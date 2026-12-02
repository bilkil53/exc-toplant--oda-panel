package tr.com.tks.odapanel;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Tam ekran panel: tasarım WebView'da, veri her 60 sn'de EWS'den. */
public class MainActivity extends Activity {
    private static final long POLL_MS = 60_000, AUTH_BACKOFF_MS = 15 * 60_000;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final EwsClient ews = new EwsClient();
    private WebView web;
    private boolean pageReady, demo;
    /** Web modunda yüklü adres (null = yerel panel). */
    private String loadedUrl;
    private boolean errorShown;
    private final Runnable retryWeb = () -> { if (loadedUrl != null) { errorShown = false; web.loadUrl(loadedUrl); } };

    /** Web modunda sunucuya ulaşılamazsa: uyarı + çark (ayarlara her zaman girilebilsin), 30 sn'de yeniden dene. */
    private void showWebError(String why) {
        errorShown = true;
        web.loadDataWithBaseURL(null, "<html><body style='background:#F3F5F8;font-family:sans-serif;color:#71869B;margin:0;"
                + "display:flex;flex-direction:column;align-items:center;justify-content:center;height:100vh;font-size:28px'>"
                + "<div>Panel sunucusuna ulaşılamıyor · yeniden deneniyor…</div><div style='font-size:18px;margin-top:12px'>"
                + android.text.Html.escapeHtml(why) + "</div>"
                + "<button onclick='Android.openSettings()' style='position:fixed;right:16px;bottom:12px;font-size:22px;"
                + "border:0;background:none;color:#71869B'>⚙ Ayarlar</button></body></html>", "text/html", "utf-8", null);
        ui.removeCallbacks(retryWeb);
        ui.postDelayed(retryWeb, 30_000);
    }
    private volatile String lastMeetingsJson;
    private volatile long lastOk;
    private final AtomicBoolean inFlight = new AtomicBoolean();

