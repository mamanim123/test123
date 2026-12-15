package app.glasses.voice;

import java.util.Locale;

/**
 * "중지·멈춰·그만·취소"를 로컬에서 먼저 판정한다. 클라우드로 보내지 않으므로 토큰이 들지 않는다.
 *
 * <p>실측 근거(합성 한국어 음성, vosk-model-small-ko-0.22):
 * <ul>
 *   <li>중지어만 담은 좁은 문법은 어떤 문장이든 중지어로 매핑한다.
 *       "오늘 군산 날씨 어때"→"라이브 그만", "유튜브 열어줘"→"라이브 그만" (일반 문장 오탐 7/7).</li>
 *   <li>전체 어휘로 받고 부분 결과는 strict, 최종 결과만 loose로 판정하면
 *       중지 정탐 8/8, 일반 문장 오탐 0/7 이었다.</li>
 * </ul>
 * 그래서 Live 중지 판정은 문법 없이(전체 어휘) 돌리고, 아래 두 단계 판정을 쓴다.
 */
final class StopWord {
    // 뜻이 분명한 말은 문장 안에 있어도 중지로 본다.
    private static final String[] STRONG = {"중지", "정지", "멈춰", "멈춤", "취소", "중단", "스톱", "stop"};

    /**
     * 실측한 한국어 소형 모델의 오인식 형태. "중지"가 진지·친지·지 등으로 튄다.
     * 문법으로는 잡을 수 없어 최종 결과 판정에서만 받아 준다.
     */
    private static final String[] MISHEARD = {"진지", "친지", "진짜", "중즈", "지지", "세트", "스탑",
            "주이소", "취소해", "말춰", "멈쳐", "멈처", "그마", "젊지", "젊 지"};

    private StopWord() {}

    /**
     * 로컬 인식기용 Vosk 문법. 중지어만 넣으면 "몇 시야"가 '취소'로, "마마야"가 '그만'으로 튀는 오탐이 생긴다.
     * 실제로 자주 쓰는 명령어를 함께 넣으면 오탐이 줄어든다(실측 확인).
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

    static String grammar() {
        return grammar("마마");
    }

    /**
     * 부분 인식용 보수적 판정. 문장이 끝나지 않은 조각에 쓰므로 정확히 일치하는 말만 인정한다.
     * 이 단계에서 관대하게 보면 "지금"·"내일"의 "지"가 중지로 잡혀 정상 대화가 끊긴다(실측).
     */
    static boolean match(String text) {
        if (text == null) return false;
        String t = text.toLowerCase(Locale.KOREAN).replaceAll("[\\s,.!?~'\"]", "");
        if (t.isEmpty()) return false;
        for (String word : STRONG) if (t.contains(word)) return true;
        // "그만"은 "그만큼", "그만하면"처럼 다른 뜻으로도 쓰이므로 짧은 명령일 때만 인정한다.
        if (t.endsWith("그만") || t.endsWith("그만해") || t.endsWith("그만해줘")) return true;
        return t.startsWith("그만") && (t.length() <= 4 || t.equals("그만좀해"));
    }

    /**
     * 최종 인식용 판정. 문장이 끝난 결과에만 쓴다. 오인식(진지·친지·세트·주이소…)과
     * 한두 글자 조각까지 중지로 받아 "말로 중지"가 실제로 되게 한다.
     */
    static boolean loose(String text) {
        if (match(text)) return true;
        if (text == null) return false;
        String t = text.toLowerCase(Locale.KOREAN).replaceAll("[\\s,.!?~'\"]", "");
        // 빈 결과는 중지가 아니다. 세션 시작 직후에는 아직 아무 말도 없어 빈 값이 나온다.
        if (t.isEmpty()) return false;
        // "그만큼"은 중지가 아닌 흔한 말이다.
        if (t.equals("그만큼")) return false;
        for (String word : MISHEARD) if (t.contains(word)) return true;
        // 최종 결과가 두 글자 이하로 남았다면 중지어가 뭉개진 것으로 본다.
        return t.length() <= 2;
    }
}
