package app.glasses.voice;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import java.util.concurrent.atomic.AtomicInteger;

/** Schedules local timed reminders with notification and TTS announcement. */
final class ReminderManager {
    private static final String CHANNEL_ID = "reminder";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicInteger NEXT_ID = new AtomicInteger(2100);

    private ReminderManager() {}

    static String schedule(Context context, int seconds, String message) {
        if (context == null) return "앱 컨텍스트를 찾을 수 없습니다.";
        if (seconds <= 0 || seconds > 86400) {
            return "리마인더는 1초에서 24시간 사이로 말씀해 주세요.";
        }
        String text = (message == null || message.trim().isEmpty()) ? "설정한 시간이 되었습니다." : message.trim();
        Context app = context.getApplicationContext();
        int id = NEXT_ID.getAndIncrement();
        long delayMs = seconds * 1000L;
        MAIN.postDelayed(() -> fire(app, id, text), delayMs);
        Log.i("LiveTools", "reminder scheduled in " + seconds + "s: " + text);
        Listen.voiceEvent("리마인더 예약 · " + formatDuration(seconds));
        return formatDuration(seconds) + " 뒤에 \"" + text + "\" 알려드릴게요.";
    }

    private static void fire(Context app, int id, String text) {
        try {
            NotificationManager nm = app.getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL_ID, "리마인더 알림", NotificationManager.IMPORTANCE_HIGH));
                Intent open = new Intent(app, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                PendingIntent pi = PendingIntent.getActivity(app, id, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                Notification notification = new Notification.Builder(app, CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                        .setContentTitle("MaMa-AI 리마인더")
                        .setContentText(text)
                        .setAutoCancel(true)
                        .setContentIntent(pi)
                        .build();
                nm.notify(id, notification);
            }
        } catch (RuntimeException ex) {
            Log.w("LiveTools", "reminder notification failed " + ex.getClass().getSimpleName());
        }
        Listen.announce(app, "리마인더입니다. " + text);
    }

    static String formatDuration(int seconds) {
        int h = seconds / 3600;
        int m = (seconds % 3600) / 60;
        int s = seconds % 60;
        StringBuilder sb = new StringBuilder();
        if (h > 0) sb.append(h).append("시간 ");
        if (m > 0) sb.append(m).append("분 ");
        if (s > 0 || sb.length() == 0) sb.append(s).append("초");
        return sb.toString().trim();
    }
}
