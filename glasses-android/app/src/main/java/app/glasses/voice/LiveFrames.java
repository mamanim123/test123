package app.glasses.voice;

/** 카메라별로 최근 수신한 프레임 하나만 보관한다. */
final class LiveFrames {
    static final class Frame {
        final String jpeg;
        final boolean glasses;
        final long at;
        Frame(String jpeg,boolean glasses,long at){
            this.jpeg=jpeg;
            this.glasses=glasses;
            this.at=at;
        }
    }
    private volatile Frame latest;
    void put(String jpeg,boolean glasses,long at){
        if(jpeg!=null&&!jpeg.isEmpty())latest=new Frame(jpeg,glasses,at);
    }
    Frame fresh(boolean glasses,long now){
        Frame f=latest;
        return f!=null&&f.glasses==glasses&&now>=f.at&&now-f.at<3000?f:null;
    }
    void clear(){latest=null;}
}
