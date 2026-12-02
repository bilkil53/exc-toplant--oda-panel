package tr.com.tks.odapanel;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/** PIN korumalı ayarlar. İlk açılışta PIN belirlenir. */
@SuppressLint("SetTextI18n")
public class SettingsActivity extends Activity {
    private static int fails;
    private static long lockedUntil;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout box;
    private TextView msg;
    private static final java.util.concurrent.atomic.AtomicBoolean UPDATING = new java.util.concurrent.atomic.AtomicBoolean();
    private static final long MAX_APK = 50L * 1024 * 1024;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(64, 48, 64, 48);
        sv.addView(box);
        setContentView(sv);
        if (Config.hasPin(this)) askPin(); else showForm();
    }

    private void askPin() {
        box.removeAllViews();
        title("Yönetici PIN");
        final EditText pin = field("PIN", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        msg = new TextView(this);
        box.addView(msg);
        button("Giriş", () -> {
            if (SystemClock.elapsedRealtime() < lockedUntil) { msg.setText("Çok fazla hatalı deneme. 5 dakika bekleyin."); return; }
            try {
                if (Config.checkPin(this, pin.getText().toString())) { fails = 0; showForm(); return; }
            } catch (Exception ignored) { }
            if (++fails >= 5) { fails = 0; lockedUntil = SystemClock.elapsedRealtime() + 5 * 60_000; }
            msg.setText("PIN hatalı");
        });
        button("İptal", this::finish);
    }

    private void showForm() {
        box.removeAllViews();
        final Config c = Config.load(this);
        title("Oda paneli ayarları");
        TextView ver = new TextView(this);
        ver.setText("Sürüm: " + version());
        box.addView(ver);
        final EditText srv = field("Panel sunucusu – web modu (ör. https://odapanel.sirket.com.tr:8443/oda/leylak). Doluysa aşağıdaki oda/EWS alanları kullanılmaz.",
                c.serverUrl, InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_CLASS_TEXT);
        final EditText room = field("Oda adı", c.roomName, InputType.TYPE_CLASS_TEXT);
        final EditText sub = field("Alt satır", c.roomSub, InputType.TYPE_CLASS_TEXT);
        final EditText mail = field("Oda e-posta adresi", c.roomEmail, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS | InputType.TYPE_CLASS_TEXT);
        final EditText user = field("Kullanıcı (ETKİALANI\\kullanıcı)", c.user, InputType.TYPE_CLASS_TEXT);
        final EditText pwd = field(c.password.isEmpty() ? "Parola" : "Parola (boş bırakılırsa değişmez)", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText p1 = field("Birincil EWS adresi", c.primaryUrl, InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_CLASS_TEXT);
        final EditText p2 = field("Yedek EWS adresi (isteğe bağlı)", c.backupUrl, InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_CLASS_TEXT);
        final EditText pin = field(Config.hasPin(this) ? "Yeni PIN (boşsa değişmez)" : "Yönetici PIN (en az 4 hane)", "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        msg = new TextView(this);
        box.addView(msg);
        android.content.SharedPreferences sp = getSharedPreferences("panel", MODE_PRIVATE);
        String instErr = sp.getString("lastInstallError", null);
        if (instErr != null) { msg.setText(instErr); sp.edit().remove("lastInstallError").apply(); }

        Runnable apply = () -> {
            c.serverUrl = srv.getText().toString().trim();
            c.roomName = room.getText().toString();
            c.roomSub = sub.getText().toString();
            c.roomEmail = mail.getText().toString().trim();
            c.user = user.getText().toString().trim();
            if (pwd.getText().length() > 0) c.password = pwd.getText().toString();
            c.primaryUrl = p1.getText().toString().trim();
            c.backupUrl = p2.getText().toString().trim();
        };
        button("Bağlantıyı test et", () -> {
            apply.run();
            msg.setText("Deneniyor…");
            if (c.webMode()) { testServer(c.serverUrl); return; }
            new Thread(() -> {
                String r;
                EwsClient ec = new EwsClient();
                StringBuilder head = new StringBuilder("Sunucular:");
                List<Ews.Meeting> ok = null;
                for (String u : new String[]{c.primaryUrl, c.backupUrl}) {
                    if (u == null || u.isEmpty()) continue;
                    String host = u.replaceFirst("^https://", "").replaceFirst("/.*$", "");
                    long t0 = System.currentTimeMillis();
                    try {
                        List<Ews.Meeting> ms = ec.fetchFrom(u, c);
                        head.append("\n").append(host).append(" → ✓ bugün ").append(ms.size()).append(" toplantı (")
                                .append(System.currentTimeMillis() - t0).append(" ms)");
                        if (ok == null) ok = ms;
                    } catch (EwsClient.AuthFailure a) {
                        head.append("\n").append(host).append(" → ✗ ").append(a.getMessage());
                        break; // yanlış parola ile diğer sunucu denenmez (hesap kilitlenmesin)
                    } catch (EwsClient.Failure f) {
                        head.append("\n").append(host).append(" → ✗ ").append(f.getMessage())
                                .append(f.detail.isEmpty() ? "" : " (" + f.detail + ")");
                    }
                }
                try {
                    if (ok == null) throw new EwsClient.Failure("Hiçbir sunucu cevap vermedi");
                    List<Ews.Meeting> ms = ok;
                    StringBuilder sb = new StringBuilder(head).append("\n\nBaşarılı: bugün " + ms.size() + " toplantı bulundu");
                    java.text.SimpleDateFormat hm = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT);
                    for (Ews.Meeting m : ms)
                        sb.append("\n").append(hm.format(new java.util.Date(m.start)))
                                .append(" · katılımcı (ham): ").append(m.rawAttendees)
                                .append(" · kabul: ").append(m.accepted.size())
                                .append(" · davetli: ").append(m.invited.size())
                                .append(" · yanıtlar: ").append(m.responses)
                                .append(" · türler: ").append(m.rawKinds)
                                .append(" · görünen ad sayısı: ").append(m.displayNames);
                    r = sb.toString();
                } catch (EwsClient.Failure f) {
                    r = head + "\n\nBaşarısız: " + f.getMessage();
                }
                final String t = r;
                ui.post(() -> msg.setText(t));
            }).start();
        });
        button("Kaydet", () -> {
            apply.run();
            String np = pin.getText().toString();
            if (!Config.hasPin(this) && np.length() < 4) { msg.setText("En az 4 haneli PIN belirleyin"); return; }
            if (np.length() > 0 && np.length() < 4) { msg.setText("PIN en az 4 hane olmalı"); return; }
            if (c.webMode() && !c.serverUrl.matches("https://[A-Za-z0-9.-]+(:\\d{1,5})?/oda/[a-z0-9-]{1,40}")) {
                msg.setText("Sunucu adresi şu biçimde olmalı: https://sunucu:8443/oda/oda-adi"); return;
            }
            if (c.webMode()) { // web modunda Exchange bilgileri tablette tutulmaz
                c.password = ""; c.user = ""; c.roomEmail = ""; c.primaryUrl = ""; c.backupUrl = "";
            }
            if (!c.complete()) { msg.setText("Oda adresi, kullanıcı, parola ve EWS adresi zorunlu"); return; }
            if (!c.webMode() && (!c.primaryUrl.startsWith("https://") || (!c.backupUrl.isEmpty() && !c.backupUrl.startsWith("https://")))) {
                msg.setText("Adresler https:// ile başlamalı"); return;
            }
            try {
                c.save(this);
                if (np.length() >= 4) Config.setPin(this, np);
                finish();
            } catch (Exception e) {
                msg.setText("Kaydedilemedi");
            }
        });
        button("Güncellemeleri denetle", this::checkUpdate);
        button("Kapat", this::finish);
        button("Uygulamadan çık", this::finishAffinity);
    }

    /** Web modu bağlantı testi: sunucunun /api/oda/... yanıtı. */
    private void testServer(String url) {
        new Thread(() -> {
            String api = url.replaceFirst("/oda/", "/api/oda/");
            long t0 = System.currentTimeMillis();
            try {
                okhttp3.OkHttpClient http = new okhttp3.OkHttpClient.Builder()
                        .callTimeout(20, java.util.concurrent.TimeUnit.SECONDS).build();
                try (okhttp3.Response r = http.newCall(new okhttp3.Request.Builder().url(api).build()).execute()) {
                    String b = r.body().string();
                    boolean ok = r.isSuccessful() && b.contains("\"ok\":true");
                    say((ok ? "✓ " : "✗ ") + "Sunucu yanıtı: HTTP " + r.code() + " (" + (System.currentTimeMillis() - t0) + " ms)"
                            + (r.isSuccessful() && !ok ? " · sunucu Exchange'e ulaşamıyor" : ""));
                }
            } catch (javax.net.ssl.SSLException e) {
                say("✗ Sertifika doğrulanamadı (" + e.getMessage() + ")");
            } catch (Exception e) {
                say("✗ Sunucuya ulaşılamıyor (" + e.getClass().getSimpleName() + ")");
            }
        }).start();
    }

    private void say(String t) { ui.post(() -> { if (msg != null) msg.setText(t); }); }

    @SuppressWarnings("deprecation")
    private long installedCode() throws Exception {
        android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
        return android.os.Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
    }

    /** Güncelleme: GitHub son yayın → indir → paket adı, sürüm ve İMZA aynı mı → Android kurulum onayı. */
    private void checkUpdate() {
        if (!UPDATING.compareAndSet(false, true)) return;
        say("Güncelleme denetleniyor…");
        new Thread(() -> {
            java.io.File apk = new java.io.File(getCacheDir(), "update.apk");
            try {
                okhttp3.OkHttpClient http = new okhttp3.OkHttpClient.Builder()
                        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                        .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS).build();
                String json;
                try (okhttp3.Response r = http.newCall(new okhttp3.Request.Builder().url(Updater.LATEST_API)
                        .header("Accept", "application/vnd.github+json").build()).execute()) {
                    if (r.code() == 404) { say("Yayın bulunamadı (depo herkese açık mı?)"); return; }
                    if (r.code() == 403 || r.code() == 429) { say("GitHub sorgu sınırı doldu, bir saat sonra tekrar deneyin"); return; }
                    if (!r.isSuccessful()) { say("GitHub yanıtı: HTTP " + r.code()); return; }
                    json = r.body().string();
                }
                Updater.Release rel = Updater.parse(json);
                long cur = installedCode();
                if (rel == null) { say("Son yayında " + Updater.APK_NAME + " bulunamadı"); return; }
                if (!Updater.isNewer(rel, cur)) { say("Uygulama güncel (" + version() + ")"); return; }
                say("Yeni sürüm " + rel.name + " indiriliyor…");
                try (okhttp3.Response r = http.newCall(new okhttp3.Request.Builder().url(rel.apkUrl).build()).execute()) {
                    if (!r.isSuccessful()) { say("İndirme başarısız: HTTP " + r.code()); return; }
                    long total = r.body().contentLength(), done = 0, lastPct = -1;
                    if (total > MAX_APK) { say("Dosya beklenenden büyük, reddedildi"); return; }
                    try (java.io.InputStream in = r.body().byteStream(); java.io.OutputStream out = new java.io.FileOutputStream(apk)) {
                        byte[] buf = new byte[65536];
                        for (int n; (n = in.read(buf)) > 0; ) {
                            out.write(buf, 0, n);
                            done += n;
                            if (done > MAX_APK) { say("Dosya beklenenden büyük, reddedildi"); return; }
                            long pct = total > 0 ? done * 100 / total : -1;
                            if (pct >= 0 && pct / 10 != lastPct / 10) { lastPct = pct; say("İndiriliyor… %" + pct); }
                        }
                    }
                    if (total > 0 && done != total) { say("İndirme yarım kaldı, tekrar deneyin"); return; }
                }
                String bad = verify(apk, cur);
                if (bad != null) { say("Güncelleme reddedildi: " + bad); return; }
                if (!getPackageManager().canRequestPackageInstalls()) {
                    say("Bu uygulamaya 'bilinmeyen uygulama yükleme' izni verin, sonra tekrar deneyin");
                    ui.post(() -> startActivity(new android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            android.net.Uri.parse("package:" + getPackageName()))));
                    return;
                }
                install(apk);
                say("Kurulum onayı bekleniyor…");
            } catch (Exception e) {
                say("Güncelleme başarısız: " + (e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException
                        || e instanceof java.net.SocketTimeoutException ? "GitHub'a ulaşılamıyor" : e.getClass().getSimpleName()));
            } finally {
                apk.delete(); // kurulum oturumu dosyanın kopyasını tutar
                UPDATING.set(false);
            }
        }).start();
    }

    /** null = uygun; aksi halde ret sebebi. İmza farklıysa ASLA kurulmaz (fail-closed). */
    @SuppressWarnings("deprecation")
    private String verify(java.io.File apk, long cur) throws Exception {
        android.content.pm.PackageManager pm = getPackageManager();
        // Android 9 öncesi: imza listesi okunamaz. Yine de güvenli: Android güncellemede aynı imzayı zorunlu tutar,
        // setAppPackageName da başka paketi reddeder.
        if (android.os.Build.VERSION.SDK_INT < 28) return null;
        android.content.pm.PackageInfo a = pm.getPackageArchiveInfo(apk.getPath(), android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
        if (a == null || a.signingInfo == null) return "dosya okunamadı";
        if (!getPackageName().equals(a.packageName)) return "farklı uygulama";
        if (a.getLongVersionCode() <= cur) return "sürüm eski";
        android.content.pm.PackageInfo me = pm.getPackageInfo(getPackageName(), android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
        if (me.signingInfo == null) return "imza okunamadı";
        java.util.Set<String> mine = new java.util.HashSet<>(), theirs = new java.util.HashSet<>();
        for (android.content.pm.Signature s : me.signingInfo.getApkContentsSigners()) mine.add(s.toCharsString());
        for (android.content.pm.Signature s : a.signingInfo.getApkContentsSigners()) theirs.add(s.toCharsString());
        return mine.equals(theirs) ? null : "imza farklı";
    }

    private void install(java.io.File apk) throws Exception {
        android.content.pm.PackageInstaller pi = getPackageManager().getPackageInstaller();
        android.content.pm.PackageInstaller.SessionParams p =
                new android.content.pm.PackageInstaller.SessionParams(android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(getPackageName());
        int id = pi.createSession(p);
        try (android.content.pm.PackageInstaller.Session s = pi.openSession(id)) {
            try {
            try (java.io.InputStream in = new java.io.FileInputStream(apk); java.io.OutputStream out = s.openWrite("app", 0, apk.length())) {
                byte[] buf = new byte[65536];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                s.fsync(out);
            }
            int fl = android.app.PendingIntent.FLAG_UPDATE_CURRENT;
            if (android.os.Build.VERSION.SDK_INT >= 31) fl |= android.app.PendingIntent.FLAG_MUTABLE; // kurucu durum bilgisini ekler
            android.content.Intent status = new android.content.Intent(this, InstallReceiver.class).setAction(InstallReceiver.ACTION);
            s.commit(android.app.PendingIntent.getBroadcast(this, 1, status, fl).getIntentSender());
            } catch (Exception e) {
                s.abandon();
                throw e;
            }
        }
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private void title(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(26);
        v.setPadding(0, 0, 0, 24);
        box.addView(v);
    }

    private EditText field(String label, String value, int type) {
        TextView l = new TextView(this);
        l.setText(label);
        l.setPadding(0, 16, 0, 0);
        box.addView(l);
        EditText e = new EditText(this);
        e.setInputType(type);
        e.setText(value);
        e.setSingleLine(true);
        box.addView(e);
        return e;
    }

    private void button(String t, Runnable r) {
        Button bt = new Button(this);
        bt.setText(t);
        bt.setOnClickListener(v -> r.run());
        box.addView(bt);
    }
}
