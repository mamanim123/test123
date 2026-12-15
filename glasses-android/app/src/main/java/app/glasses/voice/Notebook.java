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
    static List<String> find(Context c,String query){
        List<String> keys=new ArrayList<>(notes(c).getAll().keySet());
        keys.removeIf(k->!notes(c).getString(k,"").replace(" ","").contains(query.replace(" ","")));
        keys.sort(Collections.reverseOrder());
        return keys;
    }
    static String command(Context c,String text){
        String t=text.trim().replaceAll("[.!?]$","").trim();
        // "기억해 ...", "이거 기억해 ...", "... 기억해", "... 기억해줘"를 모두 받는다.
        var save=java.util.regex.Pattern.compile("^(?:(?:이거|이것|이걸|방금|지금)\\s*)?기억\\s*해\\s*(?:줘|둬|놔|두세요)?\\s*(.*)$").matcher(t);
        if(save.matches()){
            String body=save.group(1).trim();
            if(body.isEmpty())return "기억할 내용을 같이 말해 주세요. 예) 마마야 주차는 지하 2층 B12 기억해";
            return save(c,body);
        }
        var saveTail=java.util.regex.Pattern.compile("^(.+?)\\s*(?:라고\\s*)?기억\\s*해\\s*(?:줘|둬|놔|두세요)?$").matcher(t);
        if(saveTail.matches()){
            String body=saveTail.group(1).trim();
            if(!body.isEmpty())return save(c,body);
        }
        // "기억 검색 X", "X 기억 찾아", "X 뭐였지"
        var find=java.util.regex.Pattern.compile("^(?:기억\\s*검색\\s*(.+)|(.+?)\\s*기억\\s*(?:찾아|검색해|뭐였지|뭐지)?)$").matcher(t);
        if(find.matches()){
            String q=find.group(1)!=null?find.group(1):find.group(2);
            if(q==null||q.trim().isEmpty())return null;
            var keys=find(c,q.trim());
            return keys.isEmpty()?"기억을 찾지 못했어요.":notes(c).getString(keys.get(0),"");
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
