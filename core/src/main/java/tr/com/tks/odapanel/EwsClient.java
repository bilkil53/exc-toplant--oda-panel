package tr.com.tks.odapanel;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLException;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** EWS'ye NTLM ile bağlanır; birincil adres başarısızsa yedeği dener. Sertifika hatasında asla atlamaz. */
final class EwsClient {
    static class Failure extends Exception {
        private static final long serialVersionUID = 1L;
        /** Yalnızca ayarlar ekranında gösterilen ayrıntı (panel ekranında değil). */
        final String detail;
        Failure(String msg) { this(msg, ""); }
        Failure(String msg, String detail) { super(msg); this.detail = detail; }
    }

    /** 401: yanlış parola vb. Yedek adres denenmez, sorgu seyrekleşir (AD hesap kilitlenmesini önlemek için). */
    static final class AuthFailure extends Failure {
        private static final long serialVersionUID = 1L;
        AuthFailure() { super("Kimlik doğrulama başarısız – ayarları kontrol edin"); }
    }

    private static final MediaType XML = MediaType.get("text/xml; charset=utf-8");
    // Windows kimlik doğrulaması HTTP/2 üzerinde çalışmaz: yalnızca HTTP/1.1.
    private final OkHttpClient http = new OkHttpClient.Builder()
            .protocols(Collections.singletonList(Protocol.HTTP_1_1))
            .connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).callTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false).retryOnConnectionFailure(false).build();

    /** Bugünün toplantıları. Önce birincil, olmazsa yedek adres. */
    List<Ews.Meeting> today(EwsSettings c) throws Failure {
        Failure first = null;
        for (String url : new String[]{c.primaryUrl, c.backupUrl}) {
            if (url == null || url.isEmpty()) continue;
            try {
                return fetch(url, c);
            } catch (AuthFailure a) {
                throw a;
            } catch (Failure f) {
                if (first != null) throw new Failure(first.getMessage() + " (yedek: " + f.getMessage() + ")");
                first = f;
            }
        }
        throw first != null ? first : new Failure("EWS adresi ayarlı değil");
    }

    private List<Ews.Meeting> fetch(String url, EwsSettings c) throws Failure {
        ZoneId z = ZoneId.systemDefault();
        LocalDate d = LocalDate.now(z);
        Instant from = d.atStartOfDay(z).toInstant(), to = d.plusDays(1).atStartOfDay(z).toInstant();
        try {
            List<String> ids = Ews.parseFindItem(post(url, c, Ews.findItem(c.roomEmail, from, to)));
            if (ids.isEmpty()) return new ArrayList<>();
            List<Ews.Meeting> ms = Ews.parseGetItem(post(url, c, Ews.getItem(ids)), c.roomEmail);
            lastUrl = url;
            return ms;
        } catch (Ews.EwsException e) {
            switch (e.code) {
                case "ErrorNonExistentMailbox": throw new Failure("Oda posta kutusu bulunamadı");
                case "ErrorAccessDenied":
                case "ErrorFolderNotFound": throw new Failure("Takvim okuma izni yok");
                default: throw new Failure("Exchange hatası: " + e.code);
            }
        } catch (UnknownHostException | ConnectException | SocketTimeoutException e) {
            throw new Failure("Sunucuya ulaşılamıyor");
        } catch (SSLException e) {
            String msg = e.getMessage() == null ? "" : e.getMessage().replaceAll("\\s+", " ");
            throw new Failure("Sertifika doğrulanamadı", msg.length() > 300 ? msg.substring(0, 300) + "…" : msg);
        } catch (Failure f) {
            throw f;
        } catch (Exception e) {
            throw new Failure("Bağlantı hatası (" + e.getClass().getSimpleName() + ")");
        }
    }

    private static final long DEPT_TTL_MS = 12 * 60 * 60_000L, DEPT_RETRY_MS = 30 * 60_000L, DEPT_BUDGET_MS = 20_000;
    private static final int DEPT_LOOKUPS_PER_POLL = 12;
    /** adres -> {departman, ""} (unvan okunmaz) ({"",""} = adres defterinde kesin eşleşme yok). */
    private final java.util.Map<String, String[]> contactCache = new java.util.HashMap<>();
    private final java.util.Map<String, Long> contactExpiry = new java.util.HashMap<>();
    private volatile String lastUrl;

    private String[] cached(String addr) {
        if (addr == null || addr.isEmpty()) return null;
        return contactCache.get(addr.toLowerCase(java.util.Locale.ROOT));
    }

    /** Önbellekteki departman (ağ yok). */
    String department(String addr) { String[] c = cached(addr); return c == null ? "" : c[0]; }

    /**
     * Eksik departmanları adres defterinden doldurur. Toplantılar ekrana çıktıktan SONRA çağrılır.
     * Önce davet edenler, sonra davetliler; şu anki/gelecek toplantılar; en fazla 12 sorgu ve 20 sn;
     * ilk hatada durur, hata önbelleğe yazılmaz.
     * @return yeni bilgi öğrenildiyse true
     */
    boolean fillDepartments(EwsSettings c, List<Ews.Meeting> ms) {
        String url = lastUrl;
        if (url == null) return false;
        long now = System.currentTimeMillis(), deadline = now + DEPT_BUDGET_MS;
        contactExpiry.values().removeIf(t -> t < now);
        contactCache.keySet().retainAll(contactExpiry.keySet());
        List<Ews.Meeting> order = new ArrayList<>();
        for (Ews.Meeting m : ms) if (m.end > now && !m.isPrivate) order.add(m);
        order.sort((a, b) -> Long.compare(a.start, b.start));
        List<String> addrs = new ArrayList<>();
        for (Ews.Meeting m : order) addrs.add(m.organizerAddr);
        for (Ews.Meeting m : order) addrs.addAll(m.invitedMail);
        int budget = DEPT_LOOKUPS_PER_POLL;
        boolean changed = false;
        for (String addr : addrs) {
            if (addr.isEmpty() || budget <= 0 || System.currentTimeMillis() > deadline) continue;
            String key = addr.toLowerCase(java.util.Locale.ROOT);
            if (contactExpiry.containsKey(key)) continue;
            budget--;
            try {
                String[] r = Ews.parseContact(post(url, c, Ews.resolveNames(addr)), addr);
                contactCache.put(key, r);
                contactExpiry.put(key, now + DEPT_TTL_MS);
                changed |= !r[0].isEmpty() || !r[1].isEmpty();
            } catch (AuthFailure | java.io.IOException e) {
                return changed; // ağ/kimlik hatası: bu tur dur, sonraki turda yeniden dene
            } catch (Exception e) {
                // yalnızca bu adreste sorun (sunucu hatası, bozuk yanıt): kısa süre boş say, diğerlerine devam
                contactCache.put(key, new String[]{"", ""});
                contactExpiry.put(key, now + DEPT_RETRY_MS);
            }
        }
        return changed;
    }

    /** Ayarlar ekranı için tek sunucudan okuma (hangi sunucunun cevap verdiğini görmek için). */
    List<Ews.Meeting> fetchFrom(String url, EwsSettings c) throws Failure { return fetch(url, c); }

    /** NTLM el sıkışması: Type1 -> 401+Type2 -> Type3 (aynı bağlantı üzerinde). */
    private String post(String url, EwsSettings c, String soap) throws Exception {
        Ntlm ntlm = new Ntlm(c.user, c.password);
        http.connectionPool().evictAll(); // NTLM bağlantıya bağlıdır: her el sıkışma taze bağlantıyla başlar
        String challenge;
        X509Certificate cert;
        try (Response r1 = http.newCall(req(url, soap, ntlm.type1())).execute()) {
            r1.body().string();
            if (r1.code() != 401) throw new Failure("Beklenmeyen yanıt: HTTP " + r1.code());
            challenge = ntlmHeader(r1);
            if (challenge == null) throw new Failure("Sunucu NTLM sunmuyor");
            if ("close".equalsIgnoreCase(r1.header("Connection"))) throw new Failure("Sunucu NTLM bağlantısını kapattı");
            cert = r1.handshake() != null && !r1.handshake().peerCertificates().isEmpty()
                    ? (X509Certificate) r1.handshake().peerCertificates().get(0) : null;
        }
        byte[] cbt = cert == null ? null : Ntlm.channelBindingHash(cert.getEncoded(), cert.getSigAlgName());
        String host = okhttp3.HttpUrl.get(url).host();
        byte[] t3 = ntlm.type3(java.util.Base64.getMimeDecoder().decode(challenge), cbt, "HTTP/" + host);
        try (Response r2 = http.newCall(req(url, soap, t3)).execute()) {
            String body = r2.body().string();
            if (r2.code() == 401) throw new AuthFailure();
            if (r2.code() >= 500 && !body.contains("Envelope")) throw new Failure("Sunucu hatası (HTTP " + r2.code() + ")");
            if (!r2.isSuccessful() && r2.code() != 500) throw new Failure("Beklenmeyen yanıt: HTTP " + r2.code());
            return body;
        }
    }

    private static Request req(String url, String soap, byte[] token) {
        return new Request.Builder().url(url).post(RequestBody.create(soap, XML))
                .header("Authorization", "NTLM " + java.util.Base64.getEncoder().encodeToString(token))
                .header("Connection", "keep-alive").build();
    }

    private static String ntlmHeader(Response r) {
        for (String h : r.headers("WWW-Authenticate"))
            if (h.startsWith("NTLM ")) return h.substring(5).trim();
        return null;
    }
}
