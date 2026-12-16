package com.myschool.schedulewidget.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.myschool.schedulewidget.model.BreakTime;
import com.myschool.schedulewidget.model.Lesson;
import com.myschool.schedulewidget.model.ScheduleDay;
import com.myschool.schedulewidget.model.WidgetConfig;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Local cache for schedule data and per-widget configuration.
 *
 * Schedule JSON format (flexible):
 * {
 *   "profiles": [
 *     {
 *       "name": "7А",
 *       "days": [
 *         {
 *           "dayOfWeek": 1,
 *           "lessons": [
 *             {"lessonNumber":1,"subject":"Математика","teacher":"Иванова И.И.","room":"201","startTime":"08:30","endTime":"09:15"}
 *           ],
 *           "breaks": [
 *             {"afterLessonNumber":1,"durationMinutes":10}
 *           ]
 *         }
 *       ]
 *     }
 *   ]
 * }
 *
 * Also accepts a flat format without "profiles" (single default profile):
 * { "days": [ ... ] } or just [ ...days... ]
 */
public class ScheduleRepository {
    private static final String PREFS = "myschool_schedule_prefs";
    private static final String KEY_SCHEDULE_JSON = "schedule_json";
    private static final String KEY_LAST_SYNC = "last_sync";
    private static final String KEY_PROFILE_NAMES = "profile_names";
    private static final String KEY_DEFAULT_PROFILE = "default_profile";

    private static final String WIDGET_PREFS = "myschool_widget_prefs";

    private final SharedPreferences prefs;
    private final SharedPreferences widgetPrefs;

