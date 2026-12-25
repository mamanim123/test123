package app.glasses.voice;

import android.content.Intent;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/** Owned by the voice worker. Android can assign fresh port IDs after every reconnect. */
final class AudioRecovery {
    private static final ConcurrentHashMap<String,Long> lowUntil = new ConcurrentHashMap<>();
    static void battery(String address, boolean low) {
        if(address==null || address.isEmpty()) return;
        String key=address.toUpperCase(Locale.ROOT);
        if(low) lowUntil.put(key,SystemClock.elapsedRealtime()+1800000L);
        else lowUntil.remove(key);
    }

    private final String primary, backup, mic;
    final boolean paired;
    private final android.content.Context context;

    private static boolean car(android.content.Context context,String address) {
        if(!android.bluetooth.BluetoothAdapter.checkBluetoothAddress(address)) return false;
        try {
            var adapter=context.getSystemService(android.bluetooth.BluetoothManager.class).getAdapter();
            if(adapter==null) return false;
            var cls=adapter.getRemoteDevice(address).getBluetoothClass();
            return cls!=null && cls.getDeviceClass()==android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO;
        } catch(SecurityException ignored) { return false; }
    }

    static AudioPairs pair(android.content.Context context,AudioManager manager,int current,
                           java.util.Map<Integer,Long> retryAfter) {
        var prefs=context.getSharedPreferences("cameraSource",0);
        String saved=prefs.getString("address",""),label=prefs.getString("name","");
        var outputs=new ArrayList<AudioPairs.Port>();
        var inputs=new ArrayList<AudioPairs.Port>();
        long now=SystemClock.elapsedRealtime();
        int wireless=0;
        for(var d:manager.getAvailableCommunicationDevices()){
            boolean bt=Listen.bluetooth(d);
            // A2DP 로만 붙은 무선이어폰은 통화 후보 목록에 안 올라온다. 그래도 우선순위에 넣는다.
            boolean isWireless=bt || d.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                    || d.getType()==AudioDeviceInfo.TYPE_BLE_SPEAKER||d.getType()==AudioDeviceInfo.TYPE_BLE_BROADCAST;
            if(!isWireless && d.getType()!=AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) continue;
            if(isWireless) wireless++;
            String addr=d.getAddress(),name=d.getProductName().toString();
            if(retryAfter.getOrDefault(d.getId(),0L)>now) continue;
            if(isWireless && (lowUntil.getOrDefault(addr.toUpperCase(Locale.ROOT),0L)>now || car(context,addr))) continue;
            var kind=!isWireless ? AudioPairs.Kind.PHONE : AudioPairs.glasses(addr,name,saved,label)
                    ? AudioPairs.Kind.GLASSES : AudioPairs.Kind.HEADSET;
            outputs.add(new AudioPairs.Port(d.getId(),kind,addr,name));
        }
        for(var d:manager.getDevices(AudioManager.GET_DEVICES_INPUTS)){
            boolean bt=Listen.bluetooth(d);
            if(!bt && d.getType()!=AudioDeviceInfo.TYPE_BUILTIN_MIC) continue;
            inputs.add(new AudioPairs.Port(d.getId(),bt?AudioPairs.Kind.HEADSET:AudioPairs.Kind.PHONE,
                    d.getAddress(),d.getProductName().toString()));
        }
        var best=AudioPairs.best(outputs,inputs,current,wireless);
        if(best==null) best=AudioPairs.fallback(outputs,inputs,current);
        return best;
    }

    private int targetInput=-1;
    int inputId(){ return targetInput; }

    AudioDeviceInfo initial(AudioManager manager) {
        return choose(manager,-1,true);
    }

