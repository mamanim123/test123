package app.glasses.voice;

import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.net.wifi.WifiNetworkSpecifier;
import android.net.wifi.p2p.WifiP2pManager;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/**
 * 카메라 안경 연결 골격 · BLE 로 전송모드를 켜고 Wi-Fi HTTP 로 미디어를 받는다.
 * 제품별 UUID 와 명령 바이트는 devices/protocols.json 에서만 읽는다.
 * 실기 확인 전이므로 전송모드 요청 · 목록 조회 · 다운로드까지만 담당한다.
 */
final class GlassesLink {
    interface Listener {
        void status(String text);
        void files(String json);
    }

    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private static final int TRANSFER_TIMEOUT_MS = 45000;
    private static final int TRANSFER_MAX_TRIES = 3;
    private static final int HTTP_TIMEOUT_MS = 8000;

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Listener listener;
    interface FileSession {
        void connected(String ip, JSONObject http);
        void failed(String cause);
    }
    private FileSession files;
    void beginFiles(String device, FileSession session) {
        connect(device, "", false);
        files=session;
        if(gatt==null) session.failed("안경 파일 연결 실패");
    }
    boolean ownsFiles(FileSession session){return files==session;}
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic writeChar;
    private JSONObject protocol;
    private String address = "";
    private volatile String ip = "";
    private BluetoothLeScanner scanner;
    private Runnable scanEnd;
    private final Map<String, ScanResult> found = new LinkedHashMap<>();
    private final Map<String, String> names = new LinkedHashMap<>();
    // 이미 본드된 기기는 오디오(BR/EDR)로 붙어 있으면 BLE 광고를 멈추므로 스캔에 안 잡힌다.
    // 그래서 검색 결과에 본드 목록을 항상 함께 넣어 고를 수 있게 한다.
    private final Map<String, String> bonded = new LinkedHashMap<>();
    private ConnectivityManager.NetworkCallback netCallback;
    private Network glassesNet;
    private WifiP2pManager.Channel p2pChannel;
    private int transferTries;
    private FilePeers filePeers;
    private String pendingIp = "";
    private boolean groupReady;
    private void releaseFileGroup() {
        if (filePeers != null) filePeers.close();
        filePeers = null;
        groupReady = false;
        pendingIp = "";
    }
    private void finishTransferSetup() {
        if (!groupReady || pendingIp.isEmpty()) return;
        ip = pendingIp;
        cancelTransfer();
        stopPeerDiscovery();
        say("안경 Wi-Fi 주소 · " + ip);
        if(files!=null) files.connected(ip,protocol.optJSONObject("info").optJSONObject("http"));
    }

    GlassesLink(Context context) { this.context = context; }

    void setListener(Listener listener) { this.listener = listener; }

    private void say(String text) { if (listener != null) listener.status(text); }

    /** 안경 후보를 10초 동안 찾는다. 기기 이름과 광고 서비스 UUID 만 읽는다(읽기 전용). */
    void scan(Runnable done) {
        stopScan();
        found.clear();
        names.clear();
        bonded.clear();
        BluetoothAdapter adapter = context.getSystemService(BluetoothManager.class).getAdapter();
        if (adapter != null) {
            try {
                for (BluetoothDevice b : adapter.getBondedDevices())
                    bonded.put(b.getAddress(), Objects.toString(b.getName(), ""));
            } catch (RuntimeException ignored) {}
        }
        scanner = adapter == null ? null : adapter.getBluetoothLeScanner();
        if (scanner == null) { say("블루투스를 켜 주세요"); if (done != null) done.run(); return; }
        say("안경 검색 중 · 10초");
        try { scanner.startScan(scanCallback); }
        catch (Exception e) { say("검색 실패 · " + e.getMessage()); if (done != null) done.run(); return; }
        scanEnd = () -> { stopScan(); if (done != null) done.run(); };
        main.postDelayed(scanEnd, 10000);
    }

