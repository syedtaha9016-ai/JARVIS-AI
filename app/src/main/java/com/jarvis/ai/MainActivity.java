package com.jarvis.ai;

import android.app.Activity;
import android.os.Bundle;
import android.Manifest;
import android.content.pm.PackageManager;
import android.content.Context;
import android.hardware.camera2.CameraManager;
import android.speech.SpeechRecognizer;
import android.speech.RecognizerIntent;
import android.speech.RecognitionListener;
import android.speech.tts.TextToSpeech;
import android.content.Intent;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.Locale;
import java.util.ArrayList;

public class MainActivity extends Activity {

    TextView status, reply;
    Button micButton;
    SpeechRecognizer recognizer;
    TextToSpeech tts;
    CameraManager cameraManager;
    String cameraId;
    boolean torchOn = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        cameraManager = (CameraManager)getSystemService(Context.CAMERA_SERVICE);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(28, 30, 28, 30);
        layout.setBackgroundColor(Color.rgb(3, 8, 22));

        TextView title = new TextView(this);
        title.setText("J.A.R.V.I.S");
        title.setTextSize(38);
        title.setTextColor(Color.CYAN);
        title.setGravity(Gravity.CENTER);

        TextView subtitle = new TextView(this);
        subtitle.setText("PERSONAL AI SYSTEM");
        subtitle.setTextColor(Color.WHITE);
        subtitle.setTextSize(13);
        subtitle.setGravity(Gravity.CENTER);

        status = new TextView(this);
        status.setText("SYSTEM ONLINE");
        status.setTextColor(Color.GREEN);
        status.setTextSize(16);
        status.setGravity(Gravity.CENTER);
        status.setPadding(10, 40, 10, 20);

        reply = new TextView(this);
        reply.setText("Namaste! Main JARVIS hoon. Aapka intezar hai.");
        reply.setTextColor(Color.WHITE);
        reply.setTextSize(18);
        reply.setGravity(Gravity.CENTER);
        reply.setPadding(10, 30, 10, 30);

        micButton = new Button(this);
        micButton.setText("🎙  TALK TO JARVIS");
        micButton.setTextSize(17);

        Button torchButton = new Button(this);
        torchButton.setText("FLASHLIGHT ON / OFF");

        layout.addView(title);
        layout.addView(subtitle);
        layout.addView(status);
        layout.addView(reply);
        layout.addView(micButton);
        layout.addView(torchButton);

        setContentView(layout);

        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("hi", "IN"));
            }
        });

        micButton.setOnClickListener(v -> startVoice());
        torchButton.setOnClickListener(v -> toggleTorch());
    }

    private void startVoice() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                new String[]{Manifest.permission.RECORD_AUDIO}, 101);
            return;
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            speak("Voice recognition available nahi hai.");
            return;
        }

        if (recognizer != null) recognizer.destroy();

        recognizer = SpeechRecognizer.createSpeechRecognizer(this);

        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {
                status.setText("LISTENING...");
            }

            @Override public void onBeginningOfSpeech() {}

            @Override public void onRmsChanged(float rmsdB) {}

            @Override public void onBufferReceived(byte[] buffer) {}

            @Override public void onEndOfSpeech() {
                status.setText("PROCESSING...");
            }

            @Override public void onError(int error) {
                status.setText("SYSTEM ONLINE");
                reply.setText("Dobara bolkar dekhiye.");
            }

            @Override public void onResults(Bundle results) {
                ArrayList<String> data =
                    results.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);

                if (data != null && !data.isEmpty()) {
                    handleCommand(data.get(0));
                }
                status.setText("SYSTEM ONLINE");
            }

            @Override public void onPartialResults(Bundle partialResults) {}

            @Override public void onEvent(int eventType, Bundle params) {}
        });

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN");
        recognizer.startListening(intent);
    }

    private void handleCommand(String command) {
        String text = command.toLowerCase(Locale.ROOT);
        reply.setText("Aapne kaha: " + command);

        if (text.contains("flashlight on") ||
            text.contains("torch on") ||
            text.contains("टॉर्च चालू") ||
            text.contains("लाइट चालू")) {

            if (!torchOn) toggleTorch();
            else speak("Flashlight pehle se on hai.");

        } else if (text.contains("flashlight off") ||
                   text.contains("torch off") ||
                   text.contains("टॉर्च बंद") ||
                   text.contains("लाइट बंद")) {

            if (torchOn) toggleTorch();
            else speak("Flashlight pehle se off hai.");

        } else if (text.contains("hello") ||
                   text.contains("namaste") ||
                   text.contains("नमस्ते")) {

            speak("Namaste! Main JARVIS hoon. Bataiye, kya madad karun?");

        } else {
            speak("Aapki command samajh nahi aayi. Dobara boliye.");
        }
    }

    private void toggleTorch() {
        if (checkSelfPermission(Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                new String[]{Manifest.permission.CAMERA}, 102);
            return;
        }

        try {
            if (cameraId == null) {
                for (String id : cameraManager.getCameraIdList()) {
                    Boolean flash = cameraManager
                        .getCameraCharacteristics(id)
                        .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);

                    if (Boolean.TRUE.equals(flash)) {
                        cameraId = id;
                        break;
                    }
                }
            }

            if (cameraId == null) {
                speak("Is phone mein flashlight available nahi hai.");
                return;
            }

            torchOn = !torchOn;
            cameraManager.setTorchMode(cameraId, torchOn);
            speak(torchOn ? "Flashlight on kar di hai."
                          : "Flashlight off kar di hai.");

        } catch (Exception e) {
            torchOn = false;
            speak("Flashlight control nahi ho paya.");
        }
    }

    private void speak(String message) {
        reply.setText(message);
        if (tts != null) {
            tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "JARVIS");
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (grantResults.length > 0 &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            if (requestCode == 101) startVoice();
            if (requestCode == 102) toggleTorch();
        } else {
            speak("Permission nahi mili.");
        }
    }

    @Override
    protected void onDestroy() {
        if (recognizer != null) recognizer.destroy();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
