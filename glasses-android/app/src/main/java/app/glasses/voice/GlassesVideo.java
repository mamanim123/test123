package app.glasses.voice;

import android.app.AlertDialog;
import android.net.wifi.WifiManager;
import android.net.wifi.WpsInfo;
import android.net.wifi.p2p.*;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;
import org.json.JSONObject;
import java.net.*;
import java.util.ArrayList;
import java.util.Locale;

/** One foreground-initiated Wi-Fi Direct session. All state transitions run on the main thread. */
final class GlassesVideo {
    private static volatile GlassesVideo current;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Main activity;
    private final HeyCyanSdk sdk;
    private final JSONObject profile,frame;
    private final byte[] start,stop;
    private final WifiP2pManager manager;
    private WifiP2pManager.Channel channel;
    private WifiP2pGroup group;
    private AlertDialog picker;
    private String peer="",ip="";
    private boolean joining,playing,connecting,asked;
    private int wifiTries;
    private int discoveryStartRetries;
    private boolean wifiPanel;
    private long since,lastPreview,lastLive,lastDiscovery;
    // 진단용 · 프레임이 어떤 간격으로 들어오는지 세기만 한다(동작에 영향 없음).
    private long diagFrames,diagDropped,diagLastAt;
    private int discoveryRetries;
    private int notifyDiagnostics;
    private volatile RtspVideo reader;
    private final Runnable heartbeat=new Runnable(){
        @Override public void run(){
            if(current!=GlassesVideo.this)return;
            sdk.videoHeartbeat(GlassesVideo.this);
            main.postDelayed(this,5000);
        }
    };

