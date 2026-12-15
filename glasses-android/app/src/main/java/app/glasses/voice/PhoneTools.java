package app.glasses.voice;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import org.json.*;
import static android.Manifest.permission.*;

final class PhoneTools {
    static String now(){
        return ZonedDateTime.now().format(DateTimeFormatter.ofPattern("uuuu-MM-dd EEEE HH:mm:ss VV",Locale.KOREAN));
    }
    static JSONObject definition(String name,String description)throws JSONException{
        JSONObject query=new JSONObject().put("type","STRING").put("description",description);
        JSONObject schema=new JSONObject().put("type","OBJECT").put("properties",new JSONObject().put("query",query))
            .put("required",new JSONArray().put("query"));
        return new JSONObject().put("name",name).put("description",description).put("parameters",schema);
    }
    static String execute(Main m,String name,String query,BooleanSupplier active)throws Exception{
        if(m==null)return "MaMa-AI 화면을 열어 주세요.";
        if(query.trim().isEmpty()||query.length()>100)return "대상을 다시 말해 주세요.";
        boolean dial=name.equals("dial_phone");
        String target=query.replace(" ","");
        List<String> numbers=new ArrayList<>();
        Intent app=null;
        if(dial){
            String number=Commands.prefs(m).getString("tel:"+target,target.replace("-",""));
            if(valid(number))numbers.add(number);
            else{
                if(m.checkSelfPermission(READ_CONTACTS)!=0)return "기기 탭에서 연락처 접근을 허용하세요.";
                try(var cursor=m.getContentResolver().query(Phone.CONTENT_URI,new String[]{Phone.NUMBER},
                        "REPLACE("+Phone.DISPLAY_NAME+",' ','')=?",new String[]{target},null)){
                    while(cursor!=null&&cursor.moveToNext()){
                        String n=android.telephony.PhoneNumberUtils.stripSeparators(cursor.getString(0));
                        if(valid(n)&&!numbers.contains(n))numbers.add(n);
                    }
                }
            }
            if(numbers.isEmpty())return "일치하는 연락처가 없습니다.";
        }else{
            String saved=Commands.prefs(m).getString("app:"+target,null);
            if(saved!=null)app=Intent.makeMainActivity(ComponentName.unflattenFromString(saved));
            else app=Commands.resolve(m,target);
            if(app==null)return "설치된 앱을 찾지 못했습니다.";
        }
        Intent launch=app;
        var result=new CompletableFuture<String>();
        m.runOnUiThread(()->{
            if(!active.getAsBoolean()||Realtime.visible.get()!=m||result.isDone()){
                result.complete("요청 취소됨");return;
            }
            try{
                if(!dial){
                    m.startActivity(launch);
                    result.complete("앱 실행을 요청했습니다.");
                }else{
                    String[] choices=numbers.toArray(new String[0]);
                    boolean direct=m.checkSelfPermission(CALL_PHONE)==0;
                    new AlertDialog.Builder(m).setTitle(query+(direct?" · 번호를 누르면 발신":" · 전화 앱에서 확인"))
                        .setItems(choices,(dialog,index)->{
                            m.stopService(new Intent(m,Listen.class));
                            Commands.open(m,new Intent(direct?Intent.ACTION_CALL:Intent.ACTION_DIAL,Uri.fromParts("tel",choices[index],null)));
                        }).setNegativeButton("취소",null).show();
                    result.complete("화면에서 전화번호 선택을 기다립니다.");
                }
            }catch(RuntimeException ex){result.complete("실행할 수 없습니다.");}
        });
        try{return result.get(5,TimeUnit.SECONDS);}finally{result.cancel(false);}
    }
    private static boolean valid(String n){return n!=null&&n.matches("[+]?[0-9]{7,15}");}
}
