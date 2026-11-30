package tr.com.tks.odapanel;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;

/**
 * Kurulum durumu (dışa kapalı alıcı). Kullanıcı onayı gerekiyorsa Android'in onay ekranını açar.
 * Başarıda bir şey yapmaz: uygulama yeniden başlar ve panel (ana ekran) açılır.
 */
public class InstallReceiver extends BroadcastReceiver {
    static final String ACTION = "tr.com.tks.odapanel.INSTALL_STATUS";

    @SuppressWarnings("deprecation")
    @Override public void onReceive(Context c, Intent i) {
        if (!ACTION.equals(i.getAction())) return;
        int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -999);
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = Build.VERSION.SDK_INT >= 33
                    ? i.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class)
                    : i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (st != PackageInstaller.STATUS_SUCCESS) {
            String m = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            c.getSharedPreferences("panel", Context.MODE_PRIVATE).edit()
                    .putString("lastInstallError", "Kurulum yapılmadı" + (m == null ? "" : ": " + m)).apply();
        }
    }
}
