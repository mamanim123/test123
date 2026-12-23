package app.glasses.voice;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One foreground session, anchored to a freshly fetched directory. */
final class PhysicalCapture {
    enum Signal { IGNORE, CHANGED, RESYNC }
    private Set<String> files;
    private int count;
    private long expires;
    private boolean armed;

    void sync(List<String> names, long now) {
        files = new HashSet<>(names);
        count = files.size();
        expires = now + 15 * 60_000;
        armed = true;
    }

    static int readCount(byte[] frame, int magic, int report, int tag, int length, int offset) {
        if (frame == null || length < 2 || offset < 1 || offset >= length
                || frame.length != 6 + length || (frame[0]&255) != magic
                || (frame[1]&255) != report || (frame[6]&255) != tag) return -1;
        byte[] expected = GlassesFrames.encode(magic, report, Arrays.copyOfRange(frame,6,frame.length));
        return Arrays.equals(frame,expected) ? frame[6+offset]&255 : -1;
    }

    Signal receive(int value, long now, boolean busy) {
        if (!armed || value < 0) return Signal.IGNORE;
        if (busy || now >= expires) { armed=false; return Signal.RESYNC; }
        if (value == count) return Signal.IGNORE;
        if (value < count) {
            // A completed import can reduce the reported count without deleting our local copy.
            if (value != count-1 || count!=files.size()) { armed=false; return Signal.RESYNC; }
            count=value;
            return Signal.IGNORE;
        }
        armed=false;
        return value == count+1 ? Signal.CHANGED : Signal.RESYNC;
    }

    static boolean sameOrImported(List<String> before,List<String> after,String chosen) {
        Set<String> original=new HashSet<>(before);
        Set<String> remaining=new HashSet<>(after);
        if(!original.contains(chosen) || remaining.size()!=after.size())return false;
        if(original.equals(remaining))return true;
        original.remove(chosen);
        return original.equals(remaining);
    }

    String candidate(List<String> current) {
        if (files==null || current.size()!=count+1) return null;
        Set<String> added=new HashSet<>(current);
        if (added.size()!=current.size()) return null;
        added.removeAll(files);
        if (added.size()!=1) return null;
        String name=added.iterator().next();
        return name.matches("(?i)[a-z0-9_-][a-z0-9_ -]{0,119}\\.jpe?g") ? name : null;
    }
}
