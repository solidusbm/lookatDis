package net.sastx.lookatdis;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Intent;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/** Keeps the sign in front (2026-12-19). Fire OS has no way to choose another home launcher and Amazon has patched the
 *  tricks for disabling theirs, so the sign does what LCARS Home does on Google TV: an accessibility service that watches for
 *  the Fire TV launcher's windows and starts MainActivity over them at once. It also asks to filter the HOME key, which
 *  Google TV grants and Fire OS is believed to keep for itself; if Fire OS ever hands it over, HOME simply reopens the sign.
 *  Nothing else is touched: Settings, the keyboard, Wi-Fi dialogs and every other app pass through, so a person with the
 *  remote can still reach them from the sign's Menu page ("Let Fire TV home through"), which pauses the guard for a while.
 *  Enable with:  adb shell settings put secure enabled_accessibility_services net.sastx.lookatdis/.HomeGuardService
 *                adb shell settings put secure accessibility_enabled 1 */
public class HomeGuardService extends AccessibilityService {
    /** The Fire TV launcher (Fire OS 5 through 8) and the first-run wizard that fronts it after a factory reset. */
    static final String[] HOME_PKGS = { "com.amazon.tv.launcher", "com.amazon.firehomestarter" };
    static volatile boolean running = false;
    static volatile long pausedUntil = 0;
    long lastOpen = 0;

    @Override protected void onServiceConnected() {
        AccessibilityServiceInfo i = getServiceInfo();
        if (i == null) i = new AccessibilityServiceInfo();
        i.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        i.packageNames = HOME_PKGS;
        i.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        i.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC;
        setServiceInfo(i);
        running = true;
        open();                                                  // bound at boot: bring the sign up right away
    }
    @Override public boolean onUnbind(Intent intent) { running = false; return super.onUnbind(intent); }

    @Override protected boolean onKeyEvent(KeyEvent e) {
        if (e.getKeyCode() != KeyEvent.KEYCODE_HOME) return false;      // everything else goes on to the system
        if (System.currentTimeMillis() < pausedUntil) return false;      // paused: HOME works as Amazon meant it
        if (e.getAction() == KeyEvent.ACTION_UP && (e.getFlags() & KeyEvent.FLAG_CANCELED) == 0) open();
        return true;
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent ev) {
        if (ev.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (System.currentTimeMillis() < pausedUntil) return;
        CharSequence pkg = ev.getPackageName(); if (pkg == null) return;
        for (String p : HOME_PKGS) if (p.contentEquals(pkg)) { open(); return; }
    }
    void open() {
        long now = System.currentTimeMillis();
        if (now - lastOpen < 700) return; lastOpen = now;
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try { startActivity(i); } catch (Exception ex) { }
    }
    @Override public void onInterrupt() { }
}
