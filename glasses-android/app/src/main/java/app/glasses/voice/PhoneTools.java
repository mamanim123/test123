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
        try{c.startActivity(i);android.util.Log.i("LiveTools","search_place -> "+q);return "Google 지도에서 '"+q+"' 검색을 열었습니다.";}catch(RuntimeException e){android.util.Log.w("LiveTools","search_place failed");return "지도 앱을 열지 못했습니다.";}
    }
    private static boolean hasApp(Context c,String p){
        try{return c.getPackageManager().getLaunchIntentForPackage(p)!=null;}catch(RuntimeException e){return false;}
    }
    // 목적지 이름을 좌표로 바꾼다. 국내 지도 앱은 좌표가 있어야 경로를 계산한다. 실패하면 null.
    private static double[] geocode(Context c,String name){
        ExecutorService ex=Executors.newSingleThreadExecutor();
        try{
            return ex.submit(()->{
                try{
                    if(!android.location.Geocoder.isPresent())return null;
                    android.location.Geocoder g=new android.location.Geocoder(c,Locale.KOREAN);
                    java.util.List<android.location.Address> list=g.getFromLocationName(name,1);
                    if(list==null||list.isEmpty())return null;
                    android.location.Address a=list.get(0);
                    return new double[]{a.getLatitude(),a.getLongitude()};
                }catch(Exception e){return null;}
            }).get(4,TimeUnit.SECONDS);
        }catch(Exception e){return null;}
        finally{ex.shutdownNow();}
    }
    static String navigate(Context c,String q){
        String dest=q==null?"":q.trim();
        if(dest.isEmpty()){
            Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("google.navigation:q=My+Location"));
            i.setPackage("com.google.android.apps.maps");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try{c.startActivity(i);android.util.Log.i("LiveTools","navigate -> current location");return "현재 위치 지도를 열었습니다.";}catch(RuntimeException e){return "지도 앱을 열지 못했습니다.";}
        }
        double[] ll=geocode(c,dest);
        String at=ll==null?"":" ("+String.format(Locale.US,"%.5f,%.5f",ll[0],ll[1])+")";
        // 국내에서는 구글 지도가 자동차 길찾기를 계산하지 못한다('경로를 찾을 수 없음').
        // 좌표를 얻었으면 네이버 지도 즉시 안내 -> 카카오맵 -> 구글 지도 순으로 시도한다.
        if(hasApp(c,"com.nhn.android.nmap")){
            String u="nmap://navigation?dname="+Uri.encode(dest)+"&appname=app.glasses.voice"+(ll==null?"":"&dlat="+ll[0]+"&dlng="+ll[1]);
            Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(u));
            i.setPackage("com.nhn.android.nmap");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try{c.startActivity(i);android.util.Log.i("LiveTools","navigate -> naver"+at);return "네이버 지도에서 '"+dest+"' 길안내를 시작했습니다.";}catch(RuntimeException e){android.util.Log.w("LiveTools","naver nav failed");}
        }
        if(ll!=null&&hasApp(c,"net.daum.android.map")){
            Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("kakaomap://route?ep="+ll[0]+","+ll[1]+"&by=CAR"));
            i.setPackage("net.daum.android.map");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try{c.startActivity(i);android.util.Log.i("LiveTools","navigate -> kakao"+at);return "카카오맵에서 '"+dest+"' 길안내를 열었습니다.";}catch(RuntimeException e){android.util.Log.w("LiveTools","kakao nav failed");}
        }
        Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(ll==null?"google.navigation:q="+Uri.encode(dest):"google.navigation:q="+ll[0]+","+ll[1]));
        i.setPackage("com.google.android.apps.maps");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{c.startActivity(i);android.util.Log.i("LiveTools","navigate -> google"+at);return "Google 지도에서 '"+dest+"' 길안내를 시작했습니다.";}catch(RuntimeException e){return "길안내를 시작하지 못했습니다.";}
    }
    // 음악을 재생해 달라고 했던 상태인지 기억한다. Live가 닫히며 음악이 멈추면 되살린다.
    private static volatile boolean musicWanted=false;
    static void resumeIfStopped(Context c){
        if(!musicWanted)return;
        if(musicActive(c))return;
        mediaKey(c,android.view.KeyEvent.KEYCODE_MEDIA_PLAY);
        android.util.Log.i("LiveTools","music kept playing");
    }
    static void forgetMusic(){musicWanted=false;}
    static boolean mediaKey(Context c,int code){
        android.media.AudioManager am=(android.media.AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
        if(am==null)return false;
        am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN,code));
        am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP,code));
        return true;
    }
    private static boolean musicActive(Context c){
        android.media.AudioManager am=(android.media.AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
        return am!=null&&am.isMusicActive();
    }
    private static String launchMusicApp(Context c){
        String[] apps={"com.sec.android.app.music","com.google.android.apps.youtube.music","skplanet.musicmate"};
        android.content.pm.PackageManager pm=c.getPackageManager();
        for(String p:apps){
            Intent i=pm.getLaunchIntentForPackage(p);
            if(i==null)continue;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try{
                c.startActivity(i);
                mediaKey(c,android.view.KeyEvent.KEYCODE_MEDIA_PLAY);
                android.util.Log.i("LiveTools","music app opened -> "+p);
                return (p.contains("sec.android")?"삼성 뮤직":p.contains("youtube")?"유튜브 뮤직":"FLO")+"을 열어 재생했습니다.";
            }catch(RuntimeException ignored){}
        }
        return "음악 앱을 찾지 못했습니다.";
    }
    static String playMusic(Context c,String q){
        String key=q==null?"":q.trim();
        musicWanted=true;
        if(key.isEmpty()){
            // 듣던 곡이 있으면 재생키만 보내 이어 듣는다. 앱을 새로 열지 않는다.
            mediaKey(c,android.view.KeyEvent.KEYCODE_MEDIA_PLAY);
            for(int i=0;i<6;i++){
                try{Thread.sleep(200);}catch(InterruptedException ignored){}
                if(musicActive(c)){
                    android.util.Log.i("LiveTools","resume existing music");
                    return "듣던 음악을 이어서 재생했습니다.";
                }
            }
            android.util.Log.i("LiveTools","no resumable music -> open app");
            return launchMusicApp(c);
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