    private GlassesVideo(Main activity,HeyCyanSdk sdk,JSONObject profile,JSONObject frame,byte[] start,byte[] stop){
        this.activity=activity; this.sdk=sdk; this.profile=profile; this.frame=frame;
        this.start=start; this.stop=stop;
        manager=activity.getSystemService(WifiP2pManager.class);
    }
    static boolean running(){return current!=null;}
    static void stop(){if(current!=null)current.finish("안경 스트리밍 중지");}
    static void report(Main m,boolean on,String message){
        Listen.logEvent(message);
        if(!m.isDestroyed())m.js("window.Cam?.streamStatus("+on+","+JSONObject.quote(message)+")");
    }
    private void note(String message){if(current==this)report(activity,true,message);}
    static void begin(Main m,HeyCyanSdk sdk,JSONObject live,JSONObject frame,byte[] start,byte[] stop){
        if(current!=null)return;
        current=new GlassesVideo(m,sdk,live,frame,start,stop);
        Realtime.clearFrames();
        current.open();
    }
    private void open(){
        try{
            WifiManager wifi=activity.getSystemService(WifiManager.class);
            if(manager==null||wifi==null){finish("휴대폰 Wi-Fi를 켜고 다시 시작하세요");return;}
            if(!wifi.isWifiEnabled()){
                if(wifiTries==0)note("휴대폰 Wi-Fi를 켜는 중 · Wi-Fi Direct 검색을 준비합니다");
                if(wifiTries==0)try{wifi.setWifiEnabled(true);}catch(RuntimeException ignored){}
                if(++wifiTries==3)openWifiPanel();
                if(wifiTries>90){finish("휴대폰 Wi-Fi를 켜고 다시 시작하세요");return;}
                main.postDelayed(this::open,1000);return;
            }
            if(wifiPanel){wifiPanel=false;try{
                activity.startActivity(new android.content.Intent(activity,Main.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            }catch(RuntimeException ignored){}}
            channel=manager.initialize(activity,Looper.getMainLooper(),()->finish("Wi-Fi Direct 연결 종료"));
            if(channel==null){finish("Wi-Fi Direct 초기화 실패");return;}
            manager.requestGroupInfo(channel,g->{
                if(current!=this)return;
                if(g!=null){finish("기존 Wi-Fi Direct 연결을 종료하고 다시 시도하세요");return;}
                discover();
            });
            main.postDelayed(()->{if(!playing)finish("안경 영상 시간 초과 · 기본 앱 연결 및 Wi-Fi Direct 확인");},45000);
        }catch(RuntimeException e){finish("Wi-Fi Direct 권한 또는 설정을 확인하세요");}
    }
    private void openWifiPanel(){
        if(wifiPanel)return;
        wifiPanel=true;
        note("휴대폰 Wi-Fi를 켜 주세요 · 켜지면 자동으로 다시 연결합니다");
        try{
            activity.startActivity(new android.content.Intent(android.provider.Settings.Panel.ACTION_WIFI)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        }catch(RuntimeException e){
            try{
                activity.startActivity(new android.content.Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            }catch(RuntimeException ignored){}
        }
    }
    private void discover(){
        try{
            manager.discoverPeers(channel,new WifiP2pManager.ActionListener(){
                public void onFailure(int code){
                    if(current!=GlassesVideo.this)return;
                    if((code==WifiP2pManager.ERROR||code==WifiP2pManager.BUSY)&&discoveryStartRetries<3){
                        int attempt=++discoveryStartRetries;
                        note("Wi-Fi Direct 준비 대기 · 검색 재시도 "+attempt+"/3 · code="+code);
                        main.postDelayed(GlassesVideo.this::discover,500L*attempt);
                        return;
                    }
                    finish("Wi-Fi Direct 검색 실패 · "+code);
                }
                public void onSuccess(){
                    if(current!=GlassesVideo.this)return;
                    since=SystemClock.elapsedRealtime();
                    lastDiscovery=since;
                    note("안경 영상 요청 · Wi-Fi Direct 기기 검색 중");
                    sdk.startVideo(GlassesVideo.this,start);
                    main.postDelayed(heartbeat,5000);
                    poll();
                }
            });
        }catch(RuntimeException e){finish("주변 기기와 위치 권한을 확인하세요");}
    }
    private void poll(){
        if(current!=this)return;
        try{
            if(!joining)manager.requestPeers(channel,list->{
                if(current!=this||joining)return;
                var devices=new ArrayList<>(list.getDeviceList());
                String suffix=sdk.address().replace(":","").toUpperCase(Locale.ROOT);
                boolean matched=false;
                for(var d:devices){
                    if(d.deviceName!=null&&d.deviceName.toUpperCase(Locale.ROOT).endsWith(suffix)){
                        matched=true;join(d);return;
                    }
                }
                long now=SystemClock.elapsedRealtime();
                if(!matched&&now-lastDiscovery>=8000){
                    lastDiscovery=now;discoveryRetries++;
                    String names=devices.stream().map(d->String.valueOf(d.deviceName)+"/"+d.deviceAddress).collect(java.util.stream.Collectors.joining(","));
                    note(devices.isEmpty()?"Wi-Fi Direct 검색 결과 없음 · 재검색 "+discoveryRetries:
                        "안경 Wi-Fi Direct 기기 미확인 · 주변 기기 "+devices.size()+"개 ["+names+"] · 재검색 "+discoveryRetries);
                    try{manager.discoverPeers(channel,new WifiP2pManager.ActionListener(){
                        public void onSuccess(){}
                        public void onFailure(int code){if(code!=2&&current==GlassesVideo.this)note("Wi-Fi Direct 재검색 실패 · "+code);}
                    });}catch(RuntimeException e){note("Wi-Fi Direct 재검색 예외 · "+e.getClass().getSimpleName());}
                }
                if(!asked&&!devices.isEmpty()&&SystemClock.elapsedRealtime()-since>6000&&Realtime.visible.get()==activity){
                    asked=true;
                    String[] labels=devices.stream().map(d->d.deviceName).toArray(String[]::new);
                    picker=new AlertDialog.Builder(activity).setTitle("안경의 Wi-Fi Direct 기기만 선택하세요")
                        .setItems(labels,(dialog,i)->join(devices.get(i)))
                        .setNegativeButton("취소",(dialog,i)->finish("안경 연결 취소"))
                        .setOnCancelListener(dialog->finish("안경 연결 취소")).show();
                }
            });
            else manager.requestGroupInfo(channel,g->{
                if(current!=this)return;
                if(g==null){if(group!=null)finish("안경 Wi-Fi 연결 끊김");return;}
                boolean match=g.isGroupOwner()?g.getClientList().stream().anyMatch(d->peer.equalsIgnoreCase(d.deviceAddress))
                    :g.getOwner()!=null&&peer.equalsIgnoreCase(g.getOwner().deviceAddress);
                if(!match)return;
                if(group==null)note("안경 Wi-Fi 연결됨 · "+(g.isGroupOwner()?"휴대폰":"안경")+" 그룹 소유 · 영상 주소 확인 중");
                group=g;play();
            });
            main.postDelayed(this::poll,playing?4000:1000);
        }catch(RuntimeException e){finish("Wi-Fi Direct 상태 확인 실패");}
    }
    private void join(WifiP2pDevice device){
        if(current!=this||joining)return;
        if(picker!=null)picker.dismiss();
        joining=true;peer=device.deviceAddress;
        WifiP2pConfig config=new WifiP2pConfig();
        config.deviceAddress=peer;config.wps.setup=WpsInfo.PBC;
        config.groupOwnerIntent=15;
        note("안경 Wi-Fi 피어 연결 요청 · "+device.deviceName+"/"+peer);
        note("안경 Wi-Fi 연결 중 · 휴대폰의 연결 요청을 확인하세요");
        try{
            manager.connect(channel,config,new WifiP2pManager.ActionListener(){
                public void onSuccess(){}
                public void onFailure(int code){finish("안경 Wi-Fi 연결 실패 · "+code);}
            });
        }catch(RuntimeException e){finish("안경 Wi-Fi 연결 권한 확인");}
    }
    void notifyFrame(byte[] data){
        int at=frame.optInt("tagAt",-1);
        if(at<0||data.length<=at)return;
        if(notifyDiagnostics<12){
            notifyDiagnostics++;
            StringBuilder hex=new StringBuilder();
            for(byte value:data){if(hex.length()>0)hex.append(' ');hex.append(String.format(Locale.ROOT,"%02X",value&255));}
            Listen.logEvent("안경 영상 BLE 알림 #"+notifyDiagnostics+" · "+hex);
        }
        String found=GlassesFrames.ipFromNotify(data,at,frame.optInt("tagIp"),frame.optInt("ipAt"),frame.optInt("ipLen"));
        if(!found.isEmpty())main.post(()->{
            if(current!=this)return;
            ip=found;note("안경 영상 주소 수신");play();
        });
        else if((data[at]&255)==frame.optInt("tagError"))main.post(()->note("안경 Wi-Fi 연결 응답 확인 중"));
    }
    private static byte[] bytes(org.json.JSONArray array){
        if(array==null)return new byte[0];
        byte[] result=new byte[array.length()];
        for(int i=0;i<result.length;i++)result[i]=(byte)array.optInt(i);
        return result;
    }
    private void play(){
        if(connecting||group==null||ip.isEmpty())return;
        connecting=true;
        final String iface=group.getInterface(),target=ip;
        note("안경 영상 연결 중 · 첫 화면 대기");
        new Thread(()->{
            try{
                InetAddress dest=InetAddress.getByName(target);
                NetworkInterface net=NetworkInterface.getByName(iface);
                if(net==null||!dest.isSiteLocalAddress())throw new java.io.IOException("Wi-Fi Direct 주소 확인 실패");
                InetAddress local=null;
                for(InterfaceAddress addr:net.getInterfaceAddresses()){
                    if(!(addr.getAddress() instanceof Inet4Address))continue;
                    int bits=addr.getNetworkPrefixLength();
                    int mask=-1<<(32-bits);
                    if(bits>=8&&!addr.getAddress().equals(dest)&&
                        ((java.nio.ByteBuffer.wrap(addr.getAddress().getAddress()).getInt()^
                        java.nio.ByteBuffer.wrap(dest.getAddress()).getInt())&mask)==0)local=addr.getAddress();
                }
                if(local==null)throw new java.io.IOException("안경 전용 네트워크 주소 불일치");
                try(RtspVideo video=new RtspVideo()){
                    reader=video;
                    if(current!=this)return;
                    video.read(local,dest,profile.getInt("port"),profile.getString("path"),this::image);
                }
            }catch(Exception e){
                main.post(()->finish("안경 영상 종료 · "+e.getClass().getSimpleName()+" "+e.getMessage()));
            }
        },"GlassesVideo").start();
    }
    private void image(byte[] jpeg){
        if(current!=this)return;
        long now=SystemClock.elapsedRealtime();
        boolean preview=Realtime.visible.get()==activity&&now-lastPreview>=200;
        // 진단: 버려지는 프레임까지 포함해 실제 도착 간격을 기록한다. 판정·전송 로직은 건드리지 않는다.
        diagFrames++;
        long diagGap=diagLastAt==0?0:now-diagLastAt;
        diagLastAt=now;
        if(!preview&&now-lastLive<1000){
            diagDropped++;
            android.util.Log.i("GlassesVideo","frame #"+diagFrames+" +"+diagGap+"ms "+jpeg.length+"B 버림(1초간격)");
            return;
        }
        String data=Base64.encodeToString(jpeg,Base64.NO_WRAP);
        if(preview)lastPreview=now;
        boolean live=now-lastLive>=1000;
        if(live)lastLive=now;
        android.util.Log.i("GlassesVideo","frame #"+diagFrames+" +"+diagGap+"ms "+jpeg.length+"B live="+live+" preview="+preview+" 버림누적="+diagDropped);
        main.post(()->{
            if(current!=this)return;
            if(!playing){playing=true;note("안경 영상 수신 중 · Gemini Live 대화에서 장면을 질문하세요");}
            if(live)Realtime.pushGlassesFrame(data,now);
            if(preview&&Realtime.visible.get()==activity)
                activity.js("window.Cam?.streamImage('"+data+"')");
        });
    }
    void finish(String reason){
        if(Looper.myLooper()!=Looper.getMainLooper()){main.post(()->finish(reason));return;}
        if(current!=this)return;
        current=null;
        main.removeCallbacksAndMessages(null);
        if(picker!=null)picker.dismiss();
        Realtime.clearFrames();
        sdk.stopVideo(this,stop);
        if(reader!=null)reader.close();
        if(channel!=null){
            try{
                if(group!=null)manager.removeGroup(channel,null);
                else if(joining)manager.cancelConnect(channel,null);
                if(since!=0)manager.stopPeerDiscovery(channel,null);
            }catch(RuntimeException ignored){}
            channel.close();
        }
        report(activity,false,reason);
    }
}
