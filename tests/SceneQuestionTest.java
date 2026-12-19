package app.glasses.voice;

public class SceneQuestionTest {
    public static void main(String[] args){
        for(String q:new String[]{"앞에 있는건 뭐야?", "앞에 있는 거 뭐야", "마마야, 내 앞에 있는 게 뭐야?", "이게 뭐야?", "마마야 지금 어떤 상황이야?", "지금 무슨 상황이야?", "저건 뭐지?", "다시 봐 줘", "뭐가 보여?"})
            if(!SceneQuestion.needsNew(q))throw new AssertionError(q);
        for(String q:new String[]{"아까 앞에 있는 건 뭐야?", "이건 어디에 사용하는 거야?", "사진 속 이게 뭐야?", "촬영하지 말고 이게 뭐야?", "이게 뭐야 라는 말의 뜻은?", "지금 몇 시야?"})
            if(SceneQuestion.needsNew(q))throw new AssertionError(q);
        for(String s:new String[]{"마마야, 이거 번역해 줘!","이거 한글로 번역해줘","이걸 영어로 번역해 주세요","앞에 있는 글자 번역해줘","여기 뭐라고 적혀 있어?","이거 읽어줘","사진 번역해줘",
            "화면 앞에 있는 거 한글로 번역해 줘","앞에 있는 거 한글로 번역해 달라고","화면에 있는 문구 좀 바꿔 줘","저기 있는 내용 해석해 줘","이 안내문 읽어 줘"})
            if(!SceneQuestion.visual(s)||!SceneQuestion.needsNew(s))throw new AssertionError(s);
        if(!SceneQuestion.noShot("찍지 말고 이거 번역해 줘"))throw new AssertionError("noShot");
        if(SceneQuestion.noShot("화면 앞에 있는 거 한글로 번역해 줘"))throw new AssertionError("noShot false");
        for(String s:new String[]{"영어로 번역해줘","안녕하세요를 영어로 번역해줘","이 문장 번역해 줘","아까 찍은 사진 번역해줘","영어 통역 시작해","찍지 말고 이거 번역해 줘"})
            if(!SceneQuestion.nonVisualTranslation(s)||SceneQuestion.needsNew(s))throw new AssertionError(s);
        SceneQuestion scene=new SceneQuestion();
        scene.hear("이거 번역해 줘");
        if(!scene.waiting())throw new AssertionError("translation fallback");
        scene.tool();
        if(scene.waiting())throw new AssertionError("duplicate photo");
        scene.reset();
        for(int i=0;i<3;i++){
            scene.hear("앞에 있는 건 뭐야?");
            if(!scene.waiting())throw new AssertionError("missing fresh frame");
            scene.tool();
            scene.hear("앞에 있는 건 뭐야?");
            if(scene.waiting())throw new AssertionError("duplicate");
            scene.reset();
        }
        System.out.println("SceneQuestion OK");
    }
}
