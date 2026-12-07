package com.isaacishimwe.lockin.core;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Which apps can never be locked, and which system screens are watched in strict mode. */
public final class Packages {
    public static final String APP_LABEL = "Lock In";

    private Packages() {}

    /**
     * Never lockable, whatever the user picks: calling, emergency, SIM tools (mobile money),
     * the system itself and settings. The phone's own launcher, dialer, SMS app and keyboards
     * are added at runtime because they differ per phone.
     */
    public static final Set<String> ALWAYS_OPEN = new HashSet<>(Arrays.asList(
            "android",
            "com.android.systemui",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.dialer",
            "com.google.android.dialer",
            "com.samsung.android.dialer",
            "com.android.contacts",
            "com.google.android.contacts",
            "com.samsung.android.app.contacts",
            "com.transsion.contacts",
            "com.android.emergencyinfo",
            // Clocks: a locked clock app could close the screen that stops a ringing alarm.
            "com.android.deskclock",
            "com.google.android.deskclock",
            "com.transsion.deskclock",
            "com.sec.android.app.clockpackage",
            "com.android.alarmclock",
            "com.oneplus.deskclock",
            "com.coloros.alarmclock",
            "com.miui.clock",
            "com.android.emergency",
            "com.google.android.apps.safetyhub",
            "com.android.stk",
            "com.android.stk2",
            "com.android.settings",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.mms",
            "com.google.android.apps.messaging",
            "com.android.incallui",
            "com.android.cellbroadcastreceiver",
            "com.google.android.cellbroadcastreceiver"
    ));

    /** Screens where someone could uninstall or switch off Lock In. Checked only during a lock in strict mode. */
    public static boolean isSystemControlScreen(String pkg) {
        if (pkg == null) return false;
        return pkg.equals("com.android.settings")
                || pkg.endsWith(".settings")
                || pkg.endsWith("packageinstaller")
                || pkg.endsWith("permissioncontroller")
                || pkg.equals("com.miui.securitycenter")
                || pkg.equals("com.transsion.phonemaster")
                || pkg.equals("com.coloros.safecenter")
                || pkg.equals("com.samsung.android.lool");
    }

    /**
     * True only for text that is exactly the app's name. A loose match would close screens like
     * "Block incoming calls", which contains the letters "lock in".
     */
    public static boolean isOurLabel(CharSequence text) {
        if (text == null) return false;
        String s = text.toString().trim();
        return s.equalsIgnoreCase(APP_LABEL);
    }
}
