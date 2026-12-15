package com.myschool.schedulewidget.data;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import com.myschool.schedulewidget.widget.ScheduleWidgetProvider;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Receives schedule data from "Моя школа" or another source.
 *
 * Supported intent extras:
 * - schedule_json (String): raw JSON schedule payload
 * - content_uri (String): content:// URI to read JSON from
 * - profile_name (String): optional profile name to set as default
 */
public class ScheduleImportReceiver extends BroadcastReceiver {
    private static final String TAG = "ScheduleImportReceiver";
    public static final String ACTION_IMPORT = "com.myschool.schedulewidget.ACTION_IMPORT_SCHEDULE";
    public static final String EXTRA_SCHEDULE_JSON = "schedule_json";
    public static final String EXTRA_CONTENT_URI = "content_uri";
    public static final String EXTRA_PROFILE_NAME = "profile_name";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        if (!ACTION_IMPORT.equals(intent.getAction())) return;

        String json = intent.getStringExtra(EXTRA_SCHEDULE_JSON);
        if ((json == null || json.trim().isEmpty())) {
            String uriStr = intent.getStringExtra(EXTRA_CONTENT_URI);
            if (uriStr != null && !uriStr.trim().isEmpty()) {
                json = readFromUri(context, uriStr);
            }
        }

        if (json == null || json.trim().isEmpty()) {
            Log.w(TAG, "Import received but no schedule data found");
            return;
        }

        ScheduleRepository repo = new ScheduleRepository(context);
        String profile = intent.getStringExtra(EXTRA_PROFILE_NAME);
        String err = repo.importScheduleText(json, profile);
        if (err != null) {
            // fallback: try raw JSON save for backward compat
            repo.saveScheduleJson(json);
            if (profile != null && !profile.trim().isEmpty()) {
                repo.setDefaultProfile(profile.trim());
            }
        }

        Log.i(TAG, "Schedule imported, length=" + json.length());
        // Refresh all widgets
        ScheduleWidgetProvider.refreshAll(context);
    }

    private String readFromUri(Context context, String uriStr) {
        try {
            Uri uri = Uri.parse(uriStr);
            InputStream is = context.getContentResolver().openInputStream(uri);
            if (is == null) return null;
            try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append('\n');
                }
                return sb.toString();
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to read schedule from URI: " + uriStr, e);
            return null;
        }
    }
}
