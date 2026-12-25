package app.glasses.voice;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 종료 대상이 없는 단독 중지어와 명시적인 대화 종료만 처리한다.
 */
final class StopWord {
    private StopWord(){}

    // 명령 전체를 확인한다. "음악 정지"나 "유튜브 종료"는 대화 종료가 아니다.
    private static final Pattern STOP=Pattern.compile(
        "(?:마마[야아]?|비서[야아]?)?(?:이제|자)?(?:라이브|live|대화|음성|호출)?(?:를|을)?(?:좀)?"
        +"(?:중지|정지|스톱|스탑|stop|멈춰|멈춤|멈처|멈쳐|취소|중단|그만|종료|들어가|스탑중지|스톱중지)"
        +"(?:해|해줘|해줄래|해주세요|해요|줘|주세요|요|좀|라|래|라고|할래)*");

    static boolean pauseMusic(String text){
        return text!=null&&text.replace(" ","").matches("(?:음악|노래|뮤직|재생)(?:을|를)?(?:좀)?(?:멈춰|정지|일시정지|중지|꺼|그만)(?:해)?(?:줘|주세요)?[.!?]?");
    }

    // 이름 부분의 신뢰도만 사용한다. 낮은 점수는 반복해도 허용하지 않는다.
    static final class WakeGate {
        private String previous="";
        private long time;
        boolean accept(String phrase,double average,double best,long now){
            boolean repeated=phrase.equals(previous)&&now-time<3000;
            boolean accepted=average>=0.55||average>=0.40&&(best>=0.70||repeated);
            previous=!accepted&&average>=0.40?phrase:"";
            time=now;
            return accepted;
        }
    }

    // 조사 '야'가 누락된 경우에는 시험에서 확인한 질문만 허용한다.
    static String wakeQuestion(String raw,String name){
        if(name==null||name.isEmpty())return null;
        String n=name.replace(" ","");
        if(n.isEmpty())return null;
        String text=raw.replace(" ","");
        if(text.startsWith("아니"+n+"야"))text=text.substring(2);
        if(!text.startsWith(n))return null;
        String rest=text.substring(n.length());
        if(rest.isEmpty())return "";
        if(rest.matches("(해|이)?어디있는지확인해줘"))return "어디있는지확인해줘";
        if(rest.matches("이(게|건|거)뭐야"))return rest;
        if(!rest.startsWith("야")&&!rest.startsWith("아"))return null;
        rest=rest.substring(1);
        while(rest.startsWith(n+"야")||rest.startsWith(n+"아"))rest=rest.substring(n.length()+1);
        return rest.equals(n)?"":rest;
    }

    static boolean called(String compact,String name){
        return compact.equals(name)||compact.startsWith(name+"야")||compact.startsWith(name+"아");
    }

    static boolean calledLocal(String compact,String localName){
        String n=localName==null||localName.isEmpty()?"비서":localName.replace(" ","");
        return compact.equals(n)||compact.startsWith(n+"야")||compact.startsWith(n+"아");
    }

    static String grammar(String name,String localName) {
        // 로컬 명령에서 "틀어 줘"가 "멈춰"가 되는 것을 막는다.
        // Live 종료 전용 문법에 넣으면 "라이브 들어가"를 "라이브 틀어 줘"로 오인한다.
        String base=grammarForStop(name,localName).replace("이게","이 게").replace("이건","이 건");
        String n=name==null||name.isEmpty()?"마마":name;
        String extra=String.join("\",\"", "엄마 야","마음 이 아파","지금 어디 야","어디 있는지 확인 해 줘","내 위치 알려 줘",
                "스트리밍","스트리밍 켜 줘","스트리밍 꺼 줘","영상","영상 켜 줘","영상 꺼 줘","화면","안경 화면","안경 카메라","꺼","꺼 줘",
                "배터리","안경","안경 배터리","착용 감지","착용 감지 켜 줘","착용 감지 꺼 줘","동시통역","동시통역 켜 줘","통역","번역",
                "마이크","스피커","이어폰","바꿔 줘","마이크 폰 으로 바꿔 줘","마이크 안경 으로 바꿔 줘","스피커 폰 으로 바꿔 줘","스피커 안경 으로 바꿔 줘",
                "기억","기억해","기억해 줘","내 기억","내 기억 알려 줘","기억 지워 줘","메모","메모해 줘",
                n+" 야 이 게 뭐야",n+" 야 음악 틀어 줘",n+" 야 어디 있는지 확인 해 줘",n+" 야 "+n+" 야",n+" 야",n+" 야 안녕",n+" 야 지금 몇 시야",n+" 야 오늘 날씨",
                n+" 야 스트리밍 켜 줘",n+" 야 스트리밍 꺼 줘");
        base=base.substring(0,base.length()-1)+",\""+extra+"\"]";
        return base.substring(0,base.length()-1)+",\"음악 틀어 줘\",\"유튜브 종료 해 줘\",\"중지 하지 마\"]";
    }

    private static String grammarForStop(String name,String localName) {
        String n = name == null || name.isEmpty() ? "마마" : name;
        String l = localName == null || localName.isEmpty() ? "비서" : localName;
        StringBuilder b = new StringBuilder("[");
        // Live 호출어와 사용자 지정 로컬 호출어, 중지어, 자주 쓰는 명령어를 함께 넣는다.
        for (String w : new String[]{"[unk]", n, n + " 야", n + " 아", l, l + " 야", l + " 아", "중지", "정지", "멈춰", "그만", "취소", "중단", "스톱", "스탑", "종료", "라이브 스톱", "라이브 스탑",
                "라이브 중지", "라이브 정지", "라이브 취소", "라이브 그만", "라이브 종료", "라이브 들어가", "라이브", "들어가", "회의", "노래", "음악 정지", "음악 중지", "음악 멈춰", "유튜브 종료",
                "이게 뭐야", "이거 뭐야", "이건 뭐야", "앞에 이게 뭐야", "앞에 뭐가 보여", "앞에 있는 건 뭐야", "뭐가 보여", "다시 봐",
                "유튜브", "유튜브 열어", "열어", "켜", "켜줘", "오늘", "날씨", "지금", "사진", "카메라", "아니", "네", "다시", "전화", "음악", "뭐",
                "몇 시", "몇 시야", "시간", "날짜", "요일", "타이머", "알람", "분", "초", "시간", "후", "뒤", "알려", "알려줘", "그만큼", "어때", "뭐야", "있는", "앞에", "건", "안녕", "주세요", "줘"}) {
            if (b.length() > 1) b.append(',');
            b.append('"').append(w).append('"');
        }
        return b.append(']').toString();
    }

    static String grammar(String name) {
        return grammarForStop(name,"비서");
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
        return STOP.matcher(t).matches();
    }

    static boolean loose(String text){return match(text);}

    /** Vosk 단어별 신뢰도(conf) 평균이 0.72 이상일 때만 로컬 중지어로 인정해 일반 발화 오탐을 막는다. */
    static boolean confident(org.json.JSONObject res){
        if(res==null)return false;
        org.json.JSONArray words=res.optJSONArray("result");
        if(words==null||words.length()==0)return false;
        double sum=0;int count=0;
        for(int i=0;i<words.length();i++){
            org.json.JSONObject w=words.optJSONObject(i);
            if(w==null)continue;
            String word=w.optString("word","");
            if("[unk]".equals(word))return false;
            sum+=w.optDouble("conf",0);
            count++;
        }
        return count>0&&(sum/count)>=0.72;
    }
}
