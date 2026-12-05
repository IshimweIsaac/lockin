package com.isaacishimwe.lockin.core;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Everything Lock In decides lives here, with no Android code, so it can be unit tested.
 *
 * The one promise: while a lock is running, nothing can make it weaker. You can add apps,
 * add schedules or make the timer longer, but you can't remove, shorten or switch off.
 * The only early way out is the emergency PIN, held by someone you trust.
 */
public final class Rules {
    public static final long MINUTE = 60_000L;
    public static final long HOUR = 60 * MINUTE;
    public static final long DAY = 24 * HOUR;
    /** Longest timer lock. A mistake can never lock a phone for longer than this. */
    public static final long MAX_TIMER = 30 * DAY;
    /** Every day must keep at least this many unlocked minutes, so schedules can never lock forever. */
    public static final int MIN_FREE_MINUTES_PER_DAY = 60;
    public static final int PIN_MAX_FAILS = 5;
    public static final long PIN_WAIT = 10 * MINUTE;

    public final Set<String> blocked = new LinkedHashSet<>();
    public final List<Schedule> schedules = new ArrayList<>();
    /** Wall clock ms when the timer lock ends, 0 for none. */
    public long timerEnd;
    /** After an emergency unlock, schedules are paused until this wall clock ms. */
    public long pauseUntil;
    /** Block the Lock In pages in Settings (uninstall, accessibility, force stop) while locked. */
    public boolean strict = true;
    public String pinSalt;
    public String pinHash;
    public int pinFails;
    public long pinWaitUntil;

    // ---- what is locked now ----

    public boolean timerActive(long now) {
        return timerEnd > now;
    }

    public boolean scheduleActive(long now, ZoneId zone) {
        if (pauseUntil > now) return false;
        LocalDateTime t = local(now, zone);
        for (Schedule s : schedules) if (s.activeAt(t)) return true;
        return false;
    }

    public boolean locked(long now, ZoneId zone) {
        return timerActive(now) || scheduleActive(now, zone);
    }

    /** True if this app must be closed right now. */
    public boolean isBlocked(String pkg, long now, ZoneId zone) {
        return pkg != null && blocked.contains(pkg) && locked(now, zone);
    }

    /**
     * When the current lock ends (wall clock ms), following back to back schedules and the timer.
     * Returns 0 if nothing is locked.
     */
    public long lockedUntil(long now, ZoneId zone) {
        if (!locked(now, zone)) return 0;
        long t = now;
        // Walk forward through overlapping locks. Bounded so a bad state can never loop forever.
        for (int i = 0; i < 64; i++) {
            long next = t;
            if (timerEnd > t) next = Math.max(next, timerEnd);
            if (pauseUntil <= t) {
                LocalDateTime lt = local(t, zone);
                for (Schedule s : schedules) {
                    LocalDateTime end = s.windowEndFor(lt);
                    if (end != null) next = Math.max(next, end.atZone(zone).toInstant().toEpochMilli());
                }
            }
            if (next == t) return t;
            t = next;
        }
        return t;
    }

    // ---- changes: each returns null if allowed, or a reason it is refused ----

    public String addApp(String pkg) {
        blocked.add(pkg);
        return null;
    }

    public String removeApp(String pkg, long now, ZoneId zone) {
        if (locked(now, zone)) return "You can't unlock apps while a lock is running.";
        blocked.remove(pkg);
        return null;
    }

    public String startTimer(long durationMs, long now) {
        if (durationMs < MINUTE) return "Pick a longer time.";
        if (durationMs > MAX_TIMER) return "The longest lock is 30 days.";
        if (blocked.isEmpty()) return "Choose at least one app to lock first.";
        long end = now + durationMs;
        // Starting again during a lock can only make it longer.
        timerEnd = Math.max(timerEnd, end);
        return null;
    }

    /** Add a new schedule or replace one with the same id. */
    public String saveSchedule(Schedule s, long now, ZoneId zone) {
        String p = s.problem();
        if (p != null) return p;
        Schedule old = find(s.id);
        if (old != null && locked(now, zone)) return "You can't change schedules while a lock is running. You can still add new ones.";
        List<Schedule> next = new ArrayList<>(schedules);
        if (old != null) next.remove(old);
        next.add(s);
        String free = checkFreeTime(next);
        if (free != null) return free;
        schedules.clear();
        schedules.addAll(next);
        return null;
    }

