package app.glasses.voice;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/**
 * 범용 AI 안경 커스터마이징 설정(물리 버튼·카메라·소리·LED) 및 실시간 BLE 패킷 로그 관리.
 */
final class GlassesCustom {
    private static final String PREF = "glassesCustom";
    private static final int MAX_LOGS = 40;
    private static final Deque<String> BLE_LOGS = new ArrayDeque<>();
    private static final SimpleDateFormat TIME = new SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT);
    private static volatile JSONObject hwState = new JSONObject();

    private GlassesCustom() {}

    static void updateHw(String key, Object value) {
        try {
            JSONObject next = new JSONObject(hwState.toString());
            next.put(key, value);
            hwState = next;
        } catch (JSONException ignored) {}
    }

    static JSONObject hw() { return hwState; }

    static int crc16Modbus(byte[] data) {
        int crc = 0xFFFF;
        for (byte b : data) {
            crc ^= (b & 0xFF);
            for (int i = 0; i < 8; i++) {
                crc = (crc & 1) != 0 ? ((crc >>> 1) ^ 0xA001) : (crc >>> 1);
            }
        }
        return crc & 0xFFFF;
    }

    static byte[] buildBcFrame(int cmd, byte[] payload) {
        byte[] p = payload == null ? new byte[0] : payload;
        int crc = crc16Modbus(p);
        byte[] out = new byte[6 + p.length];
        out[0] = (byte) 0xBC;
        out[1] = (byte) (cmd & 0xFF);
        out[2] = (byte) (p.length & 0xFF);
        out[3] = (byte) ((p.length >>> 8) & 0xFF);
        out[4] = (byte) (crc & 0xFF);
        out[5] = (byte) ((crc >>> 8) & 0xFF);
        System.arraycopy(p, 0, out, 6, p.length);
        return out;
    }

    static JSONObject load(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREF, 0);
        JSONObject o = new JSONObject();
        try {
            o.put("singlePress", p.getString("singlePress", "explain"));
            o.put("longPress", p.getString("longPress", "none"));
            o.put("shutterSound", p.getBoolean("shutterSound", true));
            o.put("ledMode", p.getString("ledMode", "auto"));
            o.put("autoSave", p.getBoolean("autoSave", true));
        } catch (JSONException ignored) {}
        return o;
    }

    static JSONObject save(Context c, String json) {
        SharedPreferences.Editor e = c.getSharedPreferences(PREF, 0).edit();
        try {
            JSONObject in = new JSONObject(json == null ? "{}" : json);
            if (in.has("singlePress")) e.putString("singlePress", in.optString("singlePress", "explain"));
            if (in.has("longPress")) e.putString("longPress", in.optString("longPress", "interpreter"));
            if (in.has("shutterSound")) e.putBoolean("shutterSound", in.optBoolean("shutterSound", true));
            if (in.has("ledMode")) e.putString("ledMode", in.optString("ledMode", "auto"));
            if (in.has("autoSave")) e.putBoolean("autoSave", in.optBoolean("autoSave", true));
            e.apply();
        } catch (JSONException ignored) {}
        return load(c);
    }

    static void recordBle(String dir, byte[] data) {
        if (data == null || data.length == 0) return;
        StringBuilder sb = new StringBuilder();
        int lim = Math.min(data.length, 32);
        for (int i = 0; i < lim; i++) {
            if (i > 0) sb.append(' ');
            sb.append(String.format(Locale.ROOT, "%02X", data[i] & 0xff));
        }
        if (data.length > lim) sb.append(" ...(").append(data.length).append("B)");
        recordText(dir + " · " + sb);
    }

    static void recordText(String line) {
        String ts;
        synchronized (TIME) { ts = TIME.format(new Date()); }
        synchronized (BLE_LOGS) {
            BLE_LOGS.addFirst(ts + " " + line);
            while (BLE_LOGS.size() > MAX_LOGS) BLE_LOGS.removeLast();
        }
    }

    static void clearLogs() {
        synchronized (BLE_LOGS) { BLE_LOGS.clear(); }
    }

    static JSONArray recentLogs() {
        JSONArray arr = new JSONArray();
        synchronized (BLE_LOGS) {
            for (String s : BLE_LOGS) arr.put(s);
        }
        return arr;
    }

    static byte[] parseHex(String hex) {
        if (hex == null) return null;
        String clean = hex.replaceAll("[^0-9A-Fa-f]", "");
        if (clean.isEmpty() || (clean.length() & 1) != 0) return null;
        byte[] out = new byte[clean.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(clean.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }
}
