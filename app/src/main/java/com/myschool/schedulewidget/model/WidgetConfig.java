package com.myschool.schedulewidget.model;

/**
 * Per-widget configuration, persisted in SharedPreferences.
 */
public class WidgetConfig {
    public static final String MODE_COMPACT = "compact";
    public static final String MODE_FULL = "full";

    private int widgetId;
    private String mode = MODE_FULL;
    private boolean showBreaks = true;
    private boolean showRoom = true;
    private boolean showTeacher = false;
    private int refreshIntervalMinutes = 15; // sensible default
    private long lastSyncTime = 0L;
    private String profileName = ""; // selected class/profile name (if available)

    public WidgetConfig() {
    }

    public WidgetConfig(int widgetId) {
        this.widgetId = widgetId;
    }

    public int getWidgetId() { return widgetId; }
    public void setWidgetId(int widgetId) { this.widgetId = widgetId; }

    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }

    public boolean isShowBreaks() { return showBreaks; }
    public void setShowBreaks(boolean showBreaks) { this.showBreaks = showBreaks; }

    public boolean isShowRoom() { return showRoom; }
    public void setShowRoom(boolean showRoom) { this.showRoom = showRoom; }

    public boolean isShowTeacher() { return showTeacher; }
    public void setShowTeacher(boolean showTeacher) { this.showTeacher = showTeacher; }

    public int getRefreshIntervalMinutes() { return refreshIntervalMinutes; }
    public void setRefreshIntervalMinutes(int refreshIntervalMinutes) {
        this.refreshIntervalMinutes = refreshIntervalMinutes;
    }

    public long getLastSyncTime() { return lastSyncTime; }
    public void setLastSyncTime(long lastSyncTime) { this.lastSyncTime = lastSyncTime; }

    public String getProfileName() { return profileName; }
    public void setProfileName(String profileName) { this.profileName = profileName; }
}
