package com.myschool.schedulewidget.model;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Schedule for one day of week.
 */
public class ScheduleDay {
    private int dayOfWeek; // 1 = Monday .. 7 = Sunday
    private final List<Lesson> lessons = new ArrayList<>();
    private final List<BreakTime> breaks = new ArrayList<>();

    public ScheduleDay() {
    }

    public ScheduleDay(int dayOfWeek) {
        this.dayOfWeek = dayOfWeek;
    }

    public int getDayOfWeek() { return dayOfWeek; }
    public void setDayOfWeek(int dayOfWeek) { this.dayOfWeek = dayOfWeek; }

    public List<Lesson> getLessons() { return lessons; }
    public List<BreakTime> getBreaks() { return breaks; }

    public void addLesson(Lesson lesson) {
        lessons.add(lesson);
    }

    public void addBreak(BreakTime br) {
        breaks.add(br);
    }

    public void sort() {
        Collections.sort(lessons, new Comparator<Lesson>() {
            @Override
            public int compare(Lesson a, Lesson b) {
                if (a.getLessonNumber() != b.getLessonNumber()) {
                    return Integer.compare(a.getLessonNumber(), b.getLessonNumber());
                }
                return safe(a.getStartTime()).compareTo(safe(b.getStartTime()));
            }
        });
        Collections.sort(breaks, new Comparator<BreakTime>() {
            @Override
            public int compare(BreakTime a, BreakTime b) {
                return Integer.compare(a.getAfterLessonNumber(), b.getAfterLessonNumber());
            }
        });
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    public BreakTime getBreakAfterLesson(int lessonNumber) {
        for (BreakTime b : breaks) {
            if (b.getAfterLessonNumber() == lessonNumber) {
                return b;
            }
        }
        return null;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("dayOfWeek", dayOfWeek);
        JSONArray la = new JSONArray();
        for (Lesson l : lessons) la.put(l.toJson());
        o.put("lessons", la);
        JSONArray ba = new JSONArray();
        for (BreakTime b : breaks) ba.put(b.toJson());
        o.put("breaks", ba);
        return o;
    }

    public static ScheduleDay fromJson(JSONObject o) {
        ScheduleDay day = new ScheduleDay(o.optInt("dayOfWeek", 1));
        JSONArray la = o.optJSONArray("lessons");
        if (la != null) {
            for (int i = 0; i < la.length(); i++) {
                JSONObject lo = la.optJSONObject(i);
                if (lo != null) day.lessons.add(Lesson.fromJson(lo));
            }
        }
        JSONArray ba = o.optJSONArray("breaks");
        if (ba != null) {
            for (int i = 0; i < ba.length(); i++) {
                JSONObject bo = ba.optJSONObject(i);
                if (bo != null) day.breaks.add(BreakTime.fromJson(bo));
            }
        }
        day.sort();
        return day;
    }
}
