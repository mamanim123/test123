package app.glasses.voice;

import android.bluetooth.*;
import android.content.*;
import android.net.Uri;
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
    private static final int TRANSFER_TIMEOUT_MS = 15000;
    private static final int HTTP_TIMEOUT_MS = 8000;

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Listener listener;
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic writeChar;
    private JSONObject protocol;
    private String address = "";
    private volatile String ip = "";

    GlassesLink(Context context) { this.context = context; }

    void setListener(Listener listener) { this.listener = listener; }

    private void say(String text) { if (listener != null) listener.status(text); }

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

    void connect(String deviceAddress, String serviceUuid) {
        close();
        if (deviceAddress == null || deviceAddress.isEmpty()) { say("안경 주소가 필요합니다"); return; }
        if (serviceUuid == null || serviceUuid.isEmpty()) { say("안경 서비스 UUID 가 필요합니다"); return; }
        try {
            protocol = findProtocol(serviceUuid);
            if (protocol == null || protocol.optJSONObject("info") == null) {
                say("프로토콜 정보가 없습니다 · " + serviceUuid);
                return;
            }
            BluetoothAdapter adapter = context.getSystemService(BluetoothManager.class).getAdapter();
            if (adapter == null) { say("블루투스를 켜 주세요"); return; }
            BluetoothDevice device = adapter.getRemoteDevice(deviceAddress);
            address = deviceAddress;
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
                @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
                    main.post(() -> onFrame(g, c.getValue()));
                }
                @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) {
                    main.post(() -> onFrame(g, value));
                }
            }, BluetoothDevice.TRANSPORT_LE);
        } catch (Exception e) { say("연결 실패 · " + e.getMessage()); }
    }

    private void prepare(BluetoothGatt g) {
        try {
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
        } catch (Exception e) { say("특성 준비 실패 · " + e.getMessage()); }
    }

    /** BLE 로 전송모드 명령을 보내고 안경이 알려주는 Wi-Fi 주소를 기다린다. */
    void transferMode() {
        if (gatt == null || writeChar == null) { say("먼저 안경에 연결하세요"); return; }
        try {
            JSONObject transfer = protocol.optJSONObject("transfer");
            if (transfer == null) { say("전송모드 명령이 프로토콜에 없습니다"); return; }
            byte[] command = bytes(transfer.getJSONArray("command"));
            ip = "";
            boolean ok = Build.VERSION.SDK_INT >= 33
                    ? gatt.writeCharacteristic(writeChar, command, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == 0
                    : legacyWrite(command);
            say(ok ? "전송모드 요청 · 안경 Wi-Fi 주소 대기" : "명령을 보내지 못했습니다");
            main.postDelayed(() -> {
                if (ip.isEmpty()) say("안경 Wi-Fi 주소를 받지 못했습니다 · Wi-Fi Direct 상태를 확인하세요");
            }, TRANSFER_TIMEOUT_MS);
        } catch (Exception e) { say("전송모드 실패 · " + e.getMessage()); }
    }

    private boolean legacyWrite(byte[] command) {
        writeChar.setValue(command);
        return gatt.writeCharacteristic(writeChar);
    }

    private void onFrame(BluetoothGatt g, byte[] frame) {
        if (g != gatt || frame == null || protocol == null) return;
        JSONObject transfer = protocol.optJSONObject("transfer");
        JSONObject spec = transfer == null ? null : transfer.optJSONObject("frame");
        if (spec == null) return;
        int tagAt = spec.optInt("tagAt", 6);
        String found = GlassesFrames.ipFromNotify(frame, tagAt, spec.optInt("tagIp", 8), spec.optInt("ipAt", 7), 4);
        if (!found.isEmpty()) {
            ip = found;
            say("안경 Wi-Fi 주소 · " + ip);
            return;
        }
        if (GlassesFrames.isErrorFrame(frame, tagAt, spec.optInt("tagError", 9)))
            say("안경 Wi-Fi 오류 · Wi-Fi Direct 연결을 확인하세요");
    }

    void listMedia() {
        if (ip.isEmpty()) { say("안경 Wi-Fi 주소가 아직 없습니다"); return; }
        new Thread(() -> {
            try {
                String path = protocol.getJSONObject("http").optString("list", "/files/media.config");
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
                String base = protocol.getJSONObject("http").optString("file", "/files/");
                URL url = new URL("http://" + ip + base + URLEncoder.encode(name, "UTF-8").replace("+", "%20"));
                String saved = save(name, url);
                main.post(() -> say("안경 파일 저장 · " + saved));
            } catch (Exception e) {
                main.post(() -> say("다운로드 실패 · " + e.getMessage()));
            }
        }).start();
    }

    private String http(String target) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(target).openConnection();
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
        try (InputStream in = new URL(url.toString()).openStream();
             OutputStream out = resolver.openOutputStream(item)) {
            if (out == null) throw new IOException("저장 통로를 열지 못했습니다");
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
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

    void close() {
        main.removeCallbacksAndMessages(null);
        if (gatt != null) {
            try { gatt.disconnect(); gatt.close(); } catch (RuntimeException ignored) {}
            gatt = null;
        }
        writeChar = null;
        ip = "";
    }
}
