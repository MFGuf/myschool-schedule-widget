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
 * Supports one or multiple days in a single text:
 *   Расписание на пн 14 декабря 2026:
 *   08:30-09:15 Алгебра (к21)
 *   ...
 *
 *   Расписание на вт 15 декабря 2026:
 *   ...
 */
public final class ScheduleTextParser {

    private static final Pattern HEADER_PATTERN = Pattern.compile(
            "(?iu)^\\s*расписание\\s+на\\s+([а-яa-z]{2,4})\\s+(\\d{1,2})\\s+([а-я]+)\\s+(\\d{4})\\s*:?.*$");

    private static final Pattern LINE_PATTERN = Pattern.compile(
            "^\\s*(\\d{1,2}:\\d{2})\\s*[-–—]\\s*(\\d{1,2}:\\d{2})\\s+(.+?)\\s*$");

    private static final Pattern ROOM_PATTERN = Pattern.compile(
            "^(.*)\\s*\\(([^)]*)\\)\\s*$");

    private ScheduleTextParser() {}

    public static class ParseResult {
        public final List<ScheduleDay> days = new ArrayList<>();
        public String error;

        public boolean isOk() {
            return !days.isEmpty() && error == null;
        }
    }

    public static boolean looksLikeTextSchedule(String text) {
        if (text == null) return false;
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.contains("расписание на")
                && text.matches("(?s).*\\d{1,2}:\\d{2}\\s*[-–—]\\s*\\d{1,2}:\\d{2}.*");
    }

    public static ParseResult parse(String text) {
        ParseResult result = new ParseResult();
        if (text == null || text.trim().isEmpty()) {
            result.error = "Пустой текст";
            return result;
        }

        String normalized = text.replace('\u00A0', ' ').replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n");

        ScheduleDay current = null;
        List<Lesson> currentLessons = null;

        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;

            Matcher hm = HEADER_PATTERN.matcher(line);
            if (hm.matches()) {
                // flush previous
                if (current != null && currentLessons != null && !currentLessons.isEmpty()) {
                    finalizeDay(current, currentLessons);
                    result.days.add(current);
                }
                int dow = dowFromShort(hm.group(1));
                if (dow < 1) dow = detectDow(line);
                current = new ScheduleDay(dow > 0 ? dow : 1);
                currentLessons = new ArrayList<>();
                continue;
            }

            // skip known non-lesson lines
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.startsWith("расписание на")) {
                // header variant not matched by strict regex
                if (current != null && currentLessons != null && !currentLessons.isEmpty()) {
                    finalizeDay(current, currentLessons);
                    result.days.add(current);
                }
                int dow = detectDow(line);
                current = new ScheduleDay(dow > 0 ? dow : 1);
                currentLessons = new ArrayList<>();
                continue;
            }

            Matcher m = LINE_PATTERN.matcher(line);
            if (!m.matches()) continue;

            if (current == null) {
                // no header seen; guess from today? better skip until header or create default
                int dow = detectDow(normalized);
                current = new ScheduleDay(dow > 0 ? dow : 1);
                currentLessons = new ArrayList<>();
            }

            String start = normalizeTime(m.group(1));
            String end = normalizeTime(m.group(2));
            String rest = m.group(3).trim();

            String subject = rest;
            String room = "";
            Matcher rm = ROOM_PATTERN.matcher(rest);
            if (rm.matches()) {
                String possibleRoom = rm.group(2).trim();
                if (looksLikeRoom(possibleRoom)) {
                    subject = rm.group(1).trim();
                    room = cleanRoom(possibleRoom);
                }
            }

            Lesson lesson = new Lesson();
            lesson.setDayOfWeek(current.getDayOfWeek());
            lesson.setLessonNumber(currentLessons.size() + 1);
            lesson.setSubject(subject);
            lesson.setRoom(room);
            lesson.setTeacher("");
            lesson.setStartTime(start);
            lesson.setEndTime(end);
            currentLessons.add(lesson);
        }

        if (current != null && currentLessons != null && !currentLessons.isEmpty()) {
            finalizeDay(current, currentLessons);
            result.days.add(current);
        }

        if (result.days.isEmpty()) {
            result.error = "Не найдено ни одного урока";
        }
        return result;
    }

    private static void finalizeDay(ScheduleDay day, List<Lesson> lessons) {
        for (Lesson l : lessons) day.addLesson(l);
        for (int i = 0; i < lessons.size() - 1; i++) {
            int endMin = toMinutes(lessons.get(i).getEndTime());
            int startMin = toMinutes(lessons.get(i + 1).getStartTime());
            int gap = startMin - endMin;
            if (gap > 0) {
                day.addBreak(new BreakTime(0, day.getDayOfWeek(), lessons.get(i).getLessonNumber(), gap));
            }
        }
        day.sort();
    }

    private static boolean looksLikeRoom(String s) {
        if (s == null) return false;
        String t = s.trim();
        if (t.isEmpty()) return false;
        String lower = t.toLowerCase(Locale.ROOT);
        if (lower.startsWith("к") || lower.startsWith("каб") || lower.startsWith("№")) return true;
        return t.length() <= 30;
    }

    private static String cleanRoom(String room) {
        if (room == null) return "";
        return room.trim();
    }

    private static String normalizeTime(String t) {
        if (t == null) return "";
        String s = t.trim();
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
        // prefer short tokens near start
        if (lower.contains(" пн ") || lower.startsWith("пн ")) return 1;
        if (lower.contains(" вт ") || lower.startsWith("вт ")) return 2;
        if (lower.contains(" ср ") || lower.startsWith("ср ")) return 3;
        if (lower.contains(" чт ") || lower.startsWith("чт ")) return 4;
        if (lower.contains(" пт ") || lower.startsWith("пт ")) return 5;
        if (lower.contains(" сб ") || lower.startsWith("сб ")) return 6;
        if (lower.contains(" вс ") || lower.startsWith("вс ")) return 7;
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
