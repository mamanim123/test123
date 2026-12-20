package app.glasses.voice;

public class StopWordTest {
    public static void main(String[] args){
        for(String q:new String[]{"중지","라이브 중지","라이브정지","라이브 스톱","라이브 스탑 중지","스탑","스톱","라이브 멈춰","멈춰","그만","취소","그만 좀 해","Stop","중지해줘","정지!","그만해","들어가","마마야 그만","이제 스톱","라이브 종료해 줘"})
            if(!StopWord.match(q))throw new AssertionError("miss: "+q);
        for(String q:new String[]{"","오늘 날씨 알려줘","사진 찍어줘","그만큼이 뭐야","그만하면 돼","회의 종료","음악 정지","음악 들어가 줘","유튜브 종료해 줘","예약 취소","진지","친지","앱 종료","라이브 중지하지 마"})
            if(StopWord.match(q))throw new AssertionError("false: "+q);
        for(String s:new String[]{"네","왜","시간","진짜","그만큼","정지 화면","라이브 중지하지 마","세트"})
            if(StopWord.loose(s))throw new AssertionError(s);
        if(!StopWord.grammar().contains("마마 야")||!StopWord.called("마마야","마마"))throw new AssertionError();
        if(!StopWord.pauseMusic("음악 정지해 줘")||StopWord.pauseMusic("음악 정지하지 마"))throw new AssertionError();
        if(!StopWord.calledLocal("비서야날씨","비서")||StopWord.called("비서야","마마"))throw new AssertionError();
        if(!StopWord.grammar("마마","비서").contains("음악 틀어 줘")||
                StopWord.grammar("마마").contains("음악 틀어 줘"))throw new AssertionError("grammar overlap");
        var gate=new StopWord.WakeGate();
        if(gate.accept("마마",0.15,0.99,100)||gate.accept("마마",0.15,0.99,200))throw new AssertionError("noise");
        if(gate.accept("마마",0.52,0.52,500)||!gate.accept("마마",0.52,0.52,1700))throw new AssertionError("repeat");
        if(gate.accept("마마",0.52,0.52,1800)||gate.accept("마마",0.52,0.52,5000))throw new AssertionError("stale");
        if(!gate.accept("비서",0.56,0.56,5100))throw new AssertionError("clear");
        System.out.println("StopWord OK");
    }
}