    public String deleteSchedule(int id, long now, ZoneId zone) {
        if (locked(now, zone)) return "You can't delete schedules while a lock is running.";
        Schedule s = find(id);
        if (s != null) schedules.remove(s);
        return null;
    }

    public String setScheduleEnabled(int id, boolean on, long now, ZoneId zone) {
        Schedule s = find(id);
        if (s == null) return null;
        if (!on && locked(now, zone)) return "You can't switch schedules off while a lock is running.";
        if (on) {
            Schedule c = s.copy();
            c.enabled = true;
            List<Schedule> next = new ArrayList<>(schedules);
            next.set(next.indexOf(s), c);
            String free = checkFreeTime(next);
            if (free != null) return free;
        }
        s.enabled = on;
        return null;
    }

    public String setStrict(boolean on, long now, ZoneId zone) {
        if (!on && locked(now, zone)) return "You can't turn this off while a lock is running.";
        strict = on;
        return null;
    }

    public int nextScheduleId() {
        int max = 0;
        for (Schedule s : schedules) max = Math.max(max, s.id);
        return max + 1;
    }

    public Schedule find(int id) {
        for (Schedule s : schedules) if (s.id == id) return s;
        return null;
    }

    /** Schedules together must leave every day some free time, or the phone could stay locked forever. */
    public static String checkFreeTime(List<Schedule> list) {
        boolean[] week = new boolean[7 * 1440];
        for (Schedule s : list) s.markWeek(week);
        String[] names = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        for (int d = 0; d < 7; d++) {
            int free = 0;
            for (int m = 0; m < 1440; m++) if (!week[d * 1440 + m]) free++;
            if (free < MIN_FREE_MINUTES_PER_DAY) {
                return "Your schedules would lock " + names[d] + " almost all day. Leave at least one free hour every day.";
            }
        }
        return null;
    }

    // ---- emergency PIN ----

    public boolean hasPin() {
        return pinHash != null && pinSalt != null;
    }

    public String setPin(String pin, String salt, long now, ZoneId zone) {
        if (locked(now, zone)) return "You can't change the PIN while a lock is running.";
        if (pin == null || !pin.matches("\\d{4,8}")) return "The PIN must be 4 to 8 numbers.";
        pinSalt = salt;
        pinHash = Pin.hash(salt, pin);
        pinFails = 0;
        pinWaitUntil = 0;
        return null;
    }

    public String clearPin(long now, ZoneId zone) {
        if (locked(now, zone)) return "You can't remove the PIN while a lock is running.";
        pinSalt = null;
        pinHash = null;
        return null;
    }

    /** Emergency unlock: ends the timer and pauses schedules until the current lock would have ended. */
    public String emergencyUnlock(String pin, long now, ZoneId zone) {
        if (!hasPin()) return "No emergency PIN was set.";
        if (pinWaitUntil > now) {
            long mins = (pinWaitUntil - now + MINUTE - 1) / MINUTE;
            return "Too many wrong tries. Wait " + mins + " min.";
        }
        if (!Pin.matches(pinSalt, pinHash, pin)) {
            pinFails++;
            if (pinFails >= PIN_MAX_FAILS) {
                pinFails = 0;
                pinWaitUntil = now + PIN_WAIT;
                return "Wrong PIN. Too many tries, wait 10 min.";
            }
            return "Wrong PIN.";
        }
        pinFails = 0;
        long until = lockedUntil(now, zone);
        timerEnd = 0;
        pauseUntil = Math.max(pauseUntil, until);
        return null;
    }

    // ---- clock changes ----

    /**
     * Someone moving the clock forward should not end a timer early. Call this with the wall clock
     * and the time since boot from the last check and from now. Within one boot the two clocks move
     * together, so any difference is a manual clock change: the timer moves with it.
     * Returns true if the timer was adjusted.
     */
    public boolean adjustForClockChange(long lastWall, long lastElapsed, long wall, long elapsed) {
        if (lastWall == 0 || elapsed < lastElapsed) return false; // first run or rebooted
        long expected = lastWall + (elapsed - lastElapsed);
        long jump = wall - expected;
        if (Math.abs(jump) < 2 * MINUTE) return false; // normal drift and network time sync
        boolean changed = false;
        if (timerEnd > expected) {
            timerEnd += jump;
            changed = true;
        }
        if (pauseUntil > expected) {
            pauseUntil += jump;
            changed = true;
        }
        return changed;
    }

    static LocalDateTime local(long ms, ZoneId zone) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), zone);
    }
}
