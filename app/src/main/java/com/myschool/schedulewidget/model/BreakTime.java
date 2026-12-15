package com.myschool.schedulewidget.model;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Break between lessons.
 */
public class BreakTime {
    private long id;
    private int dayOfWeek; // 1 = Monday .. 7 = Sunday
    private int afterLessonNumber;
    private int durationMinutes;

    public BreakTime() {
    }

    public BreakTime(long id, int dayOfWeek, int afterLessonNumber, int durationMinutes) {
        this.id = id;
        this.dayOfWeek = dayOfWeek;
        this.afterLessonNumber = afterLessonNumber;
        this.durationMinutes = durationMinutes;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public int getDayOfWeek() { return dayOfWeek; }
    public void setDayOfWeek(int dayOfWeek) { this.dayOfWeek = dayOfWeek; }

    public int getAfterLessonNumber() { return afterLessonNumber; }
    public void setAfterLessonNumber(int afterLessonNumber) { this.afterLessonNumber = afterLessonNumber; }

    public int getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(int durationMinutes) { this.durationMinutes = durationMinutes; }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("dayOfWeek", dayOfWeek);
        o.put("afterLessonNumber", afterLessonNumber);
        o.put("durationMinutes", durationMinutes);
        return o;
    }

    public static BreakTime fromJson(JSONObject o) {
        BreakTime b = new BreakTime();
        b.id = o.optLong("id", 0);
        b.dayOfWeek = o.optInt("dayOfWeek", 1);
        b.afterLessonNumber = o.optInt("afterLessonNumber", 0);
        b.durationMinutes = o.optInt("durationMinutes", 0);
        return b;
    }
}
