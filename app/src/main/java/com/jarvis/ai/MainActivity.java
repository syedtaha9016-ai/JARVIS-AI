package com.jarvis.ai;

import android.app.Activity;
import android.os.Bundle;
import android.Manifest;
import android.content.pm.PackageManager;
import android.content.Context;
import android.content.Intent;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CameraCharacteristics;
import android.speech.SpeechRecognizer;
import android.speech.RecognizerIntent;
import android.speech.RecognitionListener;
import android.speech.tts.TextToSpeech;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.JavascriptInterface;
import android.media.AudioManager;
import android.provider.Settings;
import android.provider.AlarmClock;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.net.URL;
import java.io.OutputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final int MIC_PERMISSION = 101;
    private static final int CAMERA_PERMISSION = 102;

    // Render backend URL milne ke baad yahan asli URL lagayenge.
    private static final String API_URL =
            "https" + "://" + "jarvis-ai-mrri.onrender.com/chat";

    private WebView webView;
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private CameraManager cameraManager;
    private String cameraId;
    private boolean torchOn = false;

    private final ExecutorService network =
            Executors.newSingleThreadExecutor();

    private final JSONArray history = new JSONArray();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().setStatusBarColor(android.graphics.Color.rgb(2, 7, 17));
        getWindow().setNavigationBarColor(android.graphics.Color.rgb(2, 7, 17));

        cameraManager = (CameraManager)
                getSystemService(Context.CAMERA_SERVICE);

        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("hi", "IN"));
                tts.setSpeechRate(0.90f);
                tts.setPitch(1.0f);
            }
        });

        webView = new WebView(this);
        webView.setBackgroundColor(android.graphics.Color.rgb(2, 7, 17));

        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.getSettings().setAllowFileAccess(true);
        webView.getSettings().setAllowContentAccess(false);

        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient());
        webView.addJavascriptInterface(new JarvisBridge(), "Android");

        setContentView(webView);
        webView.loadUrl("file:///android_asset/avatar.html");
    }

    private void page(String function, String value) {
        runOnUiThread(() -> {
            if (webView != null) {
                String safe = JSONObject.quote(value);
                webView.evaluateJavascript(
                        function + "(" + safe + ")", null);
            }
        });
    }

    private void speak(String message) {
        page("setJarvisReply", message);

        if (tts != null) {
            runOnUiThread(() ->
                    tts.speak(message, TextToSpeech.QUEUE_FLUSH,
                            null, "JARVIS"));
        }
    }

    private void setStatus(String message) {
        page("setJarvisStatus", message);
    }

    private class JarvisBridge {

        @JavascriptInterface
        public void startVoice() {
            runOnUiThread(() -> startVoiceRecognition());
        }

        @JavascriptInterface
        public void sendToJarvis(String message) {
            runOnUiThread(() -> processCommand(message));
        }
    }

    private void startVoiceRecognition() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    MIC_PERMISSION);
            return;
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            speak("Voice recognition is available nahi hai.");
            return;
        }

        if (recognizer != null) {
            recognizer.destroy();
        }

        recognizer = SpeechRecognizer.createSpeechRecognizer(this);

        recognizer.setRecognitionListener(new RecognitionListener() {

            @Override
            public void onReadyForSpeech(Bundle params) {
                setStatus("LISTENING");
                page("setJarvisReply", "Main sun rahi hoon...");
            }

            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}

            @Override
            public void onEndOfSpeech() {
                setStatus("PROCESSING");
            }

            @Override
            public void onError(int error) {
                setStatus("SYSTEM ONLINE");
                speak("Awaaz samajh nahi aayi. Dobara boliye.");
            }

            @Override
            public void onResults(Bundle results) {
                ArrayList<String> data = results.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);

                if (data != null && !data.isEmpty()) {
                    processCommand(data.get(0));
                } else {
                    speak("Command dobara boliye.");
                }
            }

            @Override public void onPartialResults(Bundle results) {}
            @Override public void onEvent(int eventType, Bundle params) {}
        });

        Intent intent = new Intent(
                RecognizerIntent.ACTION_RECOGNIZE_SPEECH);

        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN");
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);

        recognizer.startListening(intent);
    }

    private void processCommand(String command) {
        if (command == null || command.trim().isEmpty()) return;

        String text = command.toLowerCase(Locale.ROOT).trim();

        page("setJarvisReply", "Aapne kaha: " + command);
        setStatus("PROCESSING");

        if (handlePhoneCommand(text)) {
            setStatus("SYSTEM ONLINE");
            return;
        }

        sendToGemini(command);
    }

    private boolean handlePhoneCommand(String text) {

        // Flashlight voice control
        if (containsAny(text, "flashlight on", "torch on",
                "light on", "टॉर्च चालू", "लाइट चालू")) {
            setTorch(true);
            return true;
        }

        if (containsAny(text, "flashlight off", "torch off",
                "light off", "टॉर्च बंद", "लाइट बंद")) {
            setTorch(false);
            return true;
        }

        // Open Android settings panels
        if (containsAny(text, "wifi settings", "open wifi",
                "वाईफाई खोलो", "वाईफाई सेटिंग")) {
            openSettings(Settings.Panel.ACTION_WIFI,
                    "Wi-Fi settings khol rahi hoon.");
            return true;
        }

        if (containsAny(text, "bluetooth settings", "open bluetooth",
                "ब्लूटूथ खोलो")) {
            openSettings(Settings.ACTION_BLUETOOTH_SETTINGS,
                    "Bluetooth settings khol rahi hoon.");
            return true;
        }

        if (containsAny(text, "location settings", "open location",
                "लोकेशन सेटिंग")) {
            openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS,
                    "Location settings khol rahi hoon.");
            return true;
        }

        if (containsAny(text, "open settings", "settings kholo",
                "सेटिंग खोलो")) {
            openSettings(Settings.ACTION_SETTINGS,
                    "Phone settings khol rahi hoon.");
            return true;
        }

        // Alarm
        if (containsAny(text, "set alarm", "alarm lagao",
                "अलार्म लगाओ")) {
            try {
                Intent alarm = new Intent(AlarmClock.ACTION_SET_ALARM);
                alarm.putExtra(AlarmClock.EXTRA_MESSAGE, "JARVIS Alarm");
                alarm.putExtra(AlarmClock.EXTRA_SKIP_UI, false);
                startActivity(alarm);
                speak("Alarm screen khol di hai. Time confirm kar dijiye.");
            } catch (Exception e) {
                speak("Alarm app open nahi ho payi.");
            }
            return true;
        }

        // Dialer only; user confirms the call
        if (containsAny(text, "open dialer", "dialer kholo",
                "phone kholo", "फोन खोलो")) {
            try {
                startActivity(new Intent(Intent.ACTION_DIAL));
                speak("Phone dialer khol diya hai.");
            } catch (Exception e) {
                speak("Phone app open nahi ho payi.");
            }
            return true;
        }

        // Volume controls
        if (containsAny(text, "volume up", "awaz badhao",
                "आवाज बढ़ाओ")) {
            AudioManager audio = (AudioManager)
                    getSystemService(AUDIO_SERVICE);
            audio.adjustVolume(AudioManager.ADJUST_RAISE,
                    AudioManager.FLAG_SHOW_UI);
            speak("Volume badha diya.");
            return true;
        }

        if (containsAny(text, "volume down", "awaz kam",
                "आवाज कम करो")) {
            AudioManager audio = (AudioManager)
                    getSystemService(AUDIO_SERVICE);
            audio.adjustVolume(AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI);
            speak("Volume kam kar diya.");
            return true;
        }

        // App launching
        if (text.startsWith("open ") || text.startsWith("launch ")
                || text.startsWith("app kholo ")) {
            String appName = text.replaceFirst(
                    "^(open |launch |app kholo )", "").trim();

            if (!appName.isEmpty()) {
                if (launchApp(appName)) {
                    speak(appName + " open kar diya.");
                } else {
                    speak("Yeh app nahi mili. App ka naam dobara batayein.");
                }
                return true;
            }
        }

        return false;
    }

    private boolean containsAny(String text, String... words) {
        for (String word : words) {
            if (text.contains(word)) return true;
        }
        return false;
    }

    private void openSettings(String action, String message) {
        try {
            startActivity(new Intent(action));
            speak(message);
        } catch (Exception e) {
            speak("Yeh settings screen open nahi ho saki.");
        }
    }

    private boolean launchApp(String requestedName) {
        try {
            Intent launcher = new Intent(Intent.ACTION_MAIN);
            launcher.addCategory(Intent.CATEGORY_LAUNCHER);

            List<android.content.pm.ResolveInfo> apps =
                    getPackageManager().queryIntentActivities(launcher, 0);

            for (android.content.pm.ResolveInfo info : apps) {
                String label = info.loadLabel(getPackageManager())
                        .toString().toLowerCase(Locale.ROOT);

                if (label.contains(requestedName)) {
                    Intent launch = getPackageManager()
                            .getLaunchIntentForPackage(
                                    info.activityInfo.packageName);

                    if (launch != null) {
                        startActivity(launch);
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private void setTorch(boolean enabled) {
        if (torchOn == enabled) {
            speak(enabled ? "Flashlight pehle se on hai."
                    : "Flashlight pehle se off hai.");
            return;
        }

        if (checkSelfPermission(Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.CAMERA},
                    CAMERA_PERMISSION);
            return;
        }

        try {
            if (cameraId == null) {
                for (String id : cameraManager.getCameraIdList()) {
                    Boolean flash = cameraManager
                            .getCameraCharacteristics(id)
                            .get(CameraCharacteristics.FLASH_INFO_AVAILABLE);

                    if (Boolean.TRUE.equals(flash)) {
                        cameraId = id;
                        break;
                    }
                }
            }

            if (cameraId == null) {
                speak("Flashlight available nahi hai.");
                return;
            }

            cameraManager.setTorchMode(cameraId, enabled);
            torchOn = enabled;
            speak(enabled ? "Flashlight on kar di."
                    : "Flashlight off kar di.");

        } catch (Exception e) {
            speak("Flashlight control nahi ho paya.");
        }
    }

    private void sendToGemini(String message) {
        setStatus("CONNECTING TO AI");

        network.execute(() -> {
            HttpURLConnection connection = null;

            try {
                if (API_URL.contains("YOUR-RENDER-SERVICE")) {
                    throw new Exception("Backend URL not configured");
                }

                JSONObject body = new JSONObject();
                body.put("message", message);
                body.put("history", history);

                connection = (HttpURLConnection)
                        new URL(API_URL).openConnection();

                connection.setRequestMethod("POST");
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(60000);
                connection.setDoOutput(true);
                connection.setRequestProperty(
                        "Content-Type", "application/json; charset=UTF-8");

                byte[] data = body.toString()
                        .getBytes(StandardCharsets.UTF_8);

                try (OutputStream out = connection.getOutputStream()) {
                    out.write(data);
                }

                int statusCode = connection.getResponseCode();

                InputStream input = statusCode >= 200 && statusCode < 300
                        ? connection.getInputStream()
                        : connection.getErrorStream();

                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int count;

                while ((count = input.read(chunk)) != -1) {
                    buffer.write(chunk, 0, count);
                }
                input.close();

                JSONObject response = new JSONObject(
                        buffer.toString("UTF-8"));

                if (statusCode < 200 || statusCode >= 300) {
                    throw new Exception(response.optString(
                            "error", "Server error " + statusCode));
                }

                String answer = response.optString("reply", "").trim();

                if (answer.isEmpty()) {
                    throw new Exception("Empty AI response");
                }

                addHistory("user", message);
                addHistory("model", answer);

                runOnUiThread(() -> {
                    setStatus("SYSTEM ONLINE");
                    speak(answer);
                });

            } catch (Exception e) {
                runOnUiThread(() -> {
                    setStatus("AI CONNECTION ERROR");
                    speak("AI server se connection nahi ho paya. Backend URL aur internet check karna hoga.");
                });
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private synchronized void addHistory(String role, String text) {
        try {
            history.put(new JSONObject()
                    .put("role", role)
                    .put("text", text));

            while (history.length() > 16) {
                history.remove(0);
            }
        } catch (org.json.JSONException e) {
            android.util.Log.e("JARVIS", "History error", e);
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults) {

        super.onRequestPermissionsResult(
                requestCode, permissions, grantResults);

        boolean granted = grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;

        if (!granted) {
            speak("Permission nahi mili.");
            return;
        }

        if (requestCode == MIC_PERMISSION) {
            startVoiceRecognition();
        } else if (requestCode == CAMERA_PERMISSION) {
            speak("Ab flashlight command dobara boliye.");
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (recognizer != null) recognizer.destroy();
        if (tts != null) tts.shutdown();
        if (webView != null) webView.destroy();

        network.shutdownNow();
        super.onDestroy();
    }
}
