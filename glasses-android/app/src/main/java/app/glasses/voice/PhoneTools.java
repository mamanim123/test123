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
                    android.util.Log.i("LiveTools","app notification path");Listen.voiceEvent("앱 실행 · 알림 경로");
                }else{
                    screen.startActivity(launch);
                    android.util.Log.i("LiveTools","app start requested");Listen.voiceEvent("앱 실행 요청 · 전환 미확인");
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
        try{c.startActivity(i);android.util.Log.i("LiveTools","search_place -> "+q);return "Google 지도에서 '"+q+"' 검색을 요청했습니다.";}catch(RuntimeException e){android.util.Log.w("LiveTools","search_place failed");return "지도 앱을 열지 못했습니다.";}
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
            try{c.startActivity(i);android.util.Log.i("LiveTools","navigate -> current location");return "현재 위치 지도 열기를 요청했습니다.";}catch(RuntimeException e){return "지도 앱을 열지 못했습니다.";}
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
            try{c.startActivity(i);android.util.Log.i("LiveTools","navigate -> naver"+at);return "네이버 지도에서 '"+dest+"' 길안내를 요청했습니다.";}catch(RuntimeException e){android.util.Log.w("LiveTools","naver nav failed");}
        }
        if(ll!=null&&hasApp(c,"net.daum.android.map")){
            Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("kakaomap://route?ep="+ll[0]+","+ll[1]+"&by=CAR"));
            i.setPackage("net.daum.android.map");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try{c.startActivity(i);android.util.Log.i("LiveTools","navigate -> kakao"+at);return "카카오맵에서 '"+dest+"' 길안내를 요청했습니다.";}catch(RuntimeException e){android.util.Log.w("LiveTools","kakao nav failed");}
        }
        Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(ll==null?"google.navigation:q="+Uri.encode(dest):"google.navigation:q="+ll[0]+","+ll[1]));
        i.setPackage("com.google.android.apps.maps");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{c.startActivity(i);android.util.Log.i("LiveTools","navigate -> google"+at);return "Google 지도에서 '"+dest+"' 길안내를 요청했습니다.";}catch(RuntimeException e){return "길안내를 시작하지 못했습니다.";}
    }
    // 음악을 재생해 달라고 했던 상태인지 기억한다. Live가 닫히며 음악이 멈추면 되살린다.
    private static volatile boolean musicWanted=false;
    static void resumeIfStopped(Context c){
        if(!musicWanted)return;
        if(musicActive(c))return;
        mediaKey(c,android.view.KeyEvent.KEYCODE_MEDIA_PLAY);
        android.util.Log.i("LiveTools","music kept playing");
    }
    static String pauseMusic(Context c){
        forgetMusic();
        if(!mediaKey(c,android.view.KeyEvent.KEYCODE_MEDIA_PAUSE))return "음악을 제어할 수 없습니다.";
        Listen.voiceEvent("음악 일시정지 요청");
        return "음악 일시정지를 요청했어요.";
    }
    static String home(Context c){
        Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{
            Main screen=Realtime.visible.get();
            if(screen==null||!screen.hasWindowFocus())return "앱을 강제 종료할 수 없어요. "+Commands.notifyAction(c,home,"홈으로 이동");
            c.startActivity(home);
            return "홈 화면 이동을 요청했어요. 앱은 백그라운드에 남을 수 있어요.";
        }catch(RuntimeException e){return "홈 화면으로 이동하지 못했어요.";}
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
                return (p.contains("sec.android")?"삼성 뮤직":p.contains("youtube")?"유튜브 뮤직":"FLO")+"에 재생을 요청했습니다.";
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
                    return "음악 재생이 감지됐어요.";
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
    // 현재 좌표. 최근 2분 내 좌표가 있으면 그대로 쓰고, 없으면 한 번만 측위를 요청한다.
    private static double[] here(Context c){
        try{
            if(c.checkSelfPermission(ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED
              &&c.checkSelfPermission(ACCESS_COARSE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return null;
            android.location.LocationManager lm=(android.location.LocationManager)c.getSystemService(Context.LOCATION_SERVICE);
            if(lm==null)return null;
            android.location.Location best=null;
            for(String p:new String[]{android.location.LocationManager.GPS_PROVIDER,android.location.LocationManager.NETWORK_PROVIDER}){
                try{android.location.Location l=lm.getLastKnownLocation(p);if(l!=null&&(best==null||l.getTime()>best.getTime()))best=l;}catch(RuntimeException ignored){}
            }
            if(best!=null&&System.currentTimeMillis()-best.getTime()<120000)return new double[]{best.getLatitude(),best.getLongitude()};
            final android.location.Location[] got=new android.location.Location[1];
            final java.util.concurrent.CountDownLatch latch=new java.util.concurrent.CountDownLatch(1);
            android.location.LocationListener lis=new android.location.LocationListener(){
                public void onLocationChanged(android.location.Location l){got[0]=l;latch.countDown();}
                public void onProviderEnabled(String p){}
                public void onProviderDisabled(String p){}
                public void onStatusChanged(String p,int s,android.os.Bundle b){}
            };
            boolean asked=false;
            for(String p:new String[]{android.location.LocationManager.NETWORK_PROVIDER,android.location.LocationManager.GPS_PROVIDER}){
                try{if(lm.isProviderEnabled(p)){lm.requestSingleUpdate(p,lis,android.os.Looper.getMainLooper());asked=true;break;}}catch(RuntimeException ignored){}
            }
            if(asked)latch.await(5,TimeUnit.SECONDS);
            android.location.Location l=got[0]!=null?got[0]:best;
            if(l==null)return null;
            return new double[]{l.getLatitude(),l.getLongitude()};
        }catch(Exception e){return null;}
    }
    private static String fetch(String url)throws Exception{
        java.net.HttpURLConnection h=(java.net.HttpURLConnection)new java.net.URL(url).openConnection();
        h.setConnectTimeout(6000);h.setReadTimeout(8000);h.setRequestProperty("Accept","application/json");
        try(java.io.InputStream in=h.getInputStream();java.util.Scanner sc=new java.util.Scanner(in,"UTF-8").useDelimiter("\\A")){
            return sc.hasNext()?sc.next():"";
        }finally{h.disconnect();}
    }
    static String location(Context c){
        double[] ll=here(c);
        if(ll==null){android.util.Log.w("LiveTools","location unavailable");return "위치를 확인할 수 없습니다. 위치 권한이 허용되어 있는지 확인해 주세요.";}
        ExecutorService ex=Executors.newSingleThreadExecutor();
        String place="";
        try{
            place=ex.submit(()->{
                try{
                    if(!android.location.Geocoder.isPresent())return "";
                    java.util.List<android.location.Address> list=new android.location.Geocoder(c,Locale.KOREAN).getFromLocation(ll[0],ll[1],1);
                    if(list==null||list.isEmpty())return "";
                    android.location.Address a=list.get(0);
                    StringBuilder sb=new StringBuilder();
                    String[] parts={a.getAdminArea(),a.getLocality(),a.getThoroughfare()};
                    for(String s:parts)if(s!=null&&!s.trim().isEmpty())sb.append(s.trim()).append(' ');
                    return sb.toString().trim();
                }catch(Exception e){return "";}
            }).get(3,TimeUnit.SECONDS);
        }catch(Exception ignored){}finally{ex.shutdownNow();}
        String at=String.format(Locale.US,"%.4f,%.4f",ll[0],ll[1]);
        android.util.Log.i("LiveTools","location -> "+at+(place.isEmpty()?"":" "+place));
        return "현재 위치는 위도 "+String.format(Locale.US,"%.4f",ll[0])+", 경도 "+String.format(Locale.US,"%.4f",ll[1])
            +(place.isEmpty()?"":" ("+place+")")+" 입니다.";
    }
    static String convertCurrency(Context c,double amount,String currency){
        String code=currency==null?"":currency.trim().toUpperCase(Locale.US);
        if(!code.matches("[A-Z]{3}")||!(amount>0))return "금액과 통화 코드를 확인해 주세요.";
        if(code.equals("KRW"))return String.format(Locale.KOREAN,"%,.0f원입니다.",amount);
        ExecutorService ex=Executors.newSingleThreadExecutor();
        try{
            String body=ex.submit(()->fetch("https://open.er-api.com/v6/latest/USD")).get(9,TimeUnit.SECONDS);
            org.json.JSONObject j=new org.json.JSONObject(body);
            if(!"success".equals(j.optString("result")))return "환율을 조회하지 못했습니다.";
            org.json.JSONObject rates=j.getJSONObject("rates");
            double krw=rates.optDouble("KRW",0),unit=rates.optDouble(code,0);
            if(!(unit>0))return "'"+code+"' 통화를 찾지 못했습니다.";
            double rate=krw/unit;
            if(!(rate>0)||Double.isInfinite(rate))return "환율을 계산하지 못했습니다.";
            long won=Math.round(amount*rate);
            String date=j.optString("time_last_update_utc","");
            android.util.Log.i("LiveTools","convert_currency -> "+amount+" "+code+" = "+won+" KRW");
            return String.format(Locale.KOREAN,"%,.0f %s는 약 %,d원입니다. (1 %s = %,.2f원 · 기준 %s)",amount,code,won,code,rate,date);
        }catch(Exception e){
            android.util.Log.w("LiveTools","convert_currency failed "+e.getClass().getSimpleName());
            return "환율을 조회하지 못했습니다. 잠시 후 다시 시도해 주세요.";
        }finally{ex.shutdownNow();}
    }
    private static String sky(int code){
        if(code==0)return "맑음";
        if(code==1||code==2)return "조금 흐림";
        if(code==3)return "흐림";
        if(code==45||code==48)return "안개";
        if(code>=51&&code<=57)return "이슬비";
        if(code>=61&&code<=67)return "비";
        if(code>=71&&code<=77)return "눈";
        if(code>=80&&code<=82)return "소나기";
        if(code>=85&&code<=86)return "눈 소나기";
        if(code>=95)return "천둥번개";
        return "날씨";
    }
    static String weather(Context c){
        double[] ll=here(c);
        if(ll==null){android.util.Log.w("LiveTools","weather no location");return "위치를 확인할 수 없어 날씨를 조회하지 못했습니다.";}
        ExecutorService ex=Executors.newSingleThreadExecutor();
        try{
            String url="https://api.open-meteo.com/v1/forecast?latitude="+String.format(Locale.US,"%.4f",ll[0])
                +"&longitude="+String.format(Locale.US,"%.4f",ll[1])
                +"&current=temperature_2m,apparent_temperature,weather_code&timezone=auto";
            String body=ex.submit(()->fetch(url)).get(9,TimeUnit.SECONDS);
            org.json.JSONObject cur=new org.json.JSONObject(body).getJSONObject("current");
            double t=cur.optDouble("temperature_2m",Double.NaN),feels=cur.optDouble("apparent_temperature",Double.NaN);
            if(Double.isNaN(t))return "날씨 정보를 읽지 못했습니다.";
            String sky=sky(cur.optInt("weather_code",-1));
            android.util.Log.i("LiveTools","weather -> "+String.format(Locale.US,"%.1f",t)+" "+sky);
            return "지금 기온은 "+String.format(Locale.KOREAN,"%.1f도",t)
                +(Double.isNaN(feels)?"":" (체감 "+String.format(Locale.KOREAN,"%.1f도",feels)+")")+", "+sky+"입니다.";
        }catch(Exception e){
            android.util.Log.w("LiveTools","weather failed "+e.getClass().getSimpleName());
            return "날씨를 조회하지 못했습니다. 잠시 후 다시 시도해 주세요.";
        }finally{ex.shutdownNow();}
    }
    private static boolean valid(String n){return n!=null&&n.matches("[+]?[0-9]{7,15}");}
}
