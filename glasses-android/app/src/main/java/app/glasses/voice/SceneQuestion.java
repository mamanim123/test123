package app.glasses.voice;

import java.util.regex.Pattern;

/** Per user turn. Never reuse the last turn's visual result for a new scene. */
final class SceneQuestion {
    static final String RULE = "최신 영상이 전달되지 않을 때는 앞에 있는 건 뭐야, 이게 뭐야, 뭐가 보여, 지금 어떤 상황이야, 다시 봐 등 현재 장면을 묻는 말은 같은 질문을 반복해도 매번 take_photo를 한 번 호출하세요. 이번 촬영의 분석 결과가 올 때까지 말하지 마세요. 촬영 실패 시 이전 사진을 대신 쓰지 말고 원인을 안내하세요. 이전 사진을 명시하거나 방금 확인한 물건의 용도만 이어서 물을 때는 직전 설명을 활용하세요.";
    private static final Pattern OLD = Pattern.compile("(아까|이전|지난|방금찍은|방금본|방금말한|그사진|사진속|찍지마|촬영하지마|찍지말|촬영하지말)");
    private static final Pattern CURRENT = Pattern.compile(
        "((?:이게|이건|이거|저게|저건|저거|요게|요건|요거|지금보이는거|지금보이는건|(?:눈?앞|앞쪽)(?:에|의)?(?:있는|보이는|보이)는?(?:물건|사물|거|것|건|게|건데)?)(?:은|는|이|가|좀|대체|도대체)*(?:뭐|무엇)(?:야|예요|에요|지|죠|냐|니|인가요|일까|입니까|인지알려줘|인지봐줘|일까요|야이거)?|(?:지금)?(?:눈?앞에)?뭐가(?:보여|보이니|있어|있니|보이나요)|(?:지금|여기|내앞에|눈앞에)?(?:어떤|무슨)상황(?:이야|이지|인가요|이에요|인지알려줘|인지설명해줘)|다시(?:한번)?(?:봐|봐줘|찍어|찍어줘|확인해줘))$");
    // 촬영을 강제로 막지 않기 위한 보조 판정. 명사·어미를 나열하지 않고 구조로 본다.
    private static final Pattern TRANSLATE = Pattern.compile("(번역|통역|해석|옮겨|바꿔|읽어|뭐라고|뭐라|적혀|써있|무슨뜻|뜻이뭐)");
    private static final Pattern DEICTIC = Pattern.compile("(이거|이걸|이것|이게|이건|요거|요걸|요것|저거|저걸|저것|저게|저건|여기|사진|화면|앞|글자|글씨|간판|안내판|안내문|메뉴판|표지판|라벨|상표|문구|내용|설명서)");
    private static final Pattern NO_SHOT = Pattern.compile("(찍지마|찍지말|촬영하지마|촬영하지말|찍을필요없|사진없이)");
    static boolean visual(String text){
        String q=text.replaceAll("[\\s\\p{P}]+","");
        return !OLD.matcher(q).find() && TRANSLATE.matcher(q).find() && DEICTIC.matcher(q).find();
    }
    static boolean nonVisualTranslation(String text){
        return (text.contains("번역")||text.contains("통역"))&&!visual(text);
    }
    static boolean noShot(String text){
        return NO_SHOT.matcher(text.replaceAll("[\\s\\p{P}]+","")).find();
    }
    static boolean needsNew(String question){
        String q=question.replaceAll("[^가-힣]","");
        return visual(question)||(!OLD.matcher(q).find() && CURRENT.matcher(q).find());
    }
    private boolean requested,started;
    void hear(String text){requested=needsNew(text);}
    void tool(){started=true;}
    boolean waiting(){return requested&&!started;}
    void reset(){requested=false;started=false;}
}
