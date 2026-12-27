package app.glasses.voice;

/** 짧은 알림과 곡 사이의 공백을 걸러 통화 장치가 반복 전환되지 않게 한다. */
final class MusicGate {
    private final long startDelay,stopDelay;
    private long since=-1;
    private boolean suspended;
    MusicGate(){this(1500,2500);}
    MusicGate(long startDelay,long stopDelay){this.startDelay=startDelay;this.stopDelay=stopDelay;}
    boolean update(boolean playing,long now){
        if(playing==suspended)since=-1;
        else if(since<0)since=now;
        else if(now-since>=(playing?startDelay:stopDelay)){
            suspended=playing;
            since=-1;
        }
        return suspended;
    }
    static boolean canYield(boolean playing,boolean busy,long quiet){
        return canYield(playing,busy,quiet,1500);
    }
    static boolean canYield(boolean playing,boolean busy,long quiet,long minQuiet){
        return playing&&!busy&&quiet>=minQuiet;
    }
}
