package app.glasses.voice;

import java.util.List;

public final class PhysicalCaptureTest {
    static void check(boolean ok){if(!ok) throw new AssertionError();}
    public static void main(String[] args) {
        var d = new PhysicalCapture();
        byte[] f = GlassesFrames.encode(19,22,new byte[]{4,8,0});
        check(PhysicalCapture.readCount(f,19,22,4,3,1)==8);
        f[4]^=1;
        check(PhysicalCapture.readCount(f,19,22,4,3,1)==-1);
        check(PhysicalCapture.readCount(new byte[3],19,22,4,3,1)==-1);
        var base=List.of("z.jpg","clip.mp4");
        check(d.receive(3,0,false)==PhysicalCapture.Signal.IGNORE);
        d.sync(base,10);
        check(d.receive(2,15,false)==PhysicalCapture.Signal.IGNORE);
        check(d.receive(3,20,false)==PhysicalCapture.Signal.CHANGED);
        check(d.receive(3,21,false)==PhysicalCapture.Signal.IGNORE);
        check("a.jpg".equals(d.candidate(List.of("clip.mp4","a.jpg","z.jpg"))));
        for(String n:List.of("../a.jpg","clip.mov","a.jpg.exe","a/1.jpg","z.jpg"))
            check(d.candidate(List.of("clip.mp4",n,"z.jpg"))==null);
        check(d.candidate(List.of("1.jpg","2.jpg","z.jpg"))==null);
        check(d.candidate(base)==null);
        check(PhysicalCapture.sameOrImported(base,base,"z.jpg"));
        check(PhysicalCapture.sameOrImported(base,List.of("clip.mp4"),"z.jpg"));
        check(!PhysicalCapture.sameOrImported(base,List.of("z.jpg"),"z.jpg"));
        check(!PhysicalCapture.sameOrImported(base,List.of("clip.mp4","b.jpg"),"z.jpg"));
        d.sync(base,30);
        check(d.receive(1,35,false)==PhysicalCapture.Signal.IGNORE);
        check(d.receive(2,40,false)==PhysicalCapture.Signal.CHANGED);
        check("b.jpg".equals(d.candidate(List.of("clip.mp4","b.jpg"))));
        d.sync(base,50);
        check(d.receive(4,55,false)==PhysicalCapture.Signal.RESYNC);
        d.sync(base,60);
        check(d.receive(3,65,true)==PhysicalCapture.Signal.RESYNC);
        d.sync(base,70);
        check(d.receive(3,999999,false)==PhysicalCapture.Signal.RESYNC);
        System.out.println("PhysicalCapture OK");
    }
}
