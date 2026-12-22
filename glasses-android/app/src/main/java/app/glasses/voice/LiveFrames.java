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
    static boolean directQuestion(String text,String purpose){
        if("translate".equals(purpose)||"sentence".equals(purpose))return false;
        return !text.matches("(?s).*(번역|정밀|작은 글|작은글|글씨|글자|읽어|적혀|적힌|써\\s*있|쓰여|뭐라고|해석|무슨\\s*뜻|뜻이\\s*뭐|문서|판독|원본|확대).*");
    }
    void clear(){latest=null;}
}
