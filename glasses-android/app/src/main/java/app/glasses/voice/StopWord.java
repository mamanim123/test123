package app.glasses.voice;

import java.util.Locale;

/** "중지·멈춰·그만·취소"를 로컬에서 먼저 판정한다. 클라우드로 보내지 않으므로 토큰이 들지 않는다. */
final class StopWord {
    // 뜻이 분명한 말은 문장 안에 있어도 중지로 본다.
    private static final String[] STRONG = {"중지", "정지", "멈춰", "멈춤", "취소", "중단", "스톱", "stop"};
    private StopWord() {}

    /**
     * Vosk 문법. 중지어만 넣으면 "몇 시야"가 '취소'로, "마마야"가 '그만'으로 튀는 오탐이 생긴다.
     * 실제로 자주 쓰는 명령어를 함께 넣으면 오탐이 사라지고 문장도 제대로 잡힌다(실측 확인).
     */
    static String grammar(String name) {
        String n = name == null || name.isEmpty() ? "마마" : name;
        StringBuilder b = new StringBuilder("[");
        // 호출어와 중지어, 자주 쓰는 명령어를 함께 넣어야 오탐이 줄어든다.
        for (String w : new String[]{n, n + "야", n + "아", "중지", "정지", "멈춰", "그만", "취소", "중단", "스톱",
                "라이브 중지", "라이브 정지", "라이브 취소", "라이브 그만",
                "유튜브", "유튜브 열어", "열어", "켜", "켜줘", "실행해",
                "몇 시", "몇 시야", "시간", "날짜", "요일"}) {
            if (b.length() > 1) b.append(',');
            b.append('"').append(w).append('"');
        }
        return b.append(']').toString();
    }

    /** 중지어만 담는 좁은 문법. Live 중지 판정에 쓴다. */
    static String grammar() {
        return grammar("마마");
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
