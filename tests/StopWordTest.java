package app.glasses.voice;

public class StopWordTest {
    public static void main(String[] args){
        for(String q:new String[]{"중지","라이브 중지","라이브 멈춰","멈춰","그만","취소","그만 좀 해","Stop","중지해줘","정지!","그만해"})
            if(!StopWord.match(q))throw new AssertionError("miss: "+q);
        for(String q:new String[]{"","오늘 날씨 알려줘","사진 찍어줘","그만큼이 뭐야","그만하면 돼"})
            if(StopWord.match(q))throw new AssertionError("false: "+q);
        System.out.println("StopWord OK");
    }
}
