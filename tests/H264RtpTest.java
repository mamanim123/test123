package app.glasses.voice;
import java.util.Arrays;
public class H264RtpTest {
    static byte[] packet(int seq,boolean end,int... payload){
        byte[] b=new byte[12+payload.length];b[0]=(byte)128;b[1]=(byte)(end?224:96);
        b[2]=(byte)(seq>>8);b[3]=(byte)seq;
        for(int i=0;i<payload.length;i++)b[12+i]=(byte)payload[i];
        return b;
    }
    static void same(byte[] actual,int... expected){
        if(expected.length==0&&actual==null)return;
        byte[] b=new byte[expected.length];
        for(int i=0;i<b.length;i++)b[i]=(byte)expected[i];
        if(!Arrays.equals(actual,b))throw new AssertionError(Arrays.toString(actual));
    }
    public static void main(String[] args){
        H264Rtp r=new H264Rtp();
        same(r.accept(packet(65535,true,0x65,12)),0,0,0,1,0x65,12);
        same(r.accept(packet(0,true,24,0,2,0x67,1,0,2,0x68,2)),0,0,0,1,0x67,1,0,0,0,1,0x68,2);
        same(r.accept(packet(1,false,0x7c,0x85,1)));
        same(r.accept(packet(2,false,0x7c,5,2)));
        same(r.accept(packet(3,true,0x7c,0x45,3)),0,0,0,1,0x65,1,2,3);
        same(r.accept(packet(4,false,0x7c,0x85,1)));
        same(r.accept(packet(6,true,0x7c,0x45,3)));
        same(r.accept(packet(7,true,24,0,42,1)));
        same(r.accept(packet(8,true,1,42)),0,0,0,1,1,42);
        System.out.println("H264Rtp OK");
    }
}
