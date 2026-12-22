package app.glasses.voice;

import java.util.List;

/** A communication port is usable only with an input belonging to the same device. */
final class AudioPairs {
    enum Kind { HEADSET, GLASSES, PHONE }
    static final class Port {
        final int id;
        final Kind kind;
        final String address, name;
        Port(int id, Kind kind, String address, String name) {
            this.id=id;
            this.kind=kind;
            this.address=valid(address) ? address : "";
            this.name=name==null ? "" : name.trim();
        }
    }
    static boolean valid(String address) {
        return address!=null && !address.isEmpty() && !address.equals("02:00:00:00:00:00")
                && !address.equals("00:00:00:00:00:00");
    }
    static boolean glasses(String address,String name,String saved,String label) {
        return valid(saved) && saved.equalsIgnoreCase(address)
                || label!=null && !label.isEmpty() && label.equalsIgnoreCase(name);
    }
    final Port out, in;
    AudioPairs(Port out,Port in) { this.out=out; this.in=in; }

    private static Port match(Port out,List<Port> inputs,int wirelessOutputs,List<Port> outputs) {
        Port only=null,named=null;
        int count=0,names=0;
        for (Port in:inputs) {
            if (out.kind==Kind.PHONE) {
                if (in.kind==Kind.PHONE) return in;
                continue;
            }
            if (in.kind==Kind.PHONE) continue;
            count++;
            if (!out.address.isEmpty() && !in.address.isEmpty()) {
                if (out.address.equalsIgnoreCase(in.address)) return in;
                continue;
            }
            only=in;
            if (!out.name.isEmpty() && out.name.equalsIgnoreCase(in.name)) {
                named=in;
                names++;
            }
        }
        if (names==1) {
            for (Port other:outputs) if (other!=out && other.kind!=Kind.PHONE
                    && out.name.equalsIgnoreCase(other.name)) return null;
            return named;
        }
        return count==1 && wirelessOutputs==1 ? only : null;
    }

    static AudioPairs best(List<Port> outputs,List<Port> inputs,int current,int wirelessOutputs) {
        AudioPairs best=null;
        for (Port out:outputs) {
            Port in=match(out,inputs,wirelessOutputs,outputs);
            if (in==null) continue;
            if (best==null || out.kind.ordinal()<best.out.kind.ordinal()
                    || out.kind==best.out.kind && out.id==current) best=new AudioPairs(out,in);
        }
        return best;
    }
}
