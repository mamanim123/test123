package app.glasses.voice;

public class SceneQuestionTest {
    public static void main(String[] args){
        for(String q:new String[]{"앞에 있는건 뭐야?", "앞에 있는 거 뭐야", "마마야, 내 앞에 있는 게 뭐야?", "이게 뭐야?", "저건 뭐지?", "다시 봐 줘", "뭐가 보여?"})
            if(!SceneQuestion.needsNew(q))throw new AssertionError(q);
        for(String q:new String[]{"아까 앞에 있는 건 뭐야?", "이건 어디에 사용하는 거야?", "사진 속 이게 뭐야?", "촬영하지 말고 이게 뭐야?", "이게 뭐야 라는 말의 뜻은?", "지금 몇 시야?"})
            if(SceneQuestion.needsNew(q))throw new AssertionError(q);
        SceneQuestion scene=new SceneQuestion();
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
