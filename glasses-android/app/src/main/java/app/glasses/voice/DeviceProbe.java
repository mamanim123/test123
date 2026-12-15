package app.glasses.voice;

import android.app.AlertDialog;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.os.*;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import org.json.*;

/** 읽기 전용. 광고와 연결 후 발견한 서비스를 분리한다. */
final class DeviceProbe {
    final Main host;
    final Handler main=new Handler(Looper.getMainLooper());
    final Map<String,ScanResult> devices=new LinkedHashMap<>();
    final List<JSONObject> profiles=new ArrayList<>();
    BluetoothLeScanner scanner;
    BluetoothGatt connection;
    TextView output;
    ArrayAdapter<String> list;
    DeviceProbe(Main host){this.host=host;}

    void close(){
        main.removeCallbacksAndMessages(null);
        try{if(scanner!=null)scanner.stopScan(callback);}catch(RuntimeException ignored){}
        scanner=null;
        if(connection!=null){connection.close();connection=null;}
    }

    void start(){
        close();devices.clear();profiles.clear();
        if(host.checkSelfPermission(android.Manifest.permission.BLUETOOTH_SCAN)!=0||
            host.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)!=0){host.requestMissing();return;}
        try {
            for(String file:host.getAssets().list("devices")){
                try(var in=host.getAssets().open("devices/"+file)){
                    profiles.add(new JSONObject(new String(Notebook.read(in),StandardCharsets.UTF_8)));
                }
            }
            BluetoothAdapter adapter=host.getSystemService(BluetoothManager.class).getAdapter();
            scanner=adapter==null?null:adapter.getBluetoothLeScanner();
            if(scanner==null)throw new IllegalStateException();
            LinearLayout box=new LinearLayout(host);box.setOrientation(LinearLayout.VERTICAL);
            output=new TextView(host);output.setTextIsSelectable(true);
            output.setText("10초 동안 검색합니다. 내 기기를 누르면 서비스와 특성을 조회합니다.");
            ScrollView scroll=new ScrollView(host);scroll.addView(output);
            ListView choices=new ListView(host);
            list=new ArrayAdapter<>(host,android.R.layout.simple_list_item_1);
            choices.setAdapter(list);
            box.addView(choices,new LinearLayout.LayoutParams(-1,0,1));
            box.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            choices.setOnItemClickListener((parent,v,i,id)->inspect(new ArrayList<>(devices.values()).get(i)));
            AlertDialog dialog=new AlertDialog.Builder(host).setTitle("BLE 실측 · 읽기 전용")
                .setView(box).setNegativeButton("닫기",null).create();
            dialog.setOnDismissListener(d->close());dialog.show();
            dialog.getWindow().setLayout(-1,(int)(host.getResources().getDisplayMetrics().heightPixels*.8));
            scanner.startScan(callback);
            main.postDelayed(()->{close();output.setText("검색 종료 · "+devices.size()+"개 발견");},10000);
        }catch(Exception e){close();host.status.setText("블루투스, 권한과 프로필을 확인하세요.");}
    }

    final ScanCallback callback=new ScanCallback(){
        public void onScanFailed(int code){if(scanner!=null){close();output.setText("검색 실패 "+code);}}
        public void onScanResult(int type,ScanResult r){
            if(scanner==null||r.getScanRecord()==null)return;
            String address=r.getDevice().getAddress();
            ScanResult old=devices.get(address);
            if(old!=null&&old.getScanRecord().getServiceUuids()!=null&&r.getScanRecord().getServiceUuids()==null)return;
            devices.put(address,r);
            if(old==null)list.add(Objects.toString(r.getScanRecord().getDeviceName(),"이름 없음")+" · "+address);
        }
    };

    String identify(ScanRecord ad)throws JSONException{
        for(String field:new String[]{"serviceUuids","manufacturerId","namePattern"}){
            for(JSONObject row:profiles){
                if(!row.optString("adapter").equals("standard"))continue;
                JSONObject m=row.getJSONObject("match");boolean hit=false;
                if(field.equals("serviceUuids")&&ad.getServiceUuids()!=null){
                    JSONArray ids=m.getJSONArray(field);
                    for(int i=0;i<ids.length();i++)hit|=ad.getServiceUuids().contains(ParcelUuid.fromString(ids.getString(i)));
                }else if(field.equals("manufacturerId")&&!m.isNull(field)){
                    hit=ad.getManufacturerSpecificData(m.getInt(field))!=null;
                }else if(field.equals("namePattern")&&!m.optString(field).isEmpty()){
                    hit=Pattern.compile(m.getString(field),Pattern.CASE_INSENSITIVE).matcher(Objects.toString(ad.getDeviceName(),"")).find();
                }
                if(hit)return row.getString("label")+" 후보 · "+field;
            }
        }
        return "미등록 기기 · 표준 정보만";
    }

    void inspect(ScanResult result){
        close();
        try{
            ScanRecord ad=result.getScanRecord();
            StringBuilder text=new StringBuilder(identify(ad)+"\n카메라 미확인 · 칩과 센서는 별도 검증\n");
            text.append("신호 ").append(result.getRssi()).append(" dBm\n광고 서비스 ").append(Objects.toString(ad.getServiceUuids(),"없음"));
            var data=ad.getManufacturerSpecificData();
            for(int i=0;i<data.size();i++)text.append("\n광고 제조사 ID ").append(data.keyAt(i));
            output.setText(text+"\n연결 중…");
            connection=result.getDevice().connectGatt(host,false,new BluetoothGattCallback(){
                public void onConnectionStateChange(BluetoothGatt g,int status,int state){
                    main.post(()->{
                        if(g!=connection)return;
                        if(status==0&&state==BluetoothProfile.STATE_CONNECTED&&g.discoverServices())return;
                        output.setText(text+"\n연결 종료 · 상태 "+status);close();
                    });
                }
                public void onServicesDiscovered(BluetoothGatt g,int status){
                    main.post(()->{
                        if(g!=connection)return;
                        if(status!=BluetoothGatt.GATT_SUCCESS)text.append("\n조회 실패 ").append(status);
                        else for(BluetoothGattService s:g.getServices()){
                            text.append("\n\n서비스 ").append(s.getUuid());
                            for(BluetoothGattCharacteristic c:s.getCharacteristics()){
                                text.append("\n특성 ").append(c.getUuid()).append(" · 속성 0x").append(Integer.toHexString(c.getProperties()));
                            }
                        }
                        output.setText(text);close();
                    });
                }
            },BluetoothDevice.TRANSPORT_LE);
            main.postDelayed(()->{output.setText(text+"\n서비스 조회 시간 초과");close();},20000);
        }catch(Exception e){close();output.setText("BLE 권한 및 기기를 확인하세요.");}
    }
}
