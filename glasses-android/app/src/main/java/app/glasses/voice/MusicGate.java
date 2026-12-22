package app.glasses.voice;

/** 짧은 알림과 곡 사이의 공백을 걸러 통화 장치가 반복 전환되지 않게 한다. */
final class MusicGate {
    private long since=-1;
    private boolean suspended;
    boolean update(boolean playing,long now){
        if(playing==suspended)since=-1;
        else if(since<0)since=now;
        else if(now-since>=(playing?1500:2500)){
            suspended=playing;
            since=-1;
        }
        return suspended;
    }
    static boolean canYield(boolean playing,boolean busy,long quiet){
        return playing&&!busy&&quiet>=1500;
    }
}
