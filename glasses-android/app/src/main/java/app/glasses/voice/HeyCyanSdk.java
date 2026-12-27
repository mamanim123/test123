package app.glasses.voice;

import android.app.Application;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.oudmon.ble.base.bluetooth.BleAction;
import com.oudmon.ble.base.bluetooth.BleBaseControl;
import com.oudmon.ble.base.bluetooth.BleOperateManager;
import com.oudmon.ble.base.bluetooth.DeviceManager;
import com.oudmon.ble.base.bluetooth.QCBluetoothCallbackCloneReceiver;
import com.oudmon.ble.base.communication.ILargeDataImageResponse;
import com.oudmon.ble.base.communication.ILargeDataResponse;
import com.oudmon.ble.base.communication.LargeDataHandler;
import com.oudmon.ble.base.communication.bigData.resp.GlassModelControlResponse;
import com.oudmon.ble.base.communication.bigData.resp.GlassesDeviceNotifyListener;
import com.oudmon.ble.base.communication.bigData.resp.GlassesDeviceNotifyRsp;
import com.oudmon.ble.base.communication.bigData.resp.PictureThumbnailsResponse;

/**
 * 안경 제조사 공식 SDK(glasses_sdk_20250723_v01.aar)를 그대로 쓴다.
 * 기존 앱(HeyCyan)과 같은 SDK·같은 호출 순서라 인증·핫스팟·촬영을 SDK 가 처리한다.
 * 제품 UUID·명령 바이트를 여기 적지 않는다 — SDK 안에 이미 들어 있다.
 */
final class HeyCyanSdk {
    interface Listener {
        void status(String text);
        void photo(String name);
    }

    private static final String TAG = "MaMaDiag";
    private static boolean started;
    private static volatile HeyCyanSdk active;
    private java.util.concurrent.CompletableFuture<String> request;
    private String deviceAddress;
    private GlassesVideo video;
    String address(){return deviceAddress;}
    // The verified GATT profile belongs to the live SDK session across screen changes.
    org.json.JSONObject videoProfile;
    interface MediaObserver { void notice(byte[] frame, boolean takingPhoto); }
    volatile MediaObserver mediaObserver;
    boolean occupied(){ return pending || video!=null; }
    void startVideo(GlassesVideo stream,byte[] command){
        if(!ready||active!=this){
            String reason="ready="+ready+", active="+(active==this);
            Listen.logEvent("안경 영상 명령 거부 · "+reason);
            stream.finish("안경 영상 명령 거부 · "+reason);
            return;
        }
        // 썸네일을 기다리는 중이어도 스트리밍을 막지 않는다 · 사진 대기는 취소한다.
        if(pending){
            cancelPhoto();
            Listen.logEvent("사진 대기 취소 후 스트리밍 시작");
        }
        video=stream;
        videoCommand(command);
    }
    /** 사진 대기(썸네일 무응답 포함)를 취소한다. 스트리밍 시작을 막지 않게 하려는 것. */
    private void cancelPhoto(){
        pending=false;
        photoAsked=false;
        photoTries=0;
        main.removeCallbacks(timeout);
        main.removeCallbacks(packetStall);
        main.removeCallbacks(shutterCheck);
        var future=request;
        request=null;
        if(future!=null)future.completeExceptionally(new IllegalStateException("안경 스트리밍 시작"));
    }
    void stopVideo(GlassesVideo stream,byte[] command){
        if(video!=stream)return;
        video=null;
        stopTries=0;
        stopSend(command);
    }
    /** 영상 중지 명령. 안경이 err≠0 으로 거부하면 300ms 뒤 한 번 더 보낸다. */
    private void stopSend(byte[] command){
        try{
            LargeDataHandler.getInstance().glassesControl(command.clone(),
                new ILargeDataResponse<GlassModelControlResponse>(){
                    @Override public void parseData(int type,GlassModelControlResponse rsp){
                        if(rsp==null)return;
                        Listen.logEvent("안경 영상 제어 응답 type="+rsp.getDataType()+" err="+rsp.getErrorCode()+(rsp.getErrorCode()!=0?" · 안경 응답 코드(동작 영향 없음)":""));
                        if(rsp.getErrorCode()!=0&&stopTries<1&&active==HeyCyanSdk.this&&video==null){
                            stopTries++;
                            Listen.logEvent("영상 중지 재전송 · "+stopTries+"회");
                            main.postDelayed(()->{if(active==HeyCyanSdk.this&&video==null)stopSend(command);},300);
                        }
                    }
                });
        }catch(Exception e){android.util.Log.w("MaMaDiag","HeyCyanSdk 실행 예외",e);}
    }
    void videoHeartbeat(GlassesVideo stream){
        if(video!=stream||!ready||active!=this)return;
        try{LargeDataHandler.getInstance().syncHeartBeat(4);}
        catch(RuntimeException e){Listen.logEvent("안경 영상 heartbeat 실패 · "+e.getClass().getSimpleName());}
    }
    void requestVideoIp(GlassesVideo stream,byte[] command){
        if(video!=stream||!ready||active!=this||command==null||command.length==0)return;
        try{
            LargeDataHandler.getInstance().glassesControl(command.clone(),new ILargeDataResponse<GlassModelControlResponse>(){
                @Override public void parseData(int type,GlassModelControlResponse rsp){
                    if(rsp!=null&&rsp.getErrorCode()!=0)Listen.logEvent("안경 영상 주소 조회 응답 err="+rsp.getErrorCode());
                }
            });
        }catch(RuntimeException e){Listen.logEvent("안경 영상 주소 조회 실패 · "+e.getClass().getSimpleName());}
    }
    private void videoCommand(byte[] command){
        try{
            LargeDataHandler.getInstance().glassesControl(command.clone(),
                new ILargeDataResponse<GlassModelControlResponse>(){
                    @Override public void parseData(int type,GlassModelControlResponse rsp){
                        if(rsp!=null)Listen.logEvent("안경 영상 제어 응답 type="+rsp.getDataType()+" err="+rsp.getErrorCode()+(rsp.getErrorCode()!=0?" · 안경 응답 코드(동작 영향 없음)":""));
                    }
                });
        }catch(Exception e){if(video!=null)video.finish("안경 영상 명령 실패");}
    }

