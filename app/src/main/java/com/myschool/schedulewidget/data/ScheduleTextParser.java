package com.myschool.schedulewidget.data;

import com.myschool.schedulewidget.model.BreakTime;
import com.myschool.schedulewidget.model.Lesson;
import com.myschool.schedulewidget.model.ScheduleDay;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses plain-text schedule shared by "Дневник / Моя школа" app.
 *
 * Expected format (one day):
 *   Расписание на вт 15 декабря 2026:
 *
 *   08:30-09:15 Основы безопасности и защиты Родины (кМалыйЗал)
 *   09:25-10:10 Геометрия (к21)
 *
 * Also tolerates minor variations (em dash, missing "к", missing room).
 */
public final class ScheduleTextParser {

    private static final Pattern HEADER_PATTERN = Pattern.compile(
            "(?iu)расписание\\s+на\\s+([а-яa-z]{2,4})\\s+(\\d{1,2})\\s+([а-я]+)\\s+(\\d{4})");

    private static final Pattern LINE_PATTERN = Pattern.compile(
            "^\\s*(\\d{1,2}:\\d{2})\\s*[-–—]\\s*(\\d{1,2}:\\d{2})\\s+(.+?)\\s*$");

    private static final Pattern ROOM_PATTERN = Pattern.compile(
            "^(.*)\\s*\\(([^)]*)\\)\\s*$");

    private ScheduleTextParser() {}

    public static class ParseResult {
        public ScheduleDay day;
        public String profileName; // null/empty if unknown
        public String error;

        public boolean isOk() {
            return day != null && error == null;
        }
    }

    public static boolean looksLikeTextSchedule(String text) {
        if (text == null) return false;
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.contains("расписание на") && lower.contains(":") && lower.matches("(?s).*\\d{1,2}:\\d{2}[-–—]\\d{1,2}:\\d{2}.*");
    }

    public static ParseResult parse(String text) {
        ParseResult result = new ParseResult();
        if (text == null || text.trim().isEmpty()) {
            result.error = "Пустой текст";
            return result;
        }

        String normalized = text.replace('\u00A0', ' ').replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n");

        int dayOfWeek = -1;
        for (String line : lines) {
            Matcher hm = HEADER_PATTERN.matcher(line.trim());
            if (hm.find()) {
                dayOfWeek = dowFromShort(hm.group(1));
                break;
            }
        }
        if (dayOfWeek < 1) {
            // Fallback: try to detect day name anywhere
            dayOfWeek = detectDow(normalized);
        }
        if (dayOfWeek < 1) {
            result.error = "Не удалось определить день недели";
            return result;
        }

        ScheduleDay day = new ScheduleDay(dayOfWeek);
        List<Lesson> lessons = new ArrayList<>();

        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            // skip header line
            if (line.toLowerCase(Locale.ROOT).startsWith("расписание на")) continue;

            Matcher m = LINE_PATTERN.matcher(line);
            if (!m.matches()) continue;

            String start = normalizeTime(m.group(1));
            String end = normalizeTime(m.group(2));
            String rest = m.group(3).trim();

            String subject = rest;
            String room = "";
            Matcher rm = ROOM_PATTERN.matcher(rest);
            if (rm.matches()) {
                String possibleRoom = rm.group(2).trim();
                // Treat as room if it looks like a room marker (starts with к/каб/№ or is short) or is the last paren group
                if (looksLikeRoom(possibleRoom)) {
                    subject = rm.group(1).trim();
                    room = cleanRoom(possibleRoom);
                }
            }

            Lesson lesson = new Lesson();
            lesson.setDayOfWeek(dayOfWeek);
            lesson.setLessonNumber(lessons.size() + 1);
            lesson.setSubject(subject);
            lesson.setRoom(room);
            lesson.setTeacher("");
            lesson.setStartTime(start);
            lesson.setEndTime(end);
            lessons.add(lesson);
        }

        if (lessons.isEmpty()) {
            result.error = "Не найдено ни одного урока";
            return result;
        }

        for (Lesson l : lessons) day.addLesson(l);

        // Derive breaks from gaps between lessons
        for (int i = 0; i < lessons.size() - 1; i++) {
            int endMin = toMinutes(lessons.get(i).getEndTime());
            int startMin = toMinutes(lessons.get(i + 1).getStartTime());
            int gap = startMin - endMin;
            if (gap > 0) {
                day.addBreak(new BreakTime(0, dayOfWeek, lessons.get(i).getLessonNumber(), gap));
            }
        }

        day.sort();
        result.day = day;
        return result;
    }

    private static boolean looksLikeRoom(String s) {
        if (s == null) return false;
        String t = s.trim();
        if (t.isEmpty()) return false;
        String lower = t.toLowerCase(Locale.ROOT);
        if (lower.startsWith("к") || lower.startsWith("каб") || lower.startsWith("№")) return true;
        // short tokens like "СпортЗал" inside parens in this app are rooms
        return t.length() <= 30;
    }

    private static String cleanRoom(String room) {
        if (room == null) return "";
        String t = room.trim();
        // Keep original (including "к" prefix style from app) but trim spaces
        return t;
    }

    private static String normalizeTime(String t) {
        if (t == null) return "";
        String s = t.trim();
        // ensure HH:mm
        String[] parts = s.split(":");
        if (parts.length != 2) return s;
        try {
            int h = Integer.parseInt(parts[0]);
            int m = Integer.parseInt(parts[1]);
            return String.format(Locale.US, "%02d:%02d", h, m);
        } catch (Exception e) {
            return s;
        }
    }

    private static int toMinutes(String hhmm) {
        try {
            String[] p = hhmm.split(":");
            return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
        } catch (Exception e) {
            return -1;
        }
    }

    private static int dowFromShort(String s) {
        if (s == null) return -1;
        String t = s.toLowerCase(Locale.ROOT).trim();
        if (t.startsWith("пн") || t.startsWith("mon")) return 1;
        if (t.startsWith("вт") || t.startsWith("tue")) return 2;
        if (t.startsWith("ср") || t.startsWith("wed")) return 3;
        if (t.startsWith("чт") || t.startsWith("thu")) return 4;
        if (t.startsWith("пт") || t.startsWith("fri")) return 5;
        if (t.startsWith("сб") || t.startsWith("sat")) return 6;
        if (t.startsWith("вс") || t.startsWith("sun")) return 7;
        return -1;
    }

    private static int detectDow(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("понедель")) return 1;
        if (lower.contains("вторник")) return 2;
        if (lower.contains("сред")) return 3;
        if (lower.contains("четверг")) return 4;
        if (lower.contains("пятниц")) return 5;
        if (lower.contains("суббот")) return 6;
        if (lower.contains("воскрес")) return 7;
        return -1;
    }
}
