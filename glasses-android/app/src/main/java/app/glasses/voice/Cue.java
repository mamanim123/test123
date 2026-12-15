package app.glasses.voice;

import android.media.AudioManager;
import android.media.ToneGenerator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 짧은 비프음/셔터음 피드백을 비동기로 재생한다. */
final class Cue {
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "audio-cue");
        t.setDaemon(true);
        return t;
    });

    private static void play(int tone, int ms) {
        EXEC.execute(() -> {
            ToneGenerator tg = null;
            try {
                tg = new ToneGenerator(AudioManager.STREAM_VOICE_CALL, 45);
                tg.startTone(tone, ms);
                Thread.sleep(ms + 40L);
            } catch (Exception ignored) {
            } finally {
                if (tg != null) try { tg.release(); } catch (Exception ignored) {}
            }
        });
    }

    static void ready() { play(ToneGenerator.TONE_PROP_BEEP, 90); }
    static void shutter() { play(ToneGenerator.TONE_PROP_ACK, 80); }
    static void reconnect() { play(ToneGenerator.TONE_PROP_BEEP2, 140); }
    static void error() { play(ToneGenerator.TONE_PROP_NACK, 160); }
}