    static boolean readyNow(){HeyCyanSdk sdk=active;return sdk!=null&&sdk.ready;}
    static boolean sendRawControl(byte[] command){
        HeyCyanSdk cur=active;
        if(cur==null||!cur.ready||command==null||command.length==0)return false;
        try{
            GlassesCustom.recordBle("TX sdk",command);
            LargeDataHandler.getInstance().glassesControl(command.clone(),new ILargeDataResponse<GlassModelControlResponse>(){
                @Override public void parseData(int type,GlassModelControlResponse rsp){
                    if(rsp!=null)GlassesCustom.recordText("TX 응답 · type="+rsp.getDataType()+" err="+rsp.getErrorCode());
                }
            });
            return true;
        }catch(RuntimeException e){
            GlassesCustom.recordText("TX 오류 · "+e.getClass().getSimpleName());
            return false;
        }
    }
    static boolean readVolume(){
        HeyCyanSdk cur=active;
        if(cur==null||!cur.ready)return false;
        try{
            LargeDataHandler.getInstance().getVolumeControl(new ILargeDataResponse<com.oudmon.ble.base.communication.bigData.resp.VolumeControlResponse>(){
                @Override public void parseData(int type,com.oudmon.ble.base.communication.bigData.resp.VolumeControlResponse r){
                    if(r==null)return;
                    try{
                        org.json.JSONObject v=new org.json.JSONObject()
                            .put("musicMin",r.getMinVolumeMusic()).put("musicMax",r.getMaxVolumeMusic()).put("music",r.getCurrVolumeMusic())
                            .put("callMin",r.getMinVolumeCall()).put("callMax",r.getMaxVolumeCall()).put("call",r.getCurrVolumeCall())
                            .put("sysMin",r.getMinVolumeSystem()).put("sysMax",r.getMaxVolumeSystem()).put("sys",r.getCurrVolumeSystem())
                            .put("type",r.getCurrVolumeType());
                        GlassesCustom.updateHw("volume",v);
                        String msg="볼륨 수신 · 음악="+r.getCurrVolumeMusic()+"/"+r.getMaxVolumeMusic()
                            +" 통화="+r.getCurrVolumeCall()+"/"+r.getMaxVolumeCall()
                            +" 시스템="+r.getCurrVolumeSystem()+"/"+r.getMaxVolumeSystem()
                            +" type="+r.getCurrVolumeType();
                        GlassesCustom.recordText(msg);
                        Listen.logEvent(msg);
                    }catch(org.json.JSONException e){android.util.Log.w("MaMaDiag","HeyCyanSdk JSON 파싱 실패",e);}
                }
            });
            GlassesCustom.recordText("TX 볼륨 조회 (bc 51)");
            return true;
        }catch(RuntimeException e){
            GlassesCustom.recordText("볼륨 조회 오류 · "+e.getClass().getSimpleName());
            return false;
        }
    }
    static boolean setVolume(int music,int call,int system){
        HeyCyanSdk cur=active;
        if(cur==null||!cur.ready)return false;
        try{
            org.json.JSONObject prev=GlassesCustom.hw().optJSONObject("volume");
            int mMin=prev!=null?prev.optInt("musicMin",0):0, mMax=prev!=null?prev.optInt("musicMax",16):16;
            int cMin=prev!=null?prev.optInt("callMin",0):0, cMax=prev!=null?prev.optInt("callMax",16):16;
            int sMin=prev!=null?prev.optInt("sysMin",0):0, sMax=prev!=null?prev.optInt("sysMax",16):16;
            int vType=prev!=null?prev.optInt("type",2):2;
            int m=Math.max(mMin,Math.min(mMax,music)), c=Math.max(cMin,Math.min(cMax,call)), s=Math.max(sMin,Math.min(sMax,system));
            LargeDataHandler.getInstance().setVolumeControl(mMin,mMax,m,cMin,cMax,c,sMin,sMax,s,vType);
            String msg="TX 볼륨 설정 · 음악="+m+" 통화="+c+" 시스템="+s+" type="+vType;
            GlassesCustom.recordText(msg);
            Listen.logEvent(msg);
            new Handler(Looper.getMainLooper()).postDelayed(HeyCyanSdk::readVolume,400);
            return true;
        }catch(RuntimeException e){
            GlassesCustom.recordText("볼륨 설정 오류 · "+e.getClass().getSimpleName());
            return false;
        }
    }
    static boolean wearCheck(boolean write,boolean open){
        HeyCyanSdk cur=active;
        if(cur==null||!cur.ready)return false;
        try{
            LargeDataHandler.getInstance().wearCheck(write,open,new ILargeDataResponse<com.oudmon.ble.base.communication.bigData.resp.GlassesWearRsp>(){
                @Override public void parseData(int type,com.oudmon.ble.base.communication.bigData.resp.GlassesWearRsp r){
                    if(r==null)return;
                    GlassesCustom.updateHw("wear",r.isOpen());
                    String msg="착용 감지 수신 · "+(r.isOpen()?"켜짐":"꺼짐");
                    GlassesCustom.recordText(msg);
                    Listen.logEvent(msg);
                }
            });
            GlassesCustom.recordText("TX 착용 감지 "+(write?(open?"켜기":"끄기"):"조회")+" (bc 46)");
            return true;
        }catch(RuntimeException e){
            GlassesCustom.recordText("착용 감지 오류 · "+e.getClass().getSimpleName());
            return false;
        }
    }
    static boolean setSpeakSoundSwitch(boolean phone){
        HeyCyanSdk cur=active;
        if(cur==null||!cur.ready)return false;
        try{
            LargeDataHandler.getInstance().speakSoundSwitch(phone);
            String msg="TX 소리 스위치(speakSoundSwitch) · phone="+phone;
            GlassesCustom.recordText(msg);
            Listen.logEvent(msg);
            return true;
        }catch(RuntimeException e){
            GlassesCustom.recordText("소리 스위치 오류 · "+e.getClass().getSimpleName());
            return false;
        }
    }
    /** SDK 연결 중(준비 완료 전)인지 · 중복 정리·재연결을 막기 위한 것. */
    static boolean startingNow(){HeyCyanSdk sdk=active;return sdk!=null&&!sdk.ready&&sdk.openedAt>0&&android.os.SystemClock.elapsedRealtime()-sdk.openedAt<20000;}
    static java.util.concurrent.CompletableFuture<String> takeSelected() {
        var future = new java.util.concurrent.CompletableFuture<String>();
        new Handler(Looper.getMainLooper()).post(() -> {
            HeyCyanSdk sdk = active;
            if (sdk == null || !sdk.ready || sdk.pending || sdk.request != null) {
                future.completeExceptionally(new IllegalStateException(sdk != null && sdk.pending
                    ? "안경 사진 수신 중입니다" : "안경을 연결하고 기본 앱에서 연결을 확인하세요"));
                return;
            }
            sdk.request = future;
            sdk.capture();
        });
        return future;
    }
    private void failPhoto(String reason) {
        pending = false;
        detachThumb();
        main.removeCallbacks(shutterCheck);
        main.removeCallbacks(packetStall);
        main.removeCallbacks(settlePhoto);
        var future = request;
        request = null;
        if (future != null) future.completeExceptionally(new IllegalStateException(reason));
        say(reason);
    }

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Listener listener;
    private QCBluetoothCallbackCloneReceiver bleReceiver;
    private GlassesDeviceNotifyListener notifyListener;
    private boolean photoAsked;
    private int photoTries;
    private int photoResume;    // 끊긴 index 부터 이어받은 횟수
    private int shutterTries;   // 촬영 알림이 안 올 때 셔터를 다시 보낸 횟수
    private int photoPackets;   // 이번 시도에서 받은 BLE 패킷 수 · 진단용
    private int photoBytes;     // 지금까지 모인 바이트 수
    private int photoTotal;     // 0xFD 헤더의 total(전체 패킷 수)
    private int photoNext;      // 다음에 기대하는 index
    private long photoLastAt;   // 직전 패킷 도착 시각 · 도착 간격 로그용
    private final java.io.ByteArrayOutputStream photoBuf = new java.io.ByteArrayOutputStream();
    private ILargeDataResponse<PictureThumbnailsResponse> photoHandler;
    /** SDK 가 private 로 두는 패킷 요청 메서드 · 슬롯 -3 을 우리가 쓰면 자동 체인이 끊기므로 직접 부른다. */
    private static java.lang.reflect.Method thumbRequest;
    static {
        try {
            thumbRequest = LargeDataHandler.class.getDeclaredMethod("syncPictureThumbnails", int.class);
            thumbRequest.setAccessible(true);
        } catch (Throwable t) { thumbRequest = null; }
    }
    private int visionTries;
    private int stopTries;

