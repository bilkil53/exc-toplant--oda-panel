package tr.com.tks.odapanel;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

/**
 * Oda paneli web servisi. Exchange'i (EWS, yalnızca okuma) sunucu okur; tabletler yalnızca sayfayı açar.
 * Adresler: /oda/{oda} (panel sayfası), /api/oda/{oda} (veri), /saglik. Yalnızca GET, yalnızca izinli ağlar.
 * Kullanım: java -jar odapanel-server.jar /etc/odapanel/odapanel.properties
 */
public final class PanelServer {
    static final long POLL_S = 60, AUTH_BACKOFF_MS = 15 * 60_000L;

    static final class Room {
        final String id, name, sub;
        final EwsSettings ews = new EwsSettings();
        volatile String json;
        volatile List<Ews.Meeting> last;
        volatile long lastOk;
        Room(String id, String name, String sub) { this.id = id; this.name = name; this.sub = sub; }
    }

    private final Map<String, Room> rooms = new LinkedHashMap<>();
    private final EwsClient ews = new EwsClient();
    private final List<long[]> allow = new ArrayList<>();
    private final byte[] page;
    private volatile long authBlockedUntil;

    PanelServer(Properties p, byte[] page) {
        this.page = page;
        String al = p.getProperty("allow", "").trim();
        if (al.isEmpty()) throw new IllegalArgumentException("allow= boş: erişime izinli ağları yazın (herkese açmak için allow=*)");
        if (!"*".equals(al))
            for (String c : al.split(","))
                if (!c.trim().isEmpty()) allow.add(cidr(c.trim()));
        for (String k : p.stringPropertyNames()) {
            if (!k.startsWith("room.") || !k.endsWith(".email")) continue;
            String id = k.substring(5, k.length() - 6);
            if (!id.matches("[a-z0-9-]{1,40}")) throw new IllegalArgumentException("Geçersiz oda kimliği: " + id);
            Room r = new Room(id, p.getProperty("room." + id + ".name", id), p.getProperty("room." + id + ".sub", ""));
            r.ews.roomEmail = p.getProperty(k).trim();
            r.ews.user = req(p, "ews.user");
            r.ews.password = req(p, "ews.password");
            r.ews.primaryUrl = req(p, "ews.url");
            r.ews.backupUrl = p.getProperty("ews.backup", "").trim();
            r.json = PanelJson.build(r.name, r.sub, null, false, "Bağlanıyor…", LocalDate.now().toString(), 0);
            rooms.put(id, r);
        }
        if (rooms.isEmpty()) throw new IllegalArgumentException("Hiç oda tanımlı değil (room.<oda>.email)");
    }

    private static String req(Properties p, String k) {
        String v = p.getProperty(k, "").trim();
        if (v.isEmpty()) throw new IllegalArgumentException("Ayar eksik: " + k);
        return v;
    }

    /** "10.198.0.0/16" → {ağ, maske}. Yalnızca IPv4. */
    static long[] cidr(String s) {
        String[] a = s.split("/");
        int bits = a.length > 1 ? Integer.parseInt(a[1]) : 32;
        if (bits < 0 || bits > 32) throw new IllegalArgumentException("Geçersiz ağ: " + s);
        long mask = bits == 0 ? 0 : (0xFFFFFFFFL << (32 - bits)) & 0xFFFFFFFFL;
        return new long[]{ipv4(a[0]) & mask, mask};
    }

    static long ipv4(String ip) {
        String[] o = ip.split("\\.");
        if (o.length != 4) throw new IllegalArgumentException("IPv4 değil: " + ip);
        long v = 0;
        for (String x : o) {
            int n = Integer.parseInt(x);
            if (n < 0 || n > 255) throw new IllegalArgumentException("IPv4 değil: " + ip);
            v = (v << 8) | n;
        }
        return v;
    }

    /** allow=* ise herkes; aksi halde yalnızca listedeki ağlar (IPv6 reddedilir). */
    boolean allowed(InetAddress a) {
        if (allow.isEmpty()) return true;
        byte[] b = a.getAddress();
        if (b.length != 4) return false;
        long ip = ((b[0] & 0xFFL) << 24) | ((b[1] & 0xFFL) << 16) | ((b[2] & 0xFFL) << 8) | (b[3] & 0xFFL);
        for (long[] c : allow) if ((ip & c[1]) == c[0]) return true;
        return false;
    }

    /** Tüm odaları sırayla yeniler (tek iş parçacığı: EwsClient önbelleği paylaşılır). */
    void pollAll() {
        String today = LocalDate.now().toString();
        if (System.currentTimeMillis() < authBlockedUntil) { // bekleme: ağa gitmeden durum/gün güncel kalsın
            for (Room r : rooms.values()) fail(r, "Kimlik doğrulama başarısız – sunucu ayarlarını kontrol edin", today);
            return;
        }
        for (Room r : rooms.values()) {
            String day = today;
            try {
                List<Ews.Meeting> ms = ews.today(r.ews);
                r.last = ms;
                r.lastOk = System.currentTimeMillis();
                r.json = PanelJson.build(r.name, r.sub, ms, true, "", day, r.lastOk, ews::department);
                if (ews.fillDepartments(r.ews, ms))
                    r.json = PanelJson.build(r.name, r.sub, ms, true, "", day, r.lastOk, ews::department);
            } catch (EwsClient.AuthFailure a) {
                authBlockedUntil = System.currentTimeMillis() + AUTH_BACKOFF_MS;
                log("Kimlik doğrulama başarısız; 15 dk beklenecek (hesap kilitlenmesin)");
                for (Room x : rooms.values()) fail(x, a.getMessage(), day);
                return;
            } catch (EwsClient.Failure f) {
                log(r.id + ": " + f.getMessage() + (f.detail.isEmpty() ? "" : " (" + f.detail + ")"));
                fail(r, f.getMessage(), day);
            } catch (RuntimeException e) {
                log(r.id + ": beklenmeyen hata " + e);
                fail(r, "Sunucu hatası", day);
            }
        }
    }

