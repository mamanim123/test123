package app.glasses.voice;

import java.util.List;

/** Port IDs are valid only while the route is available. */
final class AudioChoice {
    static int select(List<Integer> headsets,int phone,int explicit,int active,int previous){
        if(explicit>=0&&(headsets.contains(explicit)||explicit==phone))return explicit;
        if(headsets.contains(active))return active;
        if(headsets.contains(previous))return previous;
        if(!headsets.isEmpty())return headsets.get(0);
        return phone;
    }
}
