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
    static String save(Context c,String text){
        if(text.trim().isEmpty()||text.length()>4000)return "1~4000자로 입력하세요.";
        notes(c).edit().putString(String.valueOf(System.currentTimeMillis()),text.trim()).apply();
        return "이 휴대폰에 기억했어요.";
    }
    private static List<String> tokens(String text){
        String cleaned=text.toLowerCase(Locale.ROOT).replaceAll("[^가-힣a-z0-9\\s]"," ");
        List<String> out=new ArrayList<>();
        for(String raw:cleaned.split("\\s+")){
            if(raw.isEmpty())continue;
            String w=raw.replaceAll("(에서|으로|한테|에게|은|는|이|가|을|를|의|에|도|로)$","");
            if(w.length()>=2)out.add(w);
            else if(raw.length()>=2)out.add(raw);
        }
        return out;
    }
    static List<String> find(Context c,String query){
        String compact=query.replace(" ","").toLowerCase(Locale.ROOT);
        List<String> qTokens=tokens(query);
        List<String> all=new ArrayList<>(notes(c).getAll().keySet());
        all.sort(Collections.reverseOrder());
        List<String> scored=new ArrayList<>();
        Map<String,Integer> scoreMap=new HashMap<>();
        for(String k:all){
            String val=notes(c).getString(k,"");
            String vCompact=val.replace(" ","").toLowerCase(Locale.ROOT);
            int score=0;
            if(!compact.isEmpty()&&vCompact.contains(compact))score+=10;
            for(String tok:qTokens)if(vCompact.contains(tok))score+=2;
            if(score>0){scoreMap.put(k,score);scored.add(k);}
        }
        scored.sort((a,b)->{
            int cmp=Integer.compare(scoreMap.get(b),scoreMap.get(a));
            return cmp!=0?cmp:b.compareTo(a);
        });
        return scored;
    }
    static String command(Context c,String text){
        String t=text.trim().replaceAll("[.!?]$","").trim();
        // "기억해/메모해/저장해/적어둬 ..." (앞쪽 명령)
        var save=java.util.regex.Pattern.compile("^(?:(?:이거|이것|이걸|방금|지금)\\s*)?(?:기억|메모|저장|적어)\\s*(?:해|둬|놔)?\\s*(?:줘|둬|놔|두세요|주세요)?\\s*(.*)$").matcher(t);
        if(save.matches()){
            String body=save.group(1).trim();
            if(body.isEmpty())return "기억할 내용을 같이 말해 주세요. 예) 주차는 지하 2층 B12 기억해";
            return save(c,body);
        }
        // "... 기억해/메모해/저장해/적어둬" (뒤쪽 명령)
        var saveTail=java.util.regex.Pattern.compile("^(.+?)\\s*(?:라고\\s*)?(?:기억|메모|저장|적어)\\s*(?:해|둬|놔)?\\s*(?:줘|둬|놔|두세요|주세요)?$").matcher(t);
        if(saveTail.matches()){
            String body=saveTail.group(1).trim();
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
        // "기억" 단어가 없어도 자연어 질문("~ 뭐였지", "~ 어디야", "~ 어디 했지", "~ 알려줘", "~ 찾아줘")이면 저장된 기억에서 자동 검색
        var natural=java.util.regex.Pattern.compile("^(.+?)\\s*(?:뭐였지|뭐였어|뭐지|뭐야|어디였지|어디야|어디\\s*했지|어디\\s*뒀지|어디\\s*놨지|알려\\s*줘|알려주세요|찾아\\s*줘|찾아주세요)$").matcher(t);
        if(natural.matches()&&!notes(c).getAll().isEmpty()){
            String q=natural.group(1).trim();
            if(!q.isEmpty()){
                var keys=find(c,q);
                if(!keys.isEmpty())return notes(c).getString(keys.get(0),"");
            }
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
