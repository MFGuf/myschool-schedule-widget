package com.myschool.schedulewidget.model;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * One lesson in the schedule.
 */
public class Lesson {
    private long id;
    private int dayOfWeek; // 1 = Monday .. 7 = Sunday (java.time.DayOfWeek)
    private int lessonNumber;
    private String subject;
    private String teacher;
    private String room;
    private String startTime; // HH:mm (24h)
    private String endTime;   // HH:mm (24h)

    public Lesson() {
    }

    public Lesson(long id, int dayOfWeek, int lessonNumber, String subject,
                  String teacher, String room, String startTime, String endTime) {
        this.id = id;
        this.dayOfWeek = dayOfWeek;
        this.lessonNumber = lessonNumber;
        this.subject = subject;
        this.teacher = teacher;
        this.room = room;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public int getDayOfWeek() { return dayOfWeek; }
    public void setDayOfWeek(int dayOfWeek) { this.dayOfWeek = dayOfWeek; }

    public int getLessonNumber() { return lessonNumber; }
    public void setLessonNumber(int lessonNumber) { this.lessonNumber = lessonNumber; }

    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }

    public String getTeacher() { return teacher; }
    public void setTeacher(String teacher) { this.teacher = teacher; }

    public String getRoom() { return room; }
    public void setRoom(String room) { this.room = room; }

    public String getStartTime() { return startTime; }
    public void setStartTime(String startTime) { this.startTime = startTime; }

    public String getEndTime() { return endTime; }
    public void setEndTime(String endTime) { this.endTime = endTime; }

    public int getDurationMinutes() {
        return TimeUtil.minutesBetween(startTime, endTime);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("dayOfWeek", dayOfWeek);
        o.put("lessonNumber", lessonNumber);
        o.put("subject", subject);
        o.put("teacher", teacher == null ? "" : teacher);
        o.put("room", room == null ? "" : room);
        o.put("startTime", startTime);
        o.put("endTime", endTime);
        return o;
    }

    public static Lesson fromJson(JSONObject o) {
        Lesson l = new Lesson();
        l.id = o.optLong("id", 0);
        l.dayOfWeek = o.optInt("dayOfWeek", 1);
        l.lessonNumber = o.optInt("lessonNumber", 0);
        l.subject = o.optString("subject", "");
        l.teacher = o.optString("teacher", "");
        l.room = o.optString("room", "");
        l.startTime = o.optString("startTime", "");
        l.endTime = o.optString("endTime", "");
        return l;
    }

    /**
     * Helper to avoid circular dependency in model; actual logic lives in util.
     * Kept package-private simple parse here for model convenience.
     */
    static final class TimeUtil {
        static int minutesBetween(String start, String end) {
            if (start == null || end == null) return 0;
            int s = toMinutes(start);
            int e = toMinutes(end);
            int diff = e - s;
            return Math.max(diff, 0);
        }

        static int toMinutes(String hhmm) {
            try {
                String[] parts = hhmm.trim().split(":");
                int h = Integer.parseInt(parts[0]);
                int m = Integer.parseInt(parts[1]);
                return h * 60 + m;
            } catch (Exception e) {
                return 0;
            }
        }
    }
}
