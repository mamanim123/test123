package app.glasses.voice;

import android.media.*;
import android.os.SystemClock;
import java.util.function.Consumer;

final class AudioProbe {
    volatile boolean cancel;
    static volatile String actual="";
    static String name(AudioDeviceInfo d){
        if(d==null)return "확인 중";
        if(d.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC)return "휴대폰 마이크";
        if(d.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)return "휴대폰 스피커";
        return d.getProductName()+" (#"+d.getId()+")";
    }
    static AudioDeviceInfo input(AudioManager a,int id){
        for(var d:a.getDevices(AudioManager.GET_DEVICES_INPUTS))if(d.getId()==id)return d;
        return null;
    }
    static boolean matches(AudioDeviceInfo wanted,AudioDeviceInfo got){
        if(wanted==null||got==null)return false;
        return wanted.getId()==got.getId()||(wanted.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC&&got.getType()==wanted.getType());
    }
    String run(AudioManager a,int out,int in,boolean mic,Consumer<String> status){
        int old=a.getMode();AudioRecord rec=null;AudioTrack track=null;
        boolean changed=false;
        try{
            var dst=a.getAvailableCommunicationDevices().stream().filter(d->d.getId()==out).findFirst().orElse(null);
            if(dst==null)return "통화 출력 없음 · 블루투스 통화 설정을 확인하세요.";
            a.setMode(AudioManager.MODE_IN_COMMUNICATION);changed=true;
            if(!a.setCommunicationDevice(dst))return "출력 전환 거부됨";
            for(int i=0;i<40&&!cancel;i++){
                var d=a.getCommunicationDevice();if(d!=null&&d.getId()==out)break;
                Thread.sleep(100);
            }
            if(cancel)return "시험 중지";
            var current=a.getCommunicationDevice();
            if(current==null||current.getId()!=out)return "출력 불일치 · 실제 "+name(current);
            if(mic){
                var src=input(a,in);if(src==null)return "마이크를 다시 선택하세요.";
                int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                rec=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(16000,min*2));
                if(!rec.setPreferredDevice(src))return "마이크 지정 거부됨";
                rec.startRecording();short[] buf=new short[1600];int peak=0,samples=0;
                long start=SystemClock.elapsedRealtime();
                while(!cancel&&SystemClock.elapsedRealtime()-start<5000){
                    int n=rec.read(buf,0,buf.length,AudioRecord.READ_NON_BLOCKING);
                    if(n<0)return "녹음 오류";
                    var got=rec.getRoutedDevice();
                    if(!matches(src,got)){
                        if(SystemClock.elapsedRealtime()-start>1200)return "입력 불일치 · 실제 "+name(got);
                    }else if(n>0){
                        int p=0;for(int i=0;i<n;i++)p=Math.max(p,Math.abs((int)buf[i]));
                        samples+=n;peak=Math.max(p,peak);
                        status.accept(name(got)+" · 입력 피크 "+(100*p/32768)+"% "+"▮▮▮▮▮▮▮▮▮▮▮▮".substring(0,Math.min(12,p/1000)));
                    }
                    Thread.sleep(100);
                }
                return cancel?"시험 중지":samples==0||peak==0?"입력 신호 없음":name(rec.getRoutedDevice())+" · 최대 피크 "+100*peak/32768+"%";
            }
            int min=AudioTrack.getMinBufferSize(16000,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
            track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).setAudioFormat(new AudioFormat.Builder().setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(Math.max(16000,min)).build();
            track.play();short[] tone=new short[8000];
            track.write(tone,0,1600);Thread.sleep(90);
            var output=track.getRoutedDevice();
            if(cancel)return "시험 중지";
            if(output==null||output.getId()!=out)return "출력 불일치 · 실제 "+name(output);
            for(int i=0;i<tone.length;i++)tone[i]=(short)(3200*Math.sin(i*2*Math.PI*520/16000));
            if(track.write(tone,0,tone.length)!=tone.length)return "확인음 재생 실패";
            Thread.sleep(550);return "확인음 출력 · "+name(output);
        }catch(Exception ex){return "장치 시험 실패 · "+ex.getClass().getSimpleName();}
        finally{
            if(rec!=null)rec.release();if(track!=null)track.release();
            if(changed){try{a.clearCommunicationDevice();}catch(RuntimeException ignored){}try{a.setMode(old);}catch(RuntimeException ignored){}}
        }
    }
}
