package com.myschool.schedulewidget.ui;

import android.annotation.SuppressLint;
import android.appwidget.AppWidgetManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.myschool.schedulewidget.R;
import com.myschool.schedulewidget.data.ScheduleRepository;
import com.myschool.schedulewidget.data.ScheduleTextParser;
import com.myschool.schedulewidget.model.BreakTime;
import com.myschool.schedulewidget.model.Lesson;
import com.myschool.schedulewidget.model.ScheduleDay;
import com.myschool.schedulewidget.widget.ScheduleWidgetProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Opens mosreg diary in WebView, lets user log in, then extracts schedule from the rendered page.
 */
public class WebImportActivity extends AppCompatActivity {

    public static final String EXTRA_URL = "extra_url";
    public static final String DEFAULT_URL = "https://authedu.mosreg.ru/diary/schedules/day";

    private WebView webView;
    private TextView hintView;
    private ScheduleRepository repo;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_web_import);
        repo = new ScheduleRepository(this);

        webView = findViewById(R.id.web_view);
        hintView = findViewById(R.id.web_hint);
        Button btnImport = findViewById(R.id.btn_web_import);
        Button btnBack = findViewById(R.id.btn_web_back);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setUserAgentString(settings.getUserAgentString() + " MySchoolWidget/1.0");

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                hintView.setText("Загрузка: " + url);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                hintView.setText("Страница загружена. Войдите и откройте расписание, затем нажмите «Импортировать».");
            }
        });
        webView.setWebChromeClient(new WebChromeClient());

        String url = getIntent().getStringExtra(EXTRA_URL);
        if (url == null || url.trim().isEmpty()) url = DEFAULT_URL;
        webView.loadUrl(url);

        btnBack.setOnClickListener(v -> {
            if (webView.canGoBack()) webView.goBack();
            else finish();
        });

        btnImport.setOnClickListener(v -> extractAndImport());
    }

    private void extractAndImport() {
        // Get rendered page text. Also try to get a bit of structure.
        String js = "(function(){" +
                "function txt(el){return (el.innerText||el.textContent||'').trim();}" +
                "var body = txt(document.body);" +
                "return body;" +
                "})();";
        webView.evaluateJavascript(js, value -> {
            String text = unquoteJsString(value);
            if (text == null || text.trim().isEmpty()) {
                Toast.makeText(this, "Не удалось прочитать страницу. Откройте расписание и попробуйте снова.", Toast.LENGTH_LONG).show();
                return;
            }
            handleExtractedText(text);
        });
    }

    private void handleExtractedText(String pageText) {
        // Try direct parser first (if page contains the share-like format)
        if (ScheduleTextParser.looksLikeTextSchedule(pageText)) {
            String err = repo.importScheduleText(pageText, null);
            if (err == null) {
                onImportSuccess("Расписание импортировано.");
                return;
            }
        }

        // Generic extraction: find day header and lesson lines with times
        ScheduleDay day = parseDayFromPageText(pageText);
        if (day != null && !day.getLessons().isEmpty()) {
            repo.mergeDay(day, "Дневник");
            onImportSuccess("Импортировано уроков: " + day.getLessons().size());
            return;
        }

        // Save raw text for debugging? No. Show helpful error.
        Toast.makeText(this, "Не нашёл расписание на странице. Откройте день с расписанием (где видны уроки и время) и нажмите ещё раз.", Toast.LENGTH_LONG).show();
    }

    private void onImportSuccess(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        ScheduleWidgetProvider.refreshAll(this);
        setResult(RESULT_OK);
        finish();
    }

    /**
     * Best-effort parser for rendered diary page text.
     * Looks for a day-of-week hint and lines containing "HH:MM - HH:MM" or "HH:MM–HH:MM" and subject.
     */
    @Nullable
    private ScheduleDay parseDayFromPageText(String text) {
        if (text == null) return null;
        String normalized = text.replace("\\n", "\n").replace('\u00A0', ' ');
        String[] lines = normalized.split("\n");

        int dow = detectDayOfWeek(normalized);
        if (dow < 1) dow = java.time.LocalDate.now().getDayOfWeek().getValue();

        List<Lesson> lessons = new ArrayList<>();
        // Pattern: "08:30 - 09:15" or "08:30-09:15" possibly split across lines
        Pattern timeRange = Pattern.compile("(\\d{1,2}:\\d{2})\\s*[-–—]\\s*(\\d{1,2}:\\d{2})");
        Pattern timeOnly = Pattern.compile("^(\\d{1,2}:\\d{2})$");

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            Matcher m = timeRange.matcher(line);
            if (m.find()) {
                String start = normTime(m.group(1));
                String end = normTime(m.group(2));
                // Subject may be on same line after time, or on next lines
                String subject = line.substring(m.end()).trim();
                String room = "";
                // also check before time
                String before = line.substring(0, m.start()).trim();

                // Clean common separators
                subject = subject.replaceFirst("^[\\s\\-–—:]+", "").trim();

                // If subject is empty, look ahead
                if (subject.isEmpty()) {
                    for (int j = i + 1; j < Math.min(i + 4, lines.length); j++) {
                        String next = lines[j].trim();
                        if (next.isEmpty()) continue;
                        if (timeRange.matcher(next).find()) break;
                        if (timeOnly.matcher(next).matches()) continue;
                        if (isNoiseLine(next)) continue;
                        subject = next;
                        // maybe room is next
                        if (j + 1 < lines.length) {
                            String maybeRoom = lines[j + 1].trim();
                            if (looksLikeRoomLine(maybeRoom)) room = cleanRoom(maybeRoom);
                        }
                        break;
                    }
                } else {
                    // subject may contain room in parens
                    Matcher rm = Pattern.compile("^(.*)\\s*\\(([^)]{1,40})\\)\\s*$").matcher(subject);
                    if (rm.matches()) {
                        String possibleRoom = rm.group(2).trim();
                        if (looksLikeRoomValue(possibleRoom)) {
                            subject = rm.group(1).trim();
                            room = cleanRoom(possibleRoom);
                        }
                    }
                }

                // Sometimes room is on next line
                if (room.isEmpty()) {
                    for (int j = i + 1; j < Math.min(i + 3, lines.length); j++) {
                        String next = lines[j].trim();
                        if (looksLikeRoomLine(next)) { room = cleanRoom(next); break; }
                        if (timeRange.matcher(next).find()) break;
                    }
                }

                if (subject.isEmpty()) subject = "Урок";
                if (isNoiseLine(subject)) continue;

                Lesson l = new Lesson();
                l.setDayOfWeek(dow);
                l.setLessonNumber(lessons.size() + 1);
                l.setStartTime(start);
                l.setEndTime(end);
                l.setSubject(subject);
                l.setRoom(room);
                l.setTeacher("");
                lessons.add(l);
            }
        }

        if (lessons.isEmpty()) return null;

        ScheduleDay day = new ScheduleDay(dow);
        for (Lesson l : lessons) day.addLesson(l);
        // derive breaks
        for (int i = 0; i < lessons.size() - 1; i++) {
            int endMin = toMinutes(lessons.get(i).getEndTime());
            int startMin = toMinutes(lessons.get(i + 1).getStartTime());
            int gap = startMin - endMin;
            if (gap > 0) day.addBreak(new BreakTime(0, dow, lessons.get(i).getLessonNumber(), gap));
        }
        day.sort();
        return day;
    }

    private static boolean isNoiseLine(String s) {
        String l = s.toLowerCase(Locale.ROOT);
        if (l.isEmpty()) return true;
        if (l.equals("расписание")) return true;
        if (l.equals("дневник")) return true;
        if (l.startsWith("войти")) return true;
        if (l.contains("московск")) return true;
        return false;
    }

    private static boolean looksLikeRoomLine(String s) {
        if (s == null) return false;
        String t = s.trim();
        if (t.isEmpty() || t.length() > 40) return false;
        String lower = t.toLowerCase(Locale.ROOT);
        return lower.startsWith("к") || lower.startsWith("каб") || lower.startsWith("№")
                || lower.contains("спортзал") || lower.contains("зал") || lower.startsWith("кабинет");
    }

    private static boolean looksLikeRoomValue(String s) {
        if (s == null) return false;
        String t = s.trim();
        if (t.isEmpty()) return false;
        String lower = t.toLowerCase(Locale.ROOT);
        if (lower.startsWith("к") || lower.startsWith("каб") || lower.startsWith("№")) return true;
        return t.length() <= 30;
    }

    private static String cleanRoom(String room) {
        if (room == null) return "";
        return room.trim();
    }

    private static int detectDayOfWeek(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        // try "понедельник" etc
        if (lower.contains("понедельник") || lower.contains(" пн")) return 1;
        if (lower.contains("вторник") || lower.contains(" вт")) return 2;
        if (lower.contains("среда") || lower.contains(" ср")) return 3;
        if (lower.contains("четверг") || lower.contains(" чт")) return 4;
        if (lower.contains("пятница") || lower.contains(" пт")) return 5;
        if (lower.contains("суббота") || lower.contains(" сб")) return 6;
        if (lower.contains("воскресенье") || lower.contains(" вс")) return 7;
        return -1;
    }

    private static String normTime(String t) {
        try {
            String[] p = t.trim().split(":");
            return String.format(Locale.US, "%02d:%02d", Integer.parseInt(p[0]), Integer.parseInt(p[1]));
        } catch (Exception e) {
            return t.trim();
        }
    }

    private static int toMinutes(String hhmm) {
        try {
            String[] p = hhmm.split(":");
            return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
        } catch (Exception e) {
            return -1;
        }
    }

    /**
     * Unquotes a JS string returned by evaluateJavascript (which returns a JSON string literal).
     */
    private static String unquoteJsString(String value) {
        if (value == null || "null".equals(value)) return null;
        String s = value;
        // evaluateJavascript returns a quoted JSON string
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            s = s.substring(1, s.length() - 1);
        }
        // unescape common sequences
        s = s.replace("\\n", "\n")
                .replace("\\r", "\r")
                .replace("\\t", "\t")
                .replace("\\\"", "\"")
                .replace("\\\\", "\\");
        return s;
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
