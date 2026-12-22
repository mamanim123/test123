package app.glasses.voice;

import android.bluetooth.*;
import android.content.*;
import android.os.*;
import java.util.*;

// Only monitor addresses supplied by the current Bluetooth audio routes.
final class BatteryMonitor extends BroadcastReceiver {
    private static final UUID SERVICE=UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb");
    private static final UUID LEVEL=UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb");
    private static final String REPORT="android.bluetooth.device.action.BATTERY_LEVEL_CHANGED";
    private final Main host;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Map<String,Long> measured=new HashMap<>();
    private final Map<String,Integer> levels=new HashMap<>();
    private final Set<String> systemReports=new HashSet<>();
    private boolean registered;
    private final Map<Integer,BluetoothProfile> proxies=new HashMap<>();
    private BluetoothAdapter adapter;
    private final BluetoothProfile.ServiceListener profiles=new BluetoothProfile.ServiceListener(){
        public void onServiceConnected(int profile,BluetoothProfile proxy){
            if(!registered){adapter.closeProfileProxy(profile,proxy);return;}
            proxies.put(profile,proxy);
            if(watching)host.refresh();
        }
        public void onServiceDisconnected(int profile){proxies.remove(profile);if(watching)host.refresh();}
    };
    String address(String raw,int routeCount){
        String address=raw.toUpperCase(Locale.ROOT);
        if(valid(address))return address;
        BluetoothProfile headset=proxies.get(BluetoothProfile.HEADSET);
        if(routeCount==1&&headset!=null)try{
            List<BluetoothDevice> devices=headset.getConnectedDevices();
            if(devices.size()==1)return devices.get(0).getAddress();
        }catch(SecurityException ignored){}
        return "";
    }
    private boolean valid(String address){
        return BluetoothAdapter.checkBluetoothAddress(address)&&!address.equals("02:00:00:00:00:00")&&!address.equals("00:00:00:00:00:00");
    }
    void connectProfile(){
        if(adapter!=null||host.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)!=0)return;
        adapter=host.getSystemService(BluetoothManager.class).getAdapter();
        if(adapter==null)return;
        for(int id:new int[]{BluetoothProfile.HEADSET,BluetoothProfile.A2DP,BluetoothProfile.HEARING_AID,BluetoothProfile.LE_AUDIO}){
            if(id==BluetoothProfile.LE_AUDIO&&Build.VERSION.SDK_INT<33)continue;
            try{adapter.getProfileProxy(host,profiles,id);}catch(RuntimeException ignored){}
        }
    }
    // 붙어 있는데 오디오 프로파일(HFP/A2DP)이 빠진 기기는 앱이 직접 connect()를 건다.
    // 기기 이름·제품을 하드코딩하지 않는다: 본딩된 기기 중 오디오가 안 붙은 모든 기기가 대상이다.
    // 예전에는 getProfileProxy 조회만 해서, 블루투스 설정 화면을 열어야만 오디오가 붙었다.
    private final Map<String,Long> connectAsked=new HashMap<>();
    private final Map<String,Integer> connectTries=new HashMap<>();
    void audioConnect(Map<String,BluetoothDevice> connected){
        audioConnect(connected,null);
    }
    // preferred: 사용자가 스피커/마이크로 직접 고른 기기 주소(있으면 먼저 요청한다).
    void audioConnect(Map<String,BluetoothDevice> connected,Set<String> preferred){
        if(adapter==null||host.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)!=0)return;
        Set<String> headsetNow=new HashSet<>(),a2dpNow=new HashSet<>();
        try{
            BluetoothManager manager=host.getSystemService(BluetoothManager.class);
            for(BluetoothDevice d:manager.getConnectedDevices(BluetoothProfile.HEADSET))headsetNow.add(d.getAddress());
            for(BluetoothDevice d:manager.getConnectedDevices(BluetoothProfile.A2DP))a2dpNow.add(d.getAddress());
        }catch(RuntimeException ignored){}
        // Android 는 HFP(통화) 연결을 한 번에 1대만 유지한다. 삼성 HeadsetService 는 자리가 차면
        // "Reach to max size, disconnect" 로 기존 연결을 끊는다. 그래서 통화 연결은 한 번에 1대에만 건다.
        // 1순위: 사용자가 고른 기기, 2순위: 통화가 비어 있을 때 오디오가 전혀 안 붙은 기기 1대.
        String hfpWant=null;
        if(preferred!=null)for(String a:preferred){
            if(a==null||a.length()!=17||headsetNow.contains(a))continue;
            hfpWant=a;break;
        }
        if(hfpWant==null&&headsetNow.isEmpty()){
            try{
                for(BluetoothDevice device:adapter.getBondedDevices()){
                    String a=device.getAddress();
                    if(!headsetNow.contains(a)&&!a2dpNow.contains(a)){hfpWant=a;break;}
                }
            }catch(RuntimeException ignored){}
        }
        long now=SystemClock.elapsedRealtime();
        try{
            for(BluetoothDevice device:adapter.getBondedDevices()){
                String address=device.getAddress();
                boolean needHeadset=!headsetNow.contains(address)&&address.equals(hfpWant);
                boolean needA2dp=!a2dpNow.contains(address);
                if(!needHeadset&&!needA2dp){connectTries.remove(address);connectAsked.remove(address);continue;}
                // 한 번 실패할수록 간격을 늘려서(20초→40초→…→최대 5분) 연결이 겹치지 않게 한다.
                int tries=connectTries.getOrDefault(address,0);
                long wait=Math.min(300000L,20000L<<Math.min(tries,4));
                if(now-connectAsked.getOrDefault(address,-600000L)<wait)continue;
                connectAsked.put(address,now);
                connectTries.put(address,tries+1);
                String name=device.getName()==null?address:device.getName();
                if(needHeadset){
                    if(ask(proxies.get(BluetoothProfile.HEADSET),device,"통화"))android.util.Log.i("MaMaDiag","통화 오디오 연결 요청 · "+name);
                    else android.util.Log.i("MaMaDiag","통화 오디오 연결 거부 · "+name);
                }
                if(needA2dp){
                    if(ask(proxies.get(BluetoothProfile.A2DP),device,"미디어"))android.util.Log.i("MaMaDiag","미디어 오디오 연결 요청 · "+name);
                    else android.util.Log.i("MaMaDiag","미디어 오디오 연결 거부 · "+name);
                }
            }
        }catch(RuntimeException ignored){}
    }
    // BluetoothHeadset.connect / BluetoothA2dp.connect 는 공개 API가 아니라 숨김 메서드다.
    private static boolean ask(BluetoothProfile proxy,BluetoothDevice device,String tag){
        if(proxy==null){android.util.Log.i("MaMaDiag","오디오 프로파일 없음 · "+tag);return false;}
        try{
            java.lang.reflect.Method m=proxy.getClass().getMethod("connect",BluetoothDevice.class);
            Object r=m.invoke(proxy,device);
            return !(r instanceof Boolean)||(Boolean)r;
        }catch(Throwable t){
            android.util.Log.i("MaMaDiag","오디오 연결 요청 실패 · "+tag+" · "+t);
            return false;
        }
    }
    Map<String,BluetoothDevice> connected(Map<String,Set<String>> roles){
        Map<String,BluetoothDevice> result=new LinkedHashMap<>();
        for(var entry:proxies.entrySet()){
            String role=switch(entry.getKey()){
                case BluetoothProfile.HEADSET -> "통화";
                case BluetoothProfile.A2DP -> "미디어";
                case BluetoothProfile.LE_AUDIO -> "LE 오디오";
                default -> "보청기";
            };
            try{for(BluetoothDevice device:entry.getValue().getConnectedDevices()){
                result.put(device.getAddress(),device);
                roles.computeIfAbsent(device.getAddress(),k->new LinkedHashSet<>()).add(role);
            }}catch(RuntimeException ignored){}
        }
        try{for(BluetoothDevice device:host.getSystemService(BluetoothManager.class).getConnectedDevices(BluetoothProfile.GATT)){
            result.put(device.getAddress(),device);
            roles.computeIfAbsent(device.getAddress(),k->new LinkedHashSet<>()).add("BLE");
        }}catch(RuntimeException ignored){}
        return result;
    }
    void retry(){
        attempted.clear();
        connectProfile();
        host.refresh();
    }
    // 잔량이 이 값 이하로 떨어지면 다른 출력 장치로 미리 넘긴다.
    static final int LOW=15;
    private final Set<String> lowWarned=new HashSet<>();
    /** 안경 SDK 가 알려준 잔량(전용 알림 0x05)을 저장한다. GATT 조회로는 안 잡히는 기기용. */
    void sdkReport(String address,int value){
        if(address==null||value<0||value>100)return;
        main.post(()->remember(address.toUpperCase(Locale.ROOT),value,false));
    }
    private void remember(String address,int value,boolean system){
        AudioRecovery.battery(address,value<=LOW);
        levels.put(address,value);measured.put(address,System.currentTimeMillis());
        if(system)systemReports.add(address);else systemReports.remove(address);
        if(watching){
            if(value<=LOW&&lowWarned.add(address)){
                final String a=address;final int v=value;
                main.post(()->host.lowBattery(a,v));
            }else if(value>LOW)lowWarned.remove(address);
            host.refresh();
        }
    }
    String detail(String address){
        if(!valid(address))return "기기 주소 미제공";
        if(levels.containsKey(address))return (systemReports.contains(address)?"Android":"BLE")+" "+
          new java.text.SimpleDateFormat("HH:mm",Locale.KOREA).format(new Date(measured.get(address)));
        return pending.containsKey(address)?"조회 중":"기기 잔량 정보 대기";
    }
    private final Map<String,BluetoothGatt> pending=new HashMap<>();
    private final Map<String,Long> attempted=new HashMap<>();
    private boolean watching;
    BatteryMonitor(Main host){this.host=host;}
    private final Runnable poll=new Runnable(){
        public void run(){if(watching){host.refresh();main.postDelayed(this,60000);}}
    };
    void start(){
        if(watching)return;
        watching=true;
        if(!registered){
            IntentFilter filter=new IntentFilter(REPORT);
            if(Build.VERSION.SDK_INT>=33)host.registerReceiver(this,filter,android.Manifest.permission.BLUETOOTH_CONNECT,main,Context.RECEIVER_EXPORTED);
            else host.registerReceiver(this,filter,android.Manifest.permission.BLUETOOTH_CONNECT,main);
            registered=true;
        }
        connectProfile();
        poll.run();
    }
    void stop(){
        watching=false;
        main.removeCallbacksAndMessages(null);
        for(String a:new HashSet<>(pending.keySet()))finish(a,pending.get(a),-1);
    }
    void close(){
        stop();
        if(registered)host.unregisterReceiver(this);
        registered=false;
        if(adapter!=null)for(var entry:new HashMap<>(proxies).entrySet())
            adapter.closeProfileProxy(entry.getKey(),entry.getValue());
        proxies.clear();
    }
    @Override public void onReceive(Context c,Intent intent){
        BluetoothDevice device=intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
        int value=intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL",-1);
        if(device==null||value<0||value>100)return;
        String address=device.getAddress();
        if(valid(address))remember(address,value,true);
    }
    void retain(Set<String> connected){
        for(String a:new HashSet<>(pending.keySet()))if(!connected.contains(a))finish(a,pending.get(a),-1);
        attempted.keySet().retainAll(connected);
        // A system report can arrive before Android publishes the audio route.
        measured.entrySet().removeIf(e->System.currentTimeMillis()-e.getValue()>1800000L);
        levels.keySet().retainAll(measured.keySet());systemReports.retainAll(measured.keySet());
    }
    Integer read(String address){
        if(!valid(address))return null;
        long age=System.currentTimeMillis()-measured.getOrDefault(address,0L);
        if(age<0||age>1800000)levels.remove(address);
        if(!watching||pending.containsKey(address))return levels.get(address);
        long now=SystemClock.elapsedRealtime();
        if(now-attempted.getOrDefault(address,-240000L)<240000)return levels.get(address);
        attempted.put(address,now);
        try{
            BluetoothDevice device=host.getSystemService(BluetoothManager.class).getAdapter().getRemoteDevice(address);
            if(device.getType()==BluetoothDevice.DEVICE_TYPE_CLASSIC)return levels.get(address);
            BluetoothGatt gatt=device.connectGatt(host,false,new BluetoothGattCallback(){
                @Override public void onConnectionStateChange(BluetoothGatt g,int status,int state){
                    main.post(()->{
                        if(pending.get(address)!=g)return;
                        try{if(status==0&&state==BluetoothProfile.STATE_CONNECTED&&g.discoverServices())return;}
                        catch(RuntimeException ignored){}
                        finish(address,g,-1);
                    });
                }
                @Override public void onServicesDiscovered(BluetoothGatt g,int status){
                    main.post(()->{
                        if(pending.get(address)!=g)return;
                        try{
                            BluetoothGattService s=g.getService(SERVICE);
                            BluetoothGattCharacteristic ch=s==null?null:s.getCharacteristic(LEVEL);
                            if(status==0&&ch!=null&&(ch.getProperties()&BluetoothGattCharacteristic.PROPERTY_READ)!=0&&g.readCharacteristic(ch))return;
                        }catch(RuntimeException ignored){}
                        finish(address,g,-1);
                    });
                }
                @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic ch,int status){
                    onCharacteristicRead(g,ch,ch.getValue(),status);
                }
                @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic ch,byte[] data,int status){
                    int value=status==0&&LEVEL.equals(ch.getUuid())&&data!=null&&data.length==1?data[0]&255:-1;
                    main.post(()->finish(address,g,value));
                }
            },BluetoothDevice.TRANSPORT_LE);
            if(gatt!=null){pending.put(address,gatt);main.postDelayed(()->finish(address,gatt,-1),10000);}
        }catch(RuntimeException ignored){}
        return levels.get(address);
    }
    private void finish(String address,BluetoothGatt g,int value){
        if(!pending.remove(address,g))return;
        try{g.close();}catch(RuntimeException ignored){}
        if(value>=0&&value<=100&&watching)remember(address,value,false);
        else if(watching&&attempted.containsKey(address))main.post(host::refresh);
    }
}
