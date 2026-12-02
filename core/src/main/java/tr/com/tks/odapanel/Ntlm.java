package tr.com.tks.odapanel;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** NTLMv2 (MS-NLMP) istemci tarafı: Type1 üretir, Type2'den Type3 üretir. MIC ve kanal bağlama (EPA) içerir. */
public final class Ntlm {
    static final int FLAGS = 0x00000001 | 0x00000004 | 0x00000200 | 0x00008000
            | 0x00080000 | 0x00800000 | 0x20000000 | 0x80000000; // unicode,target,ntlm,sign,ess,targetinfo,128,56
    private static final byte[] SIG = "NTLMSSP\0".getBytes(StandardCharsets.US_ASCII);

    private final String user, domain, password, workstation;
    private byte[] type1;

    public Ntlm(String domainUser, String password) {
        int i = domainUser.indexOf('\\');
        this.domain = i > 0 ? domainUser.substring(0, i) : "";
        this.user = i > 0 ? domainUser.substring(i + 1) : domainUser;
        this.password = password;
        this.workstation = "ODAPANEL";
    }

    public byte[] type1() {
        ByteBuffer b = le(32);
        b.put(SIG).putInt(1).putInt(FLAGS).putLong(0).putLong(0);
        type1 = b.array();
        return type1;
    }

    /** @param cbtHash kanal bağlama özeti (16 bayt) ya da null; @param spn örn. "HTTP/mail.ornek.com" */
    public byte[] type3(byte[] type2, byte[] cbtHash, String spn) throws Exception {
        if (type2.length < 48 || !Arrays.equals(Arrays.copyOf(type2, 8), SIG) || u32(type2, 8) != 2)
            throw new IllegalArgumentException("Geçersiz NTLM Type2");
        int flags = u32(type2, 20) & FLAGS;
        byte[] serverChallenge = Arrays.copyOfRange(type2, 24, 32);
        int tiLen = u16(type2, 40), tiOff = u32(type2, 44);
        if (tiOff < 48 || tiOff + tiLen > type2.length) throw new IllegalArgumentException("Geçersiz NTLM Type2");
        byte[] targetInfo = Arrays.copyOfRange(type2, tiOff, tiOff + tiLen);

        byte[] ts = avValue(targetInfo, 7);
        if (ts == null) ts = filetimeNow();
        byte[] clientChallenge = new byte[8];
        new SecureRandom().nextBytes(clientChallenge);
        byte[] av = buildAv(targetInfo, cbtHash, spn);

        byte[] ntowf = ntowfv2(password, user, domain);
        byte[] temp = temp(ts, clientChallenge, av);
        byte[] proof = ntProof(ntowf, serverChallenge, temp);
        byte[] nt = concat(proof, temp);
        byte[] lm = new byte[24]; // sunucu zaman damgası gönderdiğinde LM yanıtı sıfır olmalı (MS-NLMP 3.1.5.1.2)
        byte[] sessionKey = hmacMd5(ntowf, proof);

        byte[] dom = utf16(domain), usr = utf16(user), ws = utf16(workstation);
        int off = 88;
        ByteBuffer b = le(off + lm.length + nt.length + dom.length + usr.length + ws.length);
        b.put(SIG).putInt(3);
        off = secbuf(b, lm.length, off);
        off = secbuf(b, nt.length, off);
        off = secbuf(b, dom.length, off);
        off = secbuf(b, usr.length, off);
        off = secbuf(b, ws.length, off);
        secbuf(b, 0, off);
        b.putInt(flags).putLong(0).put(new byte[16]);
        b.put(lm).put(nt).put(dom).put(usr).put(ws);
        byte[] t3 = b.array();
        byte[] mic = hmacMd5(sessionKey, concat(concat(type1 != null ? type1 : type1(), type2), t3));
        System.arraycopy(mic, 0, t3, 72, 16);
        return t3;
    }

    /** RFC 5929 tls-server-end-point + MS-NLMP gss_channel_bindings MD5 özeti. */
    public static byte[] channelBindingHash(byte[] certDer, String sigAlg) throws Exception {
        String a = sigAlg.toUpperCase(Locale.ROOT);
        String h = a.contains("SHA384") ? "SHA-384" : a.contains("SHA512") ? "SHA-512" : "SHA-256";
        byte[] app = concat("tls-server-end-point:".getBytes(StandardCharsets.US_ASCII),
                MessageDigest.getInstance(h).digest(certDer));
        ByteBuffer b = le(20 + app.length);
        b.putInt(0).putInt(0).putInt(0).putInt(0).putInt(app.length).put(app);
        return MessageDigest.getInstance("MD5").digest(b.array());
    }

    static byte[] buildAv(byte[] ti, byte[] cbt, String spn) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int p = 0;
        while (p + 4 <= ti.length) {
            int id = u16(ti, p), len = u16(ti, p + 2);
            if (id == 0) break;
            if (id != 6 && id != 9 && id != 10) o.write(ti, p, 4 + len);
            p += 4 + len;
        }
        writeAv(o, 6, le(4).putInt(2).array()); // MIC mevcut
        if (cbt != null) writeAv(o, 10, cbt);
        if (spn != null) writeAv(o, 9, utf16(spn));
        writeAv(o, 0, new byte[0]);
        return o.toByteArray();
    }

    static byte[] avValue(byte[] ti, int want) {
        int p = 0;
        while (p + 4 <= ti.length) {
            int id = u16(ti, p), len = u16(ti, p + 2);
            if (id == 0) return null;
            if (id == want) return Arrays.copyOfRange(ti, p + 4, p + 4 + len);
            p += 4 + len;
        }
        return null;
    }

    static byte[] ntowfv2(String pass, String user, String domain) throws Exception {
        return hmacMd5(Md4.digest(utf16(pass)), utf16(user.toUpperCase(Locale.ROOT) + domain));
    }

    static byte[] temp(byte[] ts, byte[] cc, byte[] av) {
        ByteBuffer b = le(28 + av.length + 4);
        b.put((byte) 1).put((byte) 1).putShort((short) 0).putInt(0).put(ts).put(cc).putInt(0).put(av).putInt(0);
        return b.array();
    }

    static byte[] ntProof(byte[] ntowf, byte[] serverChallenge, byte[] temp) throws Exception {
        return hmacMd5(ntowf, concat(serverChallenge, temp));
    }

    static byte[] hmacMd5(byte[] key, byte[] data) throws Exception {
        Mac m = Mac.getInstance("HmacMD5");
        m.init(new SecretKeySpec(key, "HmacMD5"));
        return m.doFinal(data);
    }

    private static byte[] filetimeNow() {
        long ft = (System.currentTimeMillis() + 11644473600000L) * 10000L;
        return le(8).putLong(ft).array();
    }

    private static void writeAv(ByteArrayOutputStream o, int id, byte[] v) {
        o.write(id & 0xff); o.write(id >> 8); o.write(v.length & 0xff); o.write(v.length >> 8);
        o.write(v, 0, v.length);
    }

    private static int secbuf(ByteBuffer b, int len, int off) {
        b.putShort((short) len).putShort((short) len).putInt(off);
        return off + len;
    }

    static byte[] utf16(String s) { return s.getBytes(StandardCharsets.UTF_16LE); }
    static ByteBuffer le(int n) { return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN); }
    static int u16(byte[] a, int o) { return (a[o] & 0xff) | (a[o + 1] & 0xff) << 8; }
    static int u32(byte[] a, int o) { return u16(a, o) | u16(a, o + 2) << 16; }
    static byte[] concat(byte[] a, byte[] b) {
        byte[] r = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }
}
