package app.glasses.voice;

import java.util.List;
import static app.glasses.voice.AudioPairs.Kind.*;

public class AudioPairsTest {
    static AudioPairs.Port port(int id,AudioPairs.Kind type,String address,String name){
        return new AudioPairs.Port(id,type,address,name);
    }
    static void expect(int out,int in,List<AudioPairs.Port> outputs,List<AudioPairs.Port> inputs,int current){
        int n=(int)outputs.stream().filter(p->p.kind!=PHONE).count();
        AudioPairs pair=AudioPairs.best(outputs,inputs,current,n);
        if(out<0 ? pair!=null : pair==null || pair.out.id!=out || pair.in.id!=in)
            throw new AssertionError("Expected "+out+"/"+in);
    }
    static void expectFallback(int out,int in,List<AudioPairs.Port> outputs,List<AudioPairs.Port> inputs,int current){
        AudioPairs pair=AudioPairs.fallback(outputs,inputs,current);
        if(out<0 ? pair!=null : pair==null || pair.out.id!=out || pair.in.id!=in)
            throw new AssertionError("Fallback expected "+out+"/"+in);
    }
    public static void main(String[] args){
        var phone=port(3,PHONE,"","speaker");
        var mic=port(11,PHONE,"","mic");
        var glasses=port(20,GLASSES,"AA","camera");
        var gi=port(21,HEADSET,"aa","camera");
        var buds=port(30,HEADSET,"BB","buds");
        var bi=port(31,HEADSET,"bb","buds");
        var all=List.of(phone,glasses,buds);
        var inputs=List.of(mic,gi,bi);
        expect(30,31,all,inputs,20);
        expect(30,31,List.of(buds,phone,glasses),inputs,3);
        expect(20,21,all,List.of(mic,gi),30);
        expect(20,21,List.of(glasses,phone),inputs,30);
        expect(3,11,List.of(phone),inputs,20);
        expect(3,11,all,List.of(mic),30);
        expect(-1,-1,List.of(glasses),List.of(bi,mic),20);
        expect(50,51,List.of(glasses,port(50,HEADSET,"BB","buds"),phone),
               List.of(mic,gi,port(51,HEADSET,"bb","buds")),20);
        expect(30,33,all,List.of(gi,mic,port(33,HEADSET,"","buds")),20);
        expect(3,11,all,List.of(mic,port(40,HEADSET,"","unknown")),3);
        expect(3,11,List.of(phone,glasses,port(45,HEADSET,"","camera")),
            List.of(mic,port(40,HEADSET,"","camera")),3);
        expect(3,11,List.of(phone,buds),List.of(mic,port(32,HEADSET,"CC","buds")),30);
        expect(30,31,List.of(phone,port(60,HEADSET,"DD","second"),buds),
            List.of(mic,bi,port(61,HEADSET,"DD","second")),30);
        // 사용자 우선순위: 무선이어폰 > AI안경 > 휴대폰.
        if(AudioPairs.rank(HEADSET)>=AudioPairs.rank(GLASSES)
            || AudioPairs.rank(GLASSES)>=AudioPairs.rank(PHONE))throw new AssertionError("priority order");
        // 이어폰과 안경이 함께 붙어 있으면 이어폰이 이긴다.
        expect(30,31,all,inputs,20);
        // 이어폰이 없으면 안경, 안경도 없으면 휴대폰.
        expect(20,21,List.of(phone,glasses),List.of(mic,gi),30);
        expect(3,11,List.of(phone),inputs,20);
        // A2DP 로만 붙아 입력이 없는 이어폰도 휴대폰 마이크와 함께 이어폰으로 나간다.
        var a2dp=port(70,HEADSET,"EE","buds");
        expectFallback(70,11,List.of(phone,a2dp),List.of(mic),3);
        // A2DP 안경도 마찬가지로 휴대폰 스피커로 떨어지지 않는다.
        var a2dpGlasses=port(80,GLASSES,"FF","camera");
        expectFallback(80,11,List.of(phone,a2dpGlasses),List.of(mic),3);
        // 이어폰(A2DP)과 안경이 함께면 이어폰이 우선이다.
        expectFallback(70,11,List.of(phone,a2dp,a2dpGlasses),List.of(mic),80);
        // 입력이 전혀 없으면 폴백하지 않는다.
        expectFallback(-1,-1,List.of(phone,a2dp),List.of(),3);
        if(!AudioPairs.glasses("AA","one","aa","two")
            || !AudioPairs.glasses("BB","camera","AA","Camera")
            || AudioPairs.glasses("BB","buds","AA","camera")
            || AudioPairs.glasses("","","",""))throw new AssertionError("camera identification");
        System.out.println("AudioPairs OK");
    }
}
