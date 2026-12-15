package com.myschool.schedulewidget.util;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class TimeUtils {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("d MMMM", new Locale("ru"));

    private TimeUtils() {
    }

    public static LocalTime parseTime(String hhmm) {
        if (hhmm == null || hhmm.trim().isEmpty()) return null;
        try {
            return LocalTime.parse(hhmm.trim(), TIME_FMT);
        } catch (Exception e) {
            return null;
        }
    }

    public static int minutesBetween(String start, String end) {
        LocalTime s = parseTime(start);
        LocalTime e = parseTime(end);
        if (s == null || e == null) return 0;
        int diff = (e.getHour() * 60 + e.getMinute()) - (s.getHour() * 60 + s.getMinute());
        return Math.max(diff, 0);
    }

    public static int minutesBetween(LocalTime a, LocalTime b) {
        int diff = (b.getHour() * 60 + b.getMinute()) - (a.getHour() * 60 + a.getMinute());
        return diff;
    }

    public static String formatTime(LocalTime time) {
        if (time == null) return "";
        return time.format(TIME_FMT);
    }

    public static String formatDate(LocalDate date) {
        if (date == null) return "";
        return date.format(DATE_FMT);
    }

    public static String dayOfWeekName(int dayOfWeek) {
        switch (dayOfWeek) {
            case 1: return "Понедельник";
            case 2: return "Вторник";
            case 3: return "Среда";
            case 4: return "Четверг";
            case 5: return "Пятница";
            case 6: return "Суббота";
            case 7: return "Воскресенье";
            default: return "";
        }
    }

    public static String dayOfWeekShort(int dayOfWeek) {
        switch (dayOfWeek) {
            case 1: return "Пн";
            case 2: return "Вт";
            case 3: return "Ср";
            case 4: return "Чт";
            case 5: return "Пт";
            case 6: return "Сб";
            case 7: return "Вс";
            default: return "";
        }
    }

    public static int todayDayOfWeek() {
        return LocalDate.now().getDayOfWeek().getValue(); // 1..7
    }

    public static String formatMinutes(int minutes) {
        if (minutes < 0) minutes = 0;
        int h = minutes / 60;
        int m = minutes % 60;
        if (h > 0 && m > 0) return h + " ч " + m + " мин";
        if (h > 0) return h + " ч";
        return m + " мин";
    }

    public static String formatMinutesShort(int minutes) {
        if (minutes < 0) minutes = 0;
        int h = minutes / 60;
        int m = minutes % 60;
        if (h > 0 && m > 0) return h + " ч " + m + " мин";
        if (h > 0) return h + " ч";
        return m + " мин";
    }

    public static String formatLastSync(long epochMillis) {
        if (epochMillis <= 0) return "нет";
        java.time.LocalDateTime dt = java.time.LocalDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(epochMillis),
                java.time.ZoneId.systemDefault());
        return dt.format(DateTimeFormatter.ofPattern("HH:mm"));
    }
}
