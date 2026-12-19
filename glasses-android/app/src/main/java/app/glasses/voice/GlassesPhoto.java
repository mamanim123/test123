package app.glasses.voice;

import android.bluetooth.*;
import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.*;
import android.util.Log;
import android.util.Base64;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.nio.charset.StandardCharsets;

/** A single, bounded still-photo transaction. No file or previous frame fallback. */
@SuppressWarnings({"MissingPermission","deprecation"})
final class GlassesPhoto extends BluetoothGattCallback {
    private static final String TAG="GlassesPhoto";
    private static final UUID CCCD=UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private static final AtomicBoolean busy=new AtomicBoolean();
    private static final Map<String,String> known=new ConcurrentHashMap<>();
    private static final Set<String> probing=ConcurrentHashMap.newKeySet();
    private static final Map<String,Long> lastProbe=new ConcurrentHashMap<>();
    private final CompletableFuture<String> result=new CompletableFuture<>();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final boolean probe;
    private final JSONArray profiles;
    private BluetoothGattCharacteristic output,input;
    private JSONObject spec;
    private PhotoPackets packets;
    private boolean waiting, fetching;
    private String stage="연결";

    private GlassesPhoto(Context app,boolean probe)throws Exception{
        this.probe=probe;
        try(var stream=app.getAssets().open("devices/protocols.json")){
            profiles=new JSONArray(new java.io.BufferedReader(new java.io.InputStreamReader(stream,StandardCharsets.UTF_8)).lines().collect(java.util.stream.Collectors.joining()));
        }
    }
    static String selected(Context c){
        return c.getSharedPreferences("camera-source",0).getString("address","");
    }
    static void select(Context c,String address){
        if(!address.isEmpty()&&!BluetoothAdapter.checkBluetoothAddress(address))return;
        c.getSharedPreferences("camera-source",0).edit().putString("address",address).apply();
    }
    static String list(Context host,Runnable refresh){
        Context c=host.getApplicationContext();
        JSONArray out=new JSONArray();
        try{
            Set<String> seen=new HashSet<>();
            BluetoothAdapter adapter=c.getSystemService(BluetoothManager.class).getAdapter();
            for(AudioDeviceInfo dev:c.getSystemService(AudioManager.class).getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
                if(dev.getType()!=AudioDeviceInfo.TYPE_BLUETOOTH_SCO&&dev.getType()!=AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)continue;
                String address=dev.getAddress();
                if(!BluetoothAdapter.checkBluetoothAddress(address)||!seen.add(address))continue;
                BluetoothDevice device=adapter.getRemoteDevice(address);
                if(device.getBondState()!=BluetoothDevice.BOND_BONDED||device.getType()!=BluetoothDevice.DEVICE_TYPE_DUAL)continue;
                if(known.containsKey(address)){
                    out.put(new JSONObject().put("id","ble:"+address).put("label","안경 카메라 · "+device.getName()));
                }else if(SystemClock.elapsedRealtime()-lastProbe.getOrDefault(address,-30000L)>15000&&probing.add(address)){
                    lastProbe.put(address,SystemClock.elapsedRealtime());
                    new Thread(()->{
                        try{
                            String name=new GlassesPhoto(c,true).run(c,device);
                            known.put(address,name);
                            refresh.run();
                        }catch(Exception e){Log.i(TAG,"카메라 확인 실패 "+e.getMessage());}
                        finally{probing.remove(address);}
                    },"CameraProbe").start();
                }
            }
        }catch(Exception e){Log.w(TAG,"장치 목록 오류",e);}
        return out.toString();
    }
    static String take(Context c,String address)throws Exception{
        if(!busy.compareAndSet(false,true))throw new Exception("안경 촬영 중입니다");
        try{
            if(address.isEmpty()||!address.equals(selected(c)))throw new Exception("안경 선택을 확인하세요");
            BluetoothDevice d=c.getSystemService(BluetoothManager.class).getAdapter().getRemoteDevice(address);
            if(d.getBondState()!=BluetoothDevice.BOND_BONDED)throw new Exception("안경 등록을 확인하세요");
            return new GlassesPhoto(c,false).run(c,d);
        }finally{busy.set(false);}
    }
    private String run(Context c,BluetoothDevice device)throws Exception{
        BluetoothGatt g=device.connectGatt(c.getApplicationContext(),false,this,BluetoothDevice.TRANSPORT_LE, BluetoothDevice.PHY_LE_1M_MASK,handler);
        if(g==null)throw new Exception("안경 연결 실패");
        try{return result.get(probe?8:21,TimeUnit.SECONDS);}
        catch(TimeoutException e){throw new Exception("안경 "+stage+" 시간 초과");}
        catch(ExecutionException e){throw new Exception(e.getCause().getMessage());}
        finally{
            result.cancel(false);
            handler.removeCallbacksAndMessages(null);
            g.close();
        }
    }
    private void fail(String msg){
        if(result.completeExceptionally(new Exception(msg)))Log.w(TAG,msg);
    }
    @Override public void onConnectionStateChange(BluetoothGatt g,int status,int state){
        if(result.isDone())return;
        if(status!=0||state!=BluetoothProfile.STATE_CONNECTED||!g.discoverServices())fail("안경 연결 실패 "+status);
    }
    @Override public void onServicesDiscovered(BluetoothGatt g,int status){
        if(result.isDone())return;
        try{
            if(status!=0){fail("서비스 조회 실패");return;}
            for(int i=0;i<profiles.length();i++){
                JSONObject p=profiles.getJSONObject(i),info=p.optJSONObject("info");
                if(info==null||!info.has("snapshot"))continue;
                JSONArray services=p.getJSONArray("services");
                for(int j=0;j<services.length();j++){
                    BluetoothGattService s=g.getService(UUID.fromString(services.getString(j)));
                    if(s==null)continue;
                    output=s.getCharacteristic(UUID.fromString(info.getString("write")));
                    input=s.getCharacteristic(UUID.fromString(info.getString("notify")));
                    if(output==null||input==null)continue;
                    Log.i(TAG,"촬영 서비스 확인 "+p.getString("id"));
                    if(probe){result.complete(p.getString("id"));return;}
                    spec=info.getJSONObject("snapshot");
                    packets=new PhotoPackets(spec.getInt("magic"));
                    stage="알림 설정";
                    if(!g.requestMtu(247))subscribe(g);
                    return;
                }
            }
            fail("안경 카메라 미확인");
        }catch(Exception e){fail("촬영 설정 오류 "+e.getMessage());}
    }
    @Override public void onMtuChanged(BluetoothGatt g,int mtu,int status){
        if(!result.isDone()&&input!=null&&!subscribed)subscribe(g);
    }
    private boolean subscribed;
    private void subscribe(BluetoothGatt g){
        subscribed=true;
        BluetoothGattDescriptor d=input.getDescriptor(CCCD);
        if(d==null||!g.setCharacteristicNotification(input,true)||
           !d.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)||!g.writeDescriptor(d))fail("사진 알림 설정 실패");
    }
    @Override public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int status){
        if(result.isDone())return;
        if(status!=0){fail("안경 알림 거절 "+status);return;}
        control(g,"vision");
        handler.postDelayed(()->{
            if(result.isDone())return;
            stage="촬영 완료 대기";
            waiting=true;
            control(g,"shutter");
        },250);
    }
    private void control(BluetoothGatt g,String key){
        try{
            JSONArray a=spec.getJSONArray(key);
            byte[] data=new byte[a.length()];
            for(int i=0;i<data.length;i++)data[i]=(byte)a.getInt(i);
            send(g,spec.getInt("control"),data);
        }catch(Exception e){fail("촬영 요청 실패");}
    }
    private void send(BluetoothGatt g,int command,byte[] payload){
        if(result.isDone())return;
        output.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE);
        output.setValue(packets.packet(command,payload));
        if(!g.writeCharacteristic(output))fail("안경 명령 전송 실패");
    }
    @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic ch,int status){
        if(status!=0)fail("안경 명령 거절 "+status);
    }
    @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){
        onCharacteristicChanged(g,c,c.getValue());
    }
    @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] data){
        if(result.isDone()||packets==null||!c.getUuid().equals(input.getUuid()))return;
        try{packets.feed(data,b->receive(g,b));}catch(Exception e){fail("사진 수신 실패 · "+e.getMessage());}
    }
    private void receive(BluetoothGatt g,byte[] b)throws Exception{
        int cmd=b[1]&255;
        Log.i(TAG,"응답 "+cmd+" 길이 "+b.length+" 단계 "+stage);
        if(waiting&&cmd==spec.getInt("report")&&b.length>6&&(b[6]&255)==spec.getInt("ready")){
            waiting=false;
            fetching=true;
            stage="사진 수신";
        }else if(fetching&&cmd==spec.getInt("fetch")){
            byte[] jpeg=packets.append(b);
            if(jpeg!=null){
                android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();
                bounds.inJustDecodeBounds=true;
                android.graphics.BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,bounds);
                if(bounds.outWidth<=0||bounds.outHeight<=0){fail("사진 디코딩 실패");return;}
                Log.i(TAG,"안경 JPEG 수신 "+bounds.outWidth+"x"+bounds.outHeight+" "+jpeg.length);
                result.complete(Base64.encodeToString(jpeg,Base64.NO_WRAP));
                return;
            }
        }else return;
        int page=packets.nextPage();
        send(g,spec.getInt("fetch"),new byte[]{(byte)spec.getInt("pagePrefix"),(byte)page,(byte)(page>>8)});
    }
}
