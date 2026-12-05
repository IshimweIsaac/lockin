package com.isaacishimwe.lockin.core;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * A weekly lock window, for example "Mon to Fri, 08:00 to 17:00".
 * A window can cross midnight (22:00 to 06:00): it then belongs to the day it starts on.
 * Pure Java so it can be tested without a phone.
 */
public final class Schedule {
    public int id;
    public String name;
    /** Bit 0 = Monday ... bit 6 = Sunday. */
    public int days;
    /** Minutes after midnight, 0..1439. */
    public int startMin;
    public int endMin;
    public boolean enabled = true;

    public Schedule(int id, String name, int days, int startMin, int endMin, boolean enabled) {
        this.id = id;
        this.name = name;
        this.days = days;
        this.startMin = startMin;
        this.endMin = endMin;
        this.enabled = enabled;
    }

    public Schedule copy() {
        return new Schedule(id, name, days, startMin, endMin, enabled);
    }

    public static int bit(DayOfWeek d) {
        return 1 << (d.getValue() - 1);
    }

    public boolean hasDay(DayOfWeek d) {
        return (days & bit(d)) != 0;
    }

    public boolean crossesMidnight() {
        return endMin < startMin;
    }

    /** Problems that make this schedule unusable, or null if it is fine. */
    public String problem() {
        if (days == 0) return "Pick at least one day.";
        if (startMin < 0 || startMin >= 1440 || endMin < 0 || endMin >= 1440) return "Pick a start and end time.";
        if (startMin == endMin) return "Start and end can't be the same time.";
        return null;
    }

    /** True if the lock window covers this moment. */
    public boolean activeAt(LocalDateTime t) {
        return enabled && problem() == null && windowEndFor(t) != null;
    }

    /** End of the window that covers t, or null if t is outside every window of this schedule. */
    public LocalDateTime windowEndFor(LocalDateTime t) {
        if (!enabled || problem() != null) return null;
        int m = t.getHour() * 60 + t.getMinute();
        LocalDate day = t.toLocalDate();
        if (!crossesMidnight()) {
            if (hasDay(day.getDayOfWeek()) && m >= startMin && m < endMin) {
                return day.atTime(LocalTime.of(endMin / 60, endMin % 60));
            }
            return null;
        }
        // Overnight window: tonight's part, or the morning part of a window that started yesterday.
        if (hasDay(day.getDayOfWeek()) && m >= startMin) {
            return day.plusDays(1).atTime(LocalTime.of(endMin / 60, endMin % 60));
        }
        if (hasDay(day.minusDays(1).getDayOfWeek()) && m < endMin) {
            return day.atTime(LocalTime.of(endMin / 60, endMin % 60));
        }
        return null;
    }

    /** Marks every locked minute of the week (index 0 = Monday 00:00) in the given array of 10080. */
    public void markWeek(boolean[] week) {
        if (!enabled || problem() != null) return;
        for (int d = 0; d < 7; d++) {
            if ((days & (1 << d)) == 0) continue;
            int start = d * 1440 + startMin;
            int len = crossesMidnight() ? (1440 - startMin) + endMin : endMin - startMin;
            for (int i = 0; i < len; i++) week[(start + i) % 10080] = true;
        }
    }

    public static String dayLetters(int days) {
        if (days == 0x7f) return "Every day";
        if (days == 0x1f) return "Mon to Fri";
        if (days == 0x60) return "Weekends";
        String[] n = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if ((days & (1 << i)) != 0) {
                if (b.length() > 0) b.append(", ");
                b.append(n[i]);
            }
        }
        return b.toString();
    }

    public static String hhmm(int min) {
        return String.format(java.util.Locale.US, "%02d:%02d", min / 60, min % 60);
    }

    public String describe() {
        return dayLetters(days) + ", " + hhmm(startMin) + " to " + hhmm(endMin)
                + (crossesMidnight() ? " (next day)" : "");
    }
}
