package app.glasses.voice;

public class LiveFramesTest {
    public static void main(String[] args) {
        LiveFrames frames = new LiveFrames();
        if (frames.fresh(true, 100) != null) throw new AssertionError("empty");
        frames.put("phone", false, 100);
        if (frames.fresh(true, 101) != null) throw new AssertionError("phone as glasses");
        frames.put("glasses", true, 200);
        if (frames.fresh(false, 201) != null) throw new AssertionError("glasses as phone");
        LiveFrames.Frame shot = frames.fresh(true, 201);
        if (!shot.jpeg.equals("glasses") || frames.fresh(true, 3199) != shot)
            throw new AssertionError("current frame");
        frames.put("", true, 3100);
        if (frames.fresh(true, 3200) != null) throw new AssertionError("stale frame");
        frames.put("new", true, 4000);
        if (frames.fresh(true, 4000) == shot) throw new AssertionError("old frame");
        frames.clear();
        if (frames.fresh(true, 4001) != null) throw new AssertionError("stopped stream");
    }
}
