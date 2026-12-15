package com.myschool.schedulewidget.ui;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

/**
 * Launcher entry point. Opens the schedule settings/import screen.
 * Widget configuration when placing a widget is handled by WidgetConfigActivity
 * via APPWIDGET_CONFIGURE intent filter.
 */
public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent intent = new Intent(this, WidgetConfigActivity.class);
        // No EXTRA_APPWIDGET_ID -> settings/import mode
        startActivity(intent);
        finish();
    }
}
