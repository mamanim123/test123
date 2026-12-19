package app.glasses.voice;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 로컬 중지 판정.
 *
 * <p>예전에는 문장 전체가 중지어와 똑같아야만 인정해서 "마마야 그만", "이제 스톱"처럼
 * 앞말이 붙으면 하나도 잡지 못했다(실기에서 중지가 한 번도 안 되던 원인).
 * 지금은 문장 끝에 중지어가 오면 받아 준다. 문장 중간의 "그만"은 "그만큼" 같은 말과
 * 구분되지 않으므로 끝일 때만 인정한다.
 */
final class StopWord {
    private StopWord(){}

    // 문장 끝에 오면 중지로 보는 말과 뒤에 붙는 어미.
    private static final Pattern TAIL=Pattern.compile(
        "(?:라이브|live|대화|음성|호출)?(?:를|을)?(?:좀)?"
        +"(?:중지|정지|스톱|스탑|stop|멈춰|멈춤|멈처|멈쳐|취소|중단|그만|종료)"
        +"(?:해|해줘|해줄래|해주세요|해요|줘|주세요|요|좀|라|래|라고|할래)*$");

    // 실측한 한국어 소형 모델의 오인식 형태. 문장 끝에 왔을 때만 받아 준다.
    private static final String[] MISHEARD={"진지","친지","중즈","주이소","말춰","멈처","멈쳐","그마","젊지","스탑"};

    static boolean called(String compact,String name){
        return compact.equals(name)||compact.startsWith(name+"야")||compact.startsWith(name+"아");
    }

    static boolean calledLocal(String compact,String localName){
        String n=localName==null||localName.isEmpty()?"비서":localName.replace(" ","");
        return compact.equals(n)||compact.startsWith(n+"야")||compact.startsWith(n+"아");
    }

    static String grammar(String name,String localName) {
        String n = name == null || name.isEmpty() ? "마마" : name;
        String l = localName == null || localName.isEmpty() ? "비서" : localName;
        StringBuilder b = new StringBuilder("[");
        // Live 호출어와 사용자 지정 로컬 호출어, 중지어, 자주 쓰는 명령어를 함께 넣는다.
        for (String w : new String[]{n, n + " 야", n + " 아", l, l + " 야", l + " 아", "중지", "정지", "멈춰", "그만", "취소", "중단", "스톱", "스탑", "종료", "라이브 스톱", "라이브 스탑",
                "라이브 중지", "라이브 정지", "라이브 취소", "라이브 그만", "라이브 종료", "라이브 들어가", "라이브",
                "이게 뭐야", "이거 뭐야", "이건 뭐야", "앞에 이게 뭐야", "앞에 뭐가 보여", "앞에 있는 건 뭐야", "뭐가 보여", "다시 봐",
                "유튜브", "유튜브 열어", "열어", "켜", "켜줘", "오늘", "날씨", "지금", "사진", "카메라", "아니", "네", "다시", "전화", "음악", "뭐",
                "몇 시", "몇 시야", "시간", "날짜", "요일", "타이머", "알람", "분", "초", "시간", "후", "뒤", "알려", "알려줘", "그만큼", "어때", "뭐야", "있는", "앞에", "건", "안녕", "주세요", "줘"}) {
            if (b.length() > 1) b.append(',');
            b.append('"').append(w).append('"');
        }
        return b.append(']').toString();
    }

    static String grammar(String name) {
        return grammar(name,"비서");
    }

    static String grammar() {
        return grammar("마마","비서");
    }

    static boolean match(String text){
        if(text==null)return false;
        String raw=text.trim();
        if(raw.isEmpty())return false;
        // 제한 문법 Vosk가 잡음에서 여러 후보를 한 문장처럼 이어 붙이는 경우가 있다.
        // 실제 종료 명령은 짧으므로 5어절을 넘는 결과는 종료로 판정하지 않는다.
        // 예: "그만 요일 지금 카메라 날씨 라이브 종료" 같은 오탐으로 Live가 끊기는 것을 방지한다.
        if(raw.split("\\s+").length>5)return false;
        // 한글/영문만 남긴다. 띄어쓰기와 문장부호 때문에 판정이 갈리지 않게 한다.
        String t=raw.toLowerCase(Locale.KOREAN).replaceAll("[^가-힣a-z]","");
        if(t.isEmpty())return false;
        if(t.endsWith("들어가")&&(t.contains("라이브")||t.contains("live")||t.contains("대화")||t.contains("음성")))return true;
        if(TAIL.matcher(t).find()){
            // "종료"는 일상 말에도 흔히 나온다("회의 종료"). 발화가 짧을 때만 종료로 본다.
            // "들어가"는 '음악 들어가 줘'(=음악 틀어줘 오인식) 때문에 중지어에서 뺐다.
            if(t.endsWith("종료")&&raw.split("\\s+").length>3)return false;
            return true;
        }
        for(String w:MISHEARD)if(t.endsWith(w))return true;
        return false;
    }

    static boolean loose(String text){return match(text);}
}
