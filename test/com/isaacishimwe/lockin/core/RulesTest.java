package com.isaacishimwe.lockin.core;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Plain Java tests, run by ./test.sh. No phone, no Gradle. */
public final class RulesTest {
    static final ZoneId Z = ZoneId.of("Africa/Kigali");
    static int passed, failed;

    static long at(String iso) {
        return LocalDateTime.parse(iso).atZone(Z).toInstant().toEpochMilli();
    }

    static void check(String name, boolean ok) {
        if (ok) passed++;
        else {
            failed++;
            System.out.println("FAIL " + name);
        }
    }

    static Schedule weekdays9to5() {
        return new Schedule(1, "Work", 0x1f, 9 * 60, 17 * 60, true);
    }

    public static void main(String[] a) {
        // 2026-12-07 is a Monday.
        String mon10 = "2026-12-07T10:00", mon18 = "2026-12-07T18:00", sat10 = "2026-12-12T10:00";

        // Schedules
        Schedule w = weekdays9to5();
        check("weekday window active", w.activeAt(LocalDateTime.parse(mon10)));
        check("after end not active", !w.activeAt(LocalDateTime.parse(mon18)));
        check("weekend not active", !w.activeAt(LocalDateTime.parse(sat10)));
        check("end is exclusive", !w.activeAt(LocalDateTime.parse("2026-12-07T17:00")));
        check("start is inclusive", w.activeAt(LocalDateTime.parse("2026-12-07T09:00")));

        Schedule night = new Schedule(2, "Night", 1 << 4, 22 * 60, 6 * 60, true); // Friday night
        check("overnight evening part", night.activeAt(LocalDateTime.parse("2026-12-11T23:00")));
        check("overnight morning part next day", night.activeAt(LocalDateTime.parse("2026-12-12T05:59")));
        check("overnight ends", !night.activeAt(LocalDateTime.parse("2026-12-12T06:00")));
        check("overnight not on thursday morning", !night.activeAt(LocalDateTime.parse("2026-12-11T05:00")));
        check("overnight end date", LocalDateTime.parse("2026-12-12T06:00")
                .equals(night.windowEndFor(LocalDateTime.parse("2026-12-11T23:30"))));
        check("disabled never active", !new Schedule(3, "x", 0x7f, 0, 600, false).activeAt(LocalDateTime.parse(mon10)));
        check("same start and end refused", new Schedule(4, "x", 0x7f, 600, 600, true).problem() != null);
        check("no days refused", new Schedule(4, "x", 0, 600, 700, true).problem() != null);
        check("describe", w.describe().equals("Mon to Fri, 09:00 to 17:00"));

        // Blocking
        Rules r = new Rules();
        r.addApp("com.zhiliaoapp.musically");
        check("not locked with no lock", !r.isBlocked("com.zhiliaoapp.musically", at(mon10), Z));
        check("schedule saved", r.saveSchedule(weekdays9to5(), at(mon18), Z) == null);
        check("blocked during schedule", r.isBlocked("com.zhiliaoapp.musically", at(mon10), Z));
        check("other apps open", !r.isBlocked("com.whatsapp", at(mon10), Z));
        check("open after schedule", !r.isBlocked("com.zhiliaoapp.musically", at(mon18), Z));
        check("null package safe", !r.isBlocked(null, at(mon10), Z));

        // Nothing weakens while locked
        check("can't remove app while locked", r.removeApp("com.zhiliaoapp.musically", at(mon10), Z) != null);
        check("can add app while locked", r.addApp("com.instagram.android") == null && r.blocked.contains("com.instagram.android"));
        check("can't delete schedule while locked", r.deleteSchedule(1, at(mon10), Z) != null);
        check("can't switch schedule off while locked", r.setScheduleEnabled(1, false, at(mon10), Z) != null);
        Schedule edit = weekdays9to5();
        edit.endMin = 10 * 60 + 30;
        check("can't edit schedule while locked", r.saveSchedule(edit, at(mon10), Z) != null);
        check("schedule unchanged", r.find(1).endMin == 17 * 60);
        check("can add new schedule while locked", r.saveSchedule(new Schedule(r.nextScheduleId(), "Eve", 0x7f, 19 * 60, 21 * 60, true), at(mon10), Z) == null);
        check("can't turn strict off while locked", r.setStrict(false, at(mon10), Z) != null && r.strict);
        check("can remove app when unlocked", r.removeApp("com.instagram.android", at(mon18), Z) == null);
        check("can delete when unlocked", r.deleteSchedule(2, at(mon18), Z) == null);

        // Timer
        Rules t = new Rules();
        long now = at(mon18);
        check("timer needs apps", t.startTimer(Rules.HOUR, now) != null);
        t.addApp("com.youtube");
        check("timer max 30 days", t.startTimer(31 * Rules.DAY, now) != null);
        check("timer starts", t.startTimer(2 * Rules.HOUR, now) == null);
        check("timer blocks", t.isBlocked("com.youtube", now + Rules.HOUR, Z));
        check("timer ends", !t.isBlocked("com.youtube", now + 2 * Rules.HOUR, Z));
        check("timer can't be shortened", t.startTimer(Rules.HOUR, now) == null && t.timerEnd == now + 2 * Rules.HOUR);
        check("timer can be extended", t.startTimer(3 * Rules.HOUR, now) == null && t.timerEnd == now + 3 * Rules.HOUR);
        check("locked until timer", t.lockedUntil(now, Z) == now + 3 * Rules.HOUR);

        // lockedUntil follows back to back locks
        Rules c = new Rules();
        c.addApp("x");
        c.saveSchedule(new Schedule(1, "a", 0x7f, 9 * 60, 12 * 60, true), at(mon18), Z);
        c.saveSchedule(new Schedule(2, "b", 0x7f, 12 * 60, 14 * 60, true), at(mon18), Z);
        check("chained schedules", c.lockedUntil(at(mon10), Z) == at("2026-12-07T14:00"));
        check("nothing locked returns 0", c.lockedUntil(at(mon18), Z) == 0);

        // Free time: schedules can never lock forever
        Rules f = new Rules();
        check("full day refused", f.saveSchedule(new Schedule(1, "a", 0x7f, 0, 23 * 60 + 30, true), at(mon18), Z) != null);
        check("23h allowed", f.saveSchedule(new Schedule(1, "a", 0x7f, 0, 23 * 60, true), at(mon18), Z) == null);
        check("filling the gap refused", f.saveSchedule(new Schedule(2, "b", 0x7f, 23 * 60, 0, true), at(mon18), Z) != null);
        check("still one schedule", f.schedules.size() == 1);
        List<Schedule> halves = new ArrayList<>();
        halves.add(new Schedule(1, "a", 0x7f, 0, 12 * 60, true));
        halves.add(new Schedule(2, "b", 0x7f, 12 * 60, 0, true));
        check("two halves of the day refused", Rules.checkFreeTime(halves) != null);
        Rules g = new Rules();
        g.saveSchedule(new Schedule(1, "a", 0x7f, 0, 23 * 60, true), at(mon18), Z);
        g.find(1).enabled = false;
        g.saveSchedule(new Schedule(2, "b", 0x7f, 22 * 60, 23 * 60 + 30, true), at(mon18), Z);
        check("re-enabling into a full day refused", g.setScheduleEnabled(1, true, at(mon18), Z) != null && !g.find(1).enabled);

        // Emergency PIN
        Rules p = new Rules();
        p.addApp("x");
        String salt = Pin.newSalt();
        check("pin must be digits", p.setPin("12ab", salt, at(mon18), Z) != null);
        check("pin set", p.setPin("4821", salt, at(mon18), Z) == null && p.hasPin());
        check("pin hash is not the pin", !p.pinHash.contains("4821"));
        p.saveSchedule(weekdays9to5(), at(mon18), Z);
        p.startTimer(5 * Rules.HOUR, at(mon10));
        check("can't change pin while locked", p.setPin("1111", salt, at(mon10), Z) != null);
        check("wrong pin refused", p.emergencyUnlock("0000", at(mon10), Z) != null && p.locked(at(mon10), Z));
        for (int i = 0; i < 4; i++) p.emergencyUnlock("0000", at(mon10), Z);
        check("pin waits after 5 fails", p.emergencyUnlock("4821", at(mon10), Z) != null && p.locked(at(mon10), Z));
        long later = at(mon10) + 11 * Rules.MINUTE;
        check("right pin unlocks", p.emergencyUnlock("4821", later, Z) == null);
        check("unlocked after pin", !p.locked(later, Z) && !p.isBlocked("x", later, Z));
        check("timer cleared", p.timerEnd == 0);
        check("schedules come back tomorrow", p.locked(at("2026-12-08T10:00"), Z));

        // Clock changes
        Rules k = new Rules();
        k.addApp("x");
        long w0 = at(mon18), e0 = 1_000_000;
        k.startTimer(Rules.HOUR, w0);
        check("normal time passing ignored", !k.adjustForClockChange(w0, e0, w0 + 10 * Rules.MINUTE, e0 + 10 * Rules.MINUTE));
        check("small drift ignored", !k.adjustForClockChange(w0, e0, w0 + 60_000, e0));
        boolean moved = k.adjustForClockChange(w0, e0, w0 + 5 * Rules.HOUR, e0 + Rules.MINUTE);
        check("clock forward moves timer", moved && k.timerEnd == w0 + 5 * Rules.HOUR - Rules.MINUTE + Rules.HOUR);
        check("still locked after clock trick", k.timerActive(w0 + 5 * Rules.HOUR + Rules.MINUTE));
        check("reboot not treated as a change", !k.adjustForClockChange(w0, e0, w0 + 9 * Rules.HOUR, 5));
        check("first run not treated as a change", !k.adjustForClockChange(0, 0, w0, e0));

        // Labels and packages
        check("exact label", Packages.isOurLabel("Lock In") && Packages.isOurLabel(" lock in "));
        check("no loose label match", !Packages.isOurLabel("Block incoming calls") && !Packages.isOurLabel("Lock Inside"));
        check("null label safe", !Packages.isOurLabel(null));
        check("settings watched", Packages.isSystemControlScreen("com.android.settings")
                && Packages.isSystemControlScreen("com.google.android.packageinstaller"));
        check("normal app not watched", !Packages.isSystemControlScreen("com.whatsapp"));
        check("dialer always open", Packages.ALWAYS_OPEN.contains("com.google.android.dialer"));
        check("clock always open", Packages.ALWAYS_OPEN.contains("com.transsion.deskclock"));
        check("contacts always open", Packages.ALWAYS_OPEN.contains("com.google.android.contacts"));

        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
