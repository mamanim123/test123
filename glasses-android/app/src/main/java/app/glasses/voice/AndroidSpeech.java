package app.glasses.voice;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

final class AndroidSpeech {
    private static final String TAG = "VoiceService";
    // 마지막 실패 사유. Listen 쪽 진단 기록에 남겨 "왜 못 알아들었는지"를 볼 수 있게 한다.
    static volatile String lastError = "";

    static String listen(Context ctx) {
        if (ctx == null || !SpeechRecognizer.isRecognitionAvailable(ctx)) return "";
        CompletableFuture<String> out = new CompletableFuture<>();
        lastError = "";
        Handler main = new Handler(Looper.getMainLooper());
        final SpeechRecognizer[] ref = new SpeechRecognizer[1];
        main.post(() -> {
            try {
                SpeechRecognizer sr = SpeechRecognizer.createSpeechRecognizer(ctx);
                ref[0] = sr;
                sr.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle params) {}
                    @Override public void onBeginningOfSpeech() {}
                    @Override public void onRmsChanged(float rmsdB) {}
                    @Override public void onBufferReceived(byte[] buffer) {}
                    @Override public void onEndOfSpeech() {}
                    @Override public void onError(int error) {
                        Log.i(TAG, "AndroidSpeech error=" + error);
                        lastError = "코드 " + error;
                        out.complete("");
                    }
                    @Override public void onResults(Bundle results) {
                        ArrayList<String> list = results != null ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) : null;
                        String text = (list != null && !list.isEmpty() && list.get(0) != null) ? list.get(0).trim() : "";
                        Log.i(TAG, "AndroidSpeech result=" + text);
                        lastError = text.isEmpty() ? "빈 결과" : "";
                        out.complete(text);
                    }
                    @Override public void onPartialResults(Bundle partialResults) {}
                    @Override public void onEvent(int eventType, Bundle params) {}
                });
                Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR");
                intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
                intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
                sr.startListening(intent);
            } catch (Exception e) {
                Log.w(TAG, "AndroidSpeech start failed", e);
                out.complete("");
            }
        });
        try {
            String text = out.get(8, TimeUnit.SECONDS);
            return text != null ? text : "";
        } catch (Exception e) {
            return "";
        } finally {
            java.util.concurrent.CountDownLatch cleaned = new java.util.concurrent.CountDownLatch(1);
            Runnable cleanup = () -> {
                try { if (ref[0] != null) { ref[0].stopListening(); ref[0].destroy(); } } catch (Exception ignored) {}
                cleaned.countDown();
            };
            if (Looper.myLooper() == Looper.getMainLooper()) cleanup.run();
            else {
                main.post(cleanup);
                try { cleaned.await(1500, TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            }
        }
    }
}
