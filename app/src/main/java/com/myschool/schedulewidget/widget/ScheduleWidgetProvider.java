package com.myschool.schedulewidget.widget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import com.myschool.schedulewidget.R;
import com.myschool.schedulewidget.data.ScheduleRepository;
import com.myschool.schedulewidget.logic.ScheduleCalculator;
import com.myschool.schedulewidget.model.BreakTime;
import com.myschool.schedulewidget.model.Lesson;
import com.myschool.schedulewidget.model.ScheduleDay;
import com.myschool.schedulewidget.model.WidgetConfig;
import com.myschool.schedulewidget.ui.WidgetConfigActivity;
import com.myschool.schedulewidget.util.TimeUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * AppWidgetProvider for "Моя школа" schedule widget.
 * Handles both compact and full layouts based on widget size.
 */
public class ScheduleWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_MANUAL_REFRESH = "com.myschool.schedulewidget.ACTION_MANUAL_REFRESH";
    public static final String ACTION_AUTO_UPDATE = "com.myschool.schedulewidget.ACTION_AUTO_UPDATE";
    private static final String EXTRA_WIDGET_ID = "extra_widget_id";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
        scheduleNextUpdate(context);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager,
                                          int appWidgetId, Bundle newOptions) {
        updateAppWidget(context, appWidgetManager, appWidgetId);
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        ScheduleRepository repo = new ScheduleRepository(context);
        for (int id : appWidgetIds) {
            repo.deleteWidgetConfig(id);
        }
    }

    @Override
    public void onEnabled(Context context) {
        // First widget added: ensure sample data exists for demo
        new ScheduleRepository(context).ensureSampleData();
        scheduleNextUpdate(context);
    }

    @Override
    public void onDisabled(Context context) {
        cancelScheduledUpdate(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent == null || intent.getAction() == null) return;
        String action = intent.getAction();
        switch (action) {
            case ACTION_MANUAL_REFRESH:
            case ACTION_AUTO_UPDATE:
            case Intent.ACTION_BOOT_COMPLETED:
            case Intent.ACTION_TIME_CHANGED:
            case Intent.ACTION_TIMEZONE_CHANGED:
                refreshAll(context);
                break;
            default:
                break;
        }
    }

    public static void refreshAll(Context context) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(context);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(context, ScheduleWidgetProvider.class));
        if (ids != null && ids.length > 0) {
            for (int id : ids) {
                updateAppWidget(context, mgr, id);
            }
        }
        scheduleNextUpdate(context);
    }

    public static void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        ScheduleRepository repo = new ScheduleRepository(context);
        WidgetConfig config = repo.getWidgetConfig(appWidgetId);

        Bundle options = appWidgetManager.getAppWidgetOptions(appWidgetId);
        int minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH);
        int minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT);
        boolean compact = isCompact(minWidth, minHeight, config);

        RemoteViews views = compact ? buildCompact(context, repo, config, appWidgetId)
                : buildFull(context, repo, config, appWidgetId);

        // Wire up manual refresh button
        Intent refreshIntent = new Intent(context, ScheduleWidgetProvider.class);
        refreshIntent.setAction(ACTION_MANUAL_REFRESH);
        refreshIntent.putExtra(EXTRA_WIDGET_ID, appWidgetId);
        refreshIntent.setData(Uri.parse("widget://refresh/" + appWidgetId));
        PendingIntent refreshPi = PendingIntent.getBroadcast(context, appWidgetId, refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.btn_refresh, refreshPi);

        // Click on body opens config / app
        Intent openIntent = new Intent(context, WidgetConfigActivity.class);
        openIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
        openIntent.putExtra(WidgetConfigActivity.EXTRA_RECONFIGURE, true);
        openIntent.setData(Uri.parse("widget://config/" + appWidgetId));
        PendingIntent openPi = PendingIntent.getActivity(context, appWidgetId + 10000, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, openPi);

        appWidgetManager.updateAppWidget(appWidgetId, views);
    }

    private static boolean isCompact(int minWidth, int minHeight, WidgetConfig config) {
        // Respect explicit mode if user chose it; but also fall back to size.
        if (WidgetConfig.MODE_COMPACT.equals(config.getMode())) {
            // If widget is actually big, still show full
            if (minWidth >= 250 && minHeight >= 250) return false;
            return true;
        }
        // MODE_FULL or unknown: use size heuristic
        if (minWidth < 250 || minHeight < 180) return true;
        return false;
    }

    private static RemoteViews buildCompact(Context context, ScheduleRepository repo,
                                            WidgetConfig config, int appWidgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_compact);
        bindHeader(context, views, repo, config);

        ScheduleDay day = repo.getScheduleForDay(TimeUtils.todayDayOfWeek(), config.getProfileName());
        ScheduleCalculator.Result r = ScheduleCalculator.calculate(day, LocalTime.now());

        applyStatusCompact(views, r, config);
        bindLastUpdated(views, repo);
        return views;
    }

    private static RemoteViews buildFull(Context context, ScheduleRepository repo,
                                         WidgetConfig config, int appWidgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_full);
        bindHeader(context, views, repo, config);

        int today = TimeUtils.todayDayOfWeek();
        ScheduleDay day = repo.getScheduleForDay(today, config.getProfileName());
        ScheduleCalculator.Result r = ScheduleCalculator.calculate(day, LocalTime.now());

        applyStatusFull(views, r, config);
        bindLessonList(context, views, day, r, config);
        bindLastUpdated(views, repo);
        return views;
    }

    private static void bindHeader(Context context, RemoteViews views, ScheduleRepository repo, WidgetConfig config) {
        LocalDate today = LocalDate.now();
        int dow = today.getDayOfWeek().getValue();
        String title = TimeUtils.dayOfWeekName(dow) + ", " + TimeUtils.formatDate(today);
        views.setTextViewText(R.id.widget_title, title);

        String profile = config.getProfileName();
        if (profile == null || profile.trim().isEmpty()) {
            profile = repo.getDefaultProfile();
        }
        if (profile != null && !profile.trim().isEmpty()) {
            views.setTextViewText(R.id.widget_profile, profile);
            views.setViewVisibility(R.id.widget_profile, View.VISIBLE);
        } else {
            views.setViewVisibility(R.id.widget_profile, View.GONE);
        }
    }

    private static void bindLastUpdated(RemoteViews views, ScheduleRepository repo) {
        long last = repo.getLastSyncTime();
        String text = "Обновлено: " + (last > 0 ? TimeUtils.formatLastSync(last) : "—");
        views.setTextViewText(R.id.widget_updated, text);
    }

    private static void applyStatusCompact(RemoteViews views, ScheduleCalculator.Result r, WidgetConfig config) {
        // Default visibility
        views.setViewVisibility(R.id.status_block, View.VISIBLE);
        views.setViewVisibility(R.id.empty_block, View.GONE);

        switch (r.state) {
            case NO_DATA:
                views.setViewVisibility(R.id.status_block, View.GONE);
                views.setViewVisibility(R.id.empty_block, View.VISIBLE);
                views.setTextViewText(R.id.empty_message,
                        "Нет данных расписания.\nОткройте настройки виджета.");
                break;
            case NO_LESSONS:
                views.setViewVisibility(R.id.status_block, View.GONE);
                views.setViewVisibility(R.id.empty_block, View.VISIBLE);
                views.setTextViewText(R.id.empty_message, "Нет уроков на сегодня");
                break;
            case BEFORE_SCHOOL:
                views.setTextViewText(R.id.status_label, "До начала уроков");
                views.setTextViewText(R.id.status_subject, safeLessonName(r.nextLesson));
                views.setTextViewText(R.id.status_time, "Через " + TimeUtils.formatMinutes(r.minutesRemaining));
                views.setTextViewText(R.id.status_next, formatNext(r.nextLesson, config));
                break;
            case IN_LESSON:
                views.setTextViewText(R.id.status_label, "Сейчас идёт урок");
                views.setTextViewText(R.id.status_subject, safeLessonName(r.currentLesson));
                views.setTextViewText(R.id.status_time, "Осталось " + TimeUtils.formatMinutes(r.minutesRemaining));
                views.setTextViewText(R.id.status_next, formatNext(r.nextLesson, config));
                break;
            case IN_BREAK:
                views.setTextViewText(R.id.status_label, "Перемена");
                String breakInfo = "Осталось " + TimeUtils.formatMinutes(r.minutesRemaining);
                if (r.currentBreak != null && config.isShowBreaks()) {
                    breakInfo += " (из " + r.currentBreak.getDurationMinutes() + " мин)";
                }
                views.setTextViewText(R.id.status_subject, breakInfo);
                views.setTextViewText(R.id.status_time, "");
                views.setTextViewText(R.id.status_next, formatNext(r.nextLesson, config));
                break;
            case AFTER_SCHOOL:
                views.setTextViewText(R.id.status_label, "Занятия закончились");
                views.setTextViewText(R.id.status_subject, "Хорошего отдыха!");
                views.setTextViewText(R.id.status_time, "");
                views.setTextViewText(R.id.status_next, "");
                break;
        }
    }

    private static void applyStatusFull(RemoteViews views, ScheduleCalculator.Result r, WidgetConfig config) {
        views.setViewVisibility(R.id.status_block, View.VISIBLE);
        views.setViewVisibility(R.id.empty_block, View.GONE);

        switch (r.state) {
            case NO_DATA:
                views.setViewVisibility(R.id.status_block, View.GONE);
                views.setViewVisibility(R.id.empty_block, View.VISIBLE);
                views.setTextViewText(R.id.empty_message,
                        "Нет данных расписания.\nОткройте настройки виджета и загрузите расписание.");
                break;
            case NO_LESSONS:
                views.setTextViewText(R.id.status_label, "Сегодня нет уроков");
                views.setTextViewText(R.id.status_detail, "Расписание на этот день отсутствует");
                views.setViewVisibility(R.id.lessons_container, View.GONE);
                break;
            case BEFORE_SCHOOL:
                views.setTextViewText(R.id.status_label, "До начала занятий");
                views.setTextViewText(R.id.status_detail,
                        "Первый урок через " + TimeUtils.formatMinutes(r.minutesRemaining)
                                + " (" + safeLessonName(r.nextLesson) + ")");
                views.setViewVisibility(R.id.lessons_container, View.VISIBLE);
                break;
            case IN_LESSON:
                views.setTextViewText(R.id.status_label, "Сейчас: " + safeLessonName(r.currentLesson));
                String detail = "Осталось " + TimeUtils.formatMinutes(r.minutesRemaining);
                if (r.nextLesson != null) {
                    detail += " • Далее: " + safeLessonName(r.nextLesson);
                }
                views.setTextViewText(R.id.status_detail, detail);
                views.setViewVisibility(R.id.lessons_container, View.VISIBLE);
                break;
            case IN_BREAK:
                views.setTextViewText(R.id.status_label, "Перемена");
                String bDetail = "Осталось " + TimeUtils.formatMinutes(r.minutesRemaining);
                if (r.nextLesson != null) {
                    bDetail += " • Далее: " + safeLessonName(r.nextLesson)
                            + " (" + r.nextLesson.getStartTime() + ")";
                }
                views.setTextViewText(R.id.status_detail, bDetail);
                views.setViewVisibility(R.id.lessons_container, View.VISIBLE);
                break;
            case AFTER_SCHOOL:
                views.setTextViewText(R.id.status_label, "Занятия закончились");
                views.setTextViewText(R.id.status_detail, "Все уроки на сегодня прошли");
                views.setViewVisibility(R.id.lessons_container, View.VISIBLE);
                break;
        }
    }

    private static void bindLessonList(Context context, RemoteViews views, ScheduleDay day,
                                       ScheduleCalculator.Result r, WidgetConfig config) {
        // Clear previous rows
        views.removeAllViews(R.id.lessons_container);

        if (day == null || day.getLessons() == null || day.getLessons().isEmpty()) {
            views.setViewVisibility(R.id.lessons_container, View.GONE);
            return;
        }

        views.setViewVisibility(R.id.lessons_container, View.VISIBLE);
        List<Lesson> lessons = day.getLessons();

        for (int i = 0; i < lessons.size(); i++) {
            Lesson lesson = lessons.get(i);
            boolean isCurrent = (r.state == ScheduleCalculator.State.IN_LESSON
                    && r.currentLesson != null
                    && r.currentLesson.getLessonNumber() == lesson.getLessonNumber()
                    && safe(lesson.getSubject()).equals(safe(r.currentLesson.getSubject()))
                    && safe(lesson.getStartTime()).equals(safe(r.currentLesson.getStartTime())));

            RemoteViews row = new RemoteViews(context.getPackageName(), R.layout.widget_lesson_row);

            // Highlight current lesson
            row.setInt(R.id.lesson_row_root, "setBackgroundResource",
                    isCurrent ? R.drawable.bg_lesson_current : R.drawable.bg_lesson_normal);

            String num = lesson.getLessonNumber() > 0 ? String.valueOf(lesson.getLessonNumber()) : "•";
            row.setTextViewText(R.id.lesson_number, num);

            row.setTextViewText(R.id.lesson_subject, safe(lesson.getSubject()));

            String timeRange = safe(lesson.getStartTime()) + "–" + safe(lesson.getEndTime());
            row.setTextViewText(R.id.lesson_time, timeRange);

            // Duration and room/teacher info
            StringBuilder meta = new StringBuilder();
            int dur = lesson.getDurationMinutes();
            if (dur > 0) meta.append(dur).append(" мин");
            if (config.isShowRoom() && lesson.getRoom() != null && !lesson.getRoom().trim().isEmpty()) {
                if (meta.length() > 0) meta.append(" • ");
                meta.append("каб. ").append(lesson.getRoom().trim());
            }
            if (config.isShowTeacher() && lesson.getTeacher() != null && !lesson.getTeacher().trim().isEmpty()) {
                if (meta.length() > 0) meta.append(" • ");
                meta.append(lesson.getTeacher().trim());
            }
            if (meta.length() > 0) {
                row.setTextViewText(R.id.lesson_meta, meta.toString());
                row.setViewVisibility(R.id.lesson_meta, View.VISIBLE);
            } else {
                row.setViewVisibility(R.id.lesson_meta, View.GONE);
            }

            views.addView(R.id.lessons_container, row);

            // Break row after lesson
            if (config.isShowBreaks() && i < lessons.size() - 1) {
                BreakTime br = day.getBreakAfterLesson(lesson.getLessonNumber());
                int breakMinutes = 0;
                if (br != null) {
                    breakMinutes = br.getDurationMinutes();
                } else {
                    // derive from gap
                    LocalTime end = TimeUtils.parseTime(lesson.getEndTime());
                    LocalTime nextStart = TimeUtils.parseTime(lessons.get(i + 1).getStartTime());
                    if (end != null && nextStart != null) {
                        breakMinutes = TimeUtils.minutesBetween(end, nextStart);
                    }
                }
                if (breakMinutes > 0) {
                    RemoteViews breakRow = new RemoteViews(context.getPackageName(), R.layout.widget_break_row);
                    breakRow.setTextViewText(R.id.break_text, "Перемена • " + breakMinutes + " мин");
                    // highlight current break
                    boolean isCurrentBreak = (r.state == ScheduleCalculator.State.IN_BREAK
                            && r.nextLesson != null
                            && r.nextLesson.getLessonNumber() == lessons.get(i + 1).getLessonNumber());
                    breakRow.setInt(R.id.break_row_root, "setBackgroundResource",
                            isCurrentBreak ? R.drawable.bg_break_current : R.drawable.bg_break_normal);
                    views.addView(R.id.lessons_container, breakRow);
                }
            }
        }
    }

    private static String formatNext(Lesson next, WidgetConfig config) {
        if (next == null) return "Следующего урока нет";
        StringBuilder sb = new StringBuilder();
        sb.append("Далее: ").append(safe(next.getSubject()));
        if (next.getStartTime() != null && !next.getStartTime().isEmpty()) {
            sb.append(" (").append(next.getStartTime()).append(")");
        }
        return sb.toString();
    }

    private static String safeLessonName(Lesson lesson) {
        if (lesson == null) return "—";
        String s = lesson.getSubject();
        return (s == null || s.trim().isEmpty()) ? "Урок" : s;
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    // -------------------- Scheduling --------------------

    /**
     * Schedule the next widget update. Uses an alarm at the next lesson boundary
     * (or a periodic fallback) so status flips on time without draining battery.
     */
    public static void scheduleNextUpdate(Context context) {
        ScheduleRepository repo = new ScheduleRepository(context);
        long nextMillis = computeNextBoundaryMillis(repo);

        // Fallback: respect configured refresh interval (minimum across widgets), default 15 min
        int intervalMin = getMinRefreshIntervalMinutes(context, repo);
        long fallback = System.currentTimeMillis() + intervalMin * 60 * 1000L;
        long triggerAt = Math.min(nextMillis, fallback);
        if (triggerAt <= System.currentTimeMillis() + 30_000L) {
            triggerAt = System.currentTimeMillis() + 60_000L; // at least 1 min from now
        }

        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = buildUpdatePendingIntent(context);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC, triggerAt, pi);
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC, triggerAt, pi);
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC, triggerAt, pi);
            } else {
                am.setExact(AlarmManager.RTC, triggerAt, pi);
            }
        } catch (Exception e) {
            // Fallback to inexact
            am.set(AlarmManager.RTC, triggerAt, pi);
        }
    }

    private static void cancelScheduledUpdate(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        am.cancel(buildUpdatePendingIntent(context));
    }

    private static PendingIntent buildUpdatePendingIntent(Context context) {
        Intent intent = new Intent(context, ScheduleWidgetProvider.class);
        intent.setAction(ACTION_AUTO_UPDATE);
        return PendingIntent.getBroadcast(context, 9999, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static int getMinRefreshIntervalMinutes(Context context, ScheduleRepository repo) {
        int min = 15;
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(context, ScheduleWidgetProvider.class));
            if (ids != null && ids.length > 0) {
                min = Integer.MAX_VALUE;
                for (int id : ids) {
                    WidgetConfig c = repo.getWidgetConfig(id);
                    min = Math.min(min, Math.max(1, c.getRefreshIntervalMinutes()));
                }
                if (min == Integer.MAX_VALUE) min = 15;
            }
        } catch (Exception ignored) {
        }
        // Clamp to reasonable range
        if (min < 1) min = 1;
        if (min > 120) min = 120;
        return min;
    }

    /**
     * Computes the next interesting boundary (lesson start/end) timestamp in millis.
     * Returns Long.MAX_VALUE if none found.
     */
    private static long computeNextBoundaryMillis(ScheduleRepository repo) {
        if (!repo.hasData()) return Long.MAX_VALUE;
        LocalDate today = LocalDate.now();
        int dow = today.getDayOfWeek().getValue();
        ScheduleDay day = repo.getScheduleForDay(dow, repo.getDefaultProfile());
        if (day == null || day.getLessons().isEmpty()) return Long.MAX_VALUE;

        LocalTime now = LocalTime.now();
        LocalTime best = null;
        for (Lesson l : day.getLessons()) {
            LocalTime start = TimeUtils.parseTime(l.getStartTime());
            LocalTime end = TimeUtils.parseTime(l.getEndTime());
            if (start != null && start.isAfter(now)) {
                if (best == null || start.isBefore(best)) best = start;
            }
            if (end != null && end.isAfter(now)) {
                if (best == null || end.isBefore(best)) best = end;
            }
        }
        if (best == null) return Long.MAX_VALUE;
        return today.atTime(best).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
}
