package app.glasses.voice;

import java.util.ArrayList;
import java.util.List;

/** 안경 notify 프레임과 media.config 해석. 안드로이드 의존 없이 시험할 수 있게 분리한다. */
final class GlassesFrames {
    private GlassesFrames() {}

    static byte[] encode(int magic, int command, byte[] payload) {
        if (payload.length > 65535 || (magic & ~255) != 0 || (command & ~255) != 0)
            throw new IllegalArgumentException("invalid frame");
        return new PhotoPackets(magic).packet(command, payload);
    }

    // 파일 전송 요청을 되돌려 준 제어 응답만 인정한다. IP 수신은 별도로 검증한다.
    static boolean echoesRequest(byte[] frame, byte[] request) {
        if (frame == null || request == null || request.length <= 6 || frame.length <= request.length
                || frame[0] != request[0] || frame[1] != request[1]) return false;
        for (int i = 6; i < request.length; i++) if (frame[i] != request[i]) return false;
        byte[] payload = java.util.Arrays.copyOfRange(frame, 6, frame.length);
        return java.util.Arrays.equals(frame, encode(frame[0] & 255, frame[1] & 255, payload));
    }

    /** notify 프레임이 안경 Wi-Fi 주소 프레임인지 판별한다. 태그 위치는 프로토콜 JSON 이 정한다. */
    static boolean isIpFrame(byte[] frame, int tagAt, int tagIp) {
        return frame != null && tagAt >= 0 && tagAt < frame.length && (frame[tagAt] & 0xff) == tagIp;
    }

    /** notify 프레임이 Wi-Fi 오류 프레임인지 판별한다. */
    static boolean isErrorFrame(byte[] frame, int tagAt, int tagError) {
        return frame != null && tagAt >= 0 && tagAt < frame.length && (frame[tagAt] & 0xff) == tagError;
    }

    /** 프레임에서 IPv4 주소를 꺼낸다. 0.0.0.0 이나 255.x 처럼 오류값이면 빈 문자열. */
    static String ipFromNotify(byte[] frame, int tagAt, int tagIp, int ipAt, int ipLen) {
        if (!isIpFrame(frame, tagAt, tagIp) || ipAt < 0 || ipLen != 4 || frame.length < ipAt + ipLen) return "";
        int[] octet = new int[4];
        for (int i = 0; i < 4; i++) octet[i] = frame[ipAt + i] & 0xff;
        if (octet[0] == 0 || octet[0] == 255) return "";
        for (int i = 1; i < 4; i++) if (octet[i] == 255) return "";
        return octet[0] + "." + octet[1] + "." + octet[2] + "." + octet[3];
    }

    /** media.config 본문을 파일 이름 목록으로 바꾼다. 빈 줄과 주석은 버린다. */
    static List<String> parseMediaConfig(String text) {
        List<String> names = new ArrayList<>();
        if (text == null) return names;
        for (String raw : text.split("[\\r\\n]+")) {
            String name = raw.trim();
            if (name.isEmpty() || name.startsWith("#")) continue;
            if (name.contains("/") || name.contains("\\") || name.contains("..")) continue;
            if (!names.contains(name)) names.add(name);
        }
        return names;
    }

    static String extension(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
    }

    static boolean isVideo(String name) {
        String e = extension(name);
        return e.equals("mp4") || e.equals("mov") || e.equals("mkv") || e.equals("avi");
    }

    static boolean isImage(String name) {
        String e = extension(name);
        return e.equals("jpg") || e.equals("jpeg") || e.equals("png");
    }

    static boolean isAudio(String name) {
        String e = extension(name);
        return e.equals("opus") || e.equals("wav") || e.equals("mp3");
    }

    static String mime(String name) {
        String e = extension(name);
        switch (e) {
            case "mp4": return "video/mp4";
            case "mov": return "video/quicktime";
            case "mkv": return "video/x-matroska";
            case "avi": return "video/x-msvideo";
            case "jpg":
            case "jpeg": return "image/jpeg";
            case "png": return "image/png";
            case "opus": return "audio/opus";
            case "wav": return "audio/wav";
            case "mp3": return "audio/mpeg";
            default: return "application/octet-stream";
        }
    }
}
