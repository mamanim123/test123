package app.glasses.voice;

public class MusicGateTest {
    public static void main(String[] args){
        MusicGate gate=new MusicGate();
        if(gate.update(true,0)||gate.update(false,1100))throw new AssertionError("notification");
        if(gate.update(true,2000)||gate.update(true,3499)||!gate.update(true,3500))throw new AssertionError("start");
        if(!gate.update(false,4000)||!gate.update(true,5000))throw new AssertionError("track gap");
        if(!gate.update(false,6000)||!gate.update(false,8499)||gate.update(false,8500))throw new AssertionError("resume");
        if(MusicGate.canYield(false,false,2000)||MusicGate.canYield(true,true,2000)
            ||MusicGate.canYield(true,false,1499)||!MusicGate.canYield(true,false,1500))throw new AssertionError("live");
        MusicGate liveGate=new MusicGate(5000,2500);
        if(liveGate.update(true,0)||liveGate.update(true,4999)||!liveGate.update(true,5000))throw new AssertionError("live start");
        if(MusicGate.canYield(true,false,7999,8000)||!MusicGate.canYield(true,false,8000,8000))throw new AssertionError("live quiet");
        System.out.println("MusicGate OK");
    }
}
