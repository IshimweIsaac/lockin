package com.isaacishimwe.lockin;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.PowerManager;
import android.provider.Settings;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.text.TextUtils;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import com.isaacishimwe.lockin.core.Packages;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Facts about this phone: its apps, and whether Lock In is set up. */
public final class Phone {
    private Phone() {}

    public static final class App {
        public final String pkg;
        public final String label;
        /** Null if the app can be locked, otherwise why it always stays open. */
        public final String alwaysOpen;

        App(String pkg, String label, String alwaysOpen) {
            this.pkg = pkg;
            this.label = label;
            this.alwaysOpen = alwaysOpen;
        }
    }

    /** Apps that must never be locked on this phone: the fixed list plus this phone's own launcher, dialer, SMS and keyboards. */
    public static Set<String> alwaysOpen(Context c) {
        Set<String> s = new HashSet<>(Packages.ALWAYS_OPEN);
        s.add(c.getPackageName());
        PackageManager pm = c.getPackageManager();
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            for (ResolveInfo r : pm.queryIntentActivities(home, 0)) s.add(r.activityInfo.packageName);
        } catch (RuntimeException ignored) {
        }
        try {
            TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
            if (tm != null && tm.getDefaultDialerPackage() != null) s.add(tm.getDefaultDialerPackage());
        } catch (RuntimeException ignored) {
        }
        try {
            String sms = Telephony.Sms.getDefaultSmsPackage(c);
            if (sms != null) s.add(sms);
        } catch (RuntimeException ignored) {
        }
        s.addAll(keyboards(c));
        return s;
    }

    private static Set<String> openCache;
    private static long openCacheAt;

    /** Same as alwaysOpen, refreshed every few minutes, for the service that asks on every app switch. */
    public static synchronized Set<String> alwaysOpenCached(Context c) {
        long now = android.os.SystemClock.uptimeMillis();
        if (openCache == null || now - openCacheAt > 5 * 60_000) {
            openCache = alwaysOpen(c);
            openCacheAt = now;
        }
        return openCache;
    }

    public static Set<String> keyboards(Context c) {
        Set<String> s = new HashSet<>();
        try {
            InputMethodManager imm = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) for (InputMethodInfo i : imm.getEnabledInputMethodList()) s.add(i.getPackageName());
        } catch (RuntimeException ignored) {
        }
        return s;
    }

    /** Every app with an icon in the app drawer, lockable first, sorted by name. Slow: call off the main thread. */
    public static List<App> launchableApps(Context c) {
        PackageManager pm = c.getPackageManager();
        Set<String> open = alwaysOpen(c);
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> seen = new HashSet<>();
        List<App> lockable = new ArrayList<>();
        List<App> fixed = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(main, 0)) {
            String pkg = r.activityInfo.packageName;
            if (!seen.add(pkg)) continue;
            String label;
            try {
                label = String.valueOf(r.activityInfo.applicationInfo.loadLabel(pm));
            } catch (RuntimeException e) {
                label = pkg;
            }
            String why = null;
            if (pkg.equals(c.getPackageName())) why = "This app";
            else if (open.contains(pkg)) why = "Always open: calls, messages, alarms and settings must keep working";
            (why == null ? lockable : fixed).add(new App(pkg, label, why));
        }
        Collections.sort(lockable, (a, b) -> a.label.compareToIgnoreCase(b.label));
        Collections.sort(fixed, (a, b) -> a.label.compareToIgnoreCase(b.label));
        lockable.addAll(fixed);
        return lockable;
    }

    public static String label(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return String.valueOf(pm.getApplicationLabel(ai));
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    public static boolean serviceOn(Context c) {
        String list = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(list)) return false;
        ComponentName me = new ComponentName(c, LockService.class);
        TextUtils.SimpleStringSplitter split = new TextUtils.SimpleStringSplitter(':');
        split.setString(list);
        for (String s : split) {
            ComponentName cn = ComponentName.unflattenFromString(s);
            if (me.equals(cn)) return true;
        }
        return false;
    }

    public static ComponentName admin(Context c) {
        return new ComponentName(c, AdminReceiver.class);
    }

    public static boolean adminOn(Context c) {
        DevicePolicyManager dpm = (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
        return dpm != null && dpm.isAdminActive(admin(c));
    }

    public static boolean batteryOk(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return pm == null || pm.isIgnoringBatteryOptimizations(c.getPackageName());
    }
}
