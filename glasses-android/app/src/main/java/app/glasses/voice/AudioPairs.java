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

    /** 사용자 우선순위: 무선이어폰 > AI안경 > 휴대폰. 숫자가 작을수록 먼저 쓴다. */
    static int rank(Kind kind) {
        switch (kind) {
            case HEADSET: return 1;
            case GLASSES: return 2;
            default: return 3;
        }
    }

    static AudioPairs best(List<Port> outputs,List<Port> inputs,int current,int wirelessOutputs) {
        AudioPairs best=null;
        for (Port out:outputs) {
            Port in=match(out,inputs,wirelessOutputs,outputs);
            if (in==null) continue;
            if (best==null || rank(out.kind)<rank(best.out.kind)
                    || out.kind==best.out.kind && out.id==current) best=new AudioPairs(out,in);
        }
        return best;
    }

    /**
     * 같은 기기의 입력을 못 찾았을 때(예: A2DP 로만 붙어 통화 프로파일이 없는 무선 기기)에도
     * 우선순위가 가장 높은 무선 출력을 휴대폰 마이크와 함께 쓴다.
     * 연결된 무선이어폰·안경이 휴대폰 스피커로 조용히 떨어지는 것을 막는다.
     */
    static AudioPairs fallback(List<Port> outputs,List<Port> inputs,int current) {
        Port phoneMic=null, pick=null;
        for (Port in:inputs) if (in.kind==Kind.PHONE) { phoneMic=in; break; }
        if (phoneMic==null) return null;
        for (Port out:outputs) {
            if (out.kind==Kind.PHONE) continue;
            if (pick==null || rank(out.kind)<rank(pick.kind)
                    || out.kind==pick.kind && out.id==current) pick=out;
        }
        return pick==null ? null : new AudioPairs(pick,phoneMic);
    }
}