    private HeyCyanSdk(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    /** 앱 시작 때 한 번만. 샘플 MyApplication.kt:36-51 과 같은 순서다. */
    static void init(Application app) {
        if (started) return;
        started = true;
        try {
            LargeDataHandler.getInstance();
            BleOperateManager.getInstance(app);
            BleOperateManager.getInstance().setApplication(app);
            BleOperateManager.getInstance().init();
            BleBaseControl.getInstance(app).setmContext(app);
            IntentFilter deviceFilter = BleAction.getDeviceIntentFilter();
            BroadcastReceiver deviceReceiver = new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    String action = i == null ? null : i.getAction();
                    if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(action)) {
                        int state = i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1);
                        if (state == BluetoothAdapter.STATE_ON) BleOperateManager.getInstance().setBluetoothTurnOff(true);
                        else if (state == BluetoothAdapter.STATE_OFF) BleOperateManager.getInstance().setBluetoothTurnOff(false);
                    }
                }
            };
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                app.registerReceiver(deviceReceiver, deviceFilter, Context.RECEIVER_EXPORTED);
            else app.registerReceiver(deviceReceiver, deviceFilter);
            Listen.logEvent("SDK 초기화 완료 · 안경 SDK 준비");
        } catch (Throwable t) {
            started = false;
            Listen.logEvent("SDK 초기화 실패 · " + t);
        }
    }

    /** SDK 연결을 시작한다. 인증·서비스 발견은 SDK 가 스스로 한다. */
    private byte[] vision;   // 비전 모드(품질) 명령 · protocols.json photo.previewTrigger
    private byte[] trigger;  // 셔터 명령 · protocols.json photo.trigger
    private volatile boolean ready;
    private volatile long openedAt;
    private volatile boolean pending;
    private final Runnable timeout = this::onTimeout;
    /** BLE 대용량(0xFD) 패킷이 600ms 이상 끊기면 유실로 판단한다 · 참고 구현(CyanBridge)과 같은 값. */
    private static final long PHOTO_STALL_MS = 1200;
    /** 재요청 전 무음 구간 · 안경 BLE 버퍼를 비우기 위한 것. */
    private static final long PHOTO_SILENT_MS = 800;
    /** 셔터를 보낸 뒤 이 시간 안에 촬영 알림(0x02)이 안 오면 셔터부터 다시 보낸다. */
    private static final long SHUTTER_WAIT_MS = 5000;
    /** 썸네일 응답을 기다리는 최대 시간 · 참고 구현(HEYCYAN_LIVE_PHOTO_REPAIR)과 같은 10초. */
    private static final long PHOTO_TIMEOUT_MS = 10000;
    /** 같은 사진을 다시 요청하는 최대 횟수 · 참고 구현은 2회 시도다. */
    private static final int PHOTO_MAX_TRIES = 1;
    /** 끊긴 index 부터 이어받는 최대 횟수 · 참고 구현(CyanBridge)의 RESUME_ATTEMPTS 4 와 같은 값. */
    private static final int PHOTO_RESUME_MAX = 4;
    /**
     * 썸네일 수신 상한 · 고정 10초(PHOTO_TIMEOUT_MS) 대신 패킷 수에 비례해 늘린다.
     * 안경은 한 index 를 중복 포함 4회(약 320ms 간격) 보내므로 20패킷이면 약 19초가 걸린다.
     * 참고 구현과 같은 식: 3000 + 600 × max(total, 40) = 27000ms.
     */
    private long photoCap() {
        return 3000L + 600L * Math.max(photoTotal, 40);
    }
    /** 촬영 알림 뒤 썸네일 요청까지 두는 안정화 시간 · 참고 구현 기본값 250ms. */
    private static final long PHOTO_SETTLE_MS = 250;
    private static int lastVideoCount = -1;
    private final Runnable shutterCheck = this::shutterRetry;
    /** 촬영 알림이 안 오면 비전 모드 + 셔터를 다시 보낸다. */
    private void shutterRetry() {
        if (!pending || photoAsked || active != HeyCyanSdk.this) return;
        if (shutterTries >= 2) return;
        shutterTries++;
        say("촬영 알림 없음 · 셔터 재시도 " + shutterTries + "회");
        main.postDelayed(shutterCheck, SHUTTER_WAIT_MS);
        if (vision != null && vision.length > 0) {
            visionTries = 0;
            sendVision();
            main.postDelayed(this::shutter, 250);
        } else shutter();
    }
    private final Runnable packetStall = () -> {
        if (!pending || !photoAsked) return;
        say("패킷 끊김 감지 · " + photoPackets + "패킷 / " + photoBytes + " bytes · " + PHOTO_STALL_MS + "ms 무응답");
        onTimeout();
    };
    private void onTimeout() {
        if (!pending) return;
        main.removeCallbacks(packetStall);
        // 썸네일 요청이 유실되는 경우가 있어(재연결 직후·스트리밍 경합) 다시 요청한다.
        // 재요청 전 800ms 무음 구간을 두어 안경 BLE 버퍼에 남은 꼬리 패킷을 비운다.
        if (photoAsked && photoTries < PHOTO_MAX_TRIES) {
            photoTries++;
            photoAsked = false;
            // 누적 버퍼·index 를 지우지 않는다 · 지우면 앞 패킷을 스스로 버려 꼬리만 남는다.
            say("썸네일 재요청 · " + photoTries + "회 · 누적 " + photoBytes + " bytes · 다음 index " + photoNext);
            main.removeCallbacks(timeout);
            main.postDelayed(timeout, photoCap());
            main.postDelayed(this::fetchPhoto, PHOTO_SILENT_MS);
            return;
        }
        // 끊긴 index 부터 이어받는다 · 참고 구현(CyanBridge)의 RESUME_ATTEMPTS 4 와 같은 방식.
        // 앞 패킷은 버리지 않고 누적을 유지한 채 다음 index 만 다시 요청한다.
        if (photoAsked && photoResume < PHOTO_RESUME_MAX) {
            photoResume++;
            photoAsked = false;
            say("썸네일 이어받기 · " + photoResume + "회 · 누적 " + photoBytes + " bytes · 다음 index " + photoNext);
            main.removeCallbacks(timeout);
            main.postDelayed(timeout, photoCap());
            main.postDelayed(this::fetchPhoto, PHOTO_SILENT_MS);
            return;
        }
        failPhoto("사진 수신 시간 초과 · 기본 앱 연결을 확인하세요");
    }
    static HeyCyanSdk connect(Context context, String address, byte[] vision, byte[] trigger, Listener listener) {
        if (!started) init((Application) context.getApplicationContext());
        if (!started) { listener.status("카메라 SDK 초기화 실패"); return null; }
        if (active != null) {
            Listen.logEvent("기존 SDK 세션 정리 후 재연결 · " + address);
            active.close();
        }
        HeyCyanSdk sdk = new HeyCyanSdk(context, listener);
        sdk.vision = vision;
        sdk.trigger = trigger;
        sdk.deviceAddress = address;
        active = sdk;
        sdk.open(address);
        return sdk;
    }

    static HeyCyanSdk active() { return active; }

    private void say(String text) {
        if (listener != null) main.post(() -> { if (active == this) listener.status(text); });
    }

    private void open(String address) {
        try {
            DeviceManager.getInstance().setDeviceAddress(address);
            DeviceManager.getInstance().setDeviceName("");
            BleOperateManager.getInstance().setNeedConnect(false);
            BleOperateManager.getInstance().setReConnectMac(address);
            registerReceivers();
            // say() 는 active 가드에 걸려 조용히 버려질 수 있다 · 연결 단계는 logcat 에 직접 남긴다.
            Listen.logEvent("SDK 연결 시작 · " + address);
            say("SDK 연결 시작");
            BleOperateManager.getInstance().connectDirectly(address);
            openedAt=android.os.SystemClock.elapsedRealtime();
            BleOperateManager.getInstance().setNeedConnect(false);
            main.postDelayed(()->{
                if(active==this&&!ready)disconnectOnce("안경 연결 시간 초과 · 전원을 켠 뒤 다시 연결하세요");
            },20000);
        } catch (Throwable t) {
            disconnectOnce("안경 연결 실패 · 전원을 확인하세요");
        }
    }

    private static long lastDisconnectNoticeAt=0L;

    private void disconnectOnce(String reason){
        if(Looper.myLooper()!=Looper.getMainLooper()){main.post(()->disconnectOnce(reason));return;}
        if(active!=this)return;
        boolean wasReady=ready;
        Context ctx=context;
        close();
        if(listener!=null)listener.status(reason);
        if(wasReady&&ctx!=null){
            long now=android.os.SystemClock.elapsedRealtime();
            if(lastDisconnectNoticeAt==0L||now-lastDisconnectNoticeAt>=30000L){
                lastDisconnectNoticeAt=now;
                Listen.announce(ctx,"안경 연결이 끊어졌습니다.");
            }
        }
    }

    private void registerReceivers() {
        if (bleReceiver == null) {
            bleReceiver = new QCBluetoothCallbackCloneReceiver() {
                @Override public void connectStatue(BluetoothDevice device, boolean connected) {
                    if(active!=HeyCyanSdk.this||device!=null&&!deviceAddress.equalsIgnoreCase(device.getAddress()))return;
                    if (connected) {
                        if (device != null && device.getName() != null) DeviceManager.getInstance().setDeviceName(device.getName());
                        say("SDK 블루투스 연결됨");
                    } else disconnectOnce("안경 연결 해제 · SDK Bluetooth 알림");
                }
                @Override public void onServiceDiscovered() {
                    if(active!=HeyCyanSdk.this||ready)return;
                    // 샘플 주석: 이 콜백 뒤에야 다른 명령을 내릴 수 있다.
                    LargeDataHandler.getInstance().initEnable();
                    BleOperateManager.getInstance().setReady(true);
                    listenNotify();
                    ready = true;
                    context.getSharedPreferences("cameraSource",0).edit().putString("address",deviceAddress).apply();
                    Listen.logEvent("SDK 준비 완료 · ready=true · " + deviceAddress);
                    say("안경 BLE 연결 준비됨 · 셔터를 눌러 카메라 응답 확인");
                }
                @Override public void bleStatus(int status, int newState) {
                    if(active!=HeyCyanSdk.this)return;
                    if(newState==android.bluetooth.BluetoothProfile.STATE_DISCONNECTED)
                        disconnectOnce("안경 연결 해제");
                    else Listen.logEvent("SDK 상태 " + status + " / " + newState);
                }
            };
            LocalBroadcastManager.getInstance(context).registerReceiver(bleReceiver, BleAction.getIntentFilter());
        }
    }

    /** 안경 알림을 받아 사진 이벤트(loadData[6]==0x02)면 썸네일을 요청한다. 샘플:786-810 그대로. */
    private void listenNotify() {
        if (notifyListener != null) return;
        notifyListener = new GlassesDeviceNotifyListener() {
            @Override public void parseData(int cmdType, GlassesDeviceNotifyRsp rsp) {
                byte[] data = rsp == null ? null : rsp.getLoadData();
                if (data == null || data.length < 7) {
                    if (data != null && data.length > 0) GlassesCustom.recordBle("RX cmd=" + cmdType, data);
                    Listen.logEvent("BLE 알림 수신 · cmd="+cmdType+" 길이="+(data==null?0:data.length)); return;
                }
                GlassesCustom.recordBle("RX cmd=" + cmdType, data);
                Listen.logEvent("BLE 알림 수신 · cmd="+cmdType+" 길이="+data.length+" kind=0x"+Integer.toHexString(data[6]&0xff));
                MediaObserver observer=mediaObserver;
                if(observer!=null){
                    byte[] copy=data.clone();
                    boolean taking=pending;
                    main.post(()->{
                        if(active==HeyCyanSdk.this && mediaObserver==observer)observer.notice(copy,taking);
                    });
                }
                if(video!=null)video.notifyFrame(data);
                int kind = data[6] & 0xff;
                if (kind == 0x05 && data.length > 8) {
                    say("안경 배터리 " + (data[7] & 0xff) + "%" + ((data[8] & 0xff) != 0 ? " 충전중" : ""));
                    Main.glassesBattery(address(), data[7] & 0xff);
                }
                else if (kind == 0x02) {
                    say("안경 촬영 알림 수신");
                    // 참고 구현: 촬영 알림 뒤 250ms 안정화 시간을 두고 썸네일을 요청한다.
                    main.removeCallbacks(settlePhoto);
                    main.postDelayed(settlePhoto, PHOTO_SETTLE_MS);
                }
                else if (kind == 0x01 && data.length >= 10) {
                    int videoCount = data[9] & 0xff;
                    boolean videoAdded = lastVideoCount >= 0 ? videoCount > lastVideoCount : videoCount > 0;
                    if (videoAdded) {
                        GlassesCustom.recordText("물리 버튼 2번 누르기 감지 (영상 " + Math.max(0, lastVideoCount) + "→" + videoCount + ")");
                        Listen.logEvent("물리 버튼 2번 누르기 감지 · 영상 " + Math.max(0, lastVideoCount) + "→" + videoCount);
                        main.post(Main::onGlassesDoublePress);
                    }
                    lastVideoCount = videoCount;
                }
            }
        };
        LargeDataHandler.getInstance().addOutDeviceListener(100, notifyListener);
        say("SDK 알림 리스너 등록");
    }

    /** 사진 촬영 — 샘플 btnCamera 와 같은 명령(0x02,0x01,0x01). */
    void capture() {
        if(video!=null){failPhoto("안경 스트리밍을 먼저 중지하세요");return;}
        if (!ready || active != this) { say("카메라 SDK 연결을 확인하세요"); return; }
        try {
            if (!BleOperateManager.getInstance().isConnected()) { failPhoto("안경이 연결되지 않았습니다"); return; }
            if (pending) { say("사진 수신 중"); return; }
            pending = true;
            main.removeCallbacks(timeout);
            main.removeCallbacks(packetStall);
            main.removeCallbacks(shutterCheck);
            main.postDelayed(timeout, PHOTO_TIMEOUT_MS);
            main.postDelayed(shutterCheck, SHUTTER_WAIT_MS);
            photoAsked = false;
            photoTries = 0;
            photoResume = 0;
            shutterTries = 0;
            photoPackets = 0;
            photoBytes = 0;
            photoTotal = 0;
            photoNext = 0;
            photoLastAt = 0;
            photoBuf.reset();
            detachThumb();
            // 공식 앱과 같은 순서: 비전 모드(품질) 먼저 → 250ms 뒤 셔터.
            if (vision != null && vision.length > 0) {
                visionTries = 0;
                sendVision();
                main.postDelayed(this::shutter, 250);
            } else shutter();
        } catch (Throwable t) {
            failPhoto("촬영 실패 · " + t);
        }
    }

    /** 비전 모드(품질) 명령. 안경이 err≠0 으로 거부하면 250ms 뒤 한 번 더 보낸다. */
    private void sendVision() {
        say("비전 모드 설정 전송");
        LargeDataHandler.getInstance().glassesControl(vision.clone(),
                new ILargeDataResponse<GlassModelControlResponse>() {
                    @Override public void parseData(int type, GlassModelControlResponse rsp) {
                        if (rsp == null) return;
                        say("비전 모드 응답 dataType=" + rsp.getDataType() + " err=" + rsp.getErrorCode()
                                + " work=" + rsp.getWorkTypeIng() + " 사진=" + rsp.getImageCount()
                                + (rsp.getErrorCode() != 0 ? " · 안경 응답 코드(촬영은 진행)" : ""));
                        if (rsp.getErrorCode() != 0 && visionTries < 1) {
                            visionTries++;
                            say("비전 모드 재전송 · " + visionTries + "회");
                            main.postDelayed(() -> { if (pending && active == HeyCyanSdk.this) sendVision(); }, 250);
                        }
                    }
                });
    }

    /** 셔터 명령(0x02,0x01,0x01). 비전 모드 뒤 250ms 에 보낸다. */
    private void shutter() {
        if (!pending || active != this) return;
        say("셔터 명령 전송");
        LargeDataHandler.getInstance().glassesControl(trigger.clone(),
                new ILargeDataResponse<GlassModelControlResponse>() {
                    @Override public void parseData(int type, GlassModelControlResponse rsp) {
                        if (rsp == null) return;
                        say("촬영 응답 dataType=" + rsp.getDataType() + " err=" + rsp.getErrorCode()
                                + " work=" + rsp.getWorkTypeIng() + " 사진=" + rsp.getImageCount());
                        if (rsp.getDataType() == 0 && rsp.getErrorCode() == 1) {
                            failPhoto("안경이 촬영을 거부했습니다 · 기본 앱에서 연결 후 돌아오세요");
                            return;
                        }
                        if (rsp.getDataType() == 1 && rsp.getErrorCode() == 0) {
                            int work = rsp.getWorkTypeIng();
                            if (work == 1 || work == 6) say("안경 촬영 모드");
                        }
                    }
                });
    }

    private final Runnable settlePhoto = this::fetchPhoto;

    /**
     * 안경에 저장된 사진 썸네일을 받아 폰 갤러리 Pictures/MaMa-AI 에 넣는다.
     * SDK 헬퍼(getPictureThumbnails)는 0xFD 헤더의 index/total 을 버리고 last 만 남긴다.
     * 그래서 응답 슬롯(-3)을 우리 핸들러로 바꿔 끼워 raw subData 를 그대로 받고,
     * 패킷 하나 받을 때마다 검증한 뒤 다음 index 를 직접 요청한다(참고 구현과 같은 방식).
     */
    private void fetchPhoto() {
        if (!pending || photoAsked || active != this) return;
        photoAsked = true;
        main.removeCallbacks(shutterCheck);
        try {
            if (!attachThumb()) { failPhoto("사진 응답 슬롯(-3) 확보 실패 · 이미 사용 중"); return; }
            requestThumb(photoNext);
        } catch (Throwable t) {
            photoAsked = false;
            failPhoto("사진 요청 실패 · " + t);
        }
    }

    /** 0xFD 응답 슬롯(-3)을 우리 핸들러로 바꿔 끼운다 · SDK 자동 요청 체인을 끊기 위한 것. */
    private boolean attachThumb() {
        try {
            LargeDataHandler h = LargeDataHandler.getInstance();
            detachThumb();
            photoHandler = new ILargeDataResponse<PictureThumbnailsResponse>() {
                @Override public void parseData(int opcode, PictureThumbnailsResponse rsp) {
                    if ((opcode & 255) != 0xFD) return;
                    onThumbPacket(rsp == null ? null : rsp.getSubData());
                }
            };
            Object prev = h.getRespMap().put(-3, photoHandler);
            if (prev != null && prev != photoHandler) say("0xFD 슬롯 교체 · 이전 핸들러 " + prev.getClass().getSimpleName());
            return true;
        } catch (Throwable t) {
            photoHandler = null;
            say("0xFD 슬롯 부착 실패 · " + t);
            return false;
        }
    }

    private void detachThumb() {
        ILargeDataResponse<PictureThumbnailsResponse> h = photoHandler;
        photoHandler = null;
        if (h == null) return;
        try { LargeDataHandler.getInstance().getRespMap().remove(-3, h); } catch (Throwable t) {}
    }

    /** 다음 패킷 index 를 요청한다 · private syncPictureThumbnails(int) 리플렉션. */
    private void requestThumb(int index) {
        try {
            if (thumbRequest == null) { say("0xFD 요청 메서드 없음 · syncPictureThumbnails"); return; }
            thumbRequest.invoke(LargeDataHandler.getInstance(), index);
        } catch (Throwable t) {
            say("0xFD 요청 실패 · index=" + index + " · " + t);
        }
    }

    private static int u16(byte[] d, int off) {
        return (d[off] & 0xFF) | ((d[off + 1] & 0xFF) << 8);
    }

    /** raw 0xFD 패킷 처리 · 헤더 11B(index/total)를 로그로 남기고 순서를 검증한다. */
    private synchronized void onThumbPacket(byte[] sub) {
        if (!pending || active != HeyCyanSdk.this) return;
        if (sub == null || sub.length < 11) {
            say("0xFD 패킷 짧음 · " + (sub == null ? 0 : sub.length) + " bytes");
            return;
        }
        int total = u16(sub, 7);
        int index = u16(sub, 9);
        int payload = sub.length - 11;
        long now = android.os.SystemClock.elapsedRealtime();
        long gap = photoLastAt == 0 ? 0 : now - photoLastAt;
        photoLastAt = now;
        if (total == 0) {
            // total=0 은 "안경 사진 세션이 끊겼다"는 뜻 · 0부터 다시 시작한다(참고 구현과 같다).
            say("0xFD 세션 종료 · total=0 · index=" + index + " · 처음부터 다시 요청");
            photoTotal = 0;
            photoNext = 0;
            photoPackets = 0;
            photoBytes = 0;
            photoBuf.reset();
            main.removeCallbacks(packetStall);
            main.postDelayed(packetStall, PHOTO_STALL_MS);
            requestThumb(0);
            return;
        }
        if (index >= total) {
            say("0xFD 범위 이상 · index=" + index + " total=" + total);
            return;
        }
        if (photoTotal != 0 && total != photoTotal) say("0xFD total 변경 · " + photoTotal + " → " + total);
        boolean firstTotal = photoTotal == 0;
        photoTotal = total;
        if (firstTotal) {
            // 전체 패킷 수를 알게 됐으니 상한을 패킷 수에 비례해 늘린다(고정 10초는 20패킷에 모자라다).
            main.removeCallbacks(timeout);
            main.postDelayed(timeout, photoCap());
        }
        if (index != photoNext) say("0xFD 순서 어긋남 · 기대=" + photoNext + " 실제=" + index + " total=" + total);
        if (index > photoNext) {
            // 앞 패킷이 아직 안 왔다 · 버리지 않고 기다린다(끊김 타이머만 재장전).
            main.removeCallbacks(packetStall);
            main.postDelayed(packetStall, PHOTO_STALL_MS);
            return;
        }
        if (index < photoNext) {
            // 이미 받은 패킷 · 다음 index 요청은 앞 패킷에서 이미 보냈으므로 다시 보내지 않는다.
            // (여기서 또 요청하면 같은 index 가 두 번씩 도착해 흐름이 끊긴다)
            main.removeCallbacks(packetStall);
            main.postDelayed(packetStall, PHOTO_STALL_MS);
            return;
        }
        if (photoBuf.size() + payload > 8 * 1024 * 1024) {
            failPhoto("안경 사진 데이터 오류 · " + photoBuf.size() + " bytes");
            return;
        }
        photoBuf.write(sub, 11, payload);
        photoPackets++;
        photoBytes = photoBuf.size();
        photoNext = index + 1;
        say("0xFD 패킷 · index=" + index + "/" + total + " · payload=" + payload
                + " · 누적=" + photoBytes + " · +" + gap + "ms");
        main.removeCallbacks(packetStall);
        main.postDelayed(packetStall, PHOTO_STALL_MS);
        if (photoNext >= total) { completeThumb(); return; }
        requestThumb(photoNext);
    }

    /** 전체 패킷이 모였을 때 · JPEG 매직 바이트를 확인하고 저장한다. */
    private void completeThumb() {
        pending = false;
        detachThumb();
        main.removeCallbacks(packetStall);
        main.removeCallbacks(shutterCheck);
        byte[] data = photoBuf.toByteArray();
        android.graphics.BitmapFactory.Options dimensions = new android.graphics.BitmapFactory.Options();
        dimensions.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length, dimensions);
        boolean jpeg = isJpeg(data);
        say("썸네일 수신 · " + data.length + " bytes · " + photoPackets + "패킷 · " + photoNext + "/" + photoTotal
                + " · MIME " + dimensions.outMimeType + " · " + dimensions.outWidth + "x" + dimensions.outHeight
                + " · 앞 16B " + headerHex(data));
        if (!jpeg) {
            failPhoto("수신한 사진 형식 오류 · JPEG 아님 · " + data.length + " bytes · 앞 16B " + headerHex(data)
                    + " · 끝 4B " + tailHex(data));
            return;
        }
        String name = "MaMa-AI_glasses_" + System.currentTimeMillis() + ".jpg";
        try {
            savePhoto(name, data);
            var future = request;
            request = null;
            if (future != null) future.complete(android.util.Base64.encodeToString(data, android.util.Base64.NO_WRAP));
            say("사진 저장 완료 · Pictures/MaMa-AI/" + name + " (" + data.length + " bytes)");
            if (listener != null) main.post(() -> listener.photo(name));
        } catch (Exception e) {
            failPhoto("사진 저장 실패 · " + e);
            photoAsked = false;
        }
    }

    /** JPEG 매직 바이트(FF D8 FF) + 끝마커(FF D9) 확인 · 잘린 JPEG 도 걸러낸다. */
    private static boolean isJpeg(byte[] d) {
        if (d == null || d.length < 5) return false;
        if ((d[0] & 0xFF) != 0xFF || (d[1] & 0xFF) != 0xD8 || (d[2] & 0xFF) != 0xFF) return false;
        int n = d.length;
        return (d[n - 2] & 0xFF) == 0xFF && (d[n - 1] & 0xFF) == 0xD9;
    }

    /** 끝 4바이트를 16진수로 · JPEG 끝마커(FF D9) 확인용. */
    private static String tailHex(byte[] d) {
        if (d == null) return "null";
        StringBuilder b = new StringBuilder();
        for (int i = Math.max(0, d.length - 4); i < d.length; i++) b.append(String.format("%02X ", d[i] & 0xFF));
        return b.toString().trim();
    }

    /** 앞 16바이트를 16진수로 · 수신 형식을 로그로 확인하기 위한 것. */
    private static String headerHex(byte[] d) {
        if (d == null) return "null";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < Math.min(16, d.length); i++) b.append(String.format("%02X ", d[i] & 0xFF));
        return b.toString().trim();
    }

    private void savePhoto(String name, byte[] data) throws Exception {
        var resolver = context.getContentResolver();
        var values = new android.content.ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/MaMa-AI");
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        var item = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (item == null) throw new java.io.IOException("MediaStore insert 실패");
        try (java.io.OutputStream out = resolver.openOutputStream(item)) {
            if (out == null) throw new java.io.IOException("MediaStore 스트림 없음");
            out.write(data);
        }
        values.clear();
        values.put(MediaStore.MediaColumns.IS_PENDING, 0);
        resolver.update(item, values, null, null);
    }

    void close() {
        if(active!=this)return;
        active=null;
        main.removeCallbacksAndMessages(null);
        if(video!=null)video.finish("안경 연결 종료");
        if (request != null) failPhoto("안경 연결 종료");
        ready = false;
        openedAt = 0;
        pending = false;
        main.removeCallbacks(timeout);
        try { if (notifyListener != null) LargeDataHandler.getInstance().removeOutDeviceListener(100); } catch (Throwable ignored) {}
        notifyListener = null;
        try { if (bleReceiver != null) LocalBroadcastManager.getInstance(context).unregisterReceiver(bleReceiver); } catch (Throwable ignored) {}
        bleReceiver = null;
        try {
            BleOperateManager manager=BleOperateManager.getInstance();
            manager.setNeedConnect(false);
            manager.setReConnectMac("");
            manager.setReady(false);
            manager.disconnect();
        } catch (RuntimeException ignored) {}
    }
}
