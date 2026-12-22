package app.glasses.voice;

import android.graphics.*;
import android.media.*;
import android.os.SystemClock;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.*;

/** Receive only H.264 video over an interleaved RTSP/TCP session on the selected interface. */
final class RtspVideo implements AutoCloseable {
    private final Socket socket=new Socket();
    private DataInputStream in;
    private OutputStream out;
    private String session="",root;
    private int sequence;
    private MediaCodec codec;
    private final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
    private long last;
    private Consumer<byte[]> receiver;
    // SDP에 파라미터 세트가 없거나 깨졌을 때는 첫 영상에서 SPS/PPS를 얻어 디코더를 연다.
    private byte[] sps,pps;
    private boolean startedCodec;
    private int width=1600,height=1200;

    private static final class Bits{
        final byte[] d;int p=8;
        Bits(byte[] d){this.d=d;}
        int bit(){int i=p>>3;if(i>=d.length)throw new RuntimeException("sps");int v=(d[i]>>(7-(p&7)))&1;p++;return v;}
        int bits(int n){int v=0;for(int i=0;i<n;i++)v=(v<<1)|bit();return v;}
        int ue(){int z=0;while(bit()==0){if(++z>31)throw new RuntimeException("sps");}return z==0?0:((1<<z)-1)+bits(z);}
        int se(){int v=ue();return (v&1)==1?(v+1)/2:-(v/2);}
    }
    /** SPS에서 실제 해상도를 읽는다. 실패하면 기본값을 유지한다. */
    private void parseSize(byte[] nal){
        try{
            Bits b=new Bits(nal);
            int profile=b.bits(8);b.bits(8);b.bits(8);b.ue();
            int chroma=1;
            if(profile==100||profile==110||profile==122||profile==244||profile==44||profile==83||profile==86||
               profile==118||profile==128||profile==138||profile==139||profile==134||profile==135){
                chroma=b.ue();
                if(chroma==3)b.bits(1);
                b.ue();b.ue();b.bits(1);
                if(b.bits(1)!=0)for(int i=0;i<(chroma==3?12:8);i++)if(b.bits(1)!=0)for(int j=0;j<(i<6?16:64);j++)b.se();
            }
            b.ue();
            int poc=b.ue();
            if(poc==0)b.ue();
            else if(poc==1){b.bits(1);b.se();b.se();for(int i=0,n=b.ue();i<n;i++)b.se();}
            b.ue();b.bits(1);
            int mbsW=b.ue()+1,mbsH=b.ue()+1;
            int frame=b.bits(1);
            if(frame==0)b.bits(1);
            b.bits(1);
            int cl=0,cr=0,ct=0,cb=0;
            if(b.bits(1)!=0){cl=b.ue();cr=b.ue();ct=b.ue();cb=b.ue();}
            int unit=chroma==0?1:(chroma==1?2:(chroma==2?2:1));
            int w=mbsW*16-unit*(cl+cr);
            int h=(2-frame)*mbsH*16-unit*(ct+cb);
            if(w>0&&h>0){width=w;height=h;}
        }catch(RuntimeException ignored){}
    }
    private boolean take(byte[] u,int start,int end){
        if(end<=start)return false;
        int type=u[start]&31;
        if(type==7&&sps==null){sps=java.util.Arrays.copyOfRange(u,start,end);parseSize(sps);return true;}
        if(type==8&&pps==null){pps=java.util.Arrays.copyOfRange(u,start,end);return true;}
        return false;
    }
    /** 한 프레임에서 SPS/PPS를 찾아 저장한다. */
    private boolean scan(byte[] u){
        boolean found=false;
        int n=u.length,start=-1;
        for(int i=0;i+2<n;i++){
            if(u[i]==0&&u[i+1]==0&&u[i+2]==1){
                if(start>=0)found|=take(u,start,i);
                start=i+3;i+=2;
            }
        }
        if(start>=0&&start<n)found|=take(u,start,n);
        return found;
    }
    private void startCodec()throws IOException{
        try{
            MediaFormat f=MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC,width,height);
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,2097152);
            ByteBuffer csd0=ByteBuffer.allocate(sps.length+4);csd0.putInt(1).put(sps).flip();
            f.setByteBuffer("csd-0",csd0);
            ByteBuffer csd1=ByteBuffer.allocate(pps.length+4);csd1.putInt(1).put(pps).flip();
            f.setByteBuffer("csd-1",csd1);
            codec.configure(f,null,null,0);
            codec.start();
            startedCodec=true;
            android.util.Log.i("MaMaDiag","영상 디코더 시작 · "+width+"x"+height+" · SPS "+sps.length+"B PPS "+pps.length+"B");
        }catch(RuntimeException e){
            android.util.Log.w("MaMaDiag","디코더 설정 실패 · "+e);
            throw new IOException("영상 디코더 설정 실패",e);
        }
    }

    @Override public void close(){try{socket.close();}catch(IOException ignored){}}
    private String line()throws IOException{
        StringBuilder s=new StringBuilder();
        for(int i=0;i<8192;i++){
            int c=in.readUnsignedByte();
            if(c=='\n')return s.toString();
            if(c!='\r')s.append((char)c);
        }
        throw new IOException("RTSP header");
    }
    private void send(String method,String url,String headers)throws IOException{
        String request=method+" "+url+" RTSP/1.0\r\nCSeq: "+(++sequence)+"\r\n"+
            (session.isEmpty()?"":"Session: "+session+"\r\n")+headers+"\r\n";
        out.write(request.getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }
    private void sendReceiverReport()throws IOException{
        int ssrc=(int)System.nanoTime();
        byte[] packet={
            (byte)0x80,(byte)201,0,1,
            (byte)(ssrc>>>24),(byte)(ssrc>>>16),(byte)(ssrc>>>8),(byte)ssrc,
            (byte)0x81,(byte)202,0,3,
            (byte)(ssrc>>>24),(byte)(ssrc>>>16),(byte)(ssrc>>>8),(byte)ssrc,
            1,4,'M','a','M','a',0,0
        };
        out.write('$');out.write(1);out.write(0);out.write(packet.length);
        out.write(packet);out.flush();
    }
    private String response(String status)throws IOException{
        if(!status.startsWith("RTSP/1.0 200"))throw new IOException("RTSP "+status.substring(0,Math.min(12,status.length())));
        int length=0;
        for(int i=0;i<80;i++){
            String header=line();
            if(header.isEmpty())break;
            int colon=header.indexOf(':');
            if(colon<0)continue;
            String value=header.substring(colon+1).trim();
            switch(header.substring(0,colon).toLowerCase(Locale.ROOT)){
                case "content-length":length=Integer.parseInt(value);break;
                case "session":session=value.split(";",2)[0];break;
            }
        }
        if(length<0||length>65536)throw new IOException("RTSP size");
        byte[] body=new byte[length];in.readFully(body);
        return new String(body,StandardCharsets.US_ASCII);
    }
    void read(InetAddress local,InetAddress dest,int port,String path,Consumer<byte[]> receiver)throws Exception{
        this.receiver=receiver;
        socket.bind(new InetSocketAddress(local,0));
        socket.connect(new InetSocketAddress(dest,port),6000);
        socket.setSoTimeout(7000);
        in=new DataInputStream(new BufferedInputStream(socket.getInputStream(),65536));
        out=socket.getOutputStream();
        root="rtsp://"+dest.getHostAddress()+":"+port+path;
        send("DESCRIBE",root,"Accept: application/sdp\r\n");
        String sdp=response(line());
        int pos=sdp.indexOf("m=video");
        if(pos<0)throw new IOException("영상 트랙 없음");
        String track=sdp.substring(pos).split("\nm=",2)[0];
        if(!track.toUpperCase(Locale.ROOT).contains("H264"))throw new IOException("H.264 영상 없음");
        Matcher control=Pattern.compile("(?m)^a=control:([^\\r\\n]+)").matcher(track);
        if(!control.find())throw new IOException("영상 경로 없음");
        String name=control.group(1).trim();
        String url=name.startsWith(root+"/")?name:root+"/"+name;
        if(!name.startsWith(root+"/")&&!name.matches("[A-Za-z0-9_=.-]+"))throw new IOException("영상 경로 확인");
        send("SETUP",url,"Transport: RTP/AVP/TCP;unicast;interleaved=0-1\r\n");
        response(line());
        if(session.isEmpty())throw new IOException("세션 없음");
        send("PLAY",root,"Range: npt=0.000-\r\n");
        response(line());
        H264Rtp rtp=new H264Rtp();
        codec=MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        try{
            Matcher params=Pattern.compile("sprop-parameter-sets=([A-Za-z0-9+/=]+),([A-Za-z0-9+/=]+)").matcher(track);
            if(params.find()){
                byte[] a=Base64.decode(params.group(1),Base64.DEFAULT);
                byte[] b=Base64.decode(params.group(2),Base64.DEFAULT);
                if(a.length>0&&(a[0]&31)==7){sps=a;parseSize(sps);}
                if(b.length>0&&(b[0]&31)==8)pps=b;
                android.util.Log.i("MaMaDiag","SDP 파라미터 세트 · SPS "+(sps==null?"없음":sps.length+"B")+" PPS "+(pps==null?"없음":pps.length+"B"));
            }else android.util.Log.i("MaMaDiag","SDP에 sprop-parameter-sets 없음 · 첫 영상에서 SPS/PPS를 얻습니다");
            if(sps!=null&&pps!=null)startCodec();
            Listen.logEvent("안경 RTSP 재생 시작");
            long keep=SystemClock.elapsedRealtime();
            long started=keep;
            while(!socket.isClosed()){
                long now=SystemClock.elapsedRealtime();
                if(now-(last==0?started:last)>10000)throw new IOException("영상 프레임 시간 초과");
                if(now-keep>=2000){
                    send("OPTIONS",root,"");
                    sendReceiverReport();
                    keep=now;
                }
                int first=in.readUnsignedByte();
                if(first!='$'){
                    // 인터리브 경계가 어긋나 바이너리가 섞여 들어오면 RTSP 상태줄일 때만 처리하고 나머지는 건너뛴다.
                    String status=(char)first+line();
                    if(status.startsWith("RTSP/"))response(status);
                    continue;
                }
                int channel=in.readUnsignedByte();
                byte[] packet=new byte[in.readUnsignedShort()];
                in.readFully(packet);
                if(channel!=0)continue;
                byte[] unit=rtp.accept(packet);
                if(unit!=null){
                    scan(unit);
                    if(!startedCodec&&sps!=null&&pps!=null)startCodec();
                    if(startedCodec)decode(unit);
                }
            }
        }finally{codec.release();}
    }
    private void decode(byte[] data)throws IOException{
        int index=codec.dequeueInputBuffer(12000);
        if(index>=0){
            ByteBuffer input=codec.getInputBuffer(index);
            if(input==null||input.capacity()<data.length)throw new IOException("영상 프레임 크기 초과");
            input.clear();input.put(data);
            codec.queueInputBuffer(index,0,data.length,System.nanoTime()/1000,0);
        }
        while(true){
            int slot=codec.dequeueOutputBuffer(info,0);
            if(slot==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED)continue;
            if(slot<0)return;
            try{
                long now=SystemClock.elapsedRealtime();
                if(now-last<190)continue;
                try(Image image=codec.getOutputImage(slot)){
                    if(image==null)continue;
                    byte[] jpeg=jpeg(image);
                    if(last==0)Listen.logEvent("안경 영상 첫 프레임 "+image.getWidth()+"×"+image.getHeight());
                    last=now;receiver.accept(jpeg);
                }
            }finally{codec.releaseOutputBuffer(slot,false);}
        }
    }
    private static byte[] jpeg(Image image)throws IOException{
        Rect crop=image.getCropRect();
        int step=Math.max(1,(Math.max(crop.width(),crop.height())+799)/800);
        int w=(crop.width()/step)&~1,h=(crop.height()/step)&~1;
        if(w<=0||h<=0)throw new IOException("영상 크기 오류");
        byte[] pixels=new byte[w*h*3/2];
        Image.Plane[] planes=image.getPlanes();
        for(int i=0;i<3;i++){
            Image.Plane plane=planes[i];
            int divisor=i==0?1:2;
            int stride=plane.getRowStride(),pixel=plane.getPixelStride();
            ByteBuffer b=plane.getBuffer();
            int start=b.position()+crop.top/divisor*stride+crop.left/divisor*pixel;
            int dst=i==0?0:w*h+(i==1?1:0);
            for(int y=0;y<h/divisor;y++){
                int p=start+y*step*stride;
                for(int x=0;x<w/divisor;x++,p+=pixel*step,dst+=divisor)pixels[dst]=b.get(p);
            }
        }
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        if(!new YuvImage(pixels,ImageFormat.NV21,w,h,null).compressToJpeg(new Rect(0,0,w,h),77,out))
            throw new IOException("영상 변환 실패");
        return out.toByteArray();
    }
}
