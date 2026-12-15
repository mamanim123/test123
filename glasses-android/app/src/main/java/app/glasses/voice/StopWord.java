package app.glasses.voice;

import java.util.Locale;

/** "중지·멈춰·그만·취소"를 로컬에서 먼저 판정한다. 클라우드로 보내지 않으므로 토큰이 들지 않는다. */
final class StopWord {
    // 뜻이 분명한 말은 문장 안에 있어도 중지로 본다.
    private static final String[] STRONG = {"중지", "정지", "멈춰", "멈춤", "취소", "중단", "스톱", "stop"};
    private StopWord() {}

    /** Vosk 문법: 중지어와 그 변형만 담는다. */
    static String grammar() {
        StringBuilder b = new StringBuilder("[");
        for (String w : new String[]{"중지", "중지해", "중지해줘", "라이브 중지", "라이브중지", "정지", "멈춰", "멈춰줘", "라이브 멈춰", "라이브멈춰", "그만", "그만해", "취소", "중단", "스톱"}) {
            if (b.length() > 1) b.append(',');
            b.append('"').append(w).append('"');
        }
        return b.append(']').toString();
    }

    static boolean match(String text) {
        if (text == null) return false;
        String t = text.toLowerCase(Locale.KOREAN).replaceAll("[\\s,.!?~'\"]", "");
        if (t.isEmpty()) return false;
        for (String word : STRONG) if (t.contains(word)) return true;
        // "그만"은 "그만큼", "그만하면"처럼 다른 뜻으로도 쓰이므로 짧은 명령일 때만 인정한다.
        if (t.endsWith("그만") || t.endsWith("그만해") || t.endsWith("그만해줘")) return true;
        return t.startsWith("그만") && (t.length() <= 4 || t.equals("그만좀해"));
    }
}
