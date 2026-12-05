package com.isaacishimwe.lockin;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import com.isaacishimwe.lockin.core.Packages;
import com.isaacishimwe.lockin.core.Rules;

import java.util.List;
import java.util.Set;

/**
 * Watches which app is on screen and closes it if it is locked right now.
 *
 * It only looks at the name of the app in front. The one exception is strict mode during a lock:
 * then it also checks whether a Settings or uninstall screen is showing "Lock In", so the lock
 * can't be switched off from there. It never reads, stores or sends anything else.
 *
 * If anything goes wrong in here it does nothing, so a bug leaves the phone open, never stuck.
 */
public final class LockService extends AccessibilityService {
    private static final long TICK_MS = 15_000;
    private static final long SCAN_GAP_MS = 400;
    private static final long BLOCK_GAP_MS = 800;
    private static final long KEYBOARDS_REFRESH_MS = 10 * 60_000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Store store;
    private Set<String> keyboards;
    private long keyboardsAt;
    private String front;
    private long lastScan;
    private String lastBlockedPkg;
    private long lastBlockAt;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                // A lock can start while you are already inside an app. Check the front app now and then.
                if (store != null && store.locked()) {
                    AccessibilityNodeInfo root = getRootInActiveWindow();
                    if (root != null && root.getPackageName() != null) {
                        String pkg = root.getPackageName().toString();
                        if (!ignore(pkg)) {
                            front = pkg;
                            check(pkg, root);
                        }
                    }
                }
            } catch (RuntimeException ignored) {
            }
            handler.postDelayed(this, TICK_MS);
        }
    };

    @Override
    protected void onServiceConnected() {
        store = Store.get(this);
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, TICK_MS);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        try {
            if (store == null || e == null || e.getPackageName() == null) return;
            String pkg = e.getPackageName().toString();
            int type = e.getEventType();
            if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                if (ignore(pkg)) return;
                front = pkg;
                check(pkg, null);
            } else if (type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
                // Only needed to catch "Lock In" scrolling into view on a Settings screen.
                if (!pkg.equals(front) || !Packages.isSystemControlScreen(pkg)) return;
                long now = SystemClock.uptimeMillis();
                if (now - lastScan < SCAN_GAP_MS) return;
                lastScan = now;
                check(pkg, null);
            }
        } catch (RuntimeException ignored) {
            // Never let a bug here crash or trap the phone.
        }
    }

    /** Windows that are not "an app you opened": our own screens, the status bar, keyboards. */
    private boolean ignore(String pkg) {
        if (pkg.equals(getPackageName()) || pkg.equals("com.android.systemui")) return true;
        long now = SystemClock.uptimeMillis();
        if (keyboards == null || now - keyboardsAt > KEYBOARDS_REFRESH_MS) {
            keyboards = Phone.keyboards(this);
            keyboardsAt = now;
        }
        return keyboards.contains(pkg);
    }

    private void check(String pkg, AccessibilityNodeInfo root) {
        store.checkClock();
        Rules r = store.rules;
        long now = store.now();
        if (!r.locked(now, store.zone())) return;
        if (r.isBlocked(pkg, now, store.zone()) && !Phone.alwaysOpenCached(this).contains(pkg)) {
            block(pkg, BlockedActivity.WHY_APP);
            return;
        }
        if (r.strict && Packages.isSystemControlScreen(pkg)) {
            if (root == null) root = getRootInActiveWindow();
            if (showsUs(root)) block(pkg, BlockedActivity.WHY_SETTINGS);
        }
    }

    private boolean showsUs(AccessibilityNodeInfo root) {
        if (root == null) return false;
        List<AccessibilityNodeInfo> hits = root.findAccessibilityNodeInfosByText(Packages.APP_LABEL);
        if (hits == null) return false;
        for (AccessibilityNodeInfo n : hits) {
            if (n != null && (Packages.isOurLabel(n.getText()) || Packages.isOurLabel(n.getContentDescription()))) {
                return true;
            }
        }
        return false;
    }

    private void block(String pkg, String why) {
        long now = SystemClock.uptimeMillis();
        if (pkg.equals(lastBlockedPkg) && now - lastBlockAt < BLOCK_GAP_MS) return;
        lastBlockedPkg = pkg;
        lastBlockAt = now;
        performGlobalAction(GLOBAL_ACTION_HOME);
        Intent i = new Intent(this, BlockedActivity.class)
                .putExtra(BlockedActivity.EXTRA_PKG, pkg)
                .putExtra(BlockedActivity.EXTRA_WHY, why)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        try {
            startActivity(i);
        } catch (RuntimeException ignored) {
            // Going home already closed the app.
        }
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(tick);
        super.onDestroy();
    }
}
