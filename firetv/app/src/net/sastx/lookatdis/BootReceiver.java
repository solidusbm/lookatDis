package net.sastx.lookatdis;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Brings the sign up after a power cycle (the stick is usually powered from the TV's USB port, so "TV on" is a cold boot)
 *  and after the app is updated in place. Android only delivers BOOT_COMPLETED to an app that has been opened once since
 *  install, which install.sh does. Starting an activity from the background needs an exemption on Android 10+: the
 *  SYSTEM_ALERT_WINDOW appop granted by install.sh, or HomeGuardService being bound (either is enough; the guard's own
 *  window watch is the second road to the same place). */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        Intent i = new Intent(c, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try { c.startActivity(i); } catch (Exception e) { }
    }
}
