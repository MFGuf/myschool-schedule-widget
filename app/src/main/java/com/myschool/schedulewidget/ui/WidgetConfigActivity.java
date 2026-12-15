package com.myschool.schedulewidget.ui;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.myschool.schedulewidget.R;
import com.myschool.schedulewidget.data.ScheduleRepository;
import com.myschool.schedulewidget.logic.ScheduleCalculator;
import com.myschool.schedulewidget.model.Lesson;
import com.myschool.schedulewidget.model.ScheduleDay;
import com.myschool.schedulewidget.model.WidgetConfig;
import com.myschool.schedulewidget.util.TimeUtils;
import com.myschool.schedulewidget.widget.ScheduleWidgetProvider;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class WidgetConfigActivity extends AppCompatActivity {

    public static final String EXTRA_RECONFIGURE = "extra_reconfigure";

    private int appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private boolean reconfigure = false;

    private ScheduleRepository repo;

    private Spinner spinnerProfile;
    private RadioGroup radioMode;
    private RadioButton radioModeFull;
    private RadioButton radioModeCompact;
    private CheckBox checkShowBreaks;
    private CheckBox checkShowRoom;
    private CheckBox checkShowTeacher;
    private Spinner spinnerInterval;
    private TextView textLastSync;
    private TextView textPreview;
    private Button btnSave;

    private final List<String> intervalLabels = Arrays.asList(
            "1 минута (чаще, больше расход батареи)",
            "5 минут",
            "15 минут (рекомендуется)",
            "30 минут",
            "60 минут"
    );
    private final int[] intervalValues = new int[]{1, 5, 15, 30, 60};

    private final ActivityResultLauncher<String[]> openDocumentLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onDocumentPicked);

    private final ActivityResultLauncher<Intent> webImportLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    refreshProfileSpinner();
                    updateLastSync();
                    updatePreview();
                }
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);
        setContentView(R.layout.activity_widget_config);

        repo = new ScheduleRepository(this);

        // Resolve widget id
        Intent intent = getIntent();
        Bundle extras = intent != null ? intent.getExtras() : null;
        if (extras != null) {
            appWidgetId = extras.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
            reconfigure = extras.getBoolean(EXTRA_RECONFIGURE, false);
        }
        // Some launchers pass the id differently
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID && intent != null) {
            appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
        }

        bindViews();
        setupIntervalSpinner();
        loadConfigIntoUi();
        refreshProfileSpinner();
        updateLastSync();
        updatePreview();
        handleIncomingShare(intent);

        Button btnLoadJson = findViewById(R.id.btn_load_json);
        Button btnLoadSample = findViewById(R.id.btn_load_sample);

        btnLoadJson.setOnClickListener(v -> openDocumentLauncher.launch(new String[]{
                "application/json",
                "text/*",
                "application/octet-stream",
                "*/*"
        }));

        btnLoadSample.setOnClickListener(v -> {
            // Force-load sample (even if data exists, overwrite with sample for demo)
            repo.saveScheduleJson(buildSampleJson());
            repo.setDefaultProfile("7А");
            Toast.makeText(this, R.string.import_success, Toast.LENGTH_SHORT).show();
            refreshProfileSpinner();
            updateLastSync();
            updatePreview();
        });

        Button btnLoginImport = findViewById(R.id.btn_login_import);
        btnLoginImport.setOnClickListener(v -> {
            Intent i = new Intent(this, WebImportActivity.class);
            i.putExtra(WebImportActivity.EXTRA_URL, "https://authedu.mosreg.ru/diary/schedules/day");
            webImportLauncher.launch(i);
        });

        btnSave.setOnClickListener(v -> onSave());
    }

    private void bindViews() {
        spinnerProfile = findViewById(R.id.spinner_profile);
        radioMode = findViewById(R.id.radio_mode);
        radioModeFull = findViewById(R.id.radio_mode_full);
        radioModeCompact = findViewById(R.id.radio_mode_compact);
        checkShowBreaks = findViewById(R.id.check_show_breaks);
        checkShowRoom = findViewById(R.id.check_show_room);
        checkShowTeacher = findViewById(R.id.check_show_teacher);
        spinnerInterval = findViewById(R.id.spinner_interval);
        textLastSync = findViewById(R.id.text_last_sync);
        textPreview = findViewById(R.id.text_preview);
        btnSave = findViewById(R.id.btn_save);

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            btnSave.setText(R.string.save);
        } else if (reconfigure) {
            btnSave.setText(R.string.save);
        } else {
            btnSave.setText(R.string.save_and_add);
        }
    }

    private void setupIntervalSpinner() {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, intervalLabels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerInterval.setAdapter(adapter);
    }

    private void loadConfigIntoUi() {
        WidgetConfig config;
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            config = repo.getWidgetConfig(appWidgetId);
        } else {
            config = new WidgetConfig(-1);
        }

        if (WidgetConfig.MODE_COMPACT.equals(config.getMode())) {
            radioModeCompact.setChecked(true);
        } else {
            radioModeFull.setChecked(true);
        }
        checkShowBreaks.setChecked(config.isShowBreaks());
        checkShowRoom.setChecked(config.isShowRoom());
        checkShowTeacher.setChecked(config.isShowTeacher());

        int intervalIndex = 2; // default 15
        for (int i = 0; i < intervalValues.length; i++) {
            if (intervalValues[i] == config.getRefreshIntervalMinutes()) {
                intervalIndex = i;
                break;
            }
        }
        spinnerInterval.setSelection(intervalIndex);
    }

    private void refreshProfileSpinner() {
        List<String> profiles = repo.getProfileNames();
        if (profiles.isEmpty()) {
            profiles = new ArrayList<>();
            profiles.add("По умолчанию");
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, profiles);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerProfile.setAdapter(adapter);

        // Select current
        String current = (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID)
                ? repo.getWidgetConfig(appWidgetId).getProfileName()
                : repo.getDefaultProfile();
        if (current == null || current.isEmpty()) current = repo.getDefaultProfile();
        int idx = profiles.indexOf(current);
        if (idx >= 0) spinnerProfile.setSelection(idx);
    }

    private void updateLastSync() {
        long last = repo.getLastSyncTime();
        String value = (last > 0) ? TimeUtils.formatLastSync(last) : "нет";
        textLastSync.setText("Последняя синхронизация: " + value);
    }

    private void updatePreview() {
        if (!repo.hasData()) {
            textPreview.setText("Нет данных. Нажмите «Загрузить расписание (JSON)» или «Загрузить пример».");
            return;
        }
        String profile = getSelectedProfile();
        int today = LocalDate.now().getDayOfWeek().getValue();
        ScheduleDay day = repo.getScheduleForDay(today, profile);
        if (day == null || day.getLessons().isEmpty()) {
            // show any other day as preview
            List<ScheduleDay> all = repo.getAllDays(profile);
            if (!all.isEmpty()) day = all.get(0);
        }
        if (day == null || day.getLessons().isEmpty()) {
            textPreview.setText("Расписание загружено, но уроков не найдено.");
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(TimeUtils.dayOfWeekName(day.getDayOfWeek())).append("\n");
        for (int i = 0; i < day.getLessons().size(); i++) {
            Lesson l = day.getLessons().get(i);
            sb.append(l.getLessonNumber()).append(". ")
                    .append(l.getSubject())
                    .append("  ")
                    .append(l.getStartTime()).append("–").append(l.getEndTime());
            if (checkShowRoom.isChecked() && l.getRoom() != null && !l.getRoom().trim().isEmpty()) {
                sb.append("  (каб. ").append(l.getRoom().trim()).append(")");
            }
            sb.append("\n");
            if (checkShowBreaks.isChecked() && i < day.getLessons().size() - 1) {
                com.myschool.schedulewidget.model.BreakTime br = day.getBreakAfterLesson(l.getLessonNumber());
                if (br != null) {
                    sb.append("   Перемена: ").append(br.getDurationMinutes()).append(" мин\n");
                }
            }
        }
        // Current status
        ScheduleCalculator.Result r = ScheduleCalculator.calculate(day, LocalTime.now());
        sb.append("\nСтатус: ").append(r.message);
        textPreview.setText(sb.toString().trim());
    }

    private String getSelectedProfile() {
        Object sel = spinnerProfile.getSelectedItem();
        if (sel == null) return repo.getDefaultProfile();
        String v = sel.toString();
        if ("По умолчанию".equals(v)) return "";
        return v;
    }

    private void handleIncomingShare(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (!Intent.ACTION_SEND.equals(action)) return;
        String shared = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (shared == null || shared.trim().isEmpty()) {
            CharSequence cs = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (cs != null) shared = cs.toString();
        }
        if (shared == null || shared.trim().isEmpty()) return;

        // Show the shared text in preview area immediately
        textPreview.setText(shared.trim());

        String err = repo.importScheduleText(shared, getSelectedProfile());
        if (err != null) {
            Toast.makeText(this, getString(R.string.import_error) + "\n" + err, Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(this, "Расписание импортировано из «Дневника»", Toast.LENGTH_SHORT).show();
        refreshProfileSpinner();
        updateLastSync();
        updatePreview();
        ScheduleWidgetProvider.refreshAll(this);

        // If launched only as share target (not widget config), close after import
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID && !reconfigure) {
            // keep screen open so user can see result; don't auto-finish
        }
    }

    private void onDocumentPicked(@Nullable Uri uri) {
        if (uri == null) return;
        try {
            String content = readTextFromUri(uri);
            if (content == null || content.trim().isEmpty()) {
                Toast.makeText(this, R.string.import_empty, Toast.LENGTH_LONG).show();
                return;
            }
            String err = repo.importScheduleText(content, getSelectedProfile());
            if (err != null) {
                Toast.makeText(this, getString(R.string.import_error) + "\n" + err, Toast.LENGTH_LONG).show();
                return;
            }
            Toast.makeText(this, R.string.import_success, Toast.LENGTH_SHORT).show();
            refreshProfileSpinner();
            updateLastSync();
            updatePreview();
            ScheduleWidgetProvider.refreshAll(this);
        } catch (Exception e) {
            Toast.makeText(this, R.string.import_error, Toast.LENGTH_LONG).show();
        }
    }

    private String readTextFromUri(Uri uri) throws Exception {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) return null;
            try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append('\n');
                }
                return sb.toString();
            }
        }
    }

    private void onSave() {
        WidgetConfig config = (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID)
                ? repo.getWidgetConfig(appWidgetId)
                : new WidgetConfig(-1);

        config.setMode(radioModeCompact.isChecked() ? WidgetConfig.MODE_COMPACT : WidgetConfig.MODE_FULL);
        config.setShowBreaks(checkShowBreaks.isChecked());
        config.setShowRoom(checkShowRoom.isChecked());
        config.setShowTeacher(checkShowTeacher.isChecked());
        int intervalPos = spinnerInterval.getSelectedItemPosition();
        if (intervalPos < 0 || intervalPos >= intervalValues.length) intervalPos = 2;
        config.setRefreshIntervalMinutes(intervalValues[intervalPos]);
        config.setProfileName(getSelectedProfile());

        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            repo.saveWidgetConfig(config);
            // also remember default profile globally
            String p = config.getProfileName();
            if (p != null && !p.trim().isEmpty()) repo.setDefaultProfile(p);

            // Update widget
            AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(this);
            ScheduleWidgetProvider.updateAppWidget(this, appWidgetManager, appWidgetId);
            ScheduleWidgetProvider.scheduleNextUpdate(this);

            Intent result = new Intent();
            result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
            setResult(RESULT_OK, result);
            Toast.makeText(this, reconfigure ? R.string.config_saved : R.string.widget_added, Toast.LENGTH_SHORT).show();
            finish();
        } else {
            // Opened from launcher (no widget id): save default profile and refresh all widgets
            String p = config.getProfileName();
            if (p != null && !p.trim().isEmpty()) repo.setDefaultProfile(p);
            ScheduleWidgetProvider.refreshAll(this);
            Toast.makeText(this, R.string.config_saved, Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    /**
     * Built-in sample JSON for quick demo/testing.
     */
    private String buildSampleJson() {
        // Use repository helper by creating a temp repo-like payload.
        // Simpler to inline a small JSON.
        return "{\n" +
                "  \"profiles\": [\n" +
                "    {\n" +
                "      \"name\": \"7А\",\n" +
                "      \"days\": [\n" +
                "        {\"dayOfWeek\":1,\"lessons\":[\n" +
                "          {\"lessonNumber\":1,\"subject\":\"Математика\",\"teacher\":\"Иванова И.И.\",\"room\":\"201\",\"startTime\":\"08:30\",\"endTime\":\"09:15\"},\n" +
                "          {\"lessonNumber\":2,\"subject\":\"Русский язык\",\"teacher\":\"Петрова О.С.\",\"room\":\"305\",\"startTime\":\"09:25\",\"endTime\":\"10:10\"},\n" +
                "          {\"lessonNumber\":3,\"subject\":\"Английский язык\",\"teacher\":\"Смирнова Е.В.\",\"room\":\"112\",\"startTime\":\"10:25\",\"endTime\":\"11:10\"},\n" +
                "          {\"lessonNumber\":4,\"subject\":\"История\",\"teacher\":\"Кузнецов А.П.\",\"room\":\"210\",\"startTime\":\"11:25\",\"endTime\":\"12:10\"},\n" +
                "          {\"lessonNumber\":5,\"subject\":\"Физика\",\"teacher\":\"Соколова Н.М.\",\"room\":\"404\",\"startTime\":\"12:20\",\"endTime\":\"13:05\"},\n" +
                "          {\"lessonNumber\":6,\"subject\":\"Физкультура\",\"teacher\":\"Волков Д.С.\",\"room\":\"Спортзал\",\"startTime\":\"13:15\",\"endTime\":\"14:00\"}\n" +
                "        ],\"breaks\":[\n" +
                "          {\"afterLessonNumber\":1,\"durationMinutes\":10},\n" +
                "          {\"afterLessonNumber\":2,\"durationMinutes\":15},\n" +
                "          {\"afterLessonNumber\":3,\"durationMinutes\":15},\n" +
                "          {\"afterLessonNumber\":4,\"durationMinutes\":10},\n" +
                "          {\"afterLessonNumber\":5,\"durationMinutes\":10}\n" +
                "        ]},\n" +
                "        {\"dayOfWeek\":2,\"lessons\":[\n" +
                "          {\"lessonNumber\":1,\"subject\":\"Литература\",\"teacher\":\"Петрова О.С.\",\"room\":\"305\",\"startTime\":\"08:30\",\"endTime\":\"09:15\"},\n" +
                "          {\"lessonNumber\":2,\"subject\":\"Математика\",\"teacher\":\"Иванова И.И.\",\"room\":\"201\",\"startTime\":\"09:25\",\"endTime\":\"10:10\"},\n" +
                "          {\"lessonNumber\":3,\"subject\":\"Биология\",\"teacher\":\"Орлова Т.Г.\",\"room\":\"320\",\"startTime\":\"10:25\",\"endTime\":\"11:10\"},\n" +
                "          {\"lessonNumber\":4,\"subject\":\"География\",\"teacher\":\"Николаев В.Р.\",\"room\":\"215\",\"startTime\":\"11:25\",\"endTime\":\"12:10\"},\n" +
                "          {\"lessonNumber\":5,\"subject\":\"Информатика\",\"teacher\":\"Федоров М.А.\",\"room\":\"401\",\"startTime\":\"12:20\",\"endTime\":\"13:05\"}\n" +
                "        ],\"breaks\":[\n" +
                "          {\"afterLessonNumber\":1,\"durationMinutes\":10},\n" +
                "          {\"afterLessonNumber\":2,\"durationMinutes\":15},\n" +
                "          {\"afterLessonNumber\":3,\"durationMinutes\":15},\n" +
                "          {\"afterLessonNumber\":4,\"durationMinutes\":10}\n" +
                "        ]},\n" +
                "        {\"dayOfWeek\":3,\"lessons\":[\n" +
                "          {\"lessonNumber\":1,\"subject\":\"Русский язык\",\"teacher\":\"Петрова О.С.\",\"room\":\"305\",\"startTime\":\"08:30\",\"endTime\":\"09:15\"},\n" +
                "          {\"lessonNumber\":2,\"subject\":\"Алгебра\",\"teacher\":\"Иванова И.И.\",\"room\":\"201\",\"startTime\":\"09:25\",\"endTime\":\"10:10\"},\n" +
                "          {\"lessonNumber\":3,\"subject\":\"Английский язык\",\"teacher\":\"Смирнова Е.В.\",\"room\":\"112\",\"startTime\":\"10:25\",\"endTime\":\"11:10\"},\n" +
                "          {\"lessonNumber\":4,\"subject\":\"Химия\",\"teacher\":\"Белова Л.Н.\",\"room\":\"330\",\"startTime\":\"11:25\",\"endTime\":\"12:10\"},\n" +
                "          {\"lessonNumber\":5,\"subject\":\"ИЗО\",\"teacher\":\"Морозова К.А.\",\"room\":\"108\",\"startTime\":\"12:20\",\"endTime\":\"13:05\"},\n" +
                "          {\"lessonNumber\":6,\"subject\":\"Музыка\",\"teacher\":\"Морозова К.А.\",\"room\":\"109\",\"startTime\":\"13:15\",\"endTime\":\"14:00\"}\n" +
                "        ],\"breaks\":[\n" +
                "          {\"afterLessonNumber\":1,\"durationMinutes\":10},\n" +
                "          {\"afterLessonNumber\":2,\"durationMinutes\":15},\n" +
                "          {\"afterLessonNumber\":3,\"durationMinutes\":15},\n" +
                "          {\"afterLessonNumber\":4,\"durationMinutes\":10},\n" +
                "          {\"afterLessonNumber\":5,\"durationMinutes\":10}\n" +
                "        ]},\n" +
                "        {\"dayOfWeek\":4,\"lessons\":[\n" +
                "          {\"lessonNumber\":1,\"subject\":\"Физика\",\"teacher\":\"Соколова Н.М.\",\"room\":\"404\",\"startTime\":\"08:30\",\"endTime\":\"09:15\"},\n" +
                "          {\"lessonNumber\":2,\"subject\":\"Математика\",\"teacher\":\"Иванова И.И.\",\"room\":\"201\",\"startTime\":\"09:25\",\"endTime\":\"10:10\"},\n" +
                "          {\"lessonNumber\":3,\"subject\":\"Обществознание\",\"teacher\":\"Кузнецов А.П.\",\"room\":\"210\",\"startTime\":\"10:25\",\"endTime\":\"11:10\"},\n" +
                "          {\"lessonNumber\":4,\"subject\":\"Русский язык\",\"teacher\":\"Петрова О.С.\",\"room\":\"305\",\"startTime\":\"11:25\",\"endTime\":\"12:10\"},\n" +
                "          {\"lessonNumber\":5,\"subject\":\"Технология\",\"teacher\":\"Лебедев С.И.\",\"room\":\"Мастерская\",\"startTime\":\"12:20\",\"endTime\":\"13:05\"}\n" +
                "        ],\"breaks\":[\n" +
                "          {\"afterLessonNumber\":1,\"durationMinutes\":10},\n" +
                "          {\"afterLessonNumber\":2,\"durationMinutes\":15},\n" +
                "          {\"afterLessonNumber\":3,\"durationMinutes\":15},\n" +
                "          {\"afterLessonNumber\":4,\"durationMinutes\":10}\n" +
                "        ]},\n" +
                "        {\"dayOfWeek\":5,\"lessons\":[\n" +
                "          {\"lessonNumber\":1,\"subject\":\"Английский язык\",\"teacher\":\"Смирнова Е.В.\",\"room\":\"112\",\"startTime\":\"08:30\",\"endTime\":\"09:15\"},\n" +
                "          {\"lessonNumber\":2,\"subject\":\"История\",\"teacher\":\"Кузнецов А.П.\",\"room\":\"210\",\"startTime\":\"09:25\",\"endTime\":\"10:10\"},\n" +
                "          {\"lessonNumber\":3,\"subject\":\"Литература\",\"teacher\":\"Петрова О.С.\",\"room\":\"305\",\"startTime\":\"10:25\",\"endTime\":\"11:10\"},\n" +
                "          {\"lessonNumber\":4,\"subject\":\"Математика\",\"teacher\":\"Иванова И.И.\",\"room\":\"201\",\"startTime\":\"11:25\",\"endTime\":\"12:10\"},\n" +
                "          {\"lessonNumber\":5,\"subject\":\"Физкультура\",\"teacher\":\"Волков Д.С.\",\"room\":\"Спортзал\",\"startTime\":\"12:20\",\"endTime\":\"13:05\"}\n" +
                "        ],\"breaks\":[\n" +
                "          {\"afterLessonNumber\":1,\"durationMinutes\":10},\n" +
                "          {\"afterLessonNumber\":2,\"durationMinutes\":15},\n" +
                "          {\"afterLessonNumber\":3,\"durationMinutes\":15},\n" +
                "          {\"afterLessonNumber\":4,\"durationMinutes\":10}\n" +
                "        ]}\n" +
                "      ]\n" +
                "    }\n" +
                "  ]\n" +
                "}";
    }
}
