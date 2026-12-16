package app.glasses.voice;

import android.app.*;
import android.content.*;
import android.widget.*;

import java.util.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

final class Notebook {
    static byte[] read(java.io.InputStream input)throws java.io.IOException{var b=new java.io.ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while((n=input.read(buf))>0)b.write(buf,0,n);return b.toByteArray();}
    static SharedPreferences notes(Context c){return c.getSharedPreferences("notes",0);}
    static final String SAVED="이 휴대폰에 기억했어요.";
    static synchronized String save(Context c,String text){
        if(text==null||text.trim().isEmpty()||text.length()>4000){Listen.logEvent("기억 저장 거절 · 길이 확인");return "1~4000자로 입력하세요.";}
        SharedPreferences p=notes(c);
        long n=System.currentTimeMillis();while(p.contains(Long.toString(n)))n++;
        String id=Long.toString(n),value=text.trim();
        boolean ok=p.edit().putString(id,value).commit()&&value.equals(p.getString(id,null));
        if(!ok)p.edit().remove(id).apply();
        Listen.logEvent(ok?"기억 저장 확인":"기억 저장 실패");
        return ok?SAVED:"저장에 실패했어요.";
    }
    static String search(Context c,String query){
        var hits=find(c,query==null?"":query.trim());
        Listen.logEvent("기억 검색 · "+hits.size()+"건");
        return hits.isEmpty()?"기억을 찾지 못했어요.":notes(c).getString(hits.get(0),"");
    }
    static boolean forget(Context c,String id){
        if(!notes(c).contains(id))return false;
        boolean ok=notes(c).edit().remove(id).commit();
        Listen.logEvent(ok?"기억 삭제 완료":"기억 삭제 실패");return ok;
    }
    private static List<String> tokens(String text){
        String cleaned=text.toLowerCase(Locale.ROOT).replaceAll("[^가-힣a-z0-9\\s]"," ");
        List<String> out=new ArrayList<>();
        for(String raw:cleaned.split("\\s+")){
            if(raw.isEmpty())continue;
            String w=raw.replaceAll("(에서|으로|한테|에게|은|는|이|가|을|를|의|에|도|로)$","");
            if(w.length()>=2)out.add(w);
            else if(w.length()==1&&w.matches("[가-힣a-z0-9]"))out.add(w);
            else if(raw.length()>=2)out.add(raw);
        }
        return out;
    }
    static List<String> searchValues(List<String> values,String query){
        String compact=query.replace(" ","").toLowerCase(Locale.ROOT);
        String stripped=query.replaceAll("(기억|메모|찾아줘|찾아|검색|알려줘|알려|뭐였지|뭐였어|뭐지|뭐야|어디였지|어디야|어디에|어디|했지|있지|있어|내가|나는|아까|방금|무슨|좀|제발)"," ").trim();
        List<String> qTokens=tokens(stripped.isEmpty()?query:stripped);
        boolean asksLive=compact.contains("산다")||compact.contains("살아")||compact.contains("사냐")||compact.contains("사는");
        List<String> scored=new ArrayList<>();
        Map<String,Integer> scoreMap=new HashMap<>();
        for(String val:values){
            String vCompact=val.replace(" ","").toLowerCase(Locale.ROOT);
            int score=0;
            if(compact.length()>=2&&vCompact.contains(compact))score+=10;
            for(String tok:qTokens){
                if(vCompact.contains(tok))score+=3;
                else if(tok.length()>=2&&vCompact.contains(tok.substring(0,2)))score+=1;
            }
            if(asksLive&&(vCompact.contains("살아")||vCompact.contains("산다")||vCompact.contains("사는")))score+=4;
            if(score>0){scoreMap.put(val,score);scored.add(val);}
        }
        scored.sort((a,b)->Integer.compare(scoreMap.get(b),scoreMap.get(a)));
        return scored;
    }
    static List<String> find(Context c,String query){
        List<String> all=new ArrayList<>(notes(c).getAll().keySet());
        all.sort(Collections.reverseOrder());
        if(query==null||query.trim().isEmpty())return all;
        List<String> vals=new ArrayList<>();
        for(String k:all)vals.add(notes(c).getString(k,""));
        List<String> hits=searchValues(vals,query);
        List<String> out=new ArrayList<>();
        for(String h:hits){
            for(String k:all){
                if(h.equals(notes(c).getString(k,""))&&!out.contains(k)){out.add(k);break;}
            }
        }
        return out;
    }
    /** 다른 로컬 명령에 해당하지 않는 자연어 질문에 대해 저장된 기억을 자동 검색한다. */
    static String recall(Context c,String text){
        if(text==null||text.trim().isEmpty())return null;
        var keys=find(c,text.trim());
        if(keys.isEmpty())return null;
        return "기억한 내용입니다. "+notes(c).getString(keys.get(0),"");
    }
    static String command(Context c,String text){
        String t=text.trim().replaceAll("[.!?]$","").trim();
        var lookup=java.util.regex.Pattern.compile("^(?:기억|메모)\\s*(?:검색(?:해줘|해)?|찾아줘|찾아|알려줘)\\s*(.*)$").matcher(t);
        if(lookup.matches())return search(c,lookup.group(1));
        if(t.matches("(?:기억|메모)\\s*(?:목록|리스트|읽어줘|보여줘|뭐야)"))t="최근 기억 알려줘";
        // "기억해/메모해/저장해/적어둬 ..." (앞쪽 명령)
        var save=java.util.regex.Pattern.compile("^(?:(?:이거|이것|이걸|방금|지금)\\s*)?(?:기억|메모|저장|적어)\\s*(?:해|둬|놔)?\\s*(?:줘|둬|놔|두세요|주세요)?\\s*(.*)$").matcher(t);
        if(save.matches()&&!t.matches("(?:기억|메모).*?(?:삭제|지워).*")){
            String body=save.group(1).trim();
            if(body.isEmpty()||body.equals("사진")||body.equals("방금 사진")){
                if(!Main.lastPhotoNote.isEmpty())return save(c,"[사진] "+Main.lastPhotoNote);
                return "기억할 내용을 같이 말해 주세요. 예) 주차는 지하 2층 B12 기억해";
            }
            return save(c,body);
        }
        // "... 기억해/메모해/저장해/적어둬" (뒤쪽 명령)
        var saveTail=java.util.regex.Pattern.compile("^(.+?)\\s*(?:라고\\s*)?(?:기억|메모|저장|적어)\\s*(?:해|둬|놔)?\\s*(?:줘|둬|놔|두세요|주세요)?$").matcher(t);
        if(saveTail.matches()){
            String body=saveTail.group(1).trim();
            if((body.equals("이거")||body.equals("이것")||body.equals("이걸")||body.equals("사진")||body.equals("방금 사진"))&&!Main.lastPhotoNote.isEmpty()){
                return save(c,"[사진] "+Main.lastPhotoNote);
            }
            if(!body.isEmpty())return save(c,body);
        }
        // "기억 검색 X", "X 기억 찾아"
        var find=java.util.regex.Pattern.compile("^(?:(?:기억|메모)\\s*(?:검색|찾아|찾아줘|알려줘)\\s*(.+)|(.+?)\\s*(?:기억|메모)\\s*(?:찾아|찾아줘|검색해|알려줘|뭐였지|뭐지|뭐야)?)$").matcher(t);
        if(find.matches()){
            String q=find.group(1)!=null?find.group(1):find.group(2);
            if(q==null||q.trim().isEmpty())return null;
            var keys=find(c,q.trim());
            return keys.isEmpty()?"기억을 찾지 못했어요.":notes(c).getString(keys.get(0),"");
        }
        // 최근 기억 목록/읽기
        if(java.util.regex.Pattern.compile("(?:아까|방금|최근|내).*(?:기억|메모)|(?:기억|메모).*(?:뭐|알려|보여|읽어|목록|리스트)").matcher(t).find()){
            List<String> all=new ArrayList<>(notes(c).getAll().keySet());
            all.sort(Collections.reverseOrder());
            if(all.isEmpty())return "저장된 기억이 없습니다.";
            StringBuilder sb=new StringBuilder("최근 기억입니다. ");
            int n=Math.min(3,all.size());
            for(int i=0;i<n;i++){
                if(i>0)sb.append(". ");
                sb.append(notes(c).getString(all.get(i),""));
            }
            return sb.toString();
        }
        // 최근 기억 삭제
        if(java.util.regex.Pattern.compile("(?:기억|메모).*(?:지워|삭제)|(?:지워|삭제).*(?:기억|메모)").matcher(t).find()){
            List<String> all=new ArrayList<>(notes(c).getAll().keySet());
            all.sort(Collections.reverseOrder());
            if(all.isEmpty())return "지울 기억이 없습니다.";
            String k=all.get(0),removed=notes(c).getString(k,"");
            if(!forget(c,k))return "기억 삭제에 실패했어요.";
            return "최근 기억을 지웠습니다. "+removed;
        }
        return null;
    }
    static void profiles(Main m){

            StringBuilder list=new StringBuilder("기본 프로필 후보입니다. 실제 연결과 기능은 미확인입니다.\n");
            try{
                for(String file:m.getAssets().list("devices")){
                    try(var input=m.getAssets().open("devices/"+file)){
                        var p=new JSONObject(new String(read(input),StandardCharsets.UTF_8));
                        list.append("\n").append(p.getString("label")).append("\n").append(p.getJSONObject("match").getJSONArray("serviceUuids").join(", ")).append("\n");
                    }
                }
            }catch(Exception e){list.append("프로필 읽기 실패");}
            new AlertDialog.Builder(m).setTitle("서비스 UUID").setMessage(list).setPositiveButton("닫기",null).show();
    }
}