    private AudioDeviceInfo choose(AudioManager manager,int current,boolean immediate) {
        var pair=pair(context,manager,current,retryAfter);
        int wanted=pair==null?-1:pair.out.id;
        if(!immediate) wanted=stable.observe(wanted,current,SystemClock.elapsedRealtime());
        if(wanted<0) return null;
        for(var route:manager.getAvailableCommunicationDevices()) if(route.getId()==wanted){
            targetInput=pair.in.id;
            return route;
        }
        return null;
    }

    private final boolean fixedPhone;
    private final AudioChoice.Stable stable=new AudioChoice.Stable();
    private final java.util.Map<Integer,Long> retryAfter=new java.util.HashMap<>();
    private long nextCheck;

    AudioRecovery(android.content.Context host,AudioManager audio, Intent start) {
        context=host;
        paired=start.getBooleanExtra("pairedAudio",false);
        var routes=audio.getAvailableCommunicationDevices();
        String key=start.getStringExtra("primaryKey");
        fixedPhone=key!=null && key.startsWith(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER+"|");
        primary=remember(routes,key,start.getIntExtra("device",-1));
        backup=remember(routes,start.getStringExtra("alternateKey"),start.getIntExtra("backup",-1));
        mic=start.getStringExtra("inputKey");
    }

    private static String remember(List<AudioDeviceInfo> routes,String key,int id){
        if(key!=null && !key.isEmpty()) return key;
        for(var route:routes) if(route.getId()==id && Listen.bluetooth(route)) return Main.deviceKey(route);
        return "";
    }

    int selectedMic(AudioManager manager) {
        if(mic==null || mic.isEmpty()) return -1;
        return Main.findByKey(Arrays.asList(manager.getDevices(AudioManager.GET_DEVICES_INPUTS)),mic);
    }

    boolean wantsWireless() {
        return !fixedPhone && primary!=null && !primary.isEmpty();
    }

    AudioDeviceInfo preferredWireless(AudioManager manager) {
        if(!wantsWireless()) return null;
        var routes=manager.getAvailableCommunicationDevices();
        int p=Main.findByKey(routes,primary);
        if(p>=0) for(var r:routes) if(r.getId()==p && Listen.allowedOutput(r)) return r;
        int b=Main.findByKey(routes,backup);
        if(b>=0) for(var r:routes) if(r.getId()==b && Listen.allowedOutput(r)) return r;
        return null;
    }

    AudioDeviceInfo target(AudioManager manager,int current,boolean failed){
        long now=SystemClock.elapsedRealtime();
        if(!failed && now<nextCheck) return null;
        nextCheck=now+750;
        if(failed) retryAfter.put(current,now+8000);
        if(paired) return choose(manager,current,failed);
        var routes=manager.getAvailableCommunicationDevices();
        var wireless=new ArrayList<Integer>();
        int phone=-1;
        boolean usable=false;
        for(var route:routes){
            int id=route.getId();
            if(route.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) phone=id;
            if(!Listen.allowedOutput(route) || retryAfter.getOrDefault(id,0L)>now) continue;
            String address=route.getAddress();
            if(address!=null && lowUntil.getOrDefault(address.toUpperCase(Locale.ROOT),0L)>now) continue;
            if(id==current) usable=true;
            int type=route.getType();
            boolean isWireless=Listen.bluetooth(route)||type==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                    ||type==AudioDeviceInfo.TYPE_BLE_SPEAKER||type==AudioDeviceInfo.TYPE_BLE_BROADCAST;
            if(isWireless) wireless.add(id);
        }
        // 무선 기기를 선택한 상태에서 연결이 끊기면 폰 스피커로 자동 전환하지 않고 일시 중지한다(사용자 직접 선택).
        if(wantsWireless() && wireless.isEmpty()) return null;
        int wanted=AudioChoice.recover(wireless,phone,Main.findByKey(routes,primary),
                Main.findByKey(routes,backup),current,usable,fixedPhone && !failed);
        if(!failed) wanted=stable.observe(wanted,current,now);
        for(var route:routes) if(route.getId()==wanted) return route;
        return null;
    }
}
