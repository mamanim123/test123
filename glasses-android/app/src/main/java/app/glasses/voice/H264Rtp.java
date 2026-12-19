package app.glasses.voice;

import java.io.ByteArrayOutputStream;

/** RFC 6184 single NAL, STAP-A and FU-A to Annex B, one access unit per marker. */
final class H264Rtp {
    private final ByteArrayOutputStream unit=new ByteArrayOutputStream();
    private static final byte[] START={0,0,0,1};
    private int expected=-1,stamp;
    private boolean fragment,broken;
    static int u16(byte[] b,int p){return (b[p]&255)*256+(b[p+1]&255);}
    private void nal(byte[] b,int offset,int len){
        unit.write(START,0,4);
        unit.write(b,offset,len);
    }
    byte[] accept(byte[] b){
        int end=b.length;
        if(end<12||(b[0]&192)!=128)return null;
        int seq=u16(b,2),timestamp=(u16(b,4)<<16)|u16(b,6);
        if(stamp!=timestamp){
            unit.reset();fragment=broken=false;stamp=timestamp;
        }
        if(expected!=-1&&seq!=expected)broken=true;
        expected=(seq+1)&65535;
        int p=12+4*(b[0]&15);
        if((b[0]&16)!=0){
            if(p+4>end)return null;
            p+=4+4*u16(b,p+2);
        }
        if((b[0]&32)!=0)end-=b[end-1]&255;
        if(p>=end||unit.size()>4194304)broken=true;
        if(!broken){
            int type=b[p]&31;
            if(type==28&&end-p>2){
                boolean start=(b[p+1]&128)!=0;
                if(start==fragment)broken=true;
                else{
                    if(start){
                        unit.write(START,0,4);
                        unit.write((b[p]&224)|(b[p+1]&31));
                    }
                    unit.write(b,p+2,end-p-2);
                    fragment=(b[p+1]&64)==0;
                }
            }else if(fragment)broken=true;
            else if(type>0&&type<24)nal(b,p,end-p);
            else if(type==24){
                p++;
                while(p+2<=end){
                    int n=u16(b,p);p+=2;
                    if(n==0||n>end-p){broken=true;break;}
                    nal(b,p,n);p+=n;
                }
                if(p!=end)broken=true;
            }else broken=true;
        }
        if((b[1]&128)==0)return null;
        byte[] result=broken||fragment||unit.size()==0?null:unit.toByteArray();
        unit.reset();fragment=broken=false;
        return result;
    }
}
