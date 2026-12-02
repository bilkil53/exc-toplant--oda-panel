package tr.com.tks.odapanel;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Uygulama içi güncelleme: GitHub'daki son yayını bulur. Ağ ve kurulum SettingsActivity'de;
 * burada yalnızca birim testli saf mantık var.
 */
final class Updater {
    static final String REPO = "bilkil53/exc-toplant--oda-panel";
    static final String LATEST_API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    static final String APK_NAME = "oda-panel.apk";

    /** Son yayın bilgisi; bulunamazsa null. */
    static final class Release {
        final long code;
        final String name, apkUrl;
        Release(long code, String name, String apkUrl) { this.code = code; this.name = name; this.apkUrl = apkUrl; }
    }

    /** GitHub "releases/latest" yanıtından sürüm (v1.0.N → N) ve oda-panel.apk adresini çıkarır. */
    static Release parse(String json) {
        if (json == null) return null;
        Matcher t = Pattern.compile("\"tag_name\"\\s*:\\s*\"v?(\\d+)\\.(\\d+)\\.(\\d+)\"").matcher(json);
        if (!t.find()) return null;
        Matcher u = Pattern.compile("\"browser_download_url\"\\s*:\\s*\"(https://github\\.com/" + Pattern.quote(REPO)
                + "/releases/download/[^\"]+/" + Pattern.quote(APK_NAME) + ")\"").matcher(json);
        if (!u.find()) return null;
        return new Release(Long.parseLong(t.group(3)), t.group(1) + "." + t.group(2) + "." + t.group(3), u.group(1));
    }

    /** Yalnızca daha yeni sürüm kurulur (eşit/eski sürüme dönüş yok). */
    static boolean isNewer(Release r, long installedCode) { return r != null && r.code > installedCode; }
}
