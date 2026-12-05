package com.isaacishimwe.lockin;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import com.isaacishimwe.lockin.core.Rules;
import com.isaacishimwe.lockin.core.Schedule;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the rules in memory for the whole app and saves every change at once.
 * The screens and the lock service run in one process, so they share this one copy.
 */
public final class Store {
    private static Store instance;

    public interface Listener {
        void onChanged();
    }

    private final SharedPreferences prefs;
    public final Rules rules = new Rules();
    private final List<Listener> listeners = new ArrayList<>();
    private long lastWall, lastElapsed, lastSavedClock;

    public static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext());
        return instance;
    }

    private Store(Context c) {
        prefs = c.getSharedPreferences("lockin", Context.MODE_PRIVATE);
        load();
    }

    public long now() {
        return System.currentTimeMillis();
    }

    public ZoneId zone() {
        return ZoneId.systemDefault();
    }

    public boolean locked() {
        return rules.locked(now(), zone());
    }

    public synchronized void addListener(Listener l) {
        listeners.add(l);
    }

    public synchronized void removeListener(Listener l) {
        listeners.remove(l);
    }

    /** Save and tell every open screen. */
    public void changed() {
        save();
        List<Listener> copy;
        synchronized (this) {
            copy = new ArrayList<>(listeners);
        }
        for (Listener l : copy) l.onChanged();
    }

    /** Called often by the service. Moves the timer if someone changed the phone's clock. */
    public void checkClock() {
        long wall = System.currentTimeMillis();
        long elapsed = SystemClock.elapsedRealtime();
        boolean moved = rules.adjustForClockChange(lastWall, lastElapsed, wall, elapsed);
        lastWall = wall;
        lastElapsed = elapsed;
        if (moved) changed();
        else if (elapsed - lastSavedClock > 60_000) {
            // Both clocks move together, so saving once a minute is enough to spot a change later.
            lastSavedClock = elapsed;
            prefs.edit().putLong("lastWall", wall).putLong("lastElapsed", elapsed).apply();
        }
    }

    private void load() {
        Rules r = rules;
        r.blocked.clear();
        r.schedules.clear();
        try {
            JSONArray apps = new JSONArray(prefs.getString("blocked", "[]"));
            for (int i = 0; i < apps.length(); i++) r.blocked.add(apps.getString(i));
            JSONArray sch = new JSONArray(prefs.getString("schedules", "[]"));
            for (int i = 0; i < sch.length(); i++) {
                JSONObject o = sch.getJSONObject(i);
                r.schedules.add(new Schedule(o.getInt("id"), o.optString("name", "Schedule"),
                        o.getInt("days"), o.getInt("start"), o.getInt("end"), o.optBoolean("on", true)));
            }
        } catch (JSONException e) {
            // A broken save should never crash the phone's lock; start from what loaded.
        }
        r.timerEnd = prefs.getLong("timerEnd", 0);
        r.pauseUntil = prefs.getLong("pauseUntil", 0);
        r.strict = prefs.getBoolean("strict", true);
        r.pinSalt = prefs.getString("pinSalt", null);
        r.pinHash = prefs.getString("pinHash", null);
        r.pinFails = prefs.getInt("pinFails", 0);
        r.pinWaitUntil = prefs.getLong("pinWaitUntil", 0);
        lastWall = prefs.getLong("lastWall", 0);
        lastElapsed = prefs.getLong("lastElapsed", 0);
    }

    private void save() {
        Rules r = rules;
        JSONArray apps = new JSONArray();
        for (String p : r.blocked) apps.put(p);
        JSONArray sch = new JSONArray();
        try {
            for (Schedule s : r.schedules) {
                sch.put(new JSONObject().put("id", s.id).put("name", s.name).put("days", s.days)
                        .put("start", s.startMin).put("end", s.endMin).put("on", s.enabled));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        // commit, not apply: a lock must be on disk before we say it started.
        prefs.edit()
                .putString("blocked", apps.toString())
                .putString("schedules", sch.toString())
                .putLong("timerEnd", r.timerEnd)
                .putLong("pauseUntil", r.pauseUntil)
                .putBoolean("strict", r.strict)
                .putString("pinSalt", r.pinSalt)
                .putString("pinHash", r.pinHash)
                .putInt("pinFails", r.pinFails)
                .putLong("pinWaitUntil", r.pinWaitUntil)
                .putLong("lastWall", lastWall)
                .putLong("lastElapsed", lastElapsed)
                .commit();
    }
}
