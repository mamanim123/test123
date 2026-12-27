package app.glasses.voice;

import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;
import static android.Manifest.permission.*;

public class Main extends Activity {
    private static final String ORIGIN="https://appassets.androidplatform.net";
    private WebView web;
    private DeviceProbe probe;
    private final BatteryMonitor batteries=new BatteryMonitor(this);
    private GlassesLink glasses;
    private final AutoPhoto autoPhoto=new AutoPhoto(this);
    private final Bridge bridge=new Bridge();
    // Only a new system connection to the saved device may trigger an automatic attempt.
    private final BroadcastReceiver glassesPower=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            String act=intent.getAction();
            android.bluetooth.BluetoothDevice dev=intent.getParcelableExtra(android.bluetooth.BluetoothDevice.EXTRA_DEVICE);
            if(act==null||dev==null||checkSelfPermission(BLUETOOTH_CONNECT)!=0)return;
            String saved=getSharedPreferences("cameraSource",0).getString("address","");
            if(!saved.equalsIgnoreCase(dev.getAddress()))return;
            // 전원을 꺼서 링크가 끊기면 남아 있던 카메라 세션을 정리한다. 다시 켰을 때 새 연결이 막히지 않게 한다.
            if(android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(act)){
                // 다른 전송(BLE/BR·EDR)이 아직 붙어 있으면 세션을 유지한다. 완전히 끊겼을 때만 정리한다.
                if(glasses!=null&&!glassesAlreadyConnected(dev.getAddress())){
                    glasses.close();
                    android.util.Log.i("MaMaDiag","안경 연결 끊김 · 카메라 세션 정리");
                }
                return;
            }
            if(!android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED.equals(act))return;
            // 전원을 껐다 켜면 BLE가 먼저 붙는다. BLE 연결로도 카메라 SDK를 다시 붙인다.
            // "안경 연결 해제"로 남은 일시정지(paused)는 물리 연결이 돌아오면 푼다.
            if(getSharedPreferences("cameraSource",0).getBoolean("paused",false)){
                getSharedPreferences("cameraSource",0).edit().putBoolean("paused",false).apply();
                android.util.Log.i("MaMaDiag","안경 연결 복귀 · 자동 연결 재개");
            }
            resumeGlasses(false);
            // 첫 시도가 늦거나 실패하면 4초 뒤 한 번 더 붙여 본다.
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->{
                if(!isDestroyed()&&glassesSelected(Main.this)&&!HeyCyanSdk.readyNow())
                    resumeGlasses(false);
            },4000);
        }
    };
    private void resumeGlasses(boolean manual){
        if(autoPhoto.transferring())return;
        var prefs=getSharedPreferences("cameraSource",0);
        String saved=prefs.getString("address","");
        if(checkSelfPermission(BLUETOOTH_CONNECT)!=0||!glassesSelected(this)||isDestroyed())return;
        if(saved.isEmpty()){if(manual)glassesNote("안경 검색에서 기기를 먼저 선택하세요");return;}
        if(!manual&&(!prefs.getBoolean("enabled",false)||prefs.getBoolean("paused",false))){
            android.util.Log.i("MaMaDiag","안경 자동 연결 대기 · 카메라 사용 "+(prefs.getBoolean("enabled",false)?"켜짐":"꺼짐")
                    +" / 일시정지 "+(prefs.getBoolean("paused",false)?"켜짐":"꺼짐"));
            return;
        }
        if(HeyCyanSdk.active()!=null||glasses!=null&&glasses.busy()){
            // 안경이 실제로 붙어 있지 않은데 세션만 남아 있으면(전원 꺼짐·블루투스 재시작) 정리하고 다시 시도한다.
            if(HeyCyanSdk.active()!=null&&!HeyCyanSdk.startingNow()
                    &&(!HeyCyanSdk.readyNow()||!glassesGattConnected(saved))){
                if(glasses!=null)glasses.close();
                else{HeyCyanSdk stale=HeyCyanSdk.active();if(stale!=null)stale.close();}
                android.util.Log.i("MaMaDiag","안경 이전 세션 정리 · 다시 연결 시도");
            }else{
                android.util.Log.i("MaMaDiag","안경 자동 연결 건너뜀 · 연결 중이거나 이미 연결됨");
                return;
            }
        }
        if(manual)prefs.edit().putBoolean("paused",false).apply();
        bridge.link().connect(saved,"",true);
    }
    // 카메라 SDK 는 BLE(GATT)로 붙는다. 오디오(BR/EDR)만 붙은 상태를 "연결됨"으로 보면
    // 끊긴 세션을 정리하지 못해 자동 재연결이 막힌다. GATT 연결만 기준으로 본다.
    private boolean glassesAlreadyConnected(String address){
        if(glassesGattConnected(address))return true;
        if(address.isEmpty()||checkSelfPermission(BLUETOOTH_CONNECT)!=0)return false;
        try{
            for(var d:getSystemService(AudioManager.class).getDevices(AudioManager.GET_DEVICES_OUTPUTS))
                if(address.equalsIgnoreCase(d.getAddress()))return true;
        }catch(SecurityException e){android.util.Log.w("MaMaDiag","glassesAlreadyConnected 권한 예외",e);}
        return false;
    }
    // 카메라 SDK 는 BLE(GATT)로 붙는다. 오디오만 붙은 상태와 구분하려고 GATT 만 따로 본다.
    private boolean glassesGattConnected(String address){
        if(address.isEmpty()||checkSelfPermission(BLUETOOTH_CONNECT)!=0)return false;
        try{
            for(var d:getSystemService(android.bluetooth.BluetoothManager.class)
                    .getConnectedDevices(android.bluetooth.BluetoothProfile.GATT))
                if(address.equalsIgnoreCase(d.getAddress()))return true;
        }catch(SecurityException e){android.util.Log.w("MaMaDiag","glassesGattConnected 권한 예외",e);}
        return false;
    }
    private String glassesLabel(){
        var prefs=getSharedPreferences("cameraSource",0);
        String saved=prefs.getString("address","");
        String name=prefs.getString("name","");
        if(!name.isEmpty())return name;
        if(saved.isEmpty()||checkSelfPermission(BLUETOOTH_CONNECT)!=0)return "안경";
        try{var d=getSystemService(android.bluetooth.BluetoothManager.class).getAdapter().getRemoteDevice(saved);
            String n=d.getName();if(n!=null&&!n.isEmpty())return n;}catch(Exception e){android.util.Log.w("MaMaDiag","glassesLabel 조회 실패",e);}
        return "안경";
    }
    final Cloud photoClient=new Cloud();
    private final Cloud textClient=new Cloud();
    private final Cloud testClient=new Cloud();
    private volatile Realtime liveTest;
    private boolean testing;
    private final Handler updates=new Handler(Looper.getMainLooper());
    private String updateId="";
    private long updateStarted;
    private boolean acknowledged;
    private String updateStatus="";
    String photoPrompt;
    String model="",key="",alias,localAlias;
    private static final String[] MODELS={"","gemini-3.6-flash","gpt-6.1-terra","muse-spark-1.3"};
    private static final String[] LIVE={"","gemini-live-1","gpt-realtime-2.1",""};
    boolean live,local;
    private volatile String switching="";
    private volatile boolean nextAuto,nextLive;
    private int switchId;
    int provider=1,device=-1,backup=-1,micDevice=-1;
    private volatile String snapshot="{}";
    private JSONArray paired=new JSONArray();
    private JSONArray devices=new JSONArray(), mics=new JSONArray(), connectedDevices=new JSONArray();
    private String connectionNote="";
    private LinearLayout root;
    TextView status;

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        IntentFilter glassesFilter=new IntentFilter(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED);
        glassesFilter.addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(glassesPower,glassesFilter,Context.RECEIVER_EXPORTED);
        else registerReceiver(glassesPower,glassesFilter);
        // BLE만 붙으면 ACTION_ACL_CONNECTED 가 오지 않는다. 연결돼 있는데 카메라 SDK 가 안 붙었으면 15초마다 다시 붙여 본다.
        final android.os.Handler glRetry=new android.os.Handler(android.os.Looper.getMainLooper());
        glRetry.postDelayed(new Runnable(){@Override public void run(){
            try{
                if(!isDestroyed()){
                    var p=getSharedPreferences("cameraSource",0);
                    String a=p.getString("address","");
                    if(glassesSelected(Main.this)&&p.getBoolean("enabled",false)&&!a.isEmpty()&&glassesAlreadyConnected(a)
                            &&(!HeyCyanSdk.readyNow()||HeyCyanSdk.active()==null||!glassesGattConnected(a))){
                        if(p.getBoolean("paused",false))p.edit().putBoolean("paused",false).apply();
                        android.util.Log.i("MaMaDiag","안경 연결 감지 · 카메라 자동 재연결 시도");
                        resumeGlasses(false);
                    }
                }
            }catch(RuntimeException ignored){}
            glRetry.postDelayed(this,15000);
        }},15000);
        Listen.openJournal(this);
        getWindow().setDecorFitsSystemWindows(false);
        getFilesDir();
        alias=getPreferences(0).getString("name","마마");
        localAlias=getPreferences(0).getString("localName","비서");
        ui=new java.lang.ref.WeakReference<>(this);
        select(getPreferences(0).getInt("ai",1));
        status=new TextView(this){
            @Override public void setText(CharSequence message,BufferType type){
                super.setText(message,type);
                if(message!=null&&message.length()>0)Toast.makeText(Main.this,message,Toast.LENGTH_SHORT).show();
            }
        };
        probe=new DeviceProbe(this);
        refresh();
        web=new WebView(this);
        // 폰 화면에서 실제로 무슨 일이 나는지 PC 크롬 개발자도구로 붙어 보려면 필요하다.
        WebView.setWebContentsDebuggingEnabled(true);
        web.setBackgroundColor(0xff171824);
        // WebView 자체에 패딩을 주면 CSS 뷰포트가 시스템 바까지 그려진다.
        FrameLayout viewport=new FrameLayout(this);
        viewport.setBackgroundColor(0xff171824);
        viewport.addView(web,new FrameLayout.LayoutParams(-1,-1));
        viewport.setOnApplyWindowInsetsListener((v,insets)->{
            var bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            return WindowInsets.CONSUMED;
        });
        WebSettings settings=web.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onPermissionRequest(PermissionRequest request){
                // 카메라만 요청해도, 카메라+마이크를 함께 요청해도 승인한다.
                // hasWindowFocus()를 요구하면 알림·키보드 때문에 목록 조회가 실패한다.
                boolean origin=ORIGIN.equals(request.getOrigin().toString().replaceFirst("/$",""));
                java.util.List<String> grant=new java.util.ArrayList<>();
                for(String r:request.getResources()){
                    if(PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)&&checkSelfPermission(CAMERA)==0)grant.add(r);
                    else if(PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)&&checkSelfPermission(RECORD_AUDIO)==0)grant.add(r);
                }
                if(origin&&!grant.isEmpty())request.grant(grant.toArray(new String[0]));
                else request.deny();
            }
            @Override public boolean onConsoleMessage(ConsoleMessage m){
                android.util.Log.i("WebConsole",m.messageLevel()+" "+m.message()+" @"+m.sourceId()+":"+m.lineNumber());
                return true;
            }
        });
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest r){return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){
                Uri uri=request.getUrl();
                String path=uri.getPath();
                if(ORIGIN.equals(uri.getScheme()+"://"+uri.getAuthority())&&path!=null
                        &&path.matches("/[a-zA-Z0-9_/-]+\\.(html|js|css)")&&"GET".equals(request.getMethod())){
                    String mime=path.endsWith(".js")?"application/javascript":path.endsWith(".css")?"text/css":"text/html";
                    try{
                        return new WebResourceResponse(mime,"UTF-8",200,"OK",Map.of(
                          "Cache-Control","no-store",
                          "Content-Security-Policy","default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-src 'none'; form-action 'none'; base-uri 'none'"),
                          getAssets().open("web"+path));
                    }catch(IOException ignored){}
                }
                return new WebResourceResponse("text/plain","UTF-8",404,"Missing",null,null);
            }
        });
        web.addJavascriptInterface(bridge,"MyAI");
        setContentView(viewport);
        viewport.requestApplyInsets();
        web.loadUrl(ORIGIN+"/dashboard.html");
        if(!getPreferences(0).getBoolean("permissions.all.v1",false)){
            showPermissions();
        }
    }

    private String missingPermissions(boolean camera){
        List<String> missing=new ArrayList<>();
        if(camera&&checkSelfPermission(CAMERA)!=0)missing.add("카메라");
        if(checkSelfPermission(RECORD_AUDIO)!=0)missing.add("마이크");
        if(checkSelfPermission(BLUETOOTH_CONNECT)!=0)missing.add("주변 기기");
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(POST_NOTIFICATIONS)!=0)missing.add("알림");
        return String.join(", ",missing);
    }
    private String[] optionalPermissions(){
        List<String> list=new ArrayList<>();
        if(checkSelfPermission(ACCESS_FINE_LOCATION)!=0){
            list.add(ACCESS_COARSE_LOCATION);
            list.add(ACCESS_FINE_LOCATION);
        }
        if(checkSelfPermission(READ_CONTACTS)!=0)list.add(READ_CONTACTS);
        if(checkSelfPermission(CALL_PHONE)!=0)list.add(CALL_PHONE);
        if(checkSelfPermission(ANSWER_PHONE_CALLS)!=0)list.add(ANSWER_PHONE_CALLS);
        return list.toArray(new String[0]);
    }
    private void showPermissions(){
        if(allMissing().length==0){
            getPreferences(0).edit().putBoolean("permissions.all.v1",true).apply();
            refresh();return;
        }
        new AlertDialog.Builder(this).setTitle("MaMa-AI 권한 설정")
            .setMessage("마이크 · 음성 대화\n카메라 · 휴대폰 촬영\n주변 기기 · 안경과 이어폰 연결\n위치 · 주변 검색과 날씨, Android 12의 안경 Wi-Fi Direct 검색\n연락처 · 이름 검색\n전화 · 직접 발신 및 전화 받기 권한\n알림 · 음성 실행 상태 표시\n\nAndroid 창에서 각각 허용하거나 거절할 수 있습니다. 기기 탭에서 다시 요청할 수 있습니다. 지도 접근성은 별도 설정입니다.")
            .setPositiveButton("권한 요청",(dialog,which)->{
                getPreferences(0).edit().putBoolean("permissions.all.v1",true).apply();
                String[] missing=allMissing();
                if(missing.length>0)requestPermissions(missing,709);
            })
            .setNegativeButton("나중에",(dialog,which)->getPreferences(0).edit().putBoolean("permissions.all.v1",true).apply())
            .show();
    }
    private String[] allMissing(){
        List<String> list=new ArrayList<>(Arrays.asList(coreMissing()));
        list.addAll(Arrays.asList(optionalPermissions()));
        return list.toArray(new String[0]);
    }
    private String[] coreMissing(){
        String[] all=Build.VERSION.SDK_INT>=33?new String[]{CAMERA,RECORD_AUDIO,BLUETOOTH_CONNECT,BLUETOOTH_SCAN,POST_NOTIFICATIONS,"android.permission.NEARBY_WIFI_DEVICES"}
                :new String[]{CAMERA,RECORD_AUDIO,BLUETOOTH_CONNECT,BLUETOOTH_SCAN};
        return Arrays.stream(all).filter(p->checkSelfPermission(p)!=0).toArray(String[]::new);
    }
    void requestMissing(){
        String[] missing=allMissing();
        if(missing.length>0)requestPermissions(missing,1);
    }
    private boolean videoPermissionPending;
    private boolean hasVideoPermission(){
        return checkSelfPermission(Build.VERSION.SDK_INT>=33?"android.permission.NEARBY_WIFI_DEVICES":ACCESS_FINE_LOCATION)==0;
    }
    boolean videoPermission(){
        if(hasVideoPermission())return true;
        if(!videoPermissionPending){
            videoPermissionPending=true;
            GlassesVideo.report(this,true,Build.VERSION.SDK_INT>=33?"안경 영상 · 주변 기기 권한 필요":"안경 Wi-Fi Direct 검색 · 정확한 위치 권한 필요");
            requestPermissions(Build.VERSION.SDK_INT>=33?new String[]{"android.permission.NEARBY_WIFI_DEVICES"}:
                    new String[]{ACCESS_COARSE_LOCATION,ACCESS_FINE_LOCATION},710);
        }
        return false;
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] results){
        super.onRequestPermissionsResult(code,p,results);
        if(code==710){
            if(!videoPermissionPending)return;
            videoPermissionPending=false;
            if(hasVideoPermission()&&glassesSelected(this))bridge.link().stream(this,true);
            else GlassesVideo.report(this,false,"안경 영상 권한 미확인 · 기기 탭의 권한 설정을 확인하세요");
            return;
        }
        if(code==709&&allMissing().length>0){
            status.setText("일부 권한 미허용 · 기기 탭에서 앱 권한 설정을 확인하세요");
        }
        if(code==708){tripLocation(false);return;}
        batteries.retry();refresh();
        if(code==1||code==33){
            String missing=missingPermissions(code==33);
            Listen.state=missing.isEmpty()?"대기":"권한 필요 · "+missing;
            if(!missing.isEmpty()&&!isFinishing()&&!isDestroyed()){
                new AlertDialog.Builder(this).setTitle("이 앱의 권한 확인")
                    .setMessage(missing+" 권한이 필요합니다. 다른 프로필의 앱에서 허용한 권한은 공유되지 않습니다.")
                    .setPositiveButton("앱 설정",(d,w)->Commands.open(this,new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))))
                    .setNegativeButton("닫기",null).show();
            }
        }
    }
    private final Handler routeHandler=new Handler(Looper.getMainLooper());
    private final Runnable refreshAudio=this::refresh;
    private void routesChanged(){
        routeHandler.removeCallbacks(refreshAudio);
        routeHandler.postDelayed(refreshAudio,250);
    }
    private final AudioDeviceCallback audioChanges=new AudioDeviceCallback(){
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] devices){routesChanged();}
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] devices){routesChanged();}
    };
    private final AudioManager.OnCommunicationDeviceChangedListener routeChange=device->routesChanged();
    private int userRoute=-1;
    private volatile String audioResult="";
    private boolean pairedAudio(){ return getPreferences(0).getBoolean("pairedAudio",true); }

    private String userRouteKey="",userMicKey="",backupKey="";
    private volatile boolean audioTesting;
    private boolean lastCamera,lastOnce;
    private String lastQuestion="";
    // 통역 전용 세션(translationConfig) 상대 언어 · 빈 값이면 일반 대화
    private String lastInterpreter="";
    // 통역 목소리 고정(Puck/Kore) · 빈 값이면 서버 기본(턴마다 바뀜)
    private String lastInterpreterVoice="";
    private final AudioProbe audioProbe=new AudioProbe();
    static String deviceKey(AudioDeviceInfo d){
        if(d==null)return "";
        String addr=d.getAddress()==null?"":d.getAddress();
        String name=d.getProductName()==null?"":d.getProductName().toString();
        return d.getType()+"|"+addr+"|"+name;
    }
    static int findByKey(java.util.Collection<AudioDeviceInfo> list,String key){
        if(key==null||key.isEmpty())return -1;
        for(AudioDeviceInfo d:list)if(key.equals(deviceKey(d)))return d.getId();
        String[] p=key.split("\\|",-1);
        if(p.length>=3){
            for(AudioDeviceInfo d:list){
                if(!String.valueOf(d.getType()).equals(p[0]))continue;
                if(!p[1].isEmpty()&&p[1].equalsIgnoreCase(d.getAddress()))return d.getId();
                if(!p[2].isEmpty()&&p[2].equals(d.getProductName()==null?"":d.getProductName().toString()))return d.getId();
            }
        }
        return -1;
    }
    // 저장해 둔 사용자 장치 선택을 되살린다.
    private void loadUserRoute(){
        var p=getPreferences(0);
        userRoute=p.getInt("userRoute",-1);
        userRouteKey=p.getString("userRouteKey","");
        backupKey=p.getString("backupKey","");
        userMicKey=p.getString("userMicKey","");
    }
    static volatile String lastPhotoNote="";
    private static final class TurnSync{long id;String h,s,shot,translation="";boolean end;}
    private static final java.util.List<TurnSync> recentTurns=new java.util.ArrayList<>();
    @Override public void onResume(){
        super.onResume();
        var audio=getSystemService(AudioManager.class);
        audio.registerAudioDeviceCallback(audioChanges,routeHandler);
        audio.addOnCommunicationDeviceChangedListener(getMainExecutor(),routeChange);
        batteries.start();
        loadUserRoute();
        refresh();
        Realtime.visible=new java.lang.ref.WeakReference<>(this);
        flushLiveTurns();
    }
    @Override public void onPause(){
        autoPhoto.stop("화면을 벗어나 자동 설명을 종료했습니다",true);
        var audio=getSystemService(AudioManager.class);
        audio.unregisterAudioDeviceCallback(audioChanges);
        audio.removeOnCommunicationDeviceChangedListener(routeChange);
        routeHandler.removeCallbacksAndMessages(null);
        if(Realtime.visible.get()==this)Realtime.visible.clear();
        audioProbe.cancel=true;
        // 예전에는 onPause 에서 배터리 폴을 멈춰서, 앱이 뒤로 가면 오디오 재연결을 아예 안 했다.
        // (Y30 이 끊긴 뒤 5분 넘게 안 돌아왔다) 60초 폴을 유지해 백그라운드에서도 다시 붙게 한다.
        super.onPause();
    }
    // 촬영 요청은 포커스와 무관하게 전달한다. 화면이 꺼져 있거나 알림이 떠 있으면 hasWindowFocus가 false가 되어
    // 8초 타임아웃 후 "사진을 받지 못했습니다"로 끝났다. 대화 중에는 항상 포커스가 있다고 볼 수 없다.
    void capture(String token,long id){js("Phone.photo("+JSONObject.quote(token)+",'"+id+"')");}
    static void liveText(long id,String h,String s,boolean end){
        liveText(id,h,s,end,"");
    }
    static void liveText(long id,String h,String s,boolean end,String shot){
        liveText(id,h,s,end,shot,"");
    }
    static void liveText(long id,String h,String s,boolean end,String shot,String translation){
        synchronized(recentTurns){
            TurnSync target=null;
            for(TurnSync t:recentTurns)if(t.id==id){target=t;break;}
            if(target==null){
                target=new TurnSync();target.id=id;
                recentTurns.add(target);
                while(recentTurns.size()>20)recentTurns.remove(0);
            }
            target.h=h==null?"":h;target.s=s==null?"":s;target.end=end;
            if(shot!=null&&!shot.isEmpty())target.shot=shot;
            if(!translation.isEmpty())target.translation=translation;
            int shots=0;
            for(int i=recentTurns.size()-1;i>=0;i--){
                TurnSync t=recentTurns.get(i);
                if(t.shot!=null&&!t.shot.isEmpty()&&++shots>5)t.shot="";
            }
        }
        Main m=ui==null?null:ui.get();
        if(m!=null)m.runOnUiThread(()->m.js("window.LiveTalk?.nativeTurn('"+id+"',"+JSONObject.quote(h)+","+JSONObject.quote(s)+","+end+","+JSONObject.quote(shot==null?"":shot)+","+JSONObject.quote(translation)+")"));
    }
    void flushLiveTurns(){
        java.util.List<TurnSync> copy=new java.util.ArrayList<>();
        synchronized(recentTurns){
            for(TurnSync t:recentTurns){
                TurnSync c=new TurnSync();c.id=t.id;c.h=t.h;c.s=t.s;c.end=t.end;c.shot=t.shot;c.translation=t.translation;copy.add(c);
            }
        }
        if(copy.isEmpty())return;
        runOnUiThread(()->{
            for(TurnSync t:copy){
                js("window.LiveTalk?.nativeTurn('"+t.id+"',"+JSONObject.quote(t.h)+","+JSONObject.quote(t.s)+","+t.end+","+JSONObject.quote(t.shot==null?"":t.shot)+","+JSONObject.quote(t.translation)+")");
            }
        });
    }
    JSONObject deviceSummary()throws JSONException{
        JSONObject data=new JSONObject(snapshot);
        JSONArray routes=data.getJSONArray("devices");
        for(int i=0;i<routes.length();i++){
            JSONObject d=routes.getJSONObject(i);
            if(d.getInt("id")==data.optInt("device"))data.put("selected",d.getString("name"));
        }
        return new JSONObject().put("selected",data.opt("selected")).put("connected",data.getJSONArray("connected")).put("note",data.optString("connectionNote"));
    }
    private void select(int id){
        SharedPreferences prefs=getPreferences(0);
        provider=id;key=Keys.read(prefs,id);model=prefs.getString("model."+id,MODELS[id]);
        live=id!=3&&prefs.getBoolean("live."+id,false);
        local=prefs.getBoolean("local",false);
        prefs.edit().putInt("ai",id).apply();
    }
    private static boolean rolesWithCalls(JSONArray rows){
        for(int i=0;i<rows.length();i++)if(rows.optJSONObject(i).optString("role").contains("통화"))return true;
        return false;
    }
    void refresh(){
        Set<String> connected=new HashSet<>();
        Set<Integer> ids=new HashSet<>();
        devices=new JSONArray();
        mics=new JSONArray();
        connectedDevices=new JSONArray();paired=new JSONArray();
        int systemRoute=-1,phoneRoute=-1,phoneMic=-1;
        List<Integer> headsets=new ArrayList<>();
        List<AudioDeviceInfo> routeList=new ArrayList<>();
        List<AudioDeviceInfo> micList=new ArrayList<>();
        boolean allowed=checkSelfPermission(BLUETOOTH_CONNECT)==0;
        connectionNote=allowed?"":"주변 기기 권한을 허용하세요.";
        try{
            {
                Map<String,Set<String>> roles=new LinkedHashMap<>();
                var audio=getSystemService(AudioManager.class);
                var routes=audio.getAvailableCommunicationDevices();
                var current=audio.getCommunicationDevice();
                if(current!=null)systemRoute=current.getId();
                int btCount=(int)routes.stream().filter(Listen::bluetooth).count();
                for(AudioDeviceInfo d:routes){
                    boolean bt=Listen.bluetooth(d);
                    // 등록된 기기면 A2DP·BLE 스피커도 목록에 보여 준다. 예전에는 SCO/BLE_HEADSET만
                    // 남겨서 A2DP로만 연결된 기기는 선택 자체가 불가능했다.
                    boolean wireless=bt||d.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                        ||d.getType()==AudioDeviceInfo.TYPE_BLE_SPEAKER||d.getType()==AudioDeviceInfo.TYPE_BLE_BROADCAST;
                    boolean wired=d.getType()==AudioDeviceInfo.TYPE_WIRED_HEADSET||d.getType()==AudioDeviceInfo.TYPE_WIRED_HEADPHONES||d.getType()==AudioDeviceInfo.TYPE_USB_HEADSET||d.getType()==AudioDeviceInfo.TYPE_USB_DEVICE;
                    if(!wireless&&!wired&&d.getType()!=AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)continue;
                    if(wireless&&!allowed)continue;
                    ids.add(d.getId());
                    routeList.add(d);
                    // A2DP 로만 붙은 무선이어폰도 통신 후보에 올려야 우선순위(이어폰>안경>폰)가 산다.
                    if(bt||wireless)headsets.add(d.getId());else if(!wireless&&!wired)phoneRoute=d.getId();
                    JSONObject row=new JSONObject().put("id",d.getId()).put("bluetooth",wireless)
                        .put("name",wireless||wired?d.getProductName().toString():"휴대폰 스피커");
                    devices.put(row);
                    if(bt){
                        String address=batteries.address(d.getAddress(),btCount);
                        if(!address.isEmpty())roles.computeIfAbsent(address,k->new LinkedHashSet<>()).add("통화");
                        else connectedDevices.put(new JSONObject().put("name",d.getProductName().toString()).put("role","통화").put("batteryInfo","기기 주소 미제공"));
                    }
                }
                // 통화 후보 목록에는 SCO가 붙은 기기만 올라온다. A2DP만 붙은 무선이어폰도
                // 목록에 보여야 사용자가 스피커·마이크로 고를 수 있다.
                for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
                    int t=d.getType();
                    boolean wireless=t==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP||t==AudioDeviceInfo.TYPE_BLE_SPEAKER||t==AudioDeviceInfo.TYPE_BLE_BROADCAST;
                    if(!wireless||!allowed||ids.contains(d.getId()))continue;
                    // 같은 기기가 통화(SCO)로 이미 목록에 있으면 두 줄로 넣지 않는다.
                    boolean dupName=false;
                    for(int i=0;i<devices.length();i++)if(d.getProductName().toString().equals(devices.optJSONObject(i).optString("name"))){dupName=true;break;}
                    if(dupName)continue;
                    ids.add(d.getId());routeList.add(d);headsets.add(d.getId());
                    devices.put(new JSONObject().put("id",d.getId()).put("bluetooth",true)
                        .put("name",d.getProductName().toString()));
                    String address=batteries.address(d.getAddress(),0);
                    if(!address.isEmpty())roles.computeIfAbsent(address,k->new LinkedHashSet<>()).add("미디어");
                }
                for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_INPUTS)){
                    boolean bt=Listen.bluetooth(d);
                    boolean wired=d.getType()==AudioDeviceInfo.TYPE_WIRED_HEADSET||d.getType()==AudioDeviceInfo.TYPE_USB_HEADSET||d.getType()==AudioDeviceInfo.TYPE_USB_DEVICE;
                    if(!bt&&!wired&&d.getType()!=AudioDeviceInfo.TYPE_BUILTIN_MIC)continue;
                    if(bt&&!allowed)continue;
                    // 휴대폰 마이크가 두 줄로 나오지 않게 한 개만, 같은 이름의 BT 마이크도 한 줄만 넣는다.
                    if(d.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC&&phoneMic>=0)continue;
                    boolean dupMic=false;
                    for(int i=0;i<mics.length();i++)if(d.getProductName().toString().equals(mics.optJSONObject(i).optString("name"))){dupMic=true;break;}
                    if(dupMic)continue;
                    micList.add(d);
                    if(d.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC&&phoneMic<0)phoneMic=d.getId();
                    mics.put(new JSONObject().put("id",d.getId()).put("bluetooth",bt)
                        .put("name",bt||wired?d.getProductName().toString():"휴대폰 마이크"));
                }
                if(allowed){
                var bluetooth=batteries.connected(roles);
                Set<String> picked=new LinkedHashSet<>();
                for(String key:new String[]{userRouteKey,userMicKey,backupKey}){
                    if(key==null||key.isEmpty())continue;
                    String[] parts=key.split("\\|",-1);
                    if(parts.length>=2&&parts[1].length()==17)picked.add(parts[1].toUpperCase(java.util.Locale.ROOT));
                }
                // 키가 비어 있어도 지금 고른 장치 id로 주소를 찾아 요청 대상에 넣는다.
                for(AudioDeviceInfo d:routeList)if(d.getId()==device||d.getId()==userRoute){
                    String a=d.getAddress();
                    if(a!=null&&a.length()==17)picked.add(a.toUpperCase(java.util.Locale.ROOT));
                }
                // In paired mode Android owns profile connections. Never wake unrelated bonded devices.
                if(!pairedAudio()) batteries.audioConnect(bluetooth,picked);
                for(var entry:roles.entrySet()){
                    String address=entry.getKey();
                    connected.add(address);
                    var bt=bluetooth.get(address);
                    String name=bt==null?null:bt.getName();
                    if(name==null||name.isEmpty()){
                        for(AudioDeviceInfo d:routes)if(address.equalsIgnoreCase(d.getAddress())){name=d.getProductName().toString();break;}
                    }
                    connectedDevices.put(new JSONObject().put("name",name==null?"블루투스 기기":name)
                        .put("role",String.join(" · ",entry.getValue()))
                        .put("battery",batteries.read(address)).put("batteryInfo",batteries.detail(address)));
                }
                var adapter=getSystemService(android.bluetooth.BluetoothManager.class).getAdapter();
                if(adapter!=null)for(var bt:adapter.getBondedDevices()){
                    if(!connected.contains(bt.getAddress())&&bt.getName()!=null)paired.put(bt.getName());
                }
                }
            }
            batteries.retain(connected);
            if(pairedAudio()){
                var pair=AudioRecovery.pair(this,getSystemService(AudioManager.class),device,java.util.Collections.emptyMap());
                device=pair==null?-1:pair.out.id;
                micDevice=pair==null?-1:pair.in.id;
                backup=-1;
            }else{
            backup=findByKey(routeList,backupKey);
            int restoredOut=findByKey(routeList,userRouteKey);
            if(restoredOut>=0)userRoute=restoredOut;
            if(!ids.contains(userRoute))userRoute=-1;
            // 사용자가 고른 장치를 먼저 살린다. 예전에는 refresh마다 다시 계산해 선택을 덮어썼다.
            if(!userRouteKey.isEmpty())userRoute=restoredOut;
            if(userRoute>=0&&ids.contains(userRoute))device=userRoute;
            else if(!userRouteKey.isEmpty()&&backup>=0)device=backup;
            // 고른 장치가 끊겼을 때를 대비해 지금 붙어 있는 다른 장치를 예비로 기억한다.
            else if(!userRouteKey.isEmpty()&&backup<0&&!headsets.isEmpty()){
                for(int h:headsets)if(h!=userRoute&&h!=systemRoute){backup=h;backupKey=deviceKey(routeList.stream().filter(d->d.getId()==h).findFirst().orElse(null));getPreferences(0).edit().putString("backupKey",backupKey).apply();break;}
            }
            else if(!Listen.active()||!ids.contains(device)){
                device=AudioChoice.select(headsets,phoneRoute,userRoute,systemRoute,device);
            }
            int restoredMic=findByKey(micList,userMicKey);
            if(restoredMic>=0)micDevice=restoredMic;
            else{
                int matchedMic=-1;
                AudioDeviceInfo outDev=null;
                for(AudioDeviceInfo d:routeList)if(d.getId()==device){outDev=d;break;}
                if(outDev!=null&&Listen.bluetooth(outDev)){
                    String addr=outDev.getAddress();
                    for(AudioDeviceInfo m:micList)if(Listen.bluetooth(m)&&(addr.isEmpty()||addr.equalsIgnoreCase(m.getAddress()))){matchedMic=m.getId();break;}
                }
                micDevice=matchedMic>=0?matchedMic:phoneMic;
            }
            if(device==backup)backup=-1;
            }
            if(allowed&&headsets.isEmpty()&&rolesWithCalls(connectedDevices))
                connectionNote="블루투스 설정에서 통화 오디오를 켜고 사용할 기기를 선택하세요.";
        }catch(JSONException|SecurityException e){connectionNote="주변 기기 권한과 블루투스 연결을 확인하세요.";}
        // 사용자가 고른 장치를 저장해 둔다. 앱을 다시 열어도 선택이 유지된다.
        if(userRoute>=0)getPreferences(0).edit().putInt("userRoute",userRoute).putString("userRouteKey",userRouteKey).apply();
        if(!userMicKey.isEmpty())getPreferences(0).edit().putString("userMicKey",userMicKey).apply();
        publish();
    }
    // 배터리가 부족해진 출력 장치에서 다른 장치(다른 무선 → 폰 스피커)로 미리 넘긴다.
    void lowBattery(String address,int value){
        if(Listen.active()){
            Listen.logEvent("배터리 부족 · "+value+"% · 음성 서비스에서 예비 장치 확인");
            return;
        }
        try{
            var audio=getSystemService(AudioManager.class);
            var routes=audio.getAvailableCommunicationDevices();
            AudioDeviceInfo cur=null,wireless=null,speaker=null;
            for(AudioDeviceInfo d:routes){
                if(d.getAddress()!=null&&d.getAddress().equalsIgnoreCase(address))cur=d;
            }
            if(cur==null)return;
            for(AudioDeviceInfo d:routes){
                if(d.getId()==cur.getId()||!Listen.allowedOutput(d))continue;
                int t=d.getType();
                boolean w=Listen.bluetooth(d)||t==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP||
                    t==AudioDeviceInfo.TYPE_BLE_SPEAKER||t==AudioDeviceInfo.TYPE_BLE_BROADCAST;
                if(w&&wireless==null)wireless=d;
                if(t==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER&&speaker==null)speaker=d;
            }
            AudioDeviceInfo next=wireless!=null?wireless:speaker;
            if(next==null||!audio.setCommunicationDevice(next))return;
            String note="배터리 부족 · "+cur.getProductName()+" "+value+"% → "+next.getProductName()+"로 전환";
            userRouteKey="";userMicKey="";userRoute=-1;
            getPreferences(0).edit().remove("userRouteKey").remove("userMicKey").putInt("userRoute",-1).apply();
            device=next.getId();
            refresh();
            connectionNote=note;publish();
            android.util.Log.i("MaMaDiag",note);
        }catch(RuntimeException e){android.util.Log.w("MaMaDiag","publish 상태 알림 실패",e);}
    }
    private void publish(){
        try{
            JSONObject saved=new JSONObject();
            for(int i=1;i<=3;i++)saved.put(""+i,getPreferences(0).contains("key."+i));
            snapshot=new JSONObject().put("saved",saved).put("live",live).put("liveModel",LIVE[provider]).put("local",local).put("updateStatus",updateStatus).put("updating",!updateId.isEmpty()).put("alias",alias).put("localAlias",localAlias).put("provider",provider).put("model",model)
                .put("audioTesting",audioTesting).put("audioInfo",Listen.active()?AudioProbe.actual:audioResult)
                .put("configured",!key.isEmpty()).put("device",device).put("micDevice",micDevice).put("backup",backup).put("devices",devices).put("mics",mics).put("paired",paired).put("connected",connectedDevices).put("connectionNote",connectionNote)
                .put("version",BuildConfig.VERSION_NAME).put("versionCode",BuildConfig.VERSION_CODE)
                .put("appLabel",getApplicationInfo().loadLabel(getPackageManager()).toString())
                .put("secondaryProfile",!getSystemService(UserManager.class).isSystemUser())
                .put("notificationPermission",Build.VERSION.SDK_INT<33||checkSelfPermission(POST_NOTIFICATIONS)==0)
                .put("cameraPermission",checkSelfPermission(CAMERA)==0)
                .put("micPermission",checkSelfPermission(RECORD_AUDIO)==0)
                .put("btPermission",checkSelfPermission(BLUETOOTH_CONNECT)==0).toString();
        }catch(JSONException e){android.util.Log.w("MaMaDiag","stateJson 생성 실패",e);}
    }
    void js(String script){
        if(web!=null&&!isFinishing()&&!isDestroyed())web.evaluateJavascript(script,null);
    }
    /** 안경 진행 상황을 대시보드 화면(#gl-note)에도 그대로 띄운다. hex 프레임 로그는 화면에 보내지 않는다. */
    private void glassesNote(String text){
        if(text==null||text.isEmpty())return;
        if(text.startsWith("수신 ")||text.startsWith("인증 능력 조회")||text.startsWith("전송모드 명령"))return;
        final String msg=text;
        runOnUiThread(()->js("window.MamaGlasses&&window.MamaGlasses.note&&window.MamaGlasses.note("+JSONObject.quote(msg)+")"));
    }
    private void changed(){publish();js("if(window.MyAI && typeof Phone!=='undefined')Phone.changed()");}
    private void tripResult(String text){
        if(!isDestroyed()&&!isFinishing())web.evaluateJavascript("window.tripReply?.("+org.json.JSONObject.quote(text)+")",null);
    }
    private void tripLocation(boolean ask){
        String fine=android.Manifest.permission.ACCESS_FINE_LOCATION;
        String coarse=android.Manifest.permission.ACCESS_COARSE_LOCATION;
        if(checkSelfPermission(fine)!=0&&checkSelfPermission(coarse)!=0){
            if(ask)requestPermissions(new String[]{fine,coarse},708);else tripResult("");
            return;
        }
        try{
            android.location.LocationManager lm=getSystemService(android.location.LocationManager.class);
            android.os.CancellationSignal cancel=new android.os.CancellationSignal();
            web.postDelayed(cancel::cancel,12000);
            lm.getCurrentLocation("fused",cancel,getMainExecutor(),l->tripResult(l==null?"":String.format(java.util.Locale.US,"%.3f,%.3f",l.getLatitude(),l.getLongitude())));
        }catch(Exception e){tripResult("");}
    }
    static boolean glassesSelected(android.content.Context context){
        return context!=null&&context.getSharedPreferences("cameraSource",0).getBoolean("glasses",false);
    }
    private static long lastLowBatteryNoticeAt=0L;
    /** 안경 SDK 가 알려준 배터리 잔량을 기기 목록에 반영한다. */
    static void glassesBattery(String address,int pct){
        Main m=ui==null?null:ui.get();
        if(m!=null){
            m.batteries.sdkReport(address,pct);
            if(pct>0&&pct<=15){
                long now=android.os.SystemClock.elapsedRealtime();
                if(lastLowBatteryNoticeAt==0L||now-lastLowBatteryNoticeAt>=600000L){
                    lastLowBatteryNoticeAt=now;
                    Listen.announce(m,"안경 배터리가 "+pct+"퍼센트 남았습니다. 충전해 주세요.");
                }
            }
        }
    }
    /** 음성 명령(로컬·Live 공용)으로 안경 스트리밍을 켜고 끈다. 실제 가능 여부를 검증해 안내 문구를 돌려준다. */
    static String streamVoice(boolean start){
        Main m=ui==null?null:ui.get();
        if(m==null)return "앱 화면이 열려 있지 않습니다.";
        if(start&&GlassesVideo.running())return "이미 안경 영상 스트리밍이 켜져 있습니다.";
        if(!start&&!GlassesVideo.running())return "안경 영상 스트리밍이 이미 꺼져 있습니다.";
        if(start&&!glassesSelected(m)){
            Listen.logEvent("안경 카메라가 선택되어 있지 않습니다");
            return "기기 탭에서 안경 카메라를 먼저 선택해 주세요.";
        }
        if(start&&!HeyCyanSdk.readyNow()){
            Listen.logEvent("안경이 아직 연결되지 않았습니다");
            return "안경이 아직 연결되지 않았습니다. 연결 후 다시 말씀해 주세요.";
        }
        m.runOnUiThread(()->{
            android.util.Log.i("MaMaCmd","voice stream -> "+(start?"on":"off"));
            if(!start)m.videoPermissionPending=false;
            m.bridge.link().stream(m,start);
        });
        return start?"안경 영상 스트리밍을 시작합니다.":"안경 영상 스트리밍을 멈췄습니다.";
    }
    /** 연결된 안경의 배터리 잔량(%)을 반환한다. 미연결·미확인이면 -1. */
    static int glassesBatteryPercent(){
        Main m=ui==null?null:ui.get();
        if(m==null)return -1;
        String addr=m.getSharedPreferences("cameraSource",0).getString("address","");
        if(addr==null||addr.isEmpty())return -1;
        return m.batteries.read(addr);
    }
    /** 음성 명령으로 안경 착용 감지를 켜거나 끈다. */
    static String wearVoice(boolean on){
        if(!HeyCyanSdk.readyNow())return "안경이 연결되어 있지 않아 착용 감지를 변경할 수 없습니다.";
        boolean ok=HeyCyanSdk.wearCheck(true,on);
        android.util.Log.i("MaMaCmd","voice wear -> "+(on?"on":"off")+" ok="+ok);
        return ok?(on?"안경 착용 감지를 켰습니다.":"안경 착용 감지를 껐습니다."):"안경 착용 감지 설정을 전송하지 못했습니다.";
    }
    /** 음성 명령으로 양방향 동시통역 화면을 연다. */
    static String openInterpreterVoice(){
        Main m=ui==null?null:ui.get();
        if(m==null)return "앱 화면이 열려 있지 않습니다.";
        m.runOnUiThread(()->m.js("window.Interpreter?.open?.()"));
        return "양방향 동시통역 화면을 열었습니다.";
    }
    /** 음성 명령으로 마이크/스피커 장치를 휴대폰·안경·이어폰 중 하나로 전환한다. */
    static String setAudioDeviceVoice(String role,String target){
        Main m=ui==null?null:ui.get();
        if(m==null)return "앱 화면이 열려 있지 않습니다.";
        String r=(role==null?"both":role.trim().toLowerCase(java.util.Locale.ROOT));
        String t=(target==null?"":target.trim().toLowerCase(java.util.Locale.ROOT));
        AudioManager audio=m.getSystemService(AudioManager.class);
        if(audio==null)return "오디오 장치를 확인할 수 없습니다.";
        String glassesAddr=m.getSharedPreferences("cameraSource",0).getString("address","");
        boolean wantPhone=t.contains("phone")||t.contains("폰")||t.contains("휴대")||t.contains("핸드폰")||t.contains("내장");
        boolean wantGlasses=t.contains("glass")||t.contains("안경")||t.contains("sky");
        boolean wantEarbuds=t.contains("ear")||t.contains("bud")||t.contains("이어폰")||t.contains("버즈")||t.contains("에어팟")||t.contains("헤드셋");
        if(!wantPhone&&!wantGlasses&&!wantEarbuds)return "휴대폰, 안경, 이어폰 중 어떤 장치로 바꿀지 말씀해 주세요.";

        AudioDeviceInfo pickedOut=null,pickedMic=null;
        if(r.equals("speaker")||r.equals("both")||r.equals("output")){
            java.util.List<AudioDeviceInfo> outs=new java.util.ArrayList<>(audio.getAvailableCommunicationDevices());
            for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS))outs.add(d);
            for(AudioDeviceInfo d:outs){
                int tp=d.getType();
                boolean isPhone=(tp==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER||tp==AudioDeviceInfo.TYPE_BUILTIN_EARPIECE);
                boolean isBt=(tp==AudioDeviceInfo.TYPE_BLUETOOTH_SCO||tp==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP||tp==AudioDeviceInfo.TYPE_BLE_HEADSET||tp==AudioDeviceInfo.TYPE_BLE_SPEAKER);
                boolean isGlass=isBt&&((!glassesAddr.isEmpty()&&glassesAddr.equalsIgnoreCase(d.getAddress()))||String.valueOf(d.getProductName()).toLowerCase(java.util.Locale.ROOT).contains("glass"));
                if(wantPhone&&tp==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER){pickedOut=d;break;}
                if(wantGlasses&&isGlass){pickedOut=d;break;}
                if(wantEarbuds&&isBt&&!isGlass){pickedOut=d;break;}
            }
        }
        if(r.equals("mic")||r.equals("both")||r.equals("input")){
            for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_INPUTS)){
                int tp=d.getType();
                boolean isPhone=(tp==AudioDeviceInfo.TYPE_BUILTIN_MIC);
                boolean isBt=(tp==AudioDeviceInfo.TYPE_BLUETOOTH_SCO||tp==AudioDeviceInfo.TYPE_BLE_HEADSET);
                boolean isGlass=isBt&&((!glassesAddr.isEmpty()&&glassesAddr.equalsIgnoreCase(d.getAddress()))||String.valueOf(d.getProductName()).toLowerCase(java.util.Locale.ROOT).contains("glass"));
                if(wantPhone&&isPhone){pickedMic=d;break;}
                if(wantGlasses&&isGlass){pickedMic=d;break;}
                if(wantEarbuds&&isBt&&!isGlass){pickedMic=d;break;}
            }
        }
        if((r.equals("speaker")||r.equals("output"))&&pickedOut==null)return (wantGlasses?"연결된 안경":wantEarbuds?"연결된 이어폰":"휴대폰")+" 스피커를 찾지 못했습니다.";
        if((r.equals("mic")||r.equals("input"))&&pickedMic==null)return (wantGlasses?"연결된 안경":wantEarbuds?"연결된 이어폰":"휴대폰")+" 마이크를 찾지 못했습니다.";
        if(pickedOut==null&&pickedMic==null)return (wantGlasses?"연결된 안경":wantEarbuds?"연결된 이어폰":"휴대폰")+" 오디오 장치를 찾지 못했습니다.";

        final AudioDeviceInfo fOut=pickedOut,fMic=pickedMic;
        String outName=fOut==null?"":(fOut.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER?"휴대폰 스피커":String.valueOf(fOut.getProductName()));
        String micName=fMic==null?"":(fMic.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC?"휴대폰 마이크":String.valueOf(fMic.getProductName()));
        m.runOnUiThread(()->{
            var ed=m.getPreferences(0).edit();
            if(fOut!=null){
                m.device=m.userRoute=fOut.getId();
                m.userRouteKey=m.deviceKey(fOut);
                ed.putInt("userRoute",m.userRoute).putString("userRouteKey",m.userRouteKey);
            }
            if(fMic!=null){
                m.micDevice=fMic.getId();
                m.userMicKey=m.deviceKey(fMic);
                ed.putString("userMicKey",m.userMicKey);
            }
            ed.apply();
            m.publish();
            Listen.logEvent("음성 오디오 장치 변경 · 출력="+(outName.isEmpty()?"유지":outName)+" · 입력="+(micName.isEmpty()?"유지":micName));
        });
        android.util.Log.i("MaMaCmd","voice audio -> role="+r+" target="+t+" out="+outName+" mic="+micName);
        if(fOut!=null&&fMic!=null)return "스피커는 "+outName+", 마이크는 "+micName+"으로 변경했습니다.";
        if(fOut!=null)return "스피커를 "+outName+"으로 변경했습니다.";
        return "마이크를 "+micName+"으로 변경했습니다.";
    }
    /** 현재 선택된 마이크·스피커 장치 이름을 반환한다. */
    static String audioDeviceStatus(){
        Main m=ui==null?null:ui.get();
        if(m==null)return "앱 화면이 열려 있지 않습니다.";
        AudioManager audio=m.getSystemService(AudioManager.class);
        if(audio==null)return "오디오 장치를 확인할 수 없습니다.";
        String outName="미선택",micName="미선택";
        for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
            if(d.getId()==m.device){outName=d.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER?"휴대폰 스피커":String.valueOf(d.getProductName());break;}
        for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_INPUTS))
            if(d.getId()==m.micDevice){micName=d.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC?"휴대폰 마이크":String.valueOf(d.getProductName());break;}
        return "현재 스피커는 "+outName+", 마이크는 "+micName+"입니다.";
    }
    /** 텍스트를 카카오톡(나와의 채팅 선택)으로 공유한다. 카카오톡 미설치 시 일반 공유 시트를 연다. */
    static String shareToKakaoStatic(Context c,String text){
        if(c==null)return "앱 화면이 열려 있지 않습니다.";
        String body=text==null?"":text.trim();
        if(body.isEmpty())return "공유할 대화 내용이 아직 없습니다.";
        Intent send=new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT,body);
        send.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{
            send.setPackage("com.kakao.talk");
            c.startActivity(send);
            android.util.Log.i("MaMaCmd","share_kakao -> com.kakao.talk ("+body.length()+" chars)");
            Listen.logEvent("카카오톡 공유 열기 · "+body.length()+"자");
            return "카카오톡 공유 화면을 열었습니다. 나와의 채팅을 선택해 전송하세요.";
        }catch(Exception ignored){
            try{
                send.setPackage(null);
                Intent chooser=Intent.createChooser(send,"대화 내용 공유");
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(chooser);
                return "공유 화면을 열었습니다.";
            }catch(Exception e){
                return "공유 화면을 열지 못했습니다.";
            }
        }
    }
    /** 음성 명령으로 현재 대화 또는 동시통역 내용을 카카오톡으로 공유한다. */
    static String shareChatVoice(boolean interp){
        Main m=ui==null?null:ui.get();
        if(m==null)return "앱 화면이 열려 있지 않습니다.";
        m.runOnUiThread(()->m.js(interp?"window.Interpreter?.shareKakao?.()":"window.shareTalkToKakao?.()"));
        return interp?"동시통역 내용을 카카오톡 공유 화면으로 열었습니다.":"대화 내용을 카카오톡 공유 화면으로 열었습니다.";
    }
    static void onGlassesDoublePress(){
        Main cur=Realtime.visible.get();
        if(cur==null||cur.isDestroyed()||cur.isFinishing())return;
        cur.runOnUiThread(()->{
            String act=GlassesCustom.load(cur).optString("longPress","stream");
            Listen.logEvent("물리 버튼 2번 누르기 실행 · "+act);
            GlassesCustom.recordText("2번 누르기 동작 실행 · "+act);
            if("stream".equals(act)){
                if(!glassesSelected(cur)){
                    android.widget.Toast.makeText(cur,"기기 탭에서 안경 카메라를 먼저 선택하세요",android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                cur.bridge.link().stream(cur,!GlassesVideo.running());
            }else if("interpreter".equals(act)){
                cur.js("window.Interpreter?.open?.()");
            }else if("stop".equals(act)){
                cur.stopService(new Intent(cur,Listen.class));
            }
        });
    }
    private final class Bridge {
        @JavascriptInterface public boolean glassesReady(){return HeyCyanSdk.readyNow();}
        @JavascriptInterface public String glassesCustomState(){
            JSONObject out=new JSONObject();
            try{
                out.put("config",GlassesCustom.load(Main.this));
                out.put("hw",GlassesCustom.hw());
                out.put("logs",GlassesCustom.recentLogs());
                out.put("ready",HeyCyanSdk.readyNow());
                out.put("streaming",GlassesVideo.running());
                out.put("name",glassesLabel());
                out.put("autoPhoto",autoPhoto.state());
                String addr=getSharedPreferences("cameraSource",0).getString("address","");
                out.put("address",addr);
            }catch(JSONException e){android.util.Log.w("MaMaDiag","glassesStatus JSON 실패",e);}
            return out.toString();
        }
        @JavascriptInterface public String saveGlassesCustom(String json){
            JSONObject saved=GlassesCustom.save(Main.this,json);
            GlassesCustom.recordText("설정 저장 · "+saved.toString());
            return saved.toString();
        }
        @JavascriptInterface public String sendGlassesCmd(String hex){
            byte[] bytes=GlassesCustom.parseHex(hex);
            if(bytes==null)return "잘못된 HEX 형식입니다 (예: 02 01 01)";
            boolean isRawFrame=(bytes[0]&0xFF)==0xBC;
            boolean ok=isRawFrame?link().sendRawGatt(bytes):(HeyCyanSdk.sendRawControl(bytes)||link().sendRawGatt(bytes));
            return ok?"전송 요청 완료 ("+bytes.length+"B)":"연결된 안경(SDK/BLE)을 찾을 수 없습니다";
        }
        @JavascriptInterface public String sendBcFrame(int cmd,String payloadHex){
            byte[] pay=payloadHex==null||payloadHex.trim().isEmpty()?new byte[0]:GlassesCustom.parseHex(payloadHex);
            if(pay==null)return "잘못된 payload HEX 형식입니다";
            byte[] frame=GlassesCustom.buildBcFrame(cmd,pay);
            boolean ok=link().sendRawGatt(frame);
            return ok?"bc 전송 완료 ("+frame.length+"B)":"BLE 직접 연결이 없습니다";
        }
        @JavascriptInterface public boolean glassesVolumeRead(){return HeyCyanSdk.readVolume();}
        @JavascriptInterface public boolean glassesVolumeSet(int music,int call,int system){return HeyCyanSdk.setVolume(music,call,system);}
        @JavascriptInterface public boolean glassesWearRead(){return HeyCyanSdk.wearCheck(false,false);}
        @JavascriptInterface public boolean glassesWearSet(boolean on){return HeyCyanSdk.wearCheck(true,on);}
        @JavascriptInterface public boolean glassesSpeakSwitch(boolean phone){return HeyCyanSdk.setSpeakSoundSwitch(phone);}
        @JavascriptInterface public String testPlaceInfo(String name,String area){return PhoneTools.placeInfo(key,name,area);}
        @JavascriptInterface public String testSetAudio(String role,String target){return setAudioDeviceVoice(role,target);}
        @JavascriptInterface public String testAudioStatus(){return audioDeviceStatus();}
        @JavascriptInterface public String shareToKakao(String text){return shareToKakaoStatic(Main.this,text);}
        @JavascriptInterface public void clearGlassesBleLog(){GlassesCustom.clearLogs();}
        @JavascriptInterface public String autoPhotoState(){return autoPhoto.state();}
        @JavascriptInterface public void toggleAutoPhoto(){runOnUiThread(()->autoPhoto.toggle(link()));}
        @JavascriptInterface public String glassesName(){return glassesLabel();}
        @JavascriptInterface public void glassesReconnect(){runOnUiThread(()->resumeGlasses(true));}
        @JavascriptInterface public boolean glassesStreaming(){return GlassesVideo.running();}
        @JavascriptInterface public void glassesStream(boolean start){
            runOnUiThread(()->{
                if(start&&!glassesSelected(Main.this))return;
                if(!start)videoPermissionPending=false;
                link().stream(Main.this,start);
            });
        }
        @JavascriptInterface public void selectGlassesCamera(boolean use,boolean enabled){
            if(!use||!enabled)runOnUiThread(()->{
                videoPermissionPending=false;
                if(glasses!=null)glasses.stream(Main.this,false);else GlassesVideo.stop();
            });
            var prefs=getSharedPreferences("cameraSource",0);
            prefs.edit().putBoolean("glasses",use).putBoolean("enabled",enabled).apply();
            String address=prefs.getString("address","");
            if(use&&enabled&&!address.isEmpty()&&checkSelfPermission(BLUETOOTH_CONNECT)==0){
                runOnUiThread(()->{
                    if(glasses==null&&glassesAlreadyConnected(address))resumeGlasses(false);
                });
            }
        }
        @JavascriptInterface public void selectedGlassesPhoto(String token){
            if(!glassesSelected(Main.this))return;
            HeyCyanSdk.takeSelected().whenComplete((jpeg,error)->runOnUiThread(()->{
                if(!isDestroyed())js("window.Cam.glassesPhoto("+JSONObject.quote(token)+","+
                    JSONObject.quote(jpeg==null?"":jpeg)+","+JSONObject.quote(error==null?"":error.getMessage())+")");
            }));
        }
        @android.webkit.JavascriptInterface public void trip(String action,String arg){
            runOnUiThread(()->{
                try{
                    Intent i;
                    switch(action){
                        case "location":tripLocation(true);return;
                        case "reader":i=new Intent(Main.this,TripReader.class);break;
                        case "map":
                            status.setText(PhoneTools.showMap(Main.this,"지도",arg,null,false));return;
                        case "walk":
                            new Thread(()->{
                                String result=PhoneTools.navigate(Main.this,arg,"도보",new MapPlan());
                                runOnUiThread(()->{if(!isDestroyed())status.setText(result);});
                            },"TripWalk").start();return;
                        case "music":i=new Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(android.app.SearchManager.QUERY,arg);break;
                        case "taxi":i=Intent.createChooser(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),"택시 앱 선택 · 예약은 직접 확인하세요");break;
                        default:return;
                    }
                    startActivity(i);
                }catch(Exception e){android.widget.Toast.makeText(Main.this,"지원 앱을 찾지 못했습니다. 앱을 직접 열어 주세요.",android.widget.Toast.LENGTH_LONG).show();}
            });
        }
        @JavascriptInterface public String snapshot(){
            try{
                String stage=switching;
                return Listen.showActivePorts(new JSONObject(snapshot)).put("pairedAudio",pairedAudio()).put("musicMode",pairedAudio()?2:getPreferences(0).getInt("musicMode",1)).put("status",stage.isEmpty()?Listen.state:stage)
                    .put("switching",!stage.isEmpty()).put("streaming",Listen.streaming)
                    .put("voiceEvents",new JSONArray(Listen.recentVoice())).put("events",new JSONArray(Listen.recentEvents()))
                    .put("audioTesting",audioTesting).put("audioInfo",Listen.active()?AudioProbe.actual:audioResult)
                    .put("waitingWake",Listen.waitingWake).put("active",Listen.active()).put("auto",stage.isEmpty()?Listen.automatic&&Listen.active():nextAuto)
                    .put("live",stage.isEmpty()?live:nextLive).toString();
            }
            catch(JSONException e){return snapshot;}
        }
        @JavascriptInterface public String memory(String q){return Notebook.command(Main.this,q);}
        @JavascriptInterface public String memoryAiSearch(String q){return Notebook.searchForAi(Main.this,q);}
        @JavascriptInterface public String memoryDelete(String q){return Notebook.deleteByQuery(Main.this,q);}
        @JavascriptInterface public String notes(){
            JSONArray list=new JSONArray();
            for(String k:Notebook.find(Main.this,"")){
                try{list.put(new JSONObject().put("id",k).put("date",Long.parseLong(k))
                    .put("text",Notebook.notes(Main.this).getString(k,"")));}
                catch(JSONException|NumberFormatException e){android.util.Log.w("MaMaDiag","노트 항목 파싱 실패 · "+k,e);}
            }
            return list.toString();
        }
        @JavascriptInterface public void forget(String id){Notebook.forget(Main.this,id);}
        /** 스트리밍 화면에서 뽑은 프레임을 Live로 계속 보내게 넘긴다. */
        @JavascriptInterface public void liveFrame(String data){Realtime.pushFrame(data);}
        /** 안경 연결 골격 · BLE 로 전송모드를 켜고 Wi-Fi HTTP 로 미디어를 받는다. */
        private GlassesLink link(){
            if(glasses==null){
                glasses=new GlassesLink(Main.this);
                glasses.setListener(new GlassesLink.Listener(){
                    public void status(String text){Listen.logEvent(text);glassesNote(text);}
                    public void files(String json){js("window.MamaGlasses&&window.MamaGlasses.files("+json+")");}
                });
            }
            return glasses;
        }
        /** 안경 후보를 10초 검색한다. 결과는 window.MamaGlasses.devices(JSON) 로 돌려준다. */
        @JavascriptInterface public void glassesScan(){
            if(checkSelfPermission(BLUETOOTH_SCAN)!=0||checkSelfPermission(BLUETOOTH_CONNECT)!=0){requestMissing();return;}
            link().scan(()->js("window.MamaGlasses&&window.MamaGlasses.devices("+JSONObject.quote(glasses==null?"[]":glasses.devices())+")"));
        }
        @JavascriptInterface public void glassesConnect(String address,String serviceUuid){
            if(checkSelfPermission(BLUETOOTH_CONNECT)!=0){requestMissing();return;}
            runOnUiThread(()->{
                getSharedPreferences("cameraSource",0).edit().putBoolean("paused",false).apply();
                link().connect(address,serviceUuid,true);
            });
        }
        @JavascriptInterface public void glassesFileConnect(String address,String serviceUuid){
            if(checkSelfPermission(BLUETOOTH_CONNECT)!=0){requestMissing();return;}
            runOnUiThread(()->link().connect(address,serviceUuid,false));
        }
        @JavascriptInterface public void glassesCapture(){runOnUiThread(()->link().capture());}
        @JavascriptInterface public void glassesCompanion(){runOnUiThread(()->link().openCompanion());}
        /** 안경이 연 Wi-Fi 에 붙는다(핫스팟이면 비밀번호도 넘긴다). */
        @JavascriptInterface public void glassesWifi(String ssid,String password){link().joinWifi(ssid,password);}
        @JavascriptInterface public void glassesTransfer(){runOnUiThread(()->link().transferMode());}
        @JavascriptInterface public void glassesList(){link().listMedia();}
        @JavascriptInterface public void glassesDownload(String name){link().download(name);}
        @JavascriptInterface public void glassesClose(){runOnUiThread(()->{
            autoPhoto.stop("안경 연결 해제",false);
            getSharedPreferences("cameraSource",0).edit().putBoolean("paused",true).apply();
            if(glasses!=null)glasses.close();
            glassesNote("안경 연결 해제");
        });}
        /** WebView에서는 blob 다운로드가 안 되므로 영상을 Movies/MaMa-AI 에 직접 저장한다. */
        private android.net.Uri videoUri=null;
        private java.io.OutputStream videoOut=null;
        private String videoName="";
        /** 긴 영상은 문자열 하나로 넘기면 브리지에서 잘리므로 나눠 받는다. */
        @JavascriptInterface public String saveVideoBegin(String name,String mime){
            try{
                var resolver=getContentResolver();
                var videos=android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
                var values=new android.content.ContentValues();
                values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME,name);
                values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE,mime);
                values.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,android.os.Environment.DIRECTORY_MOVIES+"/MaMa-AI");
                values.put(android.provider.MediaStore.MediaColumns.IS_PENDING,1);
                videoUri=resolver.insert(videos,values);
                if(videoUri==null)return "저장 위치를 만들지 못했습니다";
                videoOut=resolver.openOutputStream(videoUri);
                if(videoOut==null)return "저장 통로를 열지 못했습니다";
                videoName=name;
                return "";
            }catch(Exception e){return "저장 실패 · "+e.getMessage();}
        }
        @JavascriptInterface public void saveVideoChunk(String base64){
            try{if(videoOut!=null)videoOut.write(android.util.Base64.decode(base64,android.util.Base64.DEFAULT));}
            catch(Exception e){android.util.Log.w("MaMaDiag","saveVideoChunk 쓰기 실패",e);}
        }
        @JavascriptInterface public String saveVideoEnd(){
            try{
                if(videoOut!=null){videoOut.close();videoOut=null;}
                if(videoUri==null)return "저장 위치가 없습니다";
                var values=new android.content.ContentValues();
                values.put(android.provider.MediaStore.MediaColumns.IS_PENDING,0);
                getContentResolver().update(videoUri,values,null,null);
                videoUri=null;
                Listen.logEvent("영상 저장 완료 · Movies/MaMa-AI/"+videoName);
                return "Movies/MaMa-AI/"+videoName;
            }catch(Exception e){return "저장 실패 · "+e.getMessage();}
        }
        @JavascriptInterface public String saveVideo(String name,String mime,String base64){
            try{
                byte[] bytes=android.util.Base64.decode(base64,android.util.Base64.DEFAULT);
                var resolver=getContentResolver();
                var videos=android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
                var values=new android.content.ContentValues();
                values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME,name);
                values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE,mime);
                values.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,android.os.Environment.DIRECTORY_MOVIES+"/MaMa-AI");
                values.put(android.provider.MediaStore.MediaColumns.IS_PENDING,1);
                android.net.Uri item=resolver.insert(videos,values);
                if(item==null)return "저장 위치를 만들지 못했습니다";
                try(var stream=resolver.openOutputStream(item)){
                    if(stream==null)return "저장 통로를 열지 못했습니다";
                    stream.write(bytes);
                }
                values.clear();
                values.put(android.provider.MediaStore.MediaColumns.IS_PENDING,0);
                resolver.update(item,values,null,null);
                Listen.logEvent("영상 저장 완료 · Movies/MaMa-AI/"+name);
                return "Movies/MaMa-AI/"+name;
            }catch(Exception e){return "저장 실패 · "+e.getMessage();}
        }
        @JavascriptInterface public void post(String raw){
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                try{dispatch(new JSONObject(raw));}
                catch(JSONException|RuntimeException e){status.setText("입력과 앱 권한을 확인하세요.");}
            });
        }
    }

    private void dispatch(JSONObject data)throws JSONException{
        switch(data.getString("action")){
            case "test" -> test(data);
            case "pairedAudio" -> {
                if(!Listen.active()){
                    getPreferences(0).edit().putBoolean("pairedAudio",data.optBoolean("enabled",true)).apply();
                    changed();
                }
            }
            case "musicMode" -> {
                int mode=data.optInt("mode",-1);
                if(mode>=0&&mode<=2&&!Listen.active())getPreferences(0).edit().putInt("musicMode",mode).apply();
                changed();
            }
            case "appAlias" -> Commands.chooseAlias(this,data.optString("name"));
            case "contacts" -> requestPermissions(new String[]{READ_CONTACTS},31);
            case "calling" -> requestPermissions(new String[]{CALL_PHONE},32);
            case "ask" -> ask(data.getString("text"));
            case "provider","local","alias","localAlias" -> {
                if(Listen.active()||testing){status.setText("먼저 음성 또는 시험을 종료하세요.");changed();return;}
                if(data.has("provider")){
                    int id=data.getInt("provider");if(id<1||id>3)return;
                    select(id);changed();
                }else if(data.has("alias")){
                    String name=data.getString("alias");
                    if(!name.matches("[가-힣]{1,12}")){status.setText("한글 1~12자로 입력하세요.");return;}
                    alias=name;getPreferences(0).edit().putString("name",alias).apply();changed();
                }else if(data.has("localAlias")){
                    String name=data.getString("localAlias");
                    if(!name.matches("[가-힣]{1,12}")){status.setText("한글 1~12자로 입력하세요.");return;}
                    localAlias=name;getPreferences(0).edit().putString("localName",localAlias).apply();changed();
                }else{
                    local=data.getBoolean("on");getPreferences(0).edit().putBoolean("local",local).apply();publish();
                }
            }
            case "login" -> Commands.open(this,new Intent(Intent.ACTION_VIEW,Uri.parse("https://muse.ai/")));
            case "guide" -> Commands.open(this,new Intent(Intent.ACTION_VIEW,Uri.parse(provider==1?"https://aistudio.google.com/apikey":provider==2?"https://platform.openai.com/api-keys":"https://dev.meta.ai/")));
            case "frame" -> Realtime.frame(data.getString("token"),data.getString("data"));
            case "log" -> Listen.logEvent(data.optString("text"));
            case "live","auto","once","voice" -> requestVoice(data);
            case "stop","clear" -> {
                stopSpeaking();Listen.stopReading();
                if(Listen.active()){Listen.state="음성 종료 중";Listen.voiceEvent("음성 종료 요청");}
                switchId++;switching="";
                stopService(new Intent(this,Listen.class));
                if(data.getString("action").equals("clear")){
                    if(testing){status.setText("시험 완료 후 삭제하세요.");return;}
                    getPreferences(0).edit().remove("key."+provider).remove("model."+provider).remove("live."+provider).apply();
                    select(provider);changed();
                }
            }
            case "speak" -> speak(data.optString("text"),data.optString("lang"));
            case "speakStop" -> {stopSpeaking();Listen.stopReading();android.util.Log.i("MaMaDiag","읽기 중지 · 사용자 요청");}
            case "micCheck", "speakerCheck" -> {
                if(audioTesting||Listen.active()||testing)return;
                if(checkSelfPermission(RECORD_AUDIO)!=0||checkSelfPermission(BLUETOOTH_CONNECT)!=0){requestMissing();return;}
                boolean input=data.optBoolean("input",false);
                int outId=device,inId=micDevice;
                audioTesting=true;audioProbe.cancel=false;audioResult="장치 연결 중";publish();
                new Thread(()->{
                    String message=audioProbe.run(getSystemService(AudioManager.class),outId,inId,input,s->updates.post(()->{audioResult=s;publish();}));
                    updates.post(()->{audioTesting=false;audioResult=message;refresh();});
                },"AudioProbe").start();
            }
            case "route" -> {
                if(!audioTesting){
                    boolean restart=Listen.active(),autoWake=Listen.automatic;
                    audioResult="";
                    var audio=getSystemService(AudioManager.class);
                    if(data.has("device")&&data.getInt("device")>=0){
                        int requested=data.getInt("device");
                        userRoute=requested;device=requested;
                        for(AudioDeviceInfo d:audio.getAvailableCommunicationDevices())if(d.getId()==requested){userRouteKey=deviceKey(d);break;}
                        // A2DP로만 붙은 이어폰은 통화 후보 목록에 없다. 출력 장치 목록에서도 찾아 저장한다.
                        if(userRouteKey.isEmpty())for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS))if(d.getId()==requested){userRouteKey=deviceKey(d);break;}
                    }
                    if(data.has("mic")&&data.getInt("mic")>=0){
                        int reqMic=data.getInt("mic");
                        micDevice=reqMic;
                        for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_INPUTS))if(d.getId()==reqMic){userMicKey=deviceKey(d);break;}
                    }
                    if(data.has("backup")){
                        backup=data.getInt("backup");backupKey="";
                        for(AudioDeviceInfo d:audio.getAvailableCommunicationDevices())if(d.getId()==backup)backupKey=deviceKey(d);
                        getPreferences(0).edit().putString("backupKey",backupKey).apply();
                    }
                    refresh();
                    if(restart){
                        int ticket=++switchId;switching="음성 전환 중";
                        stopService(new Intent(this,Listen.class));
                        afterStop(ticket,60,()->start(autoWake,lastOnce,lastCamera));
                    }
                }
            }
            case "cameraPermission" -> {
                if(checkSelfPermission(CAMERA)!=0)requestPermissions(new String[]{CAMERA},33);
                else refresh();
            }
            case "refresh" -> {showPermissions();batteries.retry();}
            case "battery" -> batteries.retry();
            case "permissions" -> Commands.open(this,new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
            case "mapAccess" -> Commands.open(this,new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
            case "bluetooth" -> Commands.open(this,new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));
            case "diagRun" -> {
                Listen.logEvent("진단 · 마이크 권한 "+(checkSelfPermission(RECORD_AUDIO)==0?"허용":"없음")+" · 카메라 권한 "+(checkSelfPermission(CAMERA)==0?"허용":"없음")+" · 주변 기기 권한 "+(checkSelfPermission(BLUETOOTH_CONNECT)==0?"허용":"없음"));
                Listen.logEvent("입력 선택 "+(micDevice>=0?"있음":"없음")+" · 출력 선택 "+(device>=0?"있음":"없음")+" · "+(Listen.streaming?"Live 전송 중":Listen.waitingWake?"호출 대기":Listen.active()?"음성 실행":"음성 꺼짐"));
            }
            case "diagCopy" -> {
                getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("MaMa-AI",diagnosticText()));
                android.widget.Toast.makeText(this,"진단 기록 복사 완료",0).show();
            }
            case "diagSave" -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE,"MaMa-diagnostics.txt"),8401);
            case "diagClear" -> new AlertDialog.Builder(this).setMessage("진단 기록만 삭제할까요?").setPositiveButton("삭제",(d,w)->Listen.clearJournal()).setNegativeButton("취소",null).show();
            case "downloads" -> Commands.open(this,new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
            case "update" -> requestUpdate();
            case "scan" -> probe.start();
            case "profiles" -> Notebook.profiles(this);
            case "shortcuts" -> shortcuts();
            case "writing" -> PhotoQuestion.writing(this);
            case "photo" -> PhotoQuestion.choose(this);
            case "selectPhoto","inspect" -> {
                photoPrompt=data.optString("prompt");
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("image/*"),photoPrompt.isEmpty()?52:51);
            }
            // 카메라로 바로 찍은 사진을 번역·질문한다. 결과는 대화 화면으로 돌아간다.
            case "photoAsk" -> PhotoQuestion.ask(this,data.optString("prompt"),data.optString("image"));
            // 문장 번역 입력칸의 마이크 버튼. 한 번 듣고 글자로 돌려준다.
            case "dictate" -> new Thread(()->{
                String text=AndroidSpeech.listen(this);
                js("if(typeof Phone!=='undefined'&&Phone.dictated)Phone.dictated("+JSONObject.quote(text==null?"":text)+","+JSONObject.quote(AndroidSpeech.lastError)+")");
            }).start();
            case "exit" -> moveTaskToBack(true);
        }
    }

    // 키·모델에 섞인 공백/줄바꿈/제로폭 문자를 제거한다. 그대로 두면 Gemini가 401을 돌려준다.
    private static String clean(String value){
        if(value==null)return "";
        return value.replaceAll("[\\s\\u200B-\\u200D\\uFEFF]","");
    }

    private void test(JSONObject data)throws JSONException{
        final int ticket=data.getInt("ticket"),id=data.getInt("provider");
        if(id!=provider)return;
        final boolean stream=data.optBoolean("liveTest"),enableLive=data.optBoolean("enableLive");
        final String target=stream?LIVE[id]:clean(data.getString("model")),entered=clean(data.getString("key"));
        final String secret=entered.isEmpty()&&id==provider?key:entered;
        if(testing||Listen.active()){tested(ticket,false,"진행 중인 시험이나 음성을 먼저 종료하세요.");return;}
        if((id<1||id>3)||!target.matches("[a-zA-Z0-9._-]+")||secret.isEmpty()){
            tested(ticket,false,"모델 ID와 API 키를 확인하세요.");return;
        }
        testing=true;
        android.util.Log.i("PhoneSetup","연결 시험 · 제공자 "+id+" · 모델 "+target+" · 키 "+(entered.isEmpty()?"저장된 키":"입력 키")+" "+secret.length()+"자 · 앞 "+secret.substring(0,Math.min(4,secret.length()))+"…");
        new Thread(()->{
            String result;boolean ok=false;
            try{
                if(stream){
                    liveTest=new Realtime(id==2,target);
                    result=liveTest.test(secret);
                    ok=result.equals("실시간 세션 연결 성공");
                }else{
                    String answer=testClient.ask(id,target,secret,"대한민국의 수도는 어디인가요? 한국어로 도시 이름만 답하세요.");
                    ok=answer.contains("서울")||answer.toLowerCase(Locale.ROOT).contains("seoul");
                    result=ok?"응답 확인 · 서울":answer.matches("연결 오류 [0-9]+")?answer:"서울 응답을 확인하지 못했습니다.";
                }
            }catch(Exception error){result="연결 실패 · 네트워크, 키와 모델을 확인하세요.";}
            if(!ok&&result.matches("연결 오류 [0-9]+")){
                android.util.Log.w("PhoneSetup",result);
                result+=switch(result.substring(result.lastIndexOf(' ')+1)){
                    case "400","401" -> " · API 키와 요청 설정을 확인하세요.";
                    case "403" -> " · 서비스 접근 거부. API 키 제한과 프로젝트 권한을 확인하세요.";
                    case "404" -> " · 모델 ID를 확인하세요.";
                    case "429" -> " · API 사용 한도 또는 요청 빈도를 확인하세요.";
                    default -> " · 서비스 상태를 확인하세요.";
                };
            }
            final String message=result;final boolean success=ok;
            runOnUiThread(()->{
                testing=false;liveTest=null;
                if(isDestroyed()||provider!=id)return;
                if(success&&!stream){
                    try{Keys.save(getPreferences(0),id,secret,target);}
                    catch(Exception e){tested(ticket,false,"응답 성공 · 암호화 저장 실패");return;}
                    key=secret;model=target;
                    if(enableLive&&id!=3)saveLive(true);
                    publish();
                }
                tested(ticket,success,success&&!stream?message+" · 키 저장됨":message);
            });
        }).start();
    }
    private void tested(int ticket,boolean ok,String result){
        js("Phone.tested("+ticket+","+ok+","+JSONObject.quote(result)+")");
    }

    private void requestUpdate(){
        if(!updateId.isEmpty())return;
        if(Listen.active()||testing){
            updateStatus="음성과 연결 시험을 먼저 중지하세요.";publish();return;
        }
        new AlertDialog.Builder(this).setTitle("연결된 PC에서 업데이트")
            .setMessage("PC의 현재 소스를 빌드하고 이 앱을 다시 시작합니다. 실행 중인 대화와 임시 API 키는 사라집니다.")
            .setNegativeButton("취소",null).setPositiveButton("업데이트",(dialog,which)->{
                updateId=UUID.randomUUID().toString().replace("-","");
                try{
                    java.nio.file.Files.write(new File(getFilesDir(),"pc-request").toPath(),updateId.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                    updateStarted=SystemClock.elapsedRealtime();
                    acknowledged=false;updateStatus="PC 응답을 기다리고 있습니다…";publish();
                    updates.postDelayed(this::pollUpdate,700);
                }catch(IOException e){finishUpdate("업데이트 요청을 저장하지 못했습니다.");}
            }).show();
    }
    private void finishUpdate(String message){
        try{java.nio.file.Files.write(new File(getFilesDir(),"pc-request").toPath(),new byte[0]);}
        catch(IOException ignored){}
        updateId="";updateStatus=message;publish();
    }
    private void pollUpdate(){
        File file=new File(getFilesDir(),"pc-status");
        if(file.length()>0&&file.length()<128){
            try{
                String reply=new String(java.nio.file.Files.readAllBytes(file.toPath()),java.nio.charset.StandardCharsets.US_ASCII).trim();
                if(reply.equals(updateId+" failed")){finishUpdate("업데이트 실패 · PC 설정에서 원인을 확인하세요.");return;}
                if(reply.equals(updateId+" building")||reply.equals(updateId+" installing")){
                    acknowledged=true;
                    updateStatus=reply.endsWith(" building")?"PC에서 빌드와 서명 확인 중…":"업데이트 설치 중…";
                    publish();
                }
            }catch(IOException ignored){}
        }
        if(SystemClock.elapsedRealtime()-updateStarted>(acknowledged?840000:12000)){
            finishUpdate(acknowledged?"시간 초과 · PC의 설치 상태를 확인하세요.":"PC 설정에서 업데이트 대기를 켜고 연결을 확인하세요.");return;
        }
        updates.postDelayed(this::pollUpdate,900);
    }

    private void ask(String q){
        // 호출 이름만 보냈으면 대화를 새로 시작하라는 뜻으로 받는다.
        if(alias!=null&&!alias.isEmpty()){
            String said=q.replace(" ","");
            if(said.equals(alias)||said.equals(alias+"야")||said.equals(alias+"아"))q="안녕, 짧게 인사해 줘.";
        }
        String requested=Commands.appRequest(q);
        if(requested!=null){
            new Thread(()->{
                try{answer(PhoneTools.openApp(this,requested,"",()->!isDestroyed()));}
                catch(Exception e){answer("앱을 실행하지 못했습니다. 기기 탭에서 앱 별칭을 등록하세요.");}
            }).start();
            return;
        }
        final String ask=q;
        String local=Notebook.command(this,ask);
        if(local!=null){answer(local);return;}
        if(key.isEmpty()){answer("설정에서 AI 키를 연결하세요.");return;}
        int id=provider;String token=key,target=model;
        new Thread(()->{
            try{answer(textClient.ask(id,target,token,ask));}
            catch(Exception e){answer("연결 실패 · 키와 모델을 확인하세요.");}
        }).start();
    }
    void answer(String text){runOnUiThread(()->js("Phone.answer("+JSONObject.quote(text)+")"));}
    // 사진 번역·글 답변을 소리로도 읽어 준다. Live 세션과 무관하게 동작하도록 Main이 직접 TTS를 가진다.
    private TextToSpeech speech;
    private volatile boolean speechReady;
    private int readGeneration;
    void speak(String text){speak(text,"");}
    void speak(String text,String lang){
        if(text==null)return;
        String raw=text.trim();if(raw.isEmpty())return;
        final String out=raw.length()>1000?raw.substring(0,1000):raw;
        final Locale targetLocale=(lang!=null&&!lang.trim().isEmpty())?Locale.forLanguageTag(lang.trim()):Locale.KOREAN;
        runOnUiThread(()->{
            if(isDestroyed()||isFinishing())return;
            int generation=++readGeneration;
            if(speech==null){
                speech=new TextToSpeech(this,status->{
                    speechReady=status==TextToSpeech.SUCCESS;
                    if(generation==readGeneration&&speechReady&&speech!=null&&!isDestroyed()&&!isFinishing()){
                        speech.setLanguage(targetLocale);talkListener();speech.speak(out,TextToSpeech.QUEUE_FLUSH,null,"reply");
                    }
                });
                return;
            }
            if(!speechReady)return;
            speech.setLanguage(targetLocale);
            talkListener();
            speech.speak(out,TextToSpeech.QUEUE_FLUSH,null,"reply");
        });
    }
    /** 읽기 시작·종료를 대화창 버튼(말하기·음성 시작 ↔ 음성 중지)에 알린다. */
    private void talkListener(){
        if(speech==null)return;
        speech.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener(){
            public void onStart(String id){speaking(true);}
            public void onDone(String id){speaking(false);}
            public void onError(String id){speaking(false);}
        });
    }
    void speaking(boolean on){runOnUiThread(()->js("typeof Phone!=='undefined'&&Phone.speaking&&Phone.speaking("+on+")"));}
    static void speakingUi(boolean on){Main m=ui==null?null:ui.get();if(m!=null)m.speaking(on);}
    void stopSpeaking(){runOnUiThread(()->{readGeneration++;if(speech!=null&&speechReady)speech.stop();speaking(false);});}
    // 음성 대화의 질문과 답변도 대화 탭에 남긴다. Listen/Realtime 스레드에서 부른다.
    static volatile java.lang.ref.WeakReference<Main> ui;
    static void echo(String heard,String said){
        Main m=ui==null?null:ui.get();if(m==null)return;
        // android-ui.js의 Phone은 const라 window에 없다. typeof로 존재를 확인한다.
        m.runOnUiThread(()->m.js("if(typeof Phone!=='undefined'&&Phone.talk)Phone.talk("+JSONObject.quote(heard)+","+JSONObject.quote(said)+")"));
    }
    private void requestVoice(JSONObject data)throws JSONException{
        String action=data.getString("action");
        if(!switching.isEmpty())return;
        if(testing){status.setText("연결 시험이 끝나면 다시 눌러 주세요.");return;}
        boolean change=action.equals("live");
        boolean target=change?data.getBoolean("on"):live;
        boolean once=action.equals("once");
        // Gemini 음성(Live)이 꺼져 있거나 엔진을 로컬로 고르면 무조건 로컬로 동작한다.
        boolean stream=target&&!local&&!once&&!action.equals("auto")&&!(change&&Listen.automatic);
        boolean useLocal=!stream;
        if(!change&&!missingPermissions(false).isEmpty()){
            Listen.state="권한 필요 · "+missingPermissions(false);
            requestMissing();changed();return;
        }
        if((!useLocal||action.equals("auto")&&!local)&&key.isEmpty()){status.setText("설정에서 API 키를 먼저 연결하세요.");return;}
        if(change&&!Listen.active()){saveLive(target);return;}
        boolean auto=action.equals("auto")||(change&&Listen.automatic);
        boolean selected=glassesSelected(this);
        boolean camera=selected ? (provider==1||provider==2)&&getSharedPreferences("cameraSource",0).getBoolean("enabled",false)
            : provider==1&&stream&&data.optBoolean("camera");
        // 대시보드에서 동시통역을 누르면 첫 발화로 통역 모드를 켠다.
        lastQuestion=data.optString("question");
        lastInterpreter=data.optString("interpreter");
        lastInterpreterVoice=data.optString("voice");
        nextAuto=auto;nextLive=target;
        switching="음성 시작 확인 중";
        int ticket=++switchId;
        String info=useLocal?"기기에서만 처리합니다.":(auto?"호출어를 감지한 뒤":"지금부터")+
            (stream?" 실시간 대화 음성을":provider==1?" 질문 음성을":" 인식한 질문을")+" 전송합니다. 요금이 발생할 수 있습니다.";
        if(camera)info+=" 화면이 꺼져 있어도 시각 질문마다 선택한 카메라의 사진 한 장을 갤러리에 저장하고 "+(provider==2?"GPT":"Gemini")+"로 전송합니다. 추가 API 비용이 발생할 수 있습니다.";
        if(auto)info="호출어는 폰에서 감지합니다. 자동 대기는 알림이나 음성 종료 버튼으로 끌 때까지 계속됩니다.";
        if(auto&&camera)info+=" 사진 질문 시 촬영한 사진은 갤러리에 저장되고 AI로 전송됩니다.";
        if(!once&&provider!=3&&!key.isEmpty())info+=" 호출어로 Live를 시작하면 음성이 서버에 전송됩니다. 라이브 중지 후에는 로컬 호출 대기로 돌아갑니다.";
        if(Listen.active())info="현재 음성을 중지하고 새 모드로 전환합니다. "+info;
        new AlertDialog.Builder(this).setTitle(useLocal?"로컬 호출":Cloud.names[stream?provider+3:provider]).setMessage(info)
            .setPositiveButton(Listen.active()?"전환":"시작",(d,w)->{
                if(ticket!=switchId)return;
                switching="음성 전환 중";
                if(Listen.active())stopService(new Intent(this,Listen.class));
                afterStop(ticket,60,()->{
                    if(change)saveLive(target);
                    start(auto,once,camera);
                });
            }).setNegativeButton("취소",(d,w)->switching="").setOnCancelListener(d->switching="").show();
    }
    private void saveLive(boolean on){
        live=on&&provider!=3&&!key.isEmpty();
        if(live)local=false;
        getPreferences(0).edit().putBoolean("live."+provider,live).putBoolean("local",local).apply();
        publish();
    }
    private void afterStop(int ticket,int attempts,Runnable resume){
        if(ticket!=switchId)return;
        if(isDestroyed()||isFinishing()||Realtime.visible.get()!=this){switching="";return;}
        if(Listen.active()){
            if(attempts==0){switching="";status.setText("음성 종료 지연 · 다시 전환하세요.");return;}
            updates.postDelayed(()->afterStop(ticket,attempts-1,resume),100);
            return;
        }
        try{resume.run();}finally{switching="";}
    }
    private void start(boolean auto,boolean once,boolean camera){
        if(audioTesting){status.setText("장치 테스트 중입니다.");return;}
        lastCamera=camera;lastOnce=once;
        if(checkSelfPermission(RECORD_AUDIO)!=0||checkSelfPermission(BLUETOOTH_CONNECT)!=0||
                Build.VERSION.SDK_INT>=33&&checkSelfPermission(POST_NOTIFICATIONS)!=0){
            requestMissing();status.setText(Listen.state="설정에서 마이크, 주변 기기와 알림 권한을 확인하세요.");return;
        }
        refresh();
        if(device<0){status.setText(Listen.state="기기 탭에서 통화 장치를 선택하세요.");return;}
        boolean streaming=live&&!local&&!once&&!auto;
        if(!streaming&&backup==device){status.setText(Listen.state="예비 장치를 다르게 선택하세요.");return;}
        // Live가 꺼져 있으면 로컬(0)로 시작한다. 로컬에서 이름만 부르면 Live로 넘어간다.
        int mode=streaming?provider+3:0;
        Intent i=new Intent(this,Listen.class).putExtra("backup",backup).putExtra("device",device).putExtra("micDevice",micDevice)
            .putExtra("primaryKey",userRouteKey).putExtra("alternateKey",backupKey).putExtra("inputKey",userMicKey)
            .putExtra("pairedAudio",pairedAudio()).putExtra("musicMode",pairedAudio()?2:getPreferences(0).getInt("musicMode",1))
            .putExtra("auto",auto).putExtra("once",once).putExtra("camera",camera)
            .putExtra("alias",alias).putExtra("localAlias",localAlias).putExtra("provider",mode).putExtra("model",streaming?LIVE[provider]:model)
            .putExtra("visionModel",model)
            .putExtra("question",streaming?lastQuestion:"")
            .putExtra("interpreter",lastInterpreter)
            .putExtra("interpreterVoice",lastInterpreterVoice)
            // 로컬로 시작해도 이름만 부르면 Live로 넘어갈 수 있게 Live provider와 모델을 함께 넘긴다.
            // 토글이 꺼져 있어도 이름을 부르면 Live로 가야 하므로 key만 있으면 항상 넘긴다.
            .putExtra("live",provider!=3&&!key.isEmpty()?provider+3:0).putExtra("liveModel",LIVE[provider]);
        if(!Listen.reserve(key))return;
        Listen.automatic=auto;Listen.state="마이크 준비 중";
        try{startForegroundService(i);status.setText("시작 요청 · 알림을 확인하세요.");}
        catch(RuntimeException e){Listen.release();Listen.state="마이크 실행 불가";status.setText(Listen.state);}
    }
    EditText field(String label){
        EditText x=new EditText(this);x.setSingleLine();x.setHint(label);root.addView(x);return x;
    }
    void button(String label,Runnable action){
        Button b=new Button(this);b.setText(label);b.setOnClickListener(v->action.run());root.addView(b);
    }
    private void shortcuts(){
        ScrollView scroll=new ScrollView(this);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);scroll.addView(root);
        Commands.settings(this);
        new AlertDialog.Builder(this).setTitle("전화와 앱").setView(scroll).setNegativeButton("닫기",null).show();
    }
    private String diagnosticText(){return "MaMa-AI "+BuildConfig.VERSION_NAME+" · Android SDK "+Build.VERSION.SDK_INT+"\n"+String.join("\n",Listen.recentEvents());}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==8401){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null){
                String report=diagnosticText();
                new Thread(()->{
                    try(var out=getContentResolver().openOutputStream(data.getData(),"wt")){
                        out.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    }catch(Exception e){runOnUiThread(()->android.widget.Toast.makeText(this,"진단 파일 저장 실패",0).show());return;}
                    runOnUiThread(()->android.widget.Toast.makeText(this,"진단 파일 저장 완료",0).show());
                }).start();
            }
            return;
        }
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        if(request==52)PhotoQuestion.inspect(this,data.getData());
        if(request==51)PhotoQuestion.confirm(this,photoPrompt,data.getData());
    }
    @Override public void onBackPressed(){js("Phone.back()");}
    @Override protected void onDestroy(){
        unregisterReceiver(glassesPower);
        updates.removeCallbacksAndMessages(null);
        if(liveTest!=null)liveTest.stop();
        if(speech!=null){try{speech.stop();speech.shutdown();}catch(Exception ignored){}speech=null;speechReady=false;}
        batteries.close();probe.close();if(glasses!=null)glasses.close();new Thread(()->{photoClient.cancel();textClient.cancel();testClient.cancel();}).start();
        web.removeJavascriptInterface("MyAI");web.destroy();web=null;key="";
        super.onDestroy();
    }
}
