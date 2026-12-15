package com.myschool.schedulewidget.logic;

import com.myschool.schedulewidget.model.BreakTime;
import com.myschool.schedulewidget.model.Lesson;
import com.myschool.schedulewidget.model.ScheduleDay;
import com.myschool.schedulewidget.util.TimeUtils;

import java.time.LocalTime;
import java.util.List;

/**
 * Calculates the current schedule state for a given moment.
 */
public final class ScheduleCalculator {

    public enum State {
        NO_DATA,          // no schedule loaded
        NO_LESSONS,       // schedule exists but no lessons for the day
        BEFORE_SCHOOL,    // before first lesson
        IN_LESSON,        // during a lesson
        IN_BREAK,         // between lessons (break)
        AFTER_SCHOOL      // all lessons finished
    }

    public static final class Result {
        public State state = State.NO_DATA;
        public Lesson currentLesson;
        public Lesson nextLesson;
        public BreakTime currentBreak;
        public int minutesRemaining; // until end of lesson/break or until start
        public int dayOfWeek;
        public String message; // human-readable status
    }

    private ScheduleCalculator() {
    }

    public static Result calculate(ScheduleDay day, LocalTime now) {
        Result r = new Result();
        if (day == null) {
            r.state = State.NO_DATA;
            r.message = "Нет данных расписания";
            return r;
        }
        r.dayOfWeek = day.getDayOfWeek();
        List<Lesson> lessons = day.getLessons();
        if (lessons == null || lessons.isEmpty()) {
            r.state = State.NO_LESSONS;
            r.message = "Нет уроков на сегодня";
            return r;
        }

        // Ensure sorted (ScheduleDay.sort() normally does this, but be safe)
        Lesson first = lessons.get(0);
        Lesson last = lessons.get(lessons.size() - 1);
        LocalTime firstStart = TimeUtils.parseTime(first.getStartTime());
        LocalTime lastEnd = TimeUtils.parseTime(last.getEndTime());

        if (firstStart == null || lastEnd == null) {
            r.state = State.NO_DATA;
            r.message = "Ошибка данных расписания";
            return r;
        }

        if (now.isBefore(firstStart)) {
            r.state = State.BEFORE_SCHOOL;
            r.nextLesson = first;
            r.minutesRemaining = TimeUtils.minutesBetween(now, firstStart);
            r.message = "До начала уроков: " + TimeUtils.formatMinutes(r.minutesRemaining);
            return r;
        }

        if (!now.isBefore(lastEnd)) { // now >= lastEnd
            r.state = State.AFTER_SCHOOL;
            r.message = "Занятия закончились";
            r.minutesRemaining = 0;
            return r;
        }

        // Inside the school day: find current lesson or break
        for (int i = 0; i < lessons.size(); i++) {
            Lesson lesson = lessons.get(i);
            LocalTime start = TimeUtils.parseTime(lesson.getStartTime());
            LocalTime end = TimeUtils.parseTime(lesson.getEndTime());
            if (start == null || end == null) continue;

            // During lesson (inclusive start, exclusive end)
            if (!now.isBefore(start) && now.isBefore(end)) {
                r.state = State.IN_LESSON;
                r.currentLesson = lesson;
                r.minutesRemaining = TimeUtils.minutesBetween(now, end);
                r.nextLesson = (i + 1 < lessons.size()) ? lessons.get(i + 1) : null;
                r.message = "Осталось: " + TimeUtils.formatMinutes(r.minutesRemaining);
                return r;
            }

            // Between this lesson end and next lesson start => break
            if (i + 1 < lessons.size()) {
                Lesson next = lessons.get(i + 1);
                LocalTime nextStart = TimeUtils.parseTime(next.getStartTime());
                if (nextStart == null) continue;
                if (!now.isBefore(end) && now.isBefore(nextStart)) {
                    r.state = State.IN_BREAK;
                    r.currentBreak = day.getBreakAfterLesson(lesson.getLessonNumber());
                    r.nextLesson = next;
                    r.minutesRemaining = TimeUtils.minutesBetween(now, nextStart);
                    // if no explicit break object, compute duration from gap
                    if (r.currentBreak == null) {
                        r.currentBreak = new BreakTime(0, day.getDayOfWeek(), lesson.getLessonNumber(),
                                TimeUtils.minutesBetween(end, nextStart));
                    }
                    r.message = "Перемена: осталось " + TimeUtils.formatMinutes(r.minutesRemaining);
                    return r;
                }
            }
        }

        // Fallback: inside day span but not matched (gap/odd data) - treat as break-like
        // Find next lesson starting after now
        for (Lesson lesson : lessons) {
            LocalTime start = TimeUtils.parseTime(lesson.getStartTime());
            if (start != null && start.isAfter(now)) {
                r.state = State.IN_BREAK;
                r.nextLesson = lesson;
                r.minutesRemaining = TimeUtils.minutesBetween(now, start);
                r.message = "Перемена: осталось " + TimeUtils.formatMinutes(r.minutesRemaining);
                return r;
            }
        }

        r.state = State.AFTER_SCHOOL;
        r.message = "Занятия закончились";
        return r;
    }
}
