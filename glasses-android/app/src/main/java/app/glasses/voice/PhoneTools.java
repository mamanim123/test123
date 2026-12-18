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
        if(name.equals("open_app"))schema.getJSONObject("properties").put("alternate",
            new JSONObject().put("type","STRING").put("description","같은 앱의 영문 또는 한글 명칭"));
        if(name.equals("take_photo"))schema.getJSONObject("properties").put("purpose",
            new JSONObject().put("type","STRING")
                .put("description","scene=눈앞의 것·글자·화면을 보고 답하기, translate=화면 속 외국어를 번역, sentence=화면과 무관한 문장 번역(촬영 불필요)")
                .put("enum",new JSONArray().put("scene").put("translate").put("sentence")));
        return new JSONObject().put("name",name).put("description",description).put("parameters",schema);
    }
    static String openApp(Context context,String name,String alternate,BooleanSupplier active)throws Exception{
        if(context==null||name.trim().isEmpty())return "앱 이름을 확인하세요.";
        Intent found=Commands.resolve(context,name);
        if(found==null&&!alternate.trim().isEmpty())found=Commands.resolve(context,alternate);
        if(found==null){
            android.util.Log.i("LiveTools","app unresolved");
            return "앱을 하나로 찾지 못했습니다. 기기 탭에서 앱 별칭을 지정하세요.";
        }
        Intent launch=found.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        var result=new CompletableFuture<String>();
        context.getMainExecutor().execute(()->{
            if(!active.getAsBoolean()||result.isDone()){result.complete("요청 취소됨");return;}
            Main screen=Realtime.visible.get();
            try{
                if(screen==null||!screen.hasWindowFocus()){
                    result.complete(Commands.notifyAction(context,launch,"앱 열기 · "+name));
                    android.util.Log.i("LiveTools","app notification path");
                }else{
                    screen.startActivity(launch);
                    android.util.Log.i("LiveTools","app start requested");
                    result.complete("앱 실행을 요청했습니다.");
                }
            }catch(RuntimeException ex){
                android.util.Log.w("LiveTools","app launch "+ex.getClass().getSimpleName());
                result.complete("Android에서 앱을 열 수 없습니다.");
            }
        });
        try{return result.get(5,TimeUnit.SECONDS);}finally{result.cancel(false);}
    }
    static String dial(Main m,String query,BooleanSupplier active)throws Exception{
        if(m==null)return "MaMa-AI 화면을 열어 주세요.";
        if(query.trim().isEmpty()||query.length()>100)return "대상을 다시 말해 주세요.";

        String target=query.replace(" ","");
        List<String> numbers=new ArrayList<>();
        {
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
        }
        var result=new CompletableFuture<String>();
        m.runOnUiThread(()->{
            if(!active.getAsBoolean()||Realtime.visible.get()!=m||result.isDone()){
                result.complete("요청 취소됨");return;
            }
            try{
                    String[] choices=numbers.toArray(new String[0]);
                    boolean direct=m.checkSelfPermission(CALL_PHONE)==0;
                    new AlertDialog.Builder(m).setTitle(query+(direct?" · 번호를 누르면 발신":" · 전화 앱에서 확인"))
                        .setItems(choices,(dialog,index)->{
                            m.stopService(new Intent(m,Listen.class));
                            Commands.open(m,new Intent(direct?Intent.ACTION_CALL:Intent.ACTION_DIAL,Uri.fromParts("tel",choices[index],null)));
                        }).setNegativeButton("취소",null).show();
                    result.complete("화면에서 전화번호 선택을 기다립니다.");
            }catch(RuntimeException ex){result.complete("실행할 수 없습니다.");}
        });
        try{return result.get(5,TimeUnit.SECONDS);}finally{result.cancel(false);}
    }
    static String searchPlace(Context c,String q){
        if(q==null||q.trim().isEmpty())return "무엇을 찾을지 말해 주세요.";
        Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com/maps/search/?api=1&query="+Uri.encode(q.trim())));
        i.setPackage("com.google.android.apps.maps");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{c.startActivity(i);return "Google 지도에서 '"+q+"' 검색을 열었습니다.";}catch(RuntimeException e){return "지도 앱을 열지 못했습니다.";}
    }
    static String navigate(Context c,String q){
        if(q==null||q.trim().isEmpty())return "목적지를 말해 주세요.";
        Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("google.navigation:q="+Uri.encode(q.trim())));
        i.setPackage("com.google.android.apps.maps");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{c.startActivity(i);return "Google 지도에서 '"+q+"' 길안내를 시작했습니다.";}catch(RuntimeException e){return "길안내를 시작하지 못했습니다.";}
    }
    static String playMusic(Context c,String q){
        String key=q==null?"":q.trim();
        if(key.isEmpty()){
            android.media.AudioManager am=(android.media.AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
            if(am!=null){
                am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN,android.view.KeyEvent.KEYCODE_MEDIA_PLAY));
                am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP,android.view.KeyEvent.KEYCODE_MEDIA_PLAY));
                return "최근 음악 재생을 요청했습니다.";
            }
        }
        String[] apps={"com.sec.android.app.music","com.google.android.apps.youtube.music","skplanet.musicmate"};
        for(String p:apps){
            Intent i=new Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(android.app.SearchManager.QUERY,key).setPackage(p);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try{c.startActivity(i);return (p.contains("sec.android")?"삼성 뮤직":p.contains("youtube")?"유튜브 뮤직":"FLO")+"에서 '"+key+"' 재생을 요청했습니다.";}catch(RuntimeException ignored){}
        }
        return "음악 앱을 찾지 못했습니다.";
    }
    private static boolean valid(String n){return n!=null&&n.matches("[+]?[0-9]{7,15}");}
}
