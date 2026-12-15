package app.glasses.voice;

import java.util.Locale;

/** Local controls use whole utterances, not substrings of ordinary conversation. */
final class StopWord {
    private StopWord(){}
    static boolean called(String compact,String name){
        return compact.equals(name)||compact.startsWith(name+"야")||compact.startsWith(name+"아");
    }

    static String grammar(String name) {
        String n = name == null || name.isEmpty() ? "마마" : name;
        StringBuilder b = new StringBuilder("[");
        // 호출어와 중지어, 자주 쓰는 명령어를 함께 넣어야 오탐이 줄어든다.
        for (String w : new String[]{n, n + " 야", n + " 아", "중지", "정지", "멈춰", "그만", "취소", "중단", "스톱", "스탑", "라이브 스톱", "라이브 스탑",
                "라이브 중지", "라이브 정지", "라이브 취소", "라이브 그만",
                "유튜브", "유튜브 열어", "열어", "켜", "켜줘", "오늘", "날씨", "지금", "사진", "카메라", "아니", "네", "다시", "전화", "음악", "뭐",
                "몇 시", "몇 시야", "시간", "날짜", "요일", "그만큼", "어때", "뭐야", "있는", "앞에", "건", "안녕", "주세요", "줘"}) {
            if (b.length() > 1) b.append(',');
            b.append('"').append(w).append('"');
        }
        return b.append(']').toString();
    }

    static String grammar() {
        return grammar("마마");
    }

    static boolean match(String text){
        if(text==null)return false;
        String t=text.toLowerCase(Locale.KOREAN).replaceAll("[\\s,.!?~]","");
        if(t.matches("(?:라이브|live)?(?:중지|정지|스톱|스탑|stop){2}"))return true;
        return t.matches("(?:(?:라이브|live|대화|음성)(?:를|을)?)?(?:중지|정지|스톱|스탑|stop|멈춰|멈춤|취소|중단|그만)(?:좀)?(?:해|해줘|해줄래|해주세요|줘|주세요|요)?");
    }
    static boolean loose(String text){return match(text);}
}
