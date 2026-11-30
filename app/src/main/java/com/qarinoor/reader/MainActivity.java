package com.qarinoor.reader;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.webkit.WebViewClient;


import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private WebView webView;
    private TextToSpeech nativeTts;
    private volatile boolean nativeTtsReady = false;
    private ValueCallback<Uri[]> fileCallback;
    private static final int PICK_DOCUMENT = 4102;
    private static final int NOTIFICATION_REQUEST = 4103;
    static final String CHANNEL_ID = "qari_noor_reading";
    static final String PREFS = "qari_noor_native";
    static final String KEY_TIME = "reminder_time";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        createChannel();
        nativeTts = new TextToSpeech(this, status -> {
            nativeTtsReady = status == TextToSpeech.SUCCESS;
            if (nativeTtsReady) nativeTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) {
                    runOnUiThread(() -> { if (webView != null) webView.evaluateJavascript("window.__noorNativeSpeechNext && window.__noorNativeSpeechNext()", null); });
                }
                @Override public void onError(String id) {
                    runOnUiThread(() -> { if (webView != null) webView.evaluateJavascript("window.__noorNativeSpeechError && window.__noorNativeSpeechError()", null); });
                }
            });
        });
        webView = new WebView(this);
        setContentView(webView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowContentAccess(true);
        settings.setDatabaseEnabled(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        webView.addJavascriptInterface(new NoorBridge(), "NoorAndroid");
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/pdf",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/epub+zip", "text/plain"});
                startActivityForResult(intent, PICK_DOCUMENT);
                return true;
            }
        });
        if (state == null) webView.loadUrl("file:///android_asset/index.html");
        else webView.restoreState(state);
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "تذكيرات القراءة",
                NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("تذكير يومي هادئ بموعد القراءة");
            channel.setSound(null, null);
            channel.enableVibration(false);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    private class NoorBridge {
        @JavascriptInterface public void requestNotificationPermission() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_REQUEST);
                } else {
                    notifyPermissionResult(true);
                }
            });
        }
        @JavascriptInterface public void scheduleDailyReminder(String time) {
            if (time == null || !time.matches("\\d{2}:\\d{2}")) return;
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_TIME, time).apply();
            if (hasNotificationPermission()) scheduleNext(MainActivity.this);
        }
        @JavascriptInterface public void cancelDailyReminder() {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove(KEY_TIME).apply();
            PendingIntent pi = reminderPendingIntent(thisActivity(), PendingIntent.FLAG_NO_CREATE);
            if (pi != null) ((AlarmManager)getSystemService(ALARM_SERVICE)).cancel(pi);
        }
        @JavascriptInterface public boolean speakText(String text, String language, float rate) {
            if (!nativeTtsReady || text == null || text.trim().isEmpty()) return false;
            final String lang = (language == null || language.isEmpty()) ? "ar" : language;
            runOnUiThread(() -> {
                try {
                    int result = nativeTts.setLanguage(Locale.forLanguageTag(lang));
                    if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        if (webView != null) webView.evaluateJavascript("window.__noorNativeSpeechError && window.__noorNativeSpeechError()", null);
                        return;
                    }
                    nativeTts.setSpeechRate(Math.max(0.6f, Math.min(1.8f, rate)));
                    nativeTts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "noor-" + System.nanoTime());
                } catch (Exception ignored) {
                    if (webView != null) webView.evaluateJavascript("window.__noorNativeSpeechError && window.__noorNativeSpeechError()", null);
                }
            });
            return true;
        }
        @JavascriptInterface public void stopSpeech() { runOnUiThread(() -> { if (nativeTts != null) nativeTts.stop(); }); }
        @JavascriptInterface public void markReadToday() {
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("last_read_date", today).apply();
        }
        private Context thisActivity() { return MainActivity.this; }
    }

    private boolean hasNotificationPermission() {
        return Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }
    private void notifyPermissionResult(boolean granted) {
        if (webView != null) webView.evaluateJavascript("window.onNativeNotificationPermission && window.onNativeNotificationPermission(" + granted + ")", null);
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == NOTIFICATION_REQUEST) {
            boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
            notifyPermissionResult(granted);
            if (granted) {
                String time = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_TIME, "");
                if (!time.isEmpty()) scheduleNext(this);
            }
        }
    }

    static PendingIntent reminderPendingIntent(Context context, int flag) {
        Intent i = new Intent(context, ReminderReceiver.class).setAction("com.qarinoor.reader.DAILY_REMINDER");
        return PendingIntent.getBroadcast(context, 7201, i, flag | PendingIntent.FLAG_IMMUTABLE);
    }
    static void scheduleNext(Context context) {
        String time = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TIME, "");
        if (time == null || !time.matches("\\d{2}:\\d{2}")) return;
        try {
            String[] parts = time.split(":");
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(parts[0]));
            c.set(Calendar.MINUTE, Integer.parseInt(parts[1]));
            c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
            if (c.getTimeInMillis() <= System.currentTimeMillis()) c.add(Calendar.DAY_OF_YEAR, 1);
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            PendingIntent pi = reminderPendingIntent(context, PendingIntent.FLAG_UPDATE_CURRENT);
            if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.getTimeInMillis(), pi);
            else am.set(AlarmManager.RTC_WAKEUP, c.getTimeInMillis(), pi);
        } catch (Exception ignored) { }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_DOCUMENT && fileCallback != null) {
            Uri[] result = resultCode == RESULT_OK && data != null && data.getData() != null ? new Uri[]{data.getData()} : null;
            fileCallback.onReceiveValue(result); fileCallback = null;
        }
    }
    @Override protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) webView.saveState(outState);
        super.onSaveInstanceState(outState);
    }
    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack(); else super.onBackPressed();
    }
    @Override protected void onDestroy() {
        if (fileCallback != null) fileCallback.onReceiveValue(null);
        if (webView != null) { webView.stopLoading(); webView.destroy(); }
        if (nativeTts != null) { nativeTts.stop(); nativeTts.shutdown(); nativeTts = null; }
        super.onDestroy();
    }
}
