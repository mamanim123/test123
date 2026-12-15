package app.glasses.voice;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 로컬 모드에서 서버 없이 바로 답할 수 있는 질문만 처리한다. 토큰이 들지 않는다. */
final class LocalAnswer {
    private LocalAnswer() {}

    static String of(String question) {
        if (question == null) return null;
        String q = question.replace(" ", "");
        if (q.isEmpty()) return null;
        boolean asksTime = q.contains("몇시") || q.contains("시각") || q.contains("시간알려");
        boolean asksDate = q.contains("며칠") || q.contains("무슨요일") || q.contains("오늘날짜") || q.contains("날짜알려");
        Date now = new Date();
        if (asksTime && asksDate) return stamp(now, "yyyy년 M월 d일 EEEE a h시 m분");
        if (asksTime) return stamp(now, "a h시 m분");
        if (asksDate) return stamp(now, "M월 d일 EEEE");
        return null;
    }

    private static String stamp(Date date, String pattern) {
        return new SimpleDateFormat(pattern, Locale.KOREAN).format(date);
    }
}