    void stopScan() {
        if (scanEnd != null) { main.removeCallbacks(scanEnd); scanEnd = null; }
        if (scanner != null) {
            try { scanner.stopScan(scanCallback); } catch (RuntimeException ignored) {}
            scanner = null;
        }
    }

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override public void onScanResult(int type, ScanResult r) {
            ScanRecord ad = r.getScanRecord();
            if (ad == null) return;
            String addr = r.getDevice().getAddress();
            found.put(addr, r);
            names.put(addr, Objects.toString(ad.getDeviceName(), ""));
        }
        @Override public void onScanFailed(int code) { main.post(() -> say("검색 실패 " + code)); }
    };

    /** 찾은 기기를 JSON 배열로 돌려준다. 광고 서비스 UUID 가 protocols.json 과 맞으면 service 를 채운다. */
    String devices() {
        JSONArray out = new JSONArray();
        for (ScanResult r : found.values()) {
            try {
                ScanRecord ad = r.getScanRecord();
                JSONArray services = new JSONArray();
                String match = "";
                if (ad != null && ad.getServiceUuids() != null)
                    for (ParcelUuid u : ad.getServiceUuids()) {
                        String id = u.getUuid().toString();
                        services.put(id);
                        if (match.isEmpty() && findProtocol(id) != null) match = id;
                    }
                String addr = r.getDevice().getAddress();
                out.put(new JSONObject().put("address", addr)
                        .put("name", names.getOrDefault(addr, ""))
                        .put("rssi", r.getRssi()).put("service", match).put("services", services));
            } catch (Exception ignored) {}
        }
        // 스캔에 안 잡힌 본드 기기(이미 오디오로 연결돼 광고를 멈춘 안경)를 뒤에 붙인다.
        for (Map.Entry<String, String> e : bonded.entrySet()) {
            if (found.containsKey(e.getKey())) continue;
            try {
                out.put(new JSONObject().put("address", e.getKey()).put("name", e.getValue())
                        .put("rssi", 0).put("service", "").put("services", new JSONArray()));
            } catch (Exception ignored) {}
        }
        return out.toString();
    }

    /** 안경이 연 Wi-Fi(핫스팟 또는 Wi-Fi Direct)에 붙는다. 붙은 네트워크로만 HTTP 를 보낸다. */
    void joinWifi(String ssid, String password) {
        leaveWifi();
        if (ssid == null || ssid.isEmpty()) { say("안경 Wi-Fi 이름을 입력하세요"); return; }
        try {
            WifiNetworkSpecifier.Builder b = new WifiNetworkSpecifier.Builder().setSsid(ssid);
            if (password != null && !password.isEmpty()) b.setWpa2Passphrase(password);
            NetworkRequest request = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .setNetworkSpecifier(b.build()).build();
            ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
            netCallback = new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network n) { glassesNet = n; main.post(() -> say("안경 Wi-Fi 연결됨 · " + ssid)); }
                @Override public void onUnavailable() { main.post(() -> say("안경 Wi-Fi 연결 실패 · " + ssid)); }
                @Override public void onLost(Network n) { glassesNet = null; main.post(() -> say("안경 Wi-Fi 끊김")); }
            };
            say("안경 Wi-Fi 연결 중 · " + ssid);
            cm.requestNetwork(request, netCallback, 30000);
        } catch (Exception e) { say("Wi-Fi 연결 실패 · " + e.getMessage()); }
    }

    void leaveWifi() {
        if (netCallback != null) {
            try { context.getSystemService(ConnectivityManager.class).unregisterNetworkCallback(netCallback); }
            catch (RuntimeException ignored) {}
            netCallback = null;
        }
        glassesNet = null;
    }

    private HttpURLConnection open(String target) throws IOException {
        URL url = new URL(target);
        return glassesNet != null ? (HttpURLConnection) glassesNet.openConnection(url) : (HttpURLConnection) url.openConnection();
    }

    /** 서비스 UUID 로 protocols.json 항목을 찾는다. UUID 를 코드에 적지 않기 위해서다. */
    private JSONObject findProtocol(String serviceUuid) throws JSONException, IOException {
        try (InputStream in = context.getAssets().open("devices/protocols.json")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            JSONArray all = new JSONArray(new String(out.toByteArray(), StandardCharsets.UTF_8));
            for (int i = 0; i < all.length(); i++) {
                JSONObject row = all.getJSONObject(i);
                JSONArray ids = row.optJSONArray("services");
                for (int k = 0; ids != null && k < ids.length(); k++)
                    if (serviceUuid.equalsIgnoreCase(ids.getString(k))) return row;
            }
        }
        return null;
    }

    private HeyCyanSdk camera;
    private boolean useSdk;
    private Main pendingVideoActivity;
    private String videoAddress;
    private long videoDeadline;
    private boolean resumeVideoAfterPhoto;   // 사진을 위해 잠시 끈 스트리밍을 되살릴지
    private Main videoActivity;              // 마지막으로 스트리밍을 쓴 화면
    private boolean openCamera() throws JSONException {
        if (!useSdk || protocol == null || protocol.optString("sdk").isEmpty()) return false;
        // 공식 앱은 비전 모드를 2,1,6,q,q(5바이트)로 보낸다. previewTrigger 가 6바이트면 앞 5바이트를 쓴다.
        byte[] vision = bytes(protocol.getJSONObject("info").getJSONObject("photo").getJSONArray("previewTrigger"));
        if (vision.length > 5) vision = java.util.Arrays.copyOf(vision, 5);
        byte[] trigger = bytes(protocol.getJSONObject("info").getJSONObject("photo").getJSONArray("trigger"));
        if (gatt != null) {
            BluetoothGatt old = gatt;
            gatt = null;
            old.disconnect();
            old.close();
        }
        say("안경 서비스 확인 · 카메라 SDK 연결 중");
        camera = HeyCyanSdk.connect(context, address, vision, trigger, new HeyCyanSdk.Listener() {
            public void status(String text) {
                say(text);
                if (text.contains("사진 수신 시간 초과") || text.contains("사진 저장 실패") || text.contains("촬영을 거부")) resumeVideo();
            }
            public void photo(String name) { say("안경 사진 수신 완료 · Pictures/MaMa-AI/" + name); resumeVideo(); }
        });
        if(camera!=null)camera.videoProfile=protocol;
        return true;
    }

    void openCompanion() {
        if (camera == null || protocol == null) { say("먼저 안경을 선택해 주세요"); return; }
        String pkg = protocol.optString("companionPackage");
        android.content.Intent intent = context.getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) { say("기본 안경 앱을 직접 열어 연결해 주세요"); return; }
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    private final Runnable readyCheck=this::checkVideo;
    private void cancelVideoWait(){
        main.removeCallbacks(readyCheck);
        pendingVideoActivity=null;
    }
    void stream(Main activity,boolean start){
        if(!start){
            boolean waiting=pendingVideoActivity!=null;
            cancelVideoWait();
            resumeVideoAfterPhoto=false;
            if(GlassesVideo.running())GlassesVideo.stop();
            else if(waiting)GlassesVideo.report(activity,false,"안경 스트리밍 중지");
            return;
        }
        if(GlassesVideo.running()||pendingVideoActivity!=null)return;
        var prefs=context.getSharedPreferences("cameraSource",0);
        String selected=address.isEmpty()?prefs.getString("address",""):address;
        if(selected.isEmpty()||prefs.getBoolean("paused",false)){
            GlassesVideo.report(activity,false,"안경 검색에서 카메라를 먼저 연결하세요");return;
        }
        var sdk=HeyCyanSdk.active();
        boolean same=sdk!=null&&selected.equalsIgnoreCase(sdk.address());
        if(!(same&&(HeyCyanSdk.readyNow()||HeyCyanSdk.startingNow()))&&gatt==null){
            if(camera!=null&&!busy())close();
            connect(selected,"",true);
        }
        pendingVideoActivity=activity;
        videoAddress=selected;
        videoDeadline=android.os.SystemClock.elapsedRealtime()+25000;
        GlassesVideo.report(activity,true,"안경 SDK 준비 확인 중");
        checkVideo();
    }
    private void checkVideo(){
        Main activity=pendingVideoActivity;
        if(activity==null)return;
        if(activity.isDestroyed()||activity.isFinishing()||!Main.glassesSelected(activity)){
            cancelVideoWait();return;
        }
        var sdk=HeyCyanSdk.active();
        if(sdk!=null&&HeyCyanSdk.readyNow()&&videoAddress.equalsIgnoreCase(sdk.address())){
            cancelVideoWait();
            startVideo(activity);
            return;
        }
        if(android.os.SystemClock.elapsedRealtime()>=videoDeadline){
            cancelVideoWait();
            GlassesVideo.report(activity,false,"안경 SDK 준비 시간 초과 · 안경 전원과 BLE 연결을 확인하세요");
            return;
        }
        main.postDelayed(readyCheck,250);
    }

    private void startVideo(Main activity){
        try{
            HeyCyanSdk sdk=HeyCyanSdk.active();
            if(sdk==null||!HeyCyanSdk.readyNow()||!videoAddress.equalsIgnoreCase(sdk.address()))
                throw new IllegalStateException("선택한 안경의 SDK 연결 해제");
            JSONObject verified=sdk.videoProfile;
            if(verified==null||!verified.has("livePreview"))
                throw new IllegalStateException("연결된 안경의 영상 프로필 미확인");
            Listen.logEvent("안경 영상 SDK 준비 확인 · ready=true · 동일 세션="+(camera==sdk));
            if(!activity.videoPermission())return;
            videoActivity=activity;
            JSONObject live=verified.getJSONObject("livePreview");
            JSONObject frame=verified.getJSONObject("info").getJSONObject("transfer").getJSONObject("frame");
            GlassesVideo.begin(activity,sdk,live,frame,bytes(live.getJSONArray("start")),bytes(live.getJSONArray("stop")));
        }catch(Exception e){GlassesVideo.report(activity,false,"안경 영상 시작 실패 · "+e.getMessage());}
    }

    void capture() {
        if (camera == null) { say("안경을 검색하고 카메라에 연결해 주세요"); return; }
        // 스트리밍 중이면 사진(BLE)과 영상(Wi-Fi)이 BLE 대역에서 경합한다 · 잠시 끄고 찍은 뒤 되살린다.
        if (GlassesVideo.running()) {
            resumeVideoAfterPhoto = true;
            say("사진 촬영을 위해 스트리밍 잠시 중지");
            GlassesVideo.stop();
            main.postDelayed(() -> camera.capture(), 1200);
            return;
        }
        camera.capture();
    }

    /** 사진을 위해 끈 스트리밍을 되살린다. 사진 성공·실패 어느 쪽에서도 부른다. */
    private void resumeVideo() {
        if (!resumeVideoAfterPhoto) return;
        if (GlassesVideo.running()) { resumeVideoAfterPhoto=false; return; }
        Main activity = videoActivity != null ? videoActivity : pendingVideoActivity;
        if (activity == null) return;
        say("촬영 끝 · 스트리밍 다시 시작");
        main.postDelayed(() -> {
            if(!resumeVideoAfterPhoto)return;
            resumeVideoAfterPhoto=false;
            if(Main.glassesSelected(activity))stream(activity,true);
        }, 1500);
    }

    void connect(String deviceAddress, String serviceUuid, boolean useSdk) {
        if(useSdk&&this.useSdk&&address.equals(deviceAddress)&&busy()){
            say(HeyCyanSdk.readyNow()?"안경 BLE 준비 완료 · 촬영 응답 대기":"안경 BLE 연결 중");
            return;
        }
        close();
        this.useSdk = useSdk;
        if (deviceAddress == null || deviceAddress.isEmpty()) { say("안경 주소가 필요합니다"); return; }
        try {
            // 광고에 서비스 UUID 가 없으면 연결 후 발견한 서비스로 프로토콜을 찾는다.
            protocol = serviceUuid == null || serviceUuid.isEmpty() ? null : findProtocol(serviceUuid);
            if (protocol != null && protocol.optJSONObject("info") == null) protocol = null;
            BluetoothAdapter adapter = context.getSystemService(BluetoothManager.class).getAdapter();
            if (adapter == null) { say("블루투스를 켜 주세요"); return; }
            BluetoothDevice device = adapter.getRemoteDevice(deviceAddress);
            address = deviceAddress;
            // Verify the actual service before handing the connection to the SDK.
            protocol=null;
            say("안경 연결 중");
            gatt = device.connectGatt(context, false, new BluetoothGattCallback() {
                @Override public void onConnectionStateChange(BluetoothGatt g, int status, int state) {
                    main.post(() -> {
                        if (g != gatt) return;
                        try {
                            if (status == 0 && state == BluetoothProfile.STATE_CONNECTED && g.discoverServices()) return;
                        } catch (RuntimeException ignored) {}
                        say("안경 연결 해제 · 상태 " + status);
                        close();
                    });
                }
                @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
                    main.post(() -> {
                        if (g != gatt) return;
                        if (status != 0) { say("서비스 조회 실패 " + status); return; }
                        prepare(g);
                    });
                }
                @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor descriptor, int status) {
                    main.post(()->{
                        if(g!=gatt || files==null || !CCCD.equals(descriptor.getUuid()))return;
                        if(status!=BluetoothGatt.GATT_SUCCESS)files.failed("파일 알림 구독 실패");
                        else transferMode();
                    });
                }
                @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
                    main.post(() -> onFrame(g, c.getValue()));
                }
                @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) {
                    main.post(() -> onFrame(g, value));
                }
            }, BluetoothDevice.TRANSPORT_LE);
            BluetoothGatt attempt=gatt;
            if(useSdk&&attempt!=null)main.postDelayed(()->{
                if(gatt==attempt&&writeChar==null){
                    close();
                    say("안경 연결 시간 초과 · 전원을 켠 뒤 다시 연결하세요");
                }
            },20000);
        } catch (Exception e) { say("연결 실패 · " + e.getMessage()); }
    }

    private void prepare(BluetoothGatt g) {
        if(g!=gatt)return;
        try {
            if (protocol == null) for (BluetoothGattService s : g.getServices()) {
                JSONObject row = findProtocol(s.getUuid().toString());
                if (row != null && row.optJSONObject("info") != null) { protocol = row; break; }
            }
            if (protocol == null) { say("프로토콜 정보가 없습니다 · 아직 등록되지 않은 기기입니다"); return; }
            if(useSdk){
                JSONObject info=protocol.getJSONObject("info");
                boolean matched=false;
                for(BluetoothGattService sv:g.getServices()){
                    if(sv.getCharacteristic(UUID.fromString(info.getString("write")))!=null &&
                       sv.getCharacteristic(UUID.fromString(info.getString("notify")))!=null){matched=true;break;}
                }
                if(!matched){say("안경 카메라 미확인");close();return;}
                if(openCamera())return;
            }
            JSONObject info = protocol.getJSONObject("info");
            BluetoothGattCharacteristic w = null, n = null;
            for (BluetoothGattService s : g.getServices()) {
                if (w == null) w = s.getCharacteristic(UUID.fromString(info.getString("write")));
                if (n == null) n = s.getCharacteristic(UUID.fromString(info.getString("notify")));
            }
            if (w == null || n == null) { say("안경 특성을 찾지 못했습니다"); return; }
            writeChar = w;
            g.setCharacteristicNotification(n, true);
            BluetoothGattDescriptor d = n.getDescriptor(CCCD);
            if (d != null) {
                if (Build.VERSION.SDK_INT >= 33)
                    g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                else {
                    d.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                    g.writeDescriptor(d);
                }
            }
            say("안경 연결됨 · " + protocol.optString("label", "안경"));
            if(files!=null && d==null)files.failed("파일 알림을 지원하지 않습니다");
        } catch (Exception e) { say("특성 준비 실패 · " + e.getMessage()); }
    }

    /** BLE 로 전송모드 명령을 보내고 안경이 알려주는 Wi-Fi 주소를 기다린다. */
    private JSONObject transferSpec(){
        JSONObject info=protocol==null?null:protocol.optJSONObject("info");
        return info==null?null:info.optJSONObject("transfer");
    }
    /** Wi-Fi Direct 피어 검색을 시작한다. 파일 전송용 IP 획득 여부는 별도 검증한다. */
    private void startPeerDiscovery() {
        try {
            WifiP2pManager manager = context.getSystemService(WifiP2pManager.class);
            if (manager == null) return;
            if (p2pChannel == null) p2pChannel = manager.initialize(context, main.getLooper(), () -> p2pChannel = null);
            if (p2pChannel == null) return;
            filePeers = new FilePeers(manager, p2pChannel, main, address, this::say, () -> {
                groupReady = true;
                finishTransferSetup();
            });
            filePeers.start();
        } catch (RuntimeException e) { say("Wi-Fi Direct 검색 실패 · " + e.getMessage()); }
    }

    void stopPeerDiscovery() {
        try {
            WifiP2pManager manager = context.getSystemService(WifiP2pManager.class);
            if (manager != null && p2pChannel != null) manager.stopPeerDiscovery(p2pChannel, null);
        } catch (RuntimeException ignored) {}
    }

    /** 프로필에 지정된 제어 헤더와 파일 전송 요청을 사용한다. */
    private byte[] transferFrame(JSONObject transfer) throws JSONException {
        JSONObject wire = transfer.optJSONObject("wire");
        if (wire == null) return bytes(transfer.getJSONArray("command"));
        if (!"control".equals(wire.getString("header"))) throw new JSONException("지원하지 않는 파일 전송 프레임");
        JSONObject control = protocol.getJSONObject("info").getJSONObject("snapshot");
        return GlassesFrames.encode(control.getInt("magic"), control.getInt("control"), bytes(transfer.getJSONArray("command")));
    }

    private final Runnable retryTransfer = () -> {
        JSONObject transfer = transferSpec();
        if (transfer != null) sendTransfer(transfer);
    };

    private void cancelTransfer() {
        main.removeCallbacks(transferEnd);
        main.removeCallbacks(retryTransfer);
    }

    void transferMode() {
        if (gatt == null || writeChar == null) { say("먼저 안경에 연결하세요"); return; }
        try {
            JSONObject transfer = transferSpec();
            if (transfer == null) { say("전송모드 명령이 프로토콜에 없습니다"); return; }
            android.net.wifi.WifiManager wifi = context.getSystemService(android.net.wifi.WifiManager.class);
            if (wifi == null || !wifi.isWifiEnabled()) { say("휴대폰 Wi-Fi를 켜고 다시 시도하세요"); return; }
            ip = "";
            cancelTransfer();
            releaseFileGroup();
            transferTries = 0;
            startPeerDiscovery();
            say("전송모드 요청 · 안경 Wi-Fi 주소 대기");
            sendTransfer(transfer);
            main.postDelayed(transferEnd, TRANSFER_TIMEOUT_MS);
        } catch (Exception e) { say("전송모드 실패 · " + e.getMessage()); }
    }

    private final Runnable transferEnd = () -> {
        main.removeCallbacks(retryTransfer);
        if (ip.isEmpty()) {
            say(pendingIp.isEmpty() ? "안경 Wi-Fi 주소를 받지 못했습니다 · Wi-Fi Direct 상태를 확인하세요" : "안경 Wi-Fi Direct 연결 시간 초과");
            releaseFileGroup();
        }
        stopPeerDiscovery();
        if(files!=null && ip.isEmpty()) files.failed("안경 Wi-Fi 연결 시간 초과");
    };

    /** 제어 응답이 없을 때만 시작 요청을 재시도한다. */
    private void sendTransfer(JSONObject transfer) {
        if (gatt == null || writeChar == null || !ip.isEmpty()) return;
        try {
            byte[] frame = transferFrame(transfer);
            int type = (writeChar.getProperties() & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                    ? BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE : BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
            boolean ok = Build.VERSION.SDK_INT >= 33
                    ? gatt.writeCharacteristic(writeChar, frame, type) == 0
                    : legacyWrite(frame, type);
            Listen.logEvent("파일 전송 제어 · 시도 "+(transferTries+1)+" · 길이 "+frame.length+" · 쓰기 "+ok);
            if (!ok) say("명령을 보내지 못했습니다");
            transferTries++;
            if (transferTries < TRANSFER_MAX_TRIES) main.postDelayed(retryTransfer, transfer.optLong("retryMs", 2000));
        } catch (Exception e) { say("전송모드 실패 · " + e.getMessage()); }
    }

    private boolean legacyWrite(byte[] command, int type) {
        writeChar.setWriteType(type);
        writeChar.setValue(command);
        return gatt.writeCharacteristic(writeChar);
    }

    boolean sendRawGatt(byte[] command) {
        if (gatt == null || writeChar == null || command == null || command.length == 0) return false;
        try {
            int type = (writeChar.getProperties() & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                    ? BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE : BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
            boolean ok = Build.VERSION.SDK_INT >= 33
                    ? gatt.writeCharacteristic(writeChar, command, type) == 0
                    : legacyWrite(command, type);
            GlassesCustom.recordBle(ok ? "TX gatt" : "TX gatt 실패", command);
            return ok;
        } catch (Exception e) {
            GlassesCustom.recordText("TX gatt 오류 · " + e.getClass().getSimpleName());
            return false;
        }
    }

    private void onFrame(BluetoothGatt g, byte[] frame) {
        if (g != gatt || frame == null || protocol == null) return;
        JSONObject transfer = transferSpec();
        JSONObject spec = transfer == null ? null : transfer.optJSONObject("frame");
        if (spec == null) return;
        int tagAt = spec.optInt("tagAt", 6);
        StringBuilder hex = new StringBuilder();
        for (int i = 0; i < Math.min(frame.length, 24); i++) hex.append(String.format(Locale.ROOT, "%02X ", frame[i] & 255));
        GlassesCustom.recordBle("RX gatt", frame);
        Listen.logEvent("파일 전송 수신 · " + hex.toString().trim());
        JSONObject control = protocol.optJSONObject("info").optJSONObject("snapshot");
        if (control != null && frame.length == tagAt + 1 && (frame[1] & 255) == control.optInt("control", -1) && frame[tagAt] == 3)
            say("안경이 전송모드를 거부했습니다 · 응답 03");
        if (filePeers != null && main.hasCallbacks(retryTransfer)) {
            try {
                if (GlassesFrames.echoesRequest(frame, transferFrame(transfer))) {
                    main.removeCallbacks(retryTransfer);
                    Listen.logEvent("파일 전송 제어 응답 확인 · 재전송 중단");
                }
            } catch (JSONException e) { say("전송모드 실패 · " + e.getMessage()); }
        }
        String found = GlassesFrames.ipFromNotify(frame, tagAt, spec.optInt("tagIp", 8), spec.optInt("ipAt", 7), 4);
        if (!found.isEmpty()) {
            if (filePeers == null || !ip.isEmpty()) return;
            pendingIp = found;
            main.removeCallbacks(retryTransfer);
            Listen.logEvent("파일 전송 IP 알림 수신");
            finishTransferSetup();
            return;
        }
        if (GlassesFrames.isErrorFrame(frame, tagAt, spec.optInt("tagError", 9)))
            say("안경 Wi-Fi 오류 · Wi-Fi Direct 연결을 확인하세요");
    }

    void listMedia() {
        if (ip.isEmpty()) { say("안경 Wi-Fi 주소가 아직 없습니다"); return; }
        new Thread(() -> {
            try {
                String path = protocol.getJSONObject("info").getJSONObject("http").optString("list", "/files/media.config");
                String body = http("http://" + ip + path);
                List<String> parsed = GlassesFrames.parseMediaConfig(body);
                JSONArray out = new JSONArray();
                for (String name : parsed) out.put(name);
                main.post(() -> {
                    say("안경 미디어 " + parsed.size() + "개");
                    if (listener != null) listener.files(out.toString());
                });
            } catch (Exception e) {
                main.post(() -> say("미디어 목록 실패 · " + e.getMessage()));
            }
        }).start();
    }

    void download(String name) {
        if (ip.isEmpty()) { say("안경 Wi-Fi 주소가 아직 없습니다"); return; }
        new Thread(() -> {
            try {
                String base = protocol.getJSONObject("info").getJSONObject("http").optString("file", "/files/");
                URL url = new URL("http://" + ip + base + URLEncoder.encode(name, "UTF-8").replace("+", "%20"));
                String saved = save(name, url);
                main.post(() -> say("안경 파일 저장 · " + saved));
            } catch (Exception e) {
                main.post(() -> say("다운로드 실패 · " + e.getMessage()));
            }
        }).start();
    }

    private String http(String target) throws IOException {
        HttpURLConnection c = open(target);
        c.setConnectTimeout(HTTP_TIMEOUT_MS);
        c.setReadTimeout(HTTP_TIMEOUT_MS);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally { c.disconnect(); }
    }

    /** 안경에서 받은 파일을 폰 갤러리에 넣는다. 영상은 Movies/MaMa-AI, 사진은 Pictures/MaMa-AI. */
    private String save(String name, URL url) throws IOException {
        boolean video = GlassesFrames.isVideo(name);
        boolean image = GlassesFrames.isImage(name);
        if (!video && !image) throw new IOException("지원하지 않는 형식 · " + name);
        String folder = (video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES) + "/MaMa-AI";
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, GlassesFrames.mime(name));
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, folder);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri collection = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        ContentResolver resolver = context.getContentResolver();
        Uri item = resolver.insert(collection, values);
        if (item == null) throw new IOException("저장 위치를 만들지 못했습니다");
        HttpURLConnection c = open(url.toString());
        c.setConnectTimeout(HTTP_TIMEOUT_MS);
        c.setReadTimeout(HTTP_TIMEOUT_MS);
        boolean done = false;
        try (InputStream in = c.getInputStream();
             OutputStream out = resolver.openOutputStream(item)) {
            if (out == null) throw new IOException("저장 통로를 열지 못했습니다");
            byte[] buf = new byte[8192];
            long total = 0;
            for (int n; (n = in.read(buf)) > 0; ) { out.write(buf, 0, n); total += n; }
            long expected = c.getContentLengthLong();
            if (total == 0 || expected >= 0 && total != expected) throw new IOException("파일 수신 불완전 · " + total + "/" + expected);
            done = true;
        } finally {
            c.disconnect();
            if (!done) resolver.delete(item, null, null);
        }
        values.clear();
        values.put(MediaStore.MediaColumns.IS_PENDING, 0);
        resolver.update(item, values, null, null);
        return folder + "/" + name;
    }

    private static byte[] bytes(JSONArray command) throws JSONException {
        byte[] out = new byte[command.length()];
        for (int i = 0; i < out.length; i++) out[i] = (byte) command.getInt(i);
        return out;
    }

    String address() { return address; }

    boolean busy(){return gatt!=null||HeyCyanSdk.startingNow()||camera!=null&&camera==HeyCyanSdk.active();}
    void close() {
        FileSession oldFiles=files;
        files=null;
        if(pendingVideoActivity!=null)GlassesVideo.report(pendingVideoActivity,false,"안경 BLE 연결 해제 · 영상 준비 중단");
        cancelVideoWait();
        resumeVideoAfterPhoto=false;
        cancelTransfer();
        stopPeerDiscovery();
        releaseFileGroup();
        if (p2pChannel != null) p2pChannel.close();
        p2pChannel = null;
        if(camera!=null){camera.close();camera=null;}
        main.removeCallbacksAndMessages(null);
        stopScan();
        leaveWifi();
        if (gatt != null) {
            try { gatt.disconnect(); gatt.close(); } catch (RuntimeException ignored) {}
            gatt = null;
        }
        writeChar = null;
        ip = "";
        if(oldFiles!=null)new Handler(Looper.getMainLooper()).post(()->oldFiles.failed("파일 연결이 종료됐습니다"));
    }
}
