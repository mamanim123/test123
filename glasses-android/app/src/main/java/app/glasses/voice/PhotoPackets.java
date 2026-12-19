package app.glasses.voice;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

// Reassemble by length. A JPEG fragment may begin with the frame marker.
final class PhotoPackets {
    private final int magic;
    private final byte[] buffer=new byte[65541];
    private int used;
    private final ByteArrayOutputStream image=new ByteArrayOutputStream();
    private int total, next;

    PhotoPackets(int magic){this.magic=magic;}
    static int word(byte[] b,int i){return (b[i]&255)|((b[i+1]&255)<<8);}
    static int crc(byte[] b,int start,int end){
        int c=65535;
        for(int i=start;i<end;i++){
            c^=b[i]&255;
            for(int j=0;j<8;j++)c=(c>>>1)^((c&1)!=0?0xa001:0);
        }
        return c;
    }
    byte[] packet(int command,byte[] payload){
        int n=payload.length,c=crc(payload,0,n);
        byte[] b={(byte)magic,(byte)command,(byte)n,(byte)(n>>8),(byte)c,(byte)(c>>8)};
        b=Arrays.copyOf(b,n+6);
        System.arraycopy(payload,0,b,6,n);
        return b;
    }
    interface Receiver {void receive(byte[] packet) throws Exception;}
    void feed(byte[] data,Receiver receiver)throws Exception{
        for(byte b:data){
            if(used==0&&(b&255)!=magic)continue;
            buffer[used++]=b;
            if(used>=6&&used==6+word(buffer,2)){
                int size=used;
                used=0;
                if(crc(buffer,6,size)!=word(buffer,4))throw new Exception("사진 통신 오류");
                receiver.receive(Arrays.copyOf(buffer,size));
            }
        }
    }
    int nextPage(){return next;}
    byte[] append(byte[] frame)throws Exception{
        if(frame.length<=11||word(frame,9)!=next)throw new Exception("사진 순서 오류");
        if(next==0)total=word(frame,7);
        if(total<=next||total!=word(frame,7)||image.size()+frame.length-11>4194304)
            throw new Exception("사진 크기 오류");
        image.write(frame,11,frame.length-11);
        if(++next<total)return null;
        byte[] jpeg=image.toByteArray();
        int n=jpeg.length;
        if(n<4||jpeg[0]!=-1||jpeg[1]!=(byte)0xd8||jpeg[n-2]!=-1||jpeg[n-1]!=(byte)0xd9)
            throw new Exception("완전한 JPEG 사진이 아닙니다");
        return jpeg;
    }
}
