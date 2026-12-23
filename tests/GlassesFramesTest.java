package app.glasses.voice;

import java.util.List;

/** 안경 notify 프레임 · media.config 해석 시험. 안드로이드 없이 실행한다. */
public class GlassesFramesTest {
    public static void main(String[] args) {
        byte[] vector = "123456789".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        byte[] encoded = GlassesFrames.encode(1, 2, vector);
        if (encoded[2]!=9 || encoded[3]!=0 || (encoded[4]&255)!=0x37 || (encoded[5]&255)!=0x4b)
            throw new AssertionError("CRC-16/MODBUS");
        if (!java.util.Arrays.equals(encoded,GlassesFrames.encode(1,2,vector))) throw new AssertionError("retry");
        if (GlassesFrames.encode(1,2,new byte[256])[3]!=1) throw new AssertionError("length");
        byte[] request=GlassesFrames.encode(1, 2, new byte[]{7,8});
        byte[] response=GlassesFrames.encode(1, 2, new byte[]{7,8,9});
        if (!GlassesFrames.echoesRequest(response, request)) throw new AssertionError("echo");
        if (GlassesFrames.echoesRequest(request, request)) throw new AssertionError("request only");
        if (GlassesFrames.echoesRequest(response, GlassesFrames.encode(1,2,new byte[]{7,9})))
            throw new AssertionError("unrelated reply");
        response[4]^=1;
        if (GlassesFrames.echoesRequest(response, request)) throw new AssertionError("bad CRC");
        // 안경 IP 프레임 · 태그 0x08, 주소는 7..10
        byte[] ipFrame = new byte[]{0, 0, 0, 0, 0, 0, 0x08, (byte) 192, (byte) 168, 49, 1};
        if (!GlassesFrames.isIpFrame(ipFrame, 6, 8)) throw new AssertionError("ip frame tag");
        String ip = GlassesFrames.ipFromNotify(ipFrame, 6, 8, 7, 4);
        if (!"192.168.49.1".equals(ip)) throw new AssertionError("ip parse · " + ip);

        // 오류 프레임 · 태그 0x09, 0xFF 는 주소가 아니다
        byte[] errFrame = new byte[]{0, 0, 0, 0, 0, 0, 0x09, (byte) 0xFF, 0, 0, 0};
        if (!GlassesFrames.isErrorFrame(errFrame, 6, 9)) throw new AssertionError("error frame tag");
        if (!GlassesFrames.ipFromNotify(errFrame, 6, 8, 7, 4).isEmpty()) throw new AssertionError("error frame must not be ip");
        if (!GlassesFrames.ipFromNotify(new byte[]{0, 0, 0, 0, 0, 0, 0x08, 0, 0, 0, 0}, 6, 8, 7, 4).isEmpty())
            throw new AssertionError("0.0.0.0 must be rejected");
        if (!GlassesFrames.ipFromNotify(ipFrame, 6, 8, 9, 4).isEmpty()) throw new AssertionError("short frame must be rejected");
        if (!GlassesFrames.ipFromNotify(null, 6, 8, 7, 4).isEmpty()) throw new AssertionError("null frame");

        // media.config 목록
        List<String> names = GlassesFrames.parseMediaConfig("IMG_0001.jpg\nVID_0002.mp4\n\n# comment\nAUDIO_0003.opus\nIMG_0001.jpg\n../escape.jpg\nsub/dir.jpg\n");
        if (names.size() != 3) throw new AssertionError("count " + names);
        if (!names.get(0).equals("IMG_0001.jpg")) throw new AssertionError("first " + names.get(0));
        if (!names.get(2).equals("AUDIO_0003.opus")) throw new AssertionError("third " + names.get(2));
        if (!GlassesFrames.parseMediaConfig(null).isEmpty()) throw new AssertionError("null config");

        // 형식 판별
        if (!GlassesFrames.isVideo("VID_0002.mp4") || !GlassesFrames.isImage("IMG_0001.JPG")) throw new AssertionError("type");
        if (!GlassesFrames.isAudio("AUDIO_0003.opus")) throw new AssertionError("audio");
        if (!"video/mp4".equals(GlassesFrames.mime("VID_0002.mp4"))) throw new AssertionError("mime");
        if (!"image/jpeg".equals(GlassesFrames.mime("IMG_0001.JPG"))) throw new AssertionError("mime jpg");
        if (!"".equals(GlassesFrames.extension("noext"))) throw new AssertionError("extension");

        System.out.println("GlassesFrames OK");
    }
}
