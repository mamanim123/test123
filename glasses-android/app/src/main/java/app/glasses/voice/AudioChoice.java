package app.glasses.voice;

import java.util.List;

/** Port IDs are valid only while the route is available. */
final class AudioChoice {
    // A healthy wireless route stays in use until a higher priority device returns.
    static int recover(List<Integer> wireless, int phone, int primary, int backup,
                       int current, boolean usable, boolean fixedPhone) {
        if (fixedPhone && phone >= 0) return phone;
        if (wireless.contains(primary)) return primary;
        if (wireless.contains(backup)) return backup;
        if (usable && current != phone) return current;
        if (!wireless.isEmpty()) return wireless.get(0);
        return phone;
    }

    static final class Stable {
        private int candidate = -1;
        private long since;
        int observe(int wanted, int current, long now) {
            if (wanted == current || wanted < 0) { candidate = -1; return -1; }
            if (candidate != wanted) { candidate = wanted; since = now; return -1; }
            if (now - since < 1200) return -1;
            candidate = -1;
            return wanted;
        }
    }
    static int select(List<Integer> headsets,int phone,int explicit,int active,int previous){
        if(explicit>=0&&(headsets.contains(explicit)||explicit==phone))return explicit;
        if(headsets.contains(active))return active;
        if(headsets.contains(previous))return previous;
        if(!headsets.isEmpty())return headsets.get(0);
        return phone;
    }
}