    /** Bir sonraki sorgu, öncekinin bitişinden sonra planlanır (yığılma yok). */
    private final Runnable poll = this::refresh;

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // Yalnızca debug derlemede: CI ekran testi örnek veriyle paneli gösterir (yayın sürümünde etkisiz)
        demo = (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                && getIntent().getBooleanExtra("demo", false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
            @Override public void onPageFinished(WebView v, String u) {
                pageReady = true;
                if (loadedUrl != null) return; // web modu: sayfa veriyi sunucudan kendisi alır
                if (demo) web.evaluateJavascript("window.enableDemo()", null); else push(cachedJson());
            }

            @Override public void onReceivedError(WebView v, android.webkit.WebResourceRequest r, android.webkit.WebResourceError e) {
                if (loadedUrl != null && r.isForMainFrame()) showWebError("Bağlantı hatası");
            }

            @Override public void onReceivedHttpError(WebView v, android.webkit.WebResourceRequest r, android.webkit.WebResourceResponse e) {
                if (loadedUrl != null && r.isForMainFrame()) showWebError("Sunucu yanıtı: HTTP " + e.getStatusCode());
            }

            @Override public void onReceivedSslError(WebView v, android.webkit.SslErrorHandler h, android.net.http.SslError e) {
                h.cancel(); // sertifika hatası asla atlanmaz
                if (loadedUrl != null) showWebError("Sertifika doğrulanamadı");
            }
        });
        setContentView(web);
        web.loadDataWithBaseURL(null, asset("panel.html"), "text/html", "utf-8", null);
    }

    @Override protected void onResume() {
        super.onResume();
        hideSystemUi();
        if (demo) return;
        Config cfg = Config.load(this);
        if (!cfg.complete()) { startActivity(new Intent(this, SettingsActivity.class)); return; }
        if (cfg.webMode()) {
            ui.removeCallbacks(poll);
            if (!cfg.serverUrl.equals(loadedUrl)) { loadedUrl = cfg.serverUrl; pageReady = false; errorShown = false; web.loadUrl(loadedUrl); }
            else if (errorShown) { ui.removeCallbacks(retryWeb); ui.post(retryWeb); }
            return;
        }
        if (loadedUrl != null) { // web modundan yerel moda dönüş
            loadedUrl = null;
            ui.removeCallbacks(retryWeb);
            pageReady = false;
            web.loadDataWithBaseURL(null, asset("panel.html"), "text/html", "utf-8", null);
        }
        ui.removeCallbacks(poll);
        if (!inFlight.get()) ui.post(poll);
    }

    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(poll); ui.removeCallbacks(retryWeb); }

    @Override protected void onDestroy() { io.shutdownNow(); web.destroy(); super.onDestroy(); }

    @SuppressLint({"MissingSuperCall", "GestureBackNavigation"})
    @Override public void onBackPressed() { /* kiosk: geri tuşu kapalı */ }

    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) hideSystemUi(); }

    @SuppressWarnings("deprecation")
    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    private void refresh() {
        if (!inFlight.compareAndSet(false, true)) return;
        io.execute(() -> {
            long next = POLL_MS;
            String json;
            Config c = Config.load(this);
            try {
                List<Ews.Meeting> ms = ews.today(c);
                lastOk = System.currentTimeMillis();
                json = PanelJson.build(c.roomName, c.roomSub, ms, true, "", today(), lastOk, ews::department);
                lastMeetingsJson = json;
                save(json);
                // Toplantılar hemen ekrana; departmanlar ardından (yavaşlarsa ekran beklemez)
                final String first = json;
                ui.post(() -> { if (loadedUrl == null) push(first); });
                if (ews.fillDepartments(c, ms)) {
                    json = PanelJson.build(c.roomName, c.roomSub, ms, true, "", today(), lastOk, ews::department);
                    lastMeetingsJson = json;
                    save(json);
                }
            } catch (EwsClient.Failure f) {
                if (f instanceof EwsClient.AuthFailure) next = AUTH_BACKOFF_MS;
                String when = lastOk > 0 ? " · son güncelleme " + new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date(lastOk)) : "";
                json = PanelJson.build(c.roomName, c.roomSub, null, false, f.getMessage() + when, today(), lastOk);
            }
            final String j = json;
            final long delay = next;
            ui.post(() -> {
                inFlight.set(false);
                if (loadedUrl != null) return; // bu arada web moduna geçildi: yerel sorgu durur
                push(j);
                if (!isFinishing()) { ui.removeCallbacks(poll); ui.postDelayed(poll, delay); }
            });
        });
    }

    private static String today() { return LocalDate.now().toString(); }

    /** Hata durumunda son başarılı toplantılar ekranda kalır; sadece durum satırı değişir. */
    private void push(String json) {
        if (pageReady && json != null) web.evaluateJavascript("window.setData(" + json + ")", null);
    }

    private File cacheFile() { return new File(getFilesDir(), "last.json"); }

    private void save(String json) {
        try { Files.write(cacheFile().toPath(), json.getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) { }
    }

    /** Önbellek yalnızca bugüne aitse kullanılır; eski günün toplantıları asla gösterilmez. */
    private String cachedJson() {
        if (lastMeetingsJson != null) return lastMeetingsJson;
        try {
            String s = new String(Files.readAllBytes(cacheFile().toPath()), StandardCharsets.UTF_8);
            if (!s.contains("\"day\":\"" + today() + "\"")) return null;
            return s.replace("\"status\":\"\"", "\"status\":\"Bağlanıyor…\"");
        } catch (Exception e) {
            return null;
        }
    }

    private String asset(String name) {
        try (InputStream in = getAssets().open(name)) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
            return new String(o.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "<h1>Panel yüklenemedi</h1>";
        }
    }

    /** JS'e açılan tek yüzey: ayarlar (PIN korumalı) ve ekran parlaklığı. */
    final class Bridge {
        @JavascriptInterface public void openSettings() {
            ui.post(() -> startActivity(new Intent(MainActivity.this, SettingsActivity.class)));
        }

        @JavascriptInterface public void setDim(final boolean dim) {
            ui.post(() -> {
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.screenBrightness = dim ? 0.01f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
                getWindow().setAttributes(lp);
            });
        }
    }
}
