package tr.com.tks.odapanel;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Ayarlar. Parola Android Keystore anahtarıyla (AES-GCM) şifreli saklanır; PIN yalnızca tuzlu özet olarak. */
final class Config extends EwsSettings {
    // Depo herkese açık: kuruma özel adres/hesap varsayılanı yok, hepsi tablette ayarlardan girilir.
    static final String DEF_PRIMARY = "";
    static final String DEF_BACKUP = "";
    private static final String ALIAS = "odapanel-key";

    String roomName = "", roomSub = "";
    /** Web modu: doluysa tablet paneli bu sunucudan açar (ör. https://odapanel.../oda/leylak); EWS bilgileri gerekmez. */
    String serverUrl = "";

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("panel", Context.MODE_PRIVATE); }

    static Config load(Context ctx) {
        SharedPreferences p = prefs(ctx);
        Config c = new Config();
        c.roomName = p.getString("roomName", c.roomName);
        c.roomSub = p.getString("roomSub", c.roomSub);
        c.roomEmail = p.getString("roomEmail", c.roomEmail);
        c.user = p.getString("user", c.user);
        c.primaryUrl = p.getString("primaryUrl", c.primaryUrl);
        c.backupUrl = p.getString("backupUrl", c.backupUrl);
        c.serverUrl = p.getString("serverUrl", c.serverUrl);
        // Eski kurulum (1.0.15 ve öncesi): birincil exc1 idi, yedek mail.* → yedek birincile taşınır
        String oldP = c.primaryUrl, oldB = c.backupUrl;
        if (c.primaryUrl.contains("://exc1.")) { c.primaryUrl = c.backupUrl.contains("://exc1.") ? "" : c.backupUrl; c.backupUrl = ""; }
        if (c.backupUrl.contains("://exc1.") || c.backupUrl.equalsIgnoreCase(c.primaryUrl)) c.backupUrl = "";
        if (!oldP.equals(c.primaryUrl) || !oldB.equals(c.backupUrl)) // taşınan değer kalıcı olsun; boşsa ayarlar ekranı açılır
            p.edit().putString("primaryUrl", c.primaryUrl).putString("backupUrl", c.backupUrl).apply();
        String enc = p.getString("pwd", null);
        try {
            c.password = enc == null ? "" : decrypt(enc);
        } catch (Exception e) {
            c.password = ""; // anahtar kaybolduysa yeniden girilmeli (fail-closed)
        }
        return c;
    }

    boolean webMode() { return !serverUrl.isEmpty(); }

    boolean complete() {
        return webMode() || (!password.isEmpty() && !roomEmail.isEmpty() && !user.isEmpty() && !primaryUrl.isEmpty());
    }

    void save(Context ctx) throws Exception {
        prefs(ctx).edit().putString("roomName", roomName).putString("roomSub", roomSub)
                .putString("roomEmail", roomEmail.trim()).putString("user", user.trim())
                .putString("primaryUrl", primaryUrl.trim()).putString("backupUrl", backupUrl.trim())
                .putString("serverUrl", serverUrl.trim())
                .putString("pwd", encrypt(password)).apply();
    }

    static boolean hasPin(Context c) { return prefs(c).contains("pinHash"); }

    static void setPin(Context c, String pin) throws Exception {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        prefs(c).edit().putString("pinSalt", b64(salt)).putString("pinHash", b64(hash(salt, pin))).apply();
    }

    static boolean checkPin(Context c, String pin) throws Exception {
        SharedPreferences p = prefs(c);
        byte[] salt = Base64.decode(p.getString("pinSalt", ""), Base64.NO_WRAP);
        return MessageDigest.isEqual(hash(salt, pin), Base64.decode(p.getString("pinHash", ""), Base64.NO_WRAP));
    }

    private static byte[] hash(byte[] salt, String pin) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        d.update(salt);
        byte[] h = d.digest(pin.getBytes(StandardCharsets.UTF_8));
        for (int i = 0; i < 10000; i++) h = d.digest(h);
        return h;
    }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) return (SecretKey) ks.getKey(ALIAS, null);
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }

    private static String encrypt(String s) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key());
        return b64(c.getIV()) + ":" + b64(c.doFinal(s.getBytes(StandardCharsets.UTF_8)));
    }

    private static String decrypt(String s) throws Exception {
        String[] p = s.split(":", 2);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(p[0], Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(p[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }

    private static String b64(byte[] b) { return Base64.encodeToString(b, Base64.NO_WRAP); }
}
