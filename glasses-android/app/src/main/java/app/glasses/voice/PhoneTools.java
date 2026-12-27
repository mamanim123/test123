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
    // 통역 전용 모델(translationConfig)의 targetLanguageCode 값. 한국어로 번역할 상대 언어를 BCP-47 로 바꾼다.
    static String translateCode(String language){
        if(language==null)return "en";
        String s=language.trim().toLowerCase(Locale.ROOT);
        if(s.matches("[a-z]{2,3}(-[a-z0-9]{2,8})?"))return s;
        if(s.contains("일본")||s.contains("日")||s.contains("japan"))return "ja";
        if(s.contains("중국")||s.contains("china")||s.contains("mandarin"))return "zh";
        if(s.contains("태국")||s.contains("thai"))return "th";
        if(s.contains("베트남")||s.contains("vietnam"))return "vi";
        if(s.contains("프랑스")||s.contains("french"))return "fr";
        if(s.contains("독일")||s.contains("german"))return "de";
        if(s.contains("스페인")||s.contains("spanish"))return "es";
        if(s.contains("러시아")||s.contains("russian"))return "ru";
        if(s.contains("아랍")||s.contains("arab"))return "ar";
        if(s.contains("힌디")||s.contains("hindi"))return "hi";
        if(s.contains("인도네시아")||s.contains("indones"))return "id";
        if(s.contains("영어")||s.contains("영문")||s.contains("english"))return "en";
        return "en";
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
        if(MapPlan.mapApp(name))return active.getAsBoolean()?showMap(context,name,"",null,false):"요청 취소됨";
        Intent found=Commands.resolve(context,name);
        if(found==null&&!alternate.trim().isEmpty())found=Commands.resolve(context,alternate);
        if(found==null){
            android.util.Log.i("LiveTools","app unresolved");
            return "앱을 하나로 찾지 못했습니다. 기기 탭에서 앱 별칭을 지정하세요.";
        }
        if(found.getComponent()!=null&&MapPlan.GOOGLE_PACKAGE.equals(found.getComponent().getPackageName())
                &&MapPlan.provider(name)!=MapPlan.Provider.GOOGLE)return showMap(context,"지도","",null,false);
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
    private static volatile String pendingCallName="";
    private static volatile String pendingCallNumber="";
    private static volatile long pendingCallUntil=0L;

    static boolean hasPendingCall(){
        return !pendingCallNumber.isEmpty()&&android.os.SystemClock.elapsedRealtime()<pendingCallUntil;
    }

    static void clearPendingCall(){
        pendingCallName="";
        pendingCallNumber="";
        pendingCallUntil=0L;
    }

    static List<String> lookupNumbers(Context c,String query){
        List<String> numbers=new ArrayList<>();
        if(c==null||query==null)return numbers;
        String target=query.replace(" ","");
        if(target.isEmpty()||target.length()>100)return numbers;
        String number=Commands.prefs(c).getString("tel:"+target,target.replace("-",""));
        if(valid(number)){numbers.add(number);return numbers;}
        if(c.checkSelfPermission(READ_CONTACTS)!=0)return numbers;
        try(var cursor=c.getContentResolver().query(Phone.CONTENT_URI,new String[]{Phone.NUMBER},
                "REPLACE("+Phone.DISPLAY_NAME+",' ','')=?",new String[]{target},null)){
            while(cursor!=null&&cursor.moveToNext()){
                String n=android.telephony.PhoneNumberUtils.stripSeparators(cursor.getString(0));
                if(valid(n)&&!numbers.contains(n))numbers.add(n);
            }
        }catch(RuntimeException ex){
            android.util.Log.w("LiveTools","contacts query failed "+ex.getClass().getSimpleName());
        }
        return numbers;
    }

    private static String executeCall(Context c,String label,String number){
        boolean direct=c.checkSelfPermission(CALL_PHONE)==0;
        Intent intent=new Intent(direct?Intent.ACTION_CALL:Intent.ACTION_DIAL,Uri.fromParts("tel",number,null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        var km=c.getSystemService(android.app.KeyguardManager.class);
        boolean locked=km!=null&&km.isKeyguardLocked();
        if(!locked){
            try{
                c.stopService(new Intent(c,Listen.class));
                c.startActivity(intent);
                Listen.voiceEvent(direct?"전화 발신 요청":"다이얼 화면 열기");
                return direct?(label+"에게 전화를 걸고 있습니다."):"전화 앱에서 확인 후 발신하세요.";
            }catch(RuntimeException ex){
                android.util.Log.w("LiveTools","call start failed "+ex.getClass().getSimpleName());
            }
        }
        String notify=Commands.notifyAction(c,intent,(direct?"전화 걸기 · ":"전화 확인 · ")+label);
        return notify.startsWith("알림을")?"화면이 잠겨 있거나 백그라운드입니다. 알림을 눌러 전화를 거세요.":notify;
    }

    static String confirmPendingCall(Context c,String raw){
        if(!hasPendingCall())return null;
        String q=raw==null?"":raw.replaceAll("[\\s,.!?~]+","");
        if(q.matches("(아니|아니오|아니요|취소|그만|안해|안걸어|말고|됐어).*")){
            clearPendingCall();
            return "전화 걸기를 취소했습니다.";
        }
        if(q.matches("(응|어|네|예|그래|좋아|걸어|전화해|발신|통화|확인|해줘|걸어줘).*")){
            String name=pendingCallName,number=pendingCallNumber;
            clearPendingCall();
            return executeCall(c,name,number);
        }
        return null;
    }

    static String dial(Main m,String query,BooleanSupplier active)throws Exception{
        return dial(m,m,query,false,active);
    }

    static String dial(Context c,Main m,String query,boolean directConfirm,BooleanSupplier active)throws Exception{
        Context ctx=c!=null?c:m;
        if(ctx==null)return "앱 컨텍스트를 찾을 수 없습니다.";
        if(query==null||query.trim().isEmpty()||query.length()>100)return "대상을 다시 말해 주세요.";
        String target=query.replace(" ","");
        String alias=Commands.prefs(ctx).getString("tel:"+target,null);
        if(alias==null&&!valid(target.replace("-",""))&&ctx.checkSelfPermission(READ_CONTACTS)!=0)
            return "기기 탭에서 연락처 접근을 허용하세요.";
        List<String> numbers=lookupNumbers(ctx,query);
        if(numbers.isEmpty())return "일치하는 연락처가 없습니다.";
        if(directConfirm){
            clearPendingCall();
            return executeCall(ctx,query.trim(),numbers.get(0));
        }
        pendingCallName=query.trim();
        pendingCallNumber=numbers.get(0);
        pendingCallUntil=android.os.SystemClock.elapsedRealtime()+18000L;
        if(m==null||Realtime.visible.get()!=m||!m.hasWindowFocus()){
            boolean direct=ctx.checkSelfPermission(CALL_PHONE)==0;
            Intent intent=new Intent(direct?Intent.ACTION_CALL:Intent.ACTION_DIAL,Uri.fromParts("tel",numbers.get(0),null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Commands.notifyAction(ctx,intent,(direct?"전화 걸기 · ":"전화 확인 · ")+pendingCallName);
            return pendingCallName+"("+numbers.get(0)+")로 전화를 걸까요? 걸어 또는 취소라고 말씀하세요.";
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
                        clearPendingCall();
                        m.stopService(new Intent(m,Listen.class));
                        Commands.open(m,new Intent(direct?Intent.ACTION_CALL:Intent.ACTION_DIAL,Uri.fromParts("tel",choices[index],null)));
                    }).setNegativeButton("취소",(d,w)->clearPendingCall()).show();
                result.complete(pendingCallName+"("+numbers.get(0)+")로 전화를 걸까요? 화면에서 누르거나 걸어라고 말씀하세요.");
            }catch(RuntimeException ex){
                android.util.Log.w("LiveTools","dial dialog failed "+ex.getClass().getSimpleName());
                result.complete("실행할 수 없습니다.");
            }
        });
        try{return result.get(5,TimeUnit.SECONDS);}finally{result.cancel(false);}
    }
    static String savePlaces(Context c,MapPlan plan){
        String links=plan.links(android.os.SystemClock.elapsedRealtime());
        if(links.isEmpty())return "최근 검색 결과가 없어요. 먼저 장소를 찾아 주세요.";
        return Notebook.save(c,"[네이버 지도 검색 링크]\n"+links);
    }
    static String searchPlace(Context c,String q,MapPlan plan){
        if(MapPlan.index(q)>=0){
            var picked=plan.pick(q,android.os.SystemClock.elapsedRealtime());
            return picked==null?"최근 검색 결과가 없어요. 찾을 장소를 알려 주세요.":picked.description;
        }
        plan.remember(Collections.emptyList(),android.os.SystemClock.elapsedRealtime());
        if(q==null||q.trim().isEmpty())return "무엇을 찾을지 말해 주세요.";
        if(VoiceRequest.here(q))return location(c);
        String extracted=VoiceRequest.place(q);
        String term=(extracted.isEmpty()?q:extracted).replaceFirst("^(내 주변|내주변|가까운|근처|주변|인근)(에 있는|에있는|의|에)? *","").trim();
        if(term.isEmpty())return "어떤 장소를 찾을까요?";
        if(!android.location.Geocoder.isPresent())return "이 휴대폰에서 장소 검색 서비스를 사용할 수 없어요.";
        double[] origin=here(c);
        boolean nearby=q.matches(".*(근처|주변|인근|가까운).*")||term.matches("약국|편의점|카페|병원|맛집|주유소|식당|화장실|ATM");
        if(nearby&&origin==null)return "주변을 찾을 수 있도록 현재 위치를 확인하거나 동네 이름을 알려 주세요.";
        var pool=Executors.newSingleThreadExecutor();
        try{
            var matches=pool.submit(()->{
                var g=new android.location.Geocoder(c,Locale.KOREAN);
                List<android.location.Address> found=Collections.emptyList();
                if(origin!=null){
                    double lat=origin[0],lon=origin[1];
                    found=geocodeNameBounds(g,term,8,Math.max(-90,lat-.1),Math.max(-180,lon-.15),
                            Math.min(90,lat+.1),Math.min(180,lon+.15));
                }
                if(!nearby&&(found==null||found.isEmpty()))found=geocodeName(g,term,5);
                var results=new ArrayList<MapPlan.Place>();
                Set<String> seen=new HashSet<>();
                if(found!=null)for(var a:found){
                    if(!a.hasLatitude()||!a.hasLongitude())continue;
                    float[] d={0};
                    if(origin!=null)android.location.Location.distanceBetween(origin[0],origin[1],a.getLatitude(),a.getLongitude(),d);
                    if(nearby&&d[0]>10000)continue;
                    String address=a.getAddressLine(0);
                    String title=a.getFeatureName();
                    if(address==null||address.isBlank())continue;
                    String label=title!=null&&!title.isBlank()&&!address.contains(title)?title+" "+address:address;
                    if(origin!=null)label+=" (직선 약 "+VoiceRequest.distance(d[0])+")";
                    if(seen.add(address))results.add(new MapPlan.Place(title==null||title.isBlank()?address:title,
                        label,a.getLatitude(),a.getLongitude(),origin==null?Float.POSITIVE_INFINITY:d[0]));
                }
                android.util.Log.i("LiveTools","search_place -> candidates="+results.size());
                return results;
            }).get(6,TimeUnit.SECONDS);
            if(matches.isEmpty())return "장소를 확인하지 못했습니다. 동네나 지점 이름을 알려 주세요.";
            plan.remember(matches,android.os.SystemClock.elapsedRealtime());
            return "휴대폰 위치 서비스의 검색 후보입니다. "+plan.describe(3);
        }catch(Exception e){
            android.util.Log.w("LiveTools","search_place failed "+e.getClass().getSimpleName());
            return "장소 검색 서비스가 응답하지 않아요. 주소를 확인하지 못했습니다.";
        }finally{pool.shutdownNow();}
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
                    java.util.List<android.location.Address> list=geocodeName(g,name,1);
                    if(list==null||list.isEmpty())return null;
                    android.location.Address a=list.get(0);
                    return new double[]{a.getLatitude(),a.getLongitude()};
                }catch(Exception e){return null;}
            }).get(4,TimeUnit.SECONDS);
        }catch(Exception e){return null;}
        finally{ex.shutdownNow();}
    }
    static String navigate(Context c,String q,String spoken,MapPlan plan){
        String dest=MapPlan.stripProvider(q==null?"":q.trim());
        if(dest.isEmpty())return "어디까지 안내할까요?";
        var picked=plan.pick(dest,android.os.SystemClock.elapsedRealtime());
        if(picked==null&&MapPlan.index(dest)>=0)return "최근 검색 결과에서 그 장소를 찾지 못했어요. 목적지를 말해 주세요.";
        double[] ll=picked==null?geocode(c,dest):new double[]{picked.lat,picked.lon};
        String name=picked==null?dest:picked.title;
        if(Thread.currentThread().isInterrupted())return "길안내 요청 취소됨";
        String result=showMap(c,spoken,name,ll,MapPlan.walking(spoken));
        return ll==null?"목적지 좌표를 확인하지 못해 장소를 검색합니다. "+result:result;
    }
    static volatile long lastMapLaunchAt=0;
    static String showMap(Context c,String spoken,String query,double[] dest,boolean walk){
        var provider=MapPlan.provider(spoken);
        String q=query==null?"":query.trim();
        String enc=Uri.encode(q);
        String pkg,url,label;
        boolean route=dest!=null;
        boolean transit=!walk&&MapPlan.transit(spoken);
        if(provider==MapPlan.Provider.GOOGLE){
            pkg=MapPlan.GOOGLE_PACKAGE;label="구글 지도";
            url=route?"google.navigation:q="+dest[0]+","+dest[1]+(walk?"&mode=w":transit?"&mode=r":""):
                q.isEmpty()?"geo:0,0":"geo:0,0?q="+enc;
        }else if(provider==MapPlan.Provider.KAKAO){
            pkg="net.daum.android.map";label="카카오맵";
            url=route?"kakaomap://route?ep="+dest[0]+","+dest[1]+"&by="+(walk?"FOOT":transit?"PUBLICTRANSIT":"CAR"):
                q.isEmpty()?"kakaomap://open":"kakaomap://search?q="+enc;
        }else{
            pkg=MapPlan.NAVER_PACKAGE;label="네이버 지도";
            double[] start=route&&(walk||transit)?here(c):null;
            String from=start!=null?"slat="+start[0]+"&slng="+start[1]+"&sname="+Uri.encode("현재위치")+"&":"";
            String action=route?(walk?"route/walk":transit?"route/public":"navigation")+"?"+from+"dlat="+dest[0]+"&dlng="+dest[1]+"&dname="+enc:
                    q.isEmpty()?"map?":"search?query="+enc;
            url="nmap://"+action+(action.endsWith("?")?"":"&")+"appname="+Uri.encode(c.getPackageName());
        }
        Intent intent=new Intent(Intent.ACTION_VIEW,Uri.parse(url)).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        String task=route?(walk?"도보 길찾기":transit?"대중교통 길찾기":"길안내"):q.isEmpty()?"열기":"검색";
        try{
            if(!hasApp(c,pkg))throw new ActivityNotFoundException();
            Main screen=Realtime.visible.get();
            boolean visible=screen!=null&&screen.hasWindowFocus();
            if(visible)c.startActivity(intent);
            else if(!fullScreen(c,intent,label+" "+task)){
                android.app.ActivityOptions opts=android.app.ActivityOptions.makeBasic();
                if(android.os.Build.VERSION.SDK_INT>=34)
                    opts.setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                try{android.app.PendingIntent.getActivity(c,23,intent,android.app.PendingIntent.FLAG_IMMUTABLE|android.app.PendingIntent.FLAG_ONE_SHOT|android.app.PendingIntent.FLAG_CANCEL_CURRENT).send(c.getApplicationContext(),0,null,null,null,null,opts.toBundle());}
                catch(android.app.PendingIntent.CanceledException ignored){c.startActivity(intent);}
            }
            lastMapLaunchAt=android.os.SystemClock.elapsedRealtime();
            android.util.Log.i("LiveTools","navigate -> "+provider+" "+task+" bal="+(visible?"foreground":"fullscreen"));
            return label+" "+task+"를 요청했습니다.";
        }catch(ActivityNotFoundException|SecurityException e){
            if(provider!=MapPlan.Provider.NAVER)return label+" 앱을 열 수 없어요.";
            String web="https://map.naver.com/p/"+(q.isEmpty()?"":"search/"+enc);
            try{
                c.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(web)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                android.util.Log.i("LiveTools","navigate -> NAVER web");
                return "네이버 지도 앱을 사용할 수 없어 네이버 지도 웹 열기를 요청했습니다."+(route?" 길안내는 시작되지 않았어요.":"");
            }catch(RuntimeException ignored){return "네이버 지도 앱과 웹 화면을 열 수 없어요.";}
        }
    }
    // 화면 꺼짐·잠금·주머니 상태에서도 지도가 열리도록 전체화면 인텐트 알림을 띄운다.
    private static boolean fullScreen(Context c,Intent intent,String title){
        try{
            var nm=(android.app.NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
            if(nm==null)return false;
            var ch=new android.app.NotificationChannel("map","지도 열기",android.app.NotificationManager.IMPORTANCE_HIGH);
            ch.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
            if(!nm.areNotificationsEnabled())return false;
            var opts=android.app.ActivityOptions.makeBasic();
            if(android.os.Build.VERSION.SDK_INT>=34)
                opts.setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
            var pi=android.app.PendingIntent.getActivity(c,23,intent,
                android.app.PendingIntent.FLAG_IMMUTABLE|android.app.PendingIntent.FLAG_ONE_SHOT|android.app.PendingIntent.FLAG_CANCEL_CURRENT,opts.toBundle());
            var n=new android.app.Notification.Builder(c,"map")
                .setSmallIcon(android.R.drawable.ic_dialog_map).setContentTitle(title)
                .setContentText("길안내를 엽니다").setCategory(android.app.Notification.CATEGORY_NAVIGATION)
                .setVisibility(android.app.Notification.VISIBILITY_PUBLIC)
                .setTimeoutAfter(10000).setAutoCancel(true)
                .setFullScreenIntent(pi,true).setContentIntent(pi).build();
            nm.cancel(23);
            nm.notify(23,n);
            return true;
        }catch(RuntimeException e){return false;}
    }
    // 음악을 재생해 달라고 했던 상태인지 기억한다. Live가 닫히며 음악이 멈추면 되살린다.
    private static volatile boolean musicWanted=false;
    static void resumeIfStopped(Context c){
        if(!musicWanted)return;
        musicWanted=false;
        if(musicActive(c))return;
        mediaKey(c,android.view.KeyEvent.KEYCODE_MEDIA_PLAY);
        android.util.Log.i("LiveTools","music resume requested");
    }
    static String pauseMusic(Context c){
        forgetMusic();
        boolean wasPlaying=musicActive(c);
        if(!mediaKey(c,android.view.KeyEvent.KEYCODE_MEDIA_PAUSE))return "음악을 제어할 수 없습니다.";
        if(wasPlaying&&awaitMusic(c,false,8))return "미디어 재생이 멈췄어요.";
        Listen.voiceEvent("음악 일시정지 요청");
        return "음악 일시정지를 요청했어요.";
    }
    static String home(Context c){
        String viaAccess=MapControl.goHomeOrStopNav();
        if(viaAccess!=null)return viaAccess;
        Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{
            Main screen=Realtime.visible.get();
            boolean canBg=android.provider.Settings.canDrawOverlays(c);
            if((screen==null||!screen.hasWindowFocus())&&!canBg)return "앱을 강제 종료할 수 없어요. "+Commands.notifyAction(c,home,"홈으로 이동");
            c.startActivity(home);
            return "홈 화면으로 이동했어요. 내비 안내가 계속되면 알림이나 지도에서 종료해 주세요.";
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
    private static boolean awaitMusic(Context c,boolean playing,int attempts){
        for(int i=0;i<attempts;i++){
            if(musicActive(c)==playing)return true;
            try{Thread.sleep(150);}catch(InterruptedException e){Thread.currentThread().interrupt();return false;}
        }
        return musicActive(c)==playing;
    }
    static String playMusic(Context c,String q){
        String key=VoiceRequest.song(q==null?"":q);
        musicWanted=false;
        boolean wasPlaying=musicActive(c);
        if(key.isEmpty()){
            if(!wasPlaying)mediaKey(c,android.view.KeyEvent.KEYCODE_MEDIA_PLAY);
            if(wasPlaying||awaitMusic(c,true,7)){
                musicWanted=true;
                android.util.Log.i("LiveTools","play_music -> media active");
                return "미디어 재생이 감지됐어요.";
            }
        }
        if(Thread.currentThread().isInterrupted())return "재생 요청을 취소했습니다.";
        Intent search=new Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .putExtra(android.app.SearchManager.QUERY,key)
            .putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS,"vnd.android.cursor.item/audio")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        var pm=c.getPackageManager();
        Set<String> packages=new LinkedHashSet<>(Arrays.asList("com.sec.android.app.music","com.google.android.apps.youtube.music","skplanet.musicmate"));
        for(var match:pm.queryIntentActivities(search,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)){
            String pkg=match.activityInfo.packageName;
            if(pkg.contains("music")||pkg.contains("spotify")||pkg.contains("melon"))packages.add(pkg);
        }
        for(String pkg:packages){
            if(Thread.currentThread().isInterrupted())break;
            Intent target=new Intent(search).setPackage(pkg);
            boolean supportsSearch=target.resolveActivity(pm)!=null;
            if(!supportsSearch){
                if(!key.isEmpty())continue;
                target=pm.getLaunchIntentForPackage(pkg);
                if(target==null)continue;
                target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            try{
                c.startActivity(target);
                boolean active=awaitMusic(c,true,12);
                if(!active&&key.isEmpty()&&!Thread.currentThread().isInterrupted()){
                    mediaKey(c,android.view.KeyEvent.KEYCODE_MEDIA_PLAY);
                    active=awaitMusic(c,true,12);
                }
                musicWanted=active;
                android.util.Log.i("LiveTools","play_music -> "+pkg+" active="+active+" search="+supportsSearch);
                if(!active)return "음악 앱에 요청했지만 재생을 확인하지 못했어요.";
                return key.isEmpty()?"미디어 재생이 감지됐어요.":"재생 요청 뒤 미디어가 재생 중이에요. 곡 제목은 확인할 수 없어요.";
            }catch(android.content.ActivityNotFoundException|SecurityException ignored){}
        }
        return "재생 요청을 받을 음악 앱을 찾지 못했어요.";
    }
    // 현재 좌표. 최근 2분 내 좌표가 있으면 그대로 쓰고, 없으면 한 번만 측위를 요청한다.
    private static double[] here(Context c){
        try{
            if(c.checkSelfPermission(ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED
              &&c.checkSelfPermission(ACCESS_COARSE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return null;
            android.location.LocationManager lm=(android.location.LocationManager)c.getSystemService(Context.LOCATION_SERVICE);
            if(lm==null||!lm.isLocationEnabled())return null;
            String[] providers={android.location.LocationManager.FUSED_PROVIDER,android.location.LocationManager.NETWORK_PROVIDER,android.location.LocationManager.GPS_PROVIDER};
            android.location.Location best=null;
            for(String p:providers){
                try{android.location.Location l=lm.getLastKnownLocation(p);if(l!=null&&(best==null||l.getTime()>best.getTime()))best=l;}catch(RuntimeException ignored){}
            }
            if(best!=null&&android.os.SystemClock.elapsedRealtimeNanos()-best.getElapsedRealtimeNanos()<120000000000L)return new double[]{best.getLatitude(),best.getLongitude()};
            final android.location.Location[] got=new android.location.Location[1];
            final java.util.concurrent.CountDownLatch latch=new java.util.concurrent.CountDownLatch(1);
            var cancel=new android.os.CancellationSignal();
            boolean asked=false;
            for(String p:providers){
                try{
                    if(lm.isProviderEnabled(p)){
                        lm.getCurrentLocation(p,cancel,c.getMainExecutor(),l->{
                            if(l!=null){got[0]=l;latch.countDown();}
                        });
                        asked=true;
                    }
                }catch(RuntimeException ex){
                    android.util.Log.w("LiveTools","location provider "+p+" "+ex.getClass().getSimpleName());
                }
            }
            try{if(asked)latch.await(5,TimeUnit.SECONDS);}
            finally{cancel.cancel();}
            android.location.Location l=got[0]!=null?got[0]:best;
            if(l==null)return null;
            return new double[]{l.getLatitude(),l.getLongitude()};
        }catch(Exception e){return null;}
    }

    private static List<android.location.Address> geocodeLocation(android.location.Geocoder g,double lat,double lon,int max)throws Exception{
        if(android.os.Build.VERSION.SDK_INT>=33){
            var f=new CompletableFuture<List<android.location.Address>>();
            g.getFromLocation(lat,lon,max,new android.location.Geocoder.GeocodeListener(){
                @Override public void onGeocode(List<android.location.Address> addresses){f.complete(addresses);}
                @Override public void onError(String errorMessage){f.complete(Collections.emptyList());}
            });
            return f.get(4,TimeUnit.SECONDS);
        }
        return geocodeLocationLegacy(g,lat,lon,max);
    }
    @SuppressWarnings("deprecation")
    private static List<android.location.Address> geocodeLocationLegacy(android.location.Geocoder g,double lat,double lon,int max)throws Exception{
        return g.getFromLocation(lat,lon,max);
    }
    private static List<android.location.Address> geocodeName(android.location.Geocoder g,String name,int max)throws Exception{
        if(android.os.Build.VERSION.SDK_INT>=33){
            var f=new CompletableFuture<List<android.location.Address>>();
            g.getFromLocationName(name,max,new android.location.Geocoder.GeocodeListener(){
                @Override public void onGeocode(List<android.location.Address> addresses){f.complete(addresses);}
                @Override public void onError(String errorMessage){f.complete(Collections.emptyList());}
            });
            return f.get(4,TimeUnit.SECONDS);
        }
        return geocodeNameLegacy(g,name,max);
    }
    @SuppressWarnings("deprecation")
    private static List<android.location.Address> geocodeNameLegacy(android.location.Geocoder g,String name,int max)throws Exception{
        return g.getFromLocationName(name,max);
    }
    private static List<android.location.Address> geocodeNameBounds(android.location.Geocoder g,String name,int max,double lbLat,double lbLon,double rtLat,double rtLon)throws Exception{
        if(android.os.Build.VERSION.SDK_INT>=33){
            var f=new CompletableFuture<List<android.location.Address>>();
            g.getFromLocationName(name,max,lbLat,lbLon,rtLat,rtLon,new android.location.Geocoder.GeocodeListener(){
                @Override public void onGeocode(List<android.location.Address> addresses){f.complete(addresses);}
                @Override public void onError(String errorMessage){f.complete(Collections.emptyList());}
            });
            return f.get(4,TimeUnit.SECONDS);
        }
        return geocodeNameBoundsLegacy(g,name,max,lbLat,lbLon,rtLat,rtLon);
    }
    @SuppressWarnings("deprecation")
    private static List<android.location.Address> geocodeNameBoundsLegacy(android.location.Geocoder g,String name,int max,double lbLat,double lbLon,double rtLat,double rtLon)throws Exception{
        return g.getFromLocationName(name,max,lbLat,lbLon,rtLat,rtLon);
    }
    private static String fetch(String url)throws Exception{
        java.net.HttpURLConnection h=(java.net.HttpURLConnection)new java.net.URL(url).openConnection();
        h.setConnectTimeout(6000);h.setReadTimeout(8000);h.setRequestProperty("Accept","application/json");
        try(java.io.InputStream in=h.getInputStream();java.util.Scanner sc=new java.util.Scanner(in,"UTF-8").useDelimiter("\\A")){
            return sc.hasNext()?sc.next():"";
        }finally{h.disconnect();}
    }
    private static String locationFailure(Context c){
        if(c.checkSelfPermission(ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED
           &&c.checkSelfPermission(ACCESS_COARSE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            return "앱 위치 권한을 허용해 주세요.";
        android.location.LocationManager lm=c.getSystemService(android.location.LocationManager.class);
        if(lm==null||!lm.isLocationEnabled())return "휴대폰 위치 기능을 켜 주세요.";
        return "위치 신호를 받지 못했습니다. 앱을 열고 창가나 실외에서 다시 시도해 주세요.";
    }
    static String location(Context c){
        double[] ll=here(c);
        if(ll==null){android.util.Log.w("LiveTools","location unavailable");return locationFailure(c);}
        ExecutorService ex=Executors.newSingleThreadExecutor();
        String place="";
        try{
            place=ex.submit(()->{
                try{
                    if(!android.location.Geocoder.isPresent())return "";
                    java.util.List<android.location.Address> list=geocodeLocation(new android.location.Geocoder(c,Locale.KOREAN),ll[0],ll[1],1);
                    if(list==null||list.isEmpty())return "";
                    android.location.Address a=list.get(0);
                    StringBuilder sb=new StringBuilder();
                    if(a.getAddressLine(0)!=null&&!a.getAddressLine(0).isBlank())return a.getAddressLine(0);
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
    static String weather(Context c,String area){
        area=area.trim();
        double[] ll=null;
        if(area.isEmpty()){
            ll=here(c);
            if(ll==null){android.util.Log.w("LiveTools","weather no location");return locationFailure(c)+" 지역명과 날씨를 함께 말씀하셔도 됩니다.";}
        }else{
            if(area.length()>60)return "시군구나 동 이름으로 다시 말씀해 주세요.";
            ExecutorService lookup=Executors.newSingleThreadExecutor();
            final String query=area;
            try{
                var hits=lookup.submit(()->geocodeName(new android.location.Geocoder(c,Locale.KOREA),query,2)).get(5,TimeUnit.SECONDS);
                if(hits!=null&&!hits.isEmpty()){
                    android.location.Address hit=hits.get(0);
                    if(hits.size()>1&&!java.util.Objects.equals(hit.getAdminArea(),hits.get(1).getAdminArea()))
                        return "같은 이름의 지역이 여러 곳입니다. 시도와 시군구를 함께 말씀해 주세요.";
                    ll=new double[]{hit.getLatitude(),hit.getLongitude()};
                }
            }catch(Exception e){android.util.Log.w("LiveTools","weather geocoder "+e.getClass().getSimpleName());}
            finally{lookup.shutdownNow();}
            if(ll==null)return "해당 지역을 찾지 못했습니다. 시군구를 포함해 다시 말씀해 주세요.";
        }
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
            return (area.isEmpty()?"":area+" ")+ "지금 기온은 "+String.format(Locale.KOREAN,"%.1f도",t)
                +(Double.isNaN(feels)?"":" (체감 "+String.format(Locale.KOREAN,"%.1f도",feels)+")")+", "+sky+"입니다.";
        }catch(Exception e){
            android.util.Log.w("LiveTools","weather failed "+e.getClass().getSimpleName());
            return "날씨를 조회하지 못했습니다. 잠시 후 다시 시도해 주세요.";
        }finally{ex.shutdownNow();}
    }
    private static boolean valid(String n){return n!=null&&n.matches("[+]?[0-9]{7,15}");}

    // ---- 볼륨·미디어 제어: Live 경로와 로컬 경로가 모두 이 함수를 쓴다 ----
    static String volume(Context c,String action,String level){
        android.media.AudioManager am=(android.media.AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
        if(am==null)return "볼륨을 제어할 수 없습니다.";
        String a=action==null?"":action.trim().toLowerCase(Locale.ROOT);
        String lv=level==null?"":level.trim();
        int steps=(lv.contains("많이")||lv.contains("크게")||lv.contains("확"))?3:1;
        int[] streams=am.getMode()==android.media.AudioManager.MODE_IN_COMMUNICATION
            ?new int[]{android.media.AudioManager.STREAM_MUSIC,android.media.AudioManager.STREAM_VOICE_CALL}
            :new int[]{android.media.AudioManager.STREAM_MUSIC};
        int stream=android.media.AudioManager.STREAM_MUSIC;
        int now=am.getStreamVolume(stream),max=Math.max(1,am.getStreamMaxVolume(stream));
        int target;
        if(a.equals("mute")||a.contains("음소거")&&!a.contains("해제")&&!a.contains("풀")){
            for(int s:streams)am.adjustStreamVolume(s,android.media.AudioManager.ADJUST_MUTE,0);
            android.util.Log.i("LiveTools","volume -> mute");
            return "음소거했습니다.";
        }
        if(a.contains("해제")||a.contains("풀")||a.equals("unmute")){
            for(int s:streams)am.adjustStreamVolume(s,android.media.AudioManager.ADJUST_UNMUTE,0);
            android.util.Log.i("LiveTools","volume -> unmute");
            return "음소거를 풀었습니다.";
        }
        if(a.equals("up")||a.equals("raise")||a.contains("올")||a.contains("높")||a.contains("키"))target=Math.min(max,now+steps);
        else if(a.equals("down")||a.equals("lower")||a.contains("내")||a.contains("줄")||a.contains("낮"))target=Math.max(0,now-steps);
        else if(a.equals("max")||a.contains("최대"))target=max;
        else if(a.equals("min")||a.contains("최소")||a.contains("꺼"))target=0;
        else if(a.equals("set")||a.matches("[0-9]{1,3}")){
            int want=a.equals("set")&&lv.matches("[0-9]{1,3}")?Integer.parseInt(lv):(a.matches("[0-9]{1,3}")?Integer.parseInt(a):-1);
            target=want<0?now:Math.max(0,Math.min(max,Math.round(want*max/100f)));
        }else{
            android.util.Log.i("LiveTools","volume -> get");
            return "현재 볼륨은 "+Math.round(now*100f/max)+"퍼센트입니다.";
        }
        for(int s:streams)am.setStreamVolume(s,target,0);
        android.util.Log.i("LiveTools","volume -> "+target+"/"+max);
        return "볼륨을 "+Math.round(target*100f/max)+"퍼센트로 조절했습니다.";
    }
    static String mediaAction(Context c,String action){
        String a=action==null?"":action.trim().toLowerCase(Locale.ROOT);
        int code;
        if(a.equals("next")||a.contains("다음"))code=android.view.KeyEvent.KEYCODE_MEDIA_NEXT;
        else if(a.equals("previous")||a.equals("prev")||a.contains("이전"))code=android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS;
        else if(a.equals("pause")||a.contains("일시정지")||a.contains("멈"))code=android.view.KeyEvent.KEYCODE_MEDIA_PAUSE;
        else if(a.equals("stop")||a.contains("정지"))code=android.view.KeyEvent.KEYCODE_MEDIA_STOP;
        else if(a.matches("play|resume|재생|재개|음악재생|음악재개|다시틀어"))return playMusic(c,"");
        else return "재생, 일시정지, 다음 곡, 이전 곡 중 어떤 동작인가요?";
        if(code==android.view.KeyEvent.KEYCODE_MEDIA_PAUSE)return pauseMusic(c);
        if(code==android.view.KeyEvent.KEYCODE_MEDIA_STOP)forgetMusic();
        if(!mediaKey(c,code))return "음악을 제어할 수 없습니다.";
        android.util.Log.i("LiveTools","media -> "+a);
        return code==android.view.KeyEvent.KEYCODE_MEDIA_NEXT?"다음 곡을 요청했어요."
            :code==android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS?"이전 곡을 요청했어요.":"음악 정지를 요청했어요.";
    }
    // 앱별 딥링크 실행. 앱 이름 + 동작(검색·열기) + 검색어.
    static String appAction(Context c,String app,String action,String query){
        String name=Commands.normalized(app==null?"":app);
        String q=query==null?"":query.trim();
        String act=action==null?"":action.trim().toLowerCase(Locale.ROOT);
        if(name.matches(".*(뮤직|음악|music|멜론).*")&&act.matches("play|재생"))return playMusic(c,q);
        if(act.equals("search")&&q.isEmpty())return "검색할 내용을 알려 주세요.";
        if((name.contains("지도")||name.contains("맵")||name.contains("maps"))&&!q.isEmpty()&&VoiceRequest.here(q))
            return location(c);
        String enc=Uri.encode(q);
        Intent i=null;String label=null;
        if(name.contains("유튜브")||name.contains("youtube")){
            if(hasApp(c,"com.google.android.youtube")){
                i=new Intent(Intent.ACTION_VIEW,Uri.parse(q.isEmpty()?"https://www.youtube.com/":"https://www.youtube.com/results?search_query="+enc)).setPackage("com.google.android.youtube");
                label=q.isEmpty()?"유튜브":"유튜브 '"+q+"' 검색";
            }
        }else if(MapPlan.mapApp(name)){
            return showMap(c,name,q,null,false);
        }else if(name.contains("설정")||name.contains("세팅")||name.contains("setting")){
            String key=name+q;
            String a=key.contains("와이파이")||key.contains("wifi")?android.provider.Settings.ACTION_WIFI_SETTINGS
                :key.contains("블루투스")||key.contains("bluetooth")?android.provider.Settings.ACTION_BLUETOOTH_SETTINGS
                :key.contains("소리")||key.contains("볼륨")?android.provider.Settings.ACTION_SOUND_SETTINGS
                :key.contains("접근성")?android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS
                :key.contains("배터리")?android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS
                :android.provider.Settings.ACTION_SETTINGS;
            i=new Intent(a);label="설정";
        }else if(name.contains("문자")||name.contains("메시지")||name.contains("sms")){
            i=new Intent(Intent.ACTION_SENDTO,Uri.parse("smsto:"));label="문자";
        }else if(name.contains("전화")||name.contains("다이얼")){
            i=new Intent(Intent.ACTION_DIAL);label="전화";
        }else if(name.contains("인터넷")||name.contains("브라우저")||name.contains("크롬")||name.contains("chrome")){
            i=new Intent(Intent.ACTION_VIEW,Uri.parse(q.startsWith("http")?q:"https://www.google.com/search?q="+enc));
            label="브라우저";
        }
        if(i==null&&!name.isEmpty()&&!q.isEmpty()&&act.equals("search")){
            Intent launch=Commands.resolve(c,app);
            if(launch!=null&&launch.getComponent()!=null){
                Intent search=new Intent(Intent.ACTION_SEARCH).setPackage(launch.getComponent().getPackageName())
                        .putExtra(android.app.SearchManager.QUERY,q);
                if(search.resolveActivity(c.getPackageManager())!=null){
                    i=search;
                    label=app+" 검색";
                }
            }
        }
        if(i==null){
            android.util.Log.w("LiveTools","app_action unresolved -> "+(app==null?"":app));
            return "그 앱을 찾지 못했습니다. 앱 이름을 짧게 말해 주세요.";
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{
            c.startActivity(i);
            android.util.Log.i("LiveTools","app_action -> "+name+" "+(act.isEmpty()?"open":act));
            return label+" 요청을 보냈습니다.";
        }catch(RuntimeException e){
            android.util.Log.w("LiveTools","app_action failed");
            return "앱을 열지 못했습니다.";
        }
    }
    /** 절약형 장소/대표메뉴 안내: 경량 모델(gemini-2.5-flash) + Google Search 1회 호출, 출력 220토큰 제한. */
    static String placeInfo(String apiKey,String name,String area){
        String target=((area==null?"":area.trim())+" "+(name==null?"":name.trim())).trim();
        if(target.isEmpty())return "장소 이름을 알려 주세요.";
        if(apiKey==null||apiKey.trim().isEmpty())return "Gemini API 키가 설정되어 있지 않습니다.";
        java.net.HttpURLConnection conn=null;
        try{
            java.net.URL url=new java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.6-flash:generateContent");
            conn=(java.net.HttpURLConnection)url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(6000);conn.setReadTimeout(10000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type","application/json; charset=UTF-8");
            conn.setRequestProperty("x-goog-api-key",apiKey.trim());
            String prompt="장소 또는 요청 '"+target+"'에 대해: 특정 가게라면 이름·주소·대표메뉴 2~3가지와 특징을, '맛집/카페/식당/추천'이라면 실제 유명한 곳 2~3곳의 이름·주소·대표메뉴를, '충전소/주차장/병원/약국/주유소' 같은 시설이라면 가까운 실제 시설 2~3곳의 이름과 도로명(또는 지번) 주소를 한국어 2~3문장으로 아주 짧게 알려줘. 확인되지 않으면 추측하지 말고 확인 어렵다고 해.";
            JSONObject body=new JSONObject()
                .put("contents",new JSONArray().put(new JSONObject().put("parts",new JSONArray().put(new JSONObject().put("text",prompt)))))
                .put("tools",new JSONArray().put(new JSONObject().put("google_search",new JSONObject())))
                .put("generationConfig",new JSONObject().put("maxOutputTokens",280).put("temperature",0.2)
                    .put("thinkingConfig",new JSONObject().put("thinkingBudget",0)));
            byte[] payload=body.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            try(java.io.OutputStream os=conn.getOutputStream()){os.write(payload);}
            int code=conn.getResponseCode();
            java.io.InputStream is=code>=200&&code<300?conn.getInputStream():conn.getErrorStream();
            String resp="";
            if(is!=null){
                java.io.ByteArrayOutputStream bos=new java.io.ByteArrayOutputStream();
                byte[] buf=new byte[4096];int n;
                while((n=is.read(buf))>0)bos.write(buf,0,n);
                resp=bos.toString("UTF-8");
            }
            if(code<200||code>=300){
                android.util.Log.w("LiveTools","place_info HTTP "+code);
                return target+" 정보를 지금 불러오지 못했습니다.";
            }
            JSONObject json=new JSONObject(resp);
            JSONObject usage=json.optJSONObject("usageMetadata");
            int inTok=usage==null?0:usage.optInt("promptTokenCount",0);
            int outTok=usage==null?0:usage.optInt("candidatesTokenCount",0);
            int totTok=usage==null?0:usage.optInt("totalTokenCount",0);
            android.util.Log.i("LiveTools","place_info -> "+target+" | tokens in="+inTok+" out="+outTok+" total="+totTok);
            Listen.logEvent("장소안내 완료 · "+target+" · 토큰 입력 "+inTok+" / 출력 "+outTok+" / 합계 "+totTok);
            JSONArray cands=json.optJSONArray("candidates");
            if(cands!=null&&cands.length()>0){
                JSONObject content=cands.getJSONObject(0).optJSONObject("content");
                JSONArray parts=content==null?null:content.optJSONArray("parts");
                if(parts!=null){
                    StringBuilder sb=new StringBuilder();
                    for(int k=0;k<parts.length();k++){
                        JSONObject pObj=parts.getJSONObject(k);
                        if(pObj.optBoolean("thought"))continue;
                        String t=pObj.optString("text","");
                        if(!t.isEmpty())sb.append(t);
                    }
                    String ans=sb.toString().replaceAll("\\*+","").trim();
                    if(!ans.isEmpty())return ans;
                }
            }
            return target+"의 상세 메뉴 정보를 찾지 못했습니다.";
        }catch(Exception e){
            android.util.Log.w("LiveTools","place_info error",e);
            return target+" 정보를 조회하는 중 오류가 발생했습니다.";
        }finally{if(conn!=null)conn.disconnect();}
    }
}