    public ScheduleRepository(Context context) {
        Context app = context.getApplicationContext();
        this.prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.widgetPrefs = app.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE);
    }

    // -------------------- Schedule cache --------------------

    public synchronized void saveScheduleJson(String json) {
        prefs.edit()
                .putString(KEY_SCHEDULE_JSON, json)
                .putLong(KEY_LAST_SYNC, System.currentTimeMillis())
                .apply();
        // update profile names cache
        try {
            List<String> names = extractProfileNames(json);
            prefs.edit().putStringSet(KEY_PROFILE_NAMES, new HashSet<>(names)).apply();
            if (getDefaultProfile().isEmpty() && !names.isEmpty()) {
                prefs.edit().putString(KEY_DEFAULT_PROFILE, names.get(0)).apply();
            }
        } catch (Exception ignored) {
            // keep raw json even if profile extraction fails
        }
    }

    public synchronized String getScheduleJson() {
        return prefs.getString(KEY_SCHEDULE_JSON, null);
    }

    public synchronized long getLastSyncTime() {
        return prefs.getLong(KEY_LAST_SYNC, 0L);
    }

    public synchronized boolean hasData() {
        String json = getScheduleJson();
        return json != null && !json.trim().isEmpty();
    }

    public synchronized List<String> getProfileNames() {
        Set<String> set = prefs.getStringSet(KEY_PROFILE_NAMES, null);
        List<String> result = new ArrayList<>();
        if (set != null) result.addAll(set);
        Collections.sort(result);
        // if none cached but data exists, try to parse
        if (result.isEmpty() && hasData()) {
            result = extractProfileNames(getScheduleJson());
        }
        return result;
    }

    public synchronized String getDefaultProfile() {
        return prefs.getString(KEY_DEFAULT_PROFILE, "");
    }

    public synchronized void setDefaultProfile(String profile) {
        prefs.edit().putString(KEY_DEFAULT_PROFILE, profile == null ? "" : profile).apply();
    }

    /**
     * Returns the schedule for the given dayOfWeek (1..7) and profile.
     * If profileName is empty, uses default/first profile.
     */
    public synchronized ScheduleDay getScheduleForDay(int dayOfWeek, String profileName) {
        String json = getScheduleJson();
        if (json == null || json.trim().isEmpty()) return null;
        try {
            JSONObject root = parseRoot(json);
            JSONObject profile = selectProfile(root, profileName);
            if (profile == null) return null;
            JSONArray days = profile.optJSONArray("days");
            if (days == null) return null;
            for (int i = 0; i < days.length(); i++) {
                JSONObject d = days.optJSONObject(i);
                if (d == null) continue;
                if (d.optInt("dayOfWeek", -1) == dayOfWeek) {
                    return ScheduleDay.fromJson(d);
                }
            }
            // no entry for the day -> return empty day (no lessons)
            return new ScheduleDay(dayOfWeek);
        } catch (Exception e) {
            return null;
        }
    }

    public synchronized List<ScheduleDay> getAllDays(String profileName) {
        List<ScheduleDay> result = new ArrayList<>();
        String json = getScheduleJson();
        if (json == null || json.trim().isEmpty()) return result;
        try {
            JSONObject root = parseRoot(json);
            JSONObject profile = selectProfile(root, profileName);
            if (profile == null) return result;
            JSONArray days = profile.optJSONArray("days");
            if (days == null) return result;
            for (int i = 0; i < days.length(); i++) {
                JSONObject d = days.optJSONObject(i);
                if (d != null) result.add(ScheduleDay.fromJson(d));
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    private JSONObject parseRoot(String json) throws JSONException {
        String trimmed = json.trim();
        if (trimmed.startsWith("[")) {
            // bare array of days
            JSONObject wrapper = new JSONObject();
            JSONObject profile = new JSONObject();
            profile.put("name", "По умолчанию");
            profile.put("days", new JSONArray(trimmed));
            JSONArray profiles = new JSONArray();
            profiles.put(profile);
            wrapper.put("profiles", profiles);
            return wrapper;
        }
        JSONObject root = new JSONObject(trimmed);
        if (root.has("days") && !root.has("profiles")) {
            // single profile object
            JSONObject profile = new JSONObject();
            profile.put("name", root.optString("profileName", root.optString("name", "По умолчанию")));
            profile.put("days", root.optJSONArray("days"));
            JSONArray profiles = new JSONArray();
            profiles.put(profile);
            JSONObject wrapper = new JSONObject();
            wrapper.put("profiles", profiles);
            return wrapper;
        }
        return root;
    }

    private JSONObject selectProfile(JSONObject root, String profileName) {
        JSONArray profiles = root.optJSONArray("profiles");
        if (profiles == null || profiles.length() == 0) return null;
        String wanted = (profileName == null || profileName.trim().isEmpty())
                ? getDefaultProfile() : profileName.trim();
        // try exact match
        if (!wanted.isEmpty()) {
            for (int i = 0; i < profiles.length(); i++) {
                JSONObject p = profiles.optJSONObject(i);
                if (p != null && wanted.equals(p.optString("name", ""))) return p;
            }
        }
        // fallback to first
        return profiles.optJSONObject(0);
    }

    private List<String> extractProfileNames(String json) {
        List<String> names = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return names;
        try {
            JSONObject root = parseRoot(json);
            JSONArray profiles = root.optJSONArray("profiles");
            if (profiles == null) return names;
            for (int i = 0; i < profiles.length(); i++) {
                JSONObject p = profiles.optJSONObject(i);
                if (p != null) {
                    String name = p.optString("name", "").trim();
                    if (!name.isEmpty() && !names.contains(name)) names.add(name);
                }
            }
        } catch (Exception ignored) {
        }
        return names;
    }

    /**
     * Merges a single parsed day into the stored schedule (default profile).
     * Creates schedule/profile if missing. Used for "one day share" imports.
     */
    public synchronized void mergeDay(ScheduleDay day, String profileName) {
        if (day == null) return;
        try {
            JSONObject root;
            String json = getScheduleJson();
            if (json != null && !json.trim().isEmpty()) {
                try {
                    root = parseRoot(json);
                } catch (Exception e) {
                    root = new JSONObject();
                }
            } else {
                root = new JSONObject();
            }

            JSONArray profiles = root.optJSONArray("profiles");
            if (profiles == null) {
                profiles = new JSONArray();
                root.put("profiles", profiles);
            }

            String targetName = (profileName == null || profileName.trim().isEmpty())
                    ? getDefaultProfile() : profileName.trim();
            if (targetName.isEmpty()) targetName = "Дневник";

            JSONObject profile = null;
            for (int i = 0; i < profiles.length(); i++) {
                JSONObject p = profiles.optJSONObject(i);
                if (p != null && targetName.equals(p.optString("name", ""))) {
                    profile = p;
                    break;
                }
            }
            if (profile == null) {
                profile = new JSONObject();
                profile.put("name", targetName);
                profile.put("days", new JSONArray());
                profiles.put(profile);
            }

            JSONArray days = profile.optJSONArray("days");
            if (days == null) {
                days = new JSONArray();
                profile.put("days", days);
            }

            // Replace existing day with same dayOfWeek
            JSONArray newDays = new JSONArray();
            boolean replaced = false;
            for (int i = 0; i < days.length(); i++) {
                JSONObject d = days.optJSONObject(i);
                if (d != null && d.optInt("dayOfWeek", -1) == day.getDayOfWeek()) {
                    newDays.put(day.toJson());
                    replaced = true;
                } else if (d != null) {
                    newDays.put(d);
                }
            }
            if (!replaced) newDays.put(day.toJson());
            profile.put("days", newDays);

            saveScheduleJson(root.toString());
            if (getDefaultProfile().isEmpty()) setDefaultProfile(targetName);
        } catch (Exception ignored) {
            // as a fallback, store just this day
            try {
                JSONObject root = new JSONObject();
                JSONArray profiles = new JSONArray();
                JSONObject profile = new JSONObject();
                profile.put("name", (profileName == null || profileName.trim().isEmpty()) ? "Дневник" : profileName.trim());
                JSONArray days = new JSONArray();
                days.put(day.toJson());
                profile.put("days", days);
                profiles.put(profile);
                root.put("profiles", profiles);
                saveScheduleJson(root.toString());
            } catch (Exception ignored2) {
            }
        }
    }

    /**
     * Imports either JSON schedule or plain-text "Дневник" share.
     * Returns null on success, or error message.
     */
    public synchronized String importScheduleText(String text, String profileName) {
        if (text == null || text.trim().isEmpty()) return "Пустые данные";
        String trimmed = text.trim();
        // Try JSON first
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            try {
                // validate by parsing
                parseRoot(trimmed);
                saveScheduleJson(trimmed);
                if (profileName != null && !profileName.trim().isEmpty()) {
                    setDefaultProfile(profileName.trim());
                }
                return null;
            } catch (Exception e) {
                // fall through to text parser
            }
        }
        // Try plain text "Моя школа/Дневник" format
        if (ScheduleTextParser.looksLikeTextSchedule(trimmed)) {
            ScheduleTextParser.ParseResult r = ScheduleTextParser.parse(trimmed);
            if (r.isOk()) {
                for (ScheduleDay d : r.days) {
                    mergeDay(d, profileName);
                }
                return null;
            }
            return r.error != null ? r.error : "Не удалось разобрать расписание";
        }
        // Last attempt: maybe JSON without obvious prefix
        try {
            parseRoot(trimmed);
            saveScheduleJson(trimmed);
            if (profileName != null && !profileName.trim().isEmpty()) setDefaultProfile(profileName.trim());
            return null;
        } catch (Exception e) {
            return "Неизвестный формат. Ожидается JSON или текст вида \"Расписание на ...\"";
        }
    }

    // -------------------- Widget config --------------------

    public synchronized void saveWidgetConfig(WidgetConfig config) {
        widgetPrefs.edit()
                .putString(key(config.getWidgetId(), "mode"), config.getMode())
                .putBoolean(key(config.getWidgetId(), "showBreaks"), config.isShowBreaks())
                .putBoolean(key(config.getWidgetId(), "showRoom"), config.isShowRoom())
                .putBoolean(key(config.getWidgetId(), "showTeacher"), config.isShowTeacher())
                .putInt(key(config.getWidgetId(), "refreshInterval"), config.getRefreshIntervalMinutes())
                .putLong(key(config.getWidgetId(), "lastSync"), config.getLastSyncTime())
                .putString(key(config.getWidgetId(), "profileName"), config.getProfileName())
                .apply();
    }

    public synchronized WidgetConfig getWidgetConfig(int widgetId) {
        WidgetConfig c = new WidgetConfig(widgetId);
        c.setMode(widgetPrefs.getString(key(widgetId, "mode"), WidgetConfig.MODE_FULL));
        c.setShowBreaks(widgetPrefs.getBoolean(key(widgetId, "showBreaks"), true));
        c.setShowRoom(widgetPrefs.getBoolean(key(widgetId, "showRoom"), true));
        c.setShowTeacher(widgetPrefs.getBoolean(key(widgetId, "showTeacher"), false));
        c.setRefreshIntervalMinutes(widgetPrefs.getInt(key(widgetId, "refreshInterval"), 15));
        c.setLastSyncTime(widgetPrefs.getLong(key(widgetId, "lastSync"), 0L));
        c.setProfileName(widgetPrefs.getString(key(widgetId, "profileName"), getDefaultProfile()));
        return c;
    }

    public synchronized void deleteWidgetConfig(int widgetId) {
        widgetPrefs.edit()
                .remove(key(widgetId, "mode"))
                .remove(key(widgetId, "showBreaks"))
                .remove(key(widgetId, "showRoom"))
                .remove(key(widgetId, "showTeacher"))
                .remove(key(widgetId, "refreshInterval"))
                .remove(key(widgetId, "lastSync"))
                .remove(key(widgetId, "profileName"))
                .apply();
    }

    private static String key(int widgetId, String field) {
        return "w_" + widgetId + "_" + field;
    }

    // -------------------- Sample data --------------------

    /**
     * Loads a built-in sample schedule so the widget works out of the box for demo/testing.
     * Does not overwrite existing data.
     */
    public synchronized void ensureSampleData() {
        if (hasData()) return;
        try {
            JSONObject root = new JSONObject();
            JSONArray profiles = new JSONArray();
            JSONObject profile = new JSONObject();
            profile.put("name", "7А");
            JSONArray days = new JSONArray();

            // Monday (1) full sample
            days.put(buildSampleDay(1, new String[][]{
                    {"1", "Математика", "Иванова И.И.", "201", "08:30", "09:15"},
                    {"2", "Русский язык", "Петрова О.С.", "305", "09:25", "10:10"},
                    {"3", "Английский язык", "Смирнова Е.В.", "112", "10:25", "11:10"},
                    {"4", "История", "Кузнецов А.П.", "210", "11:25", "12:10"},
                    {"5", "Физика", "Соколова Н.М.", "404", "12:20", "13:05"},
                    {"6", "Физкультура", "Волков Д.С.", "Спортзал", "13:15", "14:00"}
            }, new int[]{10, 15, 15, 10, 10}));
            // Tuesday (2)
            days.put(buildSampleDay(2, new String[][]{
                    {"1", "Литература", "Петрова О.С.", "305", "08:30", "09:15"},
                    {"2", "Математика", "Иванова И.И.", "201", "09:25", "10:10"},
                    {"3", "Биология", "Орлова Т.Г.", "320", "10:25", "11:10"},
                    {"4", "География", "Николаев В.Р.", "215", "11:25", "12:10"},
                    {"5", "Информатика", "Федоров М.А.", "401", "12:20", "13:05"}
            }, new int[]{10, 15, 15, 10}));
            // Wednesday (3)
            days.put(buildSampleDay(3, new String[][]{
                    {"1", "Русский язык", "Петрова О.С.", "305", "08:30", "09:15"},
                    {"2", "Алгебра", "Иванова И.И.", "201", "09:25", "10:10"},
                    {"3", "Английский язык", "Смирнова Е.В.", "112", "10:25", "11:10"},
                    {"4", "Химия", "Белова Л.Н.", "330", "11:25", "12:10"},
                    {"5", "ИЗО", "Морозова К.А.", "108", "12:20", "13:05"},
                    {"6", "Музыка", "Морозова К.А.", "109", "13:15", "14:00"}
            }, new int[]{10, 15, 15, 10, 10}));
            // Thursday (4)
            days.put(buildSampleDay(4, new String[][]{
                    {"1", "Физика", "Соколова Н.М.", "404", "08:30", "09:15"},
                    {"2", "Математика", "Иванова И.И.", "201", "09:25", "10:10"},
                    {"3", "Обществознание", "Кузнецов А.П.", "210", "10:25", "11:10"},
                    {"4", "Русский язык", "Петрова О.С.", "305", "11:25", "12:10"},
                    {"5", "Технология", "Лебедев С.И.", "Мастерская", "12:20", "13:05"}
            }, new int[]{10, 15, 15, 10}));
            // Friday (5)
            days.put(buildSampleDay(5, new String[][]{
                    {"1", "Английский язык", "Смирнова Е.В.", "112", "08:30", "09:15"},
                    {"2", "История", "Кузнецов А.П.", "210", "09:25", "10:10"},
                    {"3", "Литература", "Петрова О.С.", "305", "10:25", "11:10"},
                    {"4", "Математика", "Иванова И.И.", "201", "11:25", "12:10"},
                    {"5", "Физкультура", "Волков Д.С.", "Спортзал", "12:20", "13:05"}
            }, new int[]{10, 15, 15, 10}));

            profile.put("days", days);
            profiles.put(profile);
            root.put("profiles", profiles);
            saveScheduleJson(root.toString());
        } catch (Exception ignored) {
        }
    }

    private static JSONObject buildSampleDay(int dayOfWeek, String[][] lessons, int[] breakDurations) throws JSONException {
        JSONObject day = new JSONObject();
        day.put("dayOfWeek", dayOfWeek);
        JSONArray la = new JSONArray();
        for (String[] l : lessons) {
            JSONObject o = new JSONObject();
            o.put("lessonNumber", Integer.parseInt(l[0]));
            o.put("subject", l[1]);
            o.put("teacher", l[2]);
            o.put("room", l[3]);
            o.put("startTime", l[4]);
            o.put("endTime", l[5]);
            o.put("dayOfWeek", dayOfWeek);
            la.put(o);
        }
        day.put("lessons", la);
        JSONArray ba = new JSONArray();
        for (int i = 0; i < breakDurations.length; i++) {
            JSONObject b = new JSONObject();
            b.put("afterLessonNumber", i + 1);
            b.put("durationMinutes", breakDurations[i]);
            b.put("dayOfWeek", dayOfWeek);
            ba.put(b);
        }
        day.put("breaks", ba);
        return day;
    }
}