    /** Hata: son başarılı toplantılar (yalnızca bugüne aitse) ekranda kalır, durum satırı uyarı verir. */
    private void fail(Room r, String msg, String day) {
        String when = r.lastOk > 0 ? " · son güncelleme " + java.time.Instant.ofEpochMilli(r.lastOk)
                .atZone(java.time.ZoneId.systemDefault()).toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")) : "";
        boolean sameDay = r.lastOk > 0 && java.time.Instant.ofEpochMilli(r.lastOk)
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString().equals(day);
        r.json = PanelJson.build(r.name, r.sub, sameDay ? r.last : new ArrayList<>(), false, msg + when, day, r.lastOk, ews::department);
    }

    void handle(HttpExchange e) throws java.io.IOException {
        try {
            if (!allowed(e.getRemoteAddress().getAddress())) { send(e, 403, "text/plain", "Erişim yok".getBytes(StandardCharsets.UTF_8)); return; }
            String m = e.getRequestMethod();
            if (!"GET".equals(m) && !"HEAD".equals(m)) { send(e, 405, "text/plain", new byte[0]); return; }
            String path = e.getRequestURI().getPath();
            if (path.length() > 1 && path.endsWith("/")) path = path.substring(0, path.length() - 1);
            if ("/saglik".equals(path)) { send(e, 200, "text/plain", "ok".getBytes(StandardCharsets.UTF_8)); return; }
            boolean api = path.startsWith("/api/oda/");
            String id = api ? path.substring(9) : path.startsWith("/oda/") ? path.substring(5) : null;
            Room r = id == null ? null : rooms.get(id);
            if (r == null) { send(e, 404, "text/plain", "Bulunamadı".getBytes(StandardCharsets.UTF_8)); return; }
            if (api) send(e, 200, "application/json; charset=utf-8", r.json.getBytes(StandardCharsets.UTF_8));
            else send(e, 200, "text/html; charset=utf-8", page);
        } finally {
            e.close();
        }
    }

    private static void send(HttpExchange e, int code, String type, byte[] body) throws java.io.IOException {
        var h = e.getResponseHeaders();
        h.set("Content-Type", type);
        h.set("Cache-Control", "no-store");
        h.set("X-Content-Type-Options", "nosniff");
        h.set("Referrer-Policy", "no-referrer");
        h.set("Strict-Transport-Security", "max-age=31536000");
        h.set("Content-Security-Policy", "default-src 'self'; img-src 'self' data:; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; frame-ancestors 'none'");
        boolean head = "HEAD".equals(e.getRequestMethod());
        e.sendResponseHeaders(code, head ? -1 : (body.length == 0 ? -1 : body.length));
        if (!head && body.length > 0) try (OutputStream o = e.getResponseBody()) { o.write(body); }
    }

    static void log(String s) { System.out.println(LocalTime.now().withNano(0) + " " + s); }

    public static void main(String[] a) throws Exception {
        if (a.length != 1) { System.err.println("Kullanım: java -jar odapanel-server.jar <ayar-dosyası>"); System.exit(2); }
        Properties p = new Properties();
        try (InputStreamReader in = new InputStreamReader(new FileInputStream(a[0]), StandardCharsets.UTF_8)) { p.load(in); }
        byte[] page;
        try (InputStream in = PanelServer.class.getResourceAsStream("/panel.html")) {
            if (in == null) throw new IllegalStateException("panel.html paketlenmemiş");
            page = in.readAllBytes();
        }
        PanelServer s = new PanelServer(p, page);

        KeyStore ks = KeyStore.getInstance("PKCS12");
        char[] pw = req(p, "tls.password").toCharArray();
        try (FileInputStream in = new FileInputStream(req(p, "tls.keystore"))) { ks.load(in, pw); }
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(ks, pw);
        java.util.Arrays.fill(pw, '\0');
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(kmf.getKeyManagers(), null, null);

        int port = Integer.parseInt(p.getProperty("listen.port", "8443").trim());
        HttpsServer http = HttpsServer.create(new InetSocketAddress(port), 32);
        http.setHttpsConfigurator(new HttpsConfigurator(tls));
        http.createContext("/", s::handle);
        http.setExecutor(Executors.newFixedThreadPool(4));

        ScheduledExecutorService poll = Executors.newSingleThreadScheduledExecutor();
        poll.scheduleWithFixedDelay(() -> {
            try { s.pollAll(); } catch (Throwable t) { log("Yenileme hatası: " + t); }
        }, 0, POLL_S, TimeUnit.SECONDS);
        http.start();
        log("Oda paneli servisi " + port + " portunda; odalar: " + s.rooms.keySet()
                + "; izinli ağlar: " + (s.allow.isEmpty() ? "HEPSİ (allow= ayarı önerilir)" : p.getProperty("allow")));
    }
}
