package app.glasses.voice;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.provider.*;

final class Commands {
 static Intent camera(){return new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);}
 // 설치된 실행 가능 앱을 이름으로 찾는다. 별칭 등록 없이도 자연어로 모든 설치 앱을 실행한다.
 private static final java.util.Map<String,String[]> ALIASES=java.util.Map.ofEntries(
  java.util.Map.entry("카톡",new String[]{"카카오톡","kakaotalk"}),
  java.util.Map.entry("카카오톡",new String[]{"kakaotalk"}),
  java.util.Map.entry("유튜브",new String[]{"youtube"}),
  java.util.Map.entry("인스타",new String[]{"instagram","인스타그램"}),
  java.util.Map.entry("인스타그램",new String[]{"instagram"}),
  java.util.Map.entry("크롬",new String[]{"chrome"}),
  java.util.Map.entry("티맵",new String[]{"tmap"}),
  java.util.Map.entry("카카오맵",new String[]{"kakaomap"}),
  java.util.Map.entry("카카오택시",new String[]{"카카오t","kakaot"}),
  java.util.Map.entry("배민",new String[]{"배달의민족"}),
  java.util.Map.entry("넷플릭스",new String[]{"netflix"}),
  java.util.Map.entry("스포티파이",new String[]{"spotify"}),
  java.util.Map.entry("텔레그램",new String[]{"telegram"}),
  java.util.Map.entry("지메일",new String[]{"gmail"}),
  java.util.Map.entry("구글",new String[]{"google"}),
  java.util.Map.entry("네이버",new String[]{"naver"}),
  java.util.Map.entry("네이버지도",new String[]{"navermap","nmap"}),
  java.util.Map.entry("문자",new String[]{"메시지","messages"}),
  java.util.Map.entry("메시지",new String[]{"messages"}),
  java.util.Map.entry("달력",new String[]{"캘린더","calendar"}),
  java.util.Map.entry("사진첩",new String[]{"갤러리","gallery","포토","photos"}),
  java.util.Map.entry("전화기",new String[]{"전화","phone","다이얼"}),
  java.util.Map.entry("음악",new String[]{"뮤직","music","유튜브뮤직","멜론","지니"})
 );
 private static int editDistance(String a,String b){
  int n=a.length(),m=b.length();
  int[] dp=new int[m+1];
  for(int j=0;j<=m;j++)dp[j]=j;
  for(int i=1;i<=n;i++){
   int prev=dp[0];dp[0]=i;
   for(int j=1;j<=m;j++){
    int tmp=dp[j];
    dp[j]=Math.min(Math.min(dp[j]+1,dp[j-1]+1),prev+(a.charAt(i-1)==b.charAt(j-1)?0:1));
    prev=tmp;
   }
  }
  return dp[m];
 }
 static Intent resolve(Context c,String name){
  String want=normalized(name);
  if(want.isEmpty())return null;
  String saved=prefs(c).getString("app:"+want,prefs(c).getString("app:"+name,null));
  var pm=c.getPackageManager();
  ComponentName preferred=saved==null?null:ComponentName.unflattenFromString(saved);
  var list=pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0);
  java.util.List<String> candidates=new java.util.ArrayList<>();
  candidates.add(want);
  String[] extra=ALIASES.get(want);
  if(extra!=null)for(String e:extra)candidates.add(normalized(e));
  ComponentName best=null;
  int bestScore=0;
  for(var info:list){
   var a=info.activityInfo;
   if(!a.exported||!a.enabled||a.packageName.equals(c.getPackageName()))continue;
   ComponentName component=new ComponentName(a.packageName,a.name);
   if(component.equals(preferred))return Intent.makeMainActivity(component);
   String label=normalized(info.loadLabel(pm).toString());
   String app=normalized(a.applicationInfo.loadLabel(pm).toString());
   String pkg=a.packageName.toLowerCase(java.util.Locale.ROOT);
   int score=0;
   for(String cand:candidates){
    if(cand.isEmpty())continue;
    int s=0;
    if(label.equals(cand)||pkg.equals(cand))s=6;
    else if(app.equals(cand))s=5;
    else if(pkg.endsWith("."+cand))s=4;
    else if(cand.length()>=2&&(label.startsWith(cand)||app.startsWith(cand)))s=3;
    else if(cand.length()>=2&&(label.contains(cand)||app.contains(cand)||pkg.contains(cand)))s=2;
    else if(cand.length()>=2&&label.length()>=2&&editDistance(cand,label)<=1)s=1;
    if(s>score)score=s;
   }
   if(score>bestScore){bestScore=score;best=component;}
  }
  if(best==null)return null;
  return Intent.makeMainActivity(best);
 }
 static String normalized(String name){
  return name.toLowerCase(java.util.Locale.ROOT).replaceAll("[ _·-]","").trim();
 }
 static String appRequest(String text){
  var match=java.util.regex.Pattern.compile("(?i)^open +([a-z0-9._ -]{1,60})$|^(.{1,40}?)(?: 앱| 어플)?(?:을|를)? *(?:실행시켜|실행해|실행|열어|켜|틀어|띄워|들어가)(?: *줘| *주세요| *해줘)?[.!]?$").matcher(text.trim());
  return match.matches()?(match.group(1)!=null?match.group(1):match.group(2)).trim():null;
 }
 static void chooseAlias(Main m,String alias){
  String key=normalized(alias);
  if(key.isEmpty()){m.status.setText("앱 별칭을 입력하세요.");return;}
  var pm=m.getPackageManager();
  var list=pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0);
  list.removeIf(i->!i.activityInfo.exported||i.activityInfo.packageName.equals(m.getPackageName()));
  list.sort(new android.content.pm.ResolveInfo.DisplayNameComparator(pm));
  String[] labels=new String[list.size()];
  for(int i=0;i<labels.length;i++)labels[i]=list.get(i).loadLabel(pm)+" · "+list.get(i).activityInfo.packageName;
  new AlertDialog.Builder(m).setTitle(alias+" · 실행할 앱 선택").setItems(labels,(dialog,i)->{
   var a=list.get(i).activityInfo;
   prefs(m).edit().putString("app:"+key,new ComponentName(a.packageName,a.name).flattenToString()).apply();
   m.status.setText(alias+" 등록 완료");
  }).show();
 }
 static void open(Main m,Intent action){try{m.startActivity(action);}catch(RuntimeException e){m.status.setText("실행할 앱이 없거나 접근이 제한됩니다");}}
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("shortcuts",0);}
 static void settings(Main m){
  var alias=m.field("앱 또는 전화 별칭 · 한글");
  var number=m.field("전화 등록 시에만 번호 입력");number.setInputType(android.text.InputType.TYPE_CLASS_PHONE);number.setSaveEnabled(false);
  m.button("별칭에 설치 앱 지정",()->{
   String a=alias.getText().toString().trim();if(!a.matches("[가-힣]{1,15}")){m.status.setText("한글 별칭을 입력하세요");return;}
   chooseAlias(m,a);
  });
  m.button("별칭에 전화번호 저장 · 기존 번호 대체",()->{
   String a=alias.getText().toString().trim(),n=number.getText().toString().replaceAll("[- ]","");
   if(!a.matches("[가-힣]{1,15}")||!n.matches("[+]?[0-9]{7,15}")){m.status.setText("한글 별칭과 번호를 확인하세요");return;}
   prefs(m).edit().putString("tel:"+a,n).apply();number.setText("");m.status.setText(a+" 전화 등록 완료");
  });
  m.button("해당 별칭의 앱·전화 삭제",()->{String a=alias.getText().toString().trim();prefs(m).edit().remove("app:"+a).remove("tel:"+a).apply();m.getSystemService(NotificationManager.class).cancel(19);m.status.setText("별칭 삭제 요청 완료");});
  var question=m.field("다른 앱으로 공유할 질문 · 직접 전송");question.setSaveEnabled(false);
  m.button("질문 공유 · 대상 직접 선택",()->{if(question.length()>0)open(m,Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,question.getText().toString()),"질문 전달"));});
 }
 static String handle(Listen service,String raw){
  String q=raw.replace(" ","");Intent target=null;String label;
  android.util.Log.i("MaMaCmd","local command: "+raw);
  if(q.contains("배터리")){
   Intent bat=service.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
   int level=bat==null?-1:bat.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL,-1);
   int scale=bat==null?100:bat.getIntExtra(android.os.BatteryManager.EXTRA_SCALE,100);
   int pct=level<0?-1:(level*100/Math.max(1,scale));
   return pct<0?"배터리 정보를 확인할 수 없습니다.":"현재 배터리는 "+pct+"퍼센트입니다.";
  }
  if(q.contains("볼륨")||q.contains("소리")){
   var am=(android.media.AudioManager)service.getSystemService(Context.AUDIO_SERVICE);
   if(am!=null){
    if(q.contains("올려")||q.contains("높여")||q.contains("키워")){am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,android.media.AudioManager.ADJUST_RAISE,android.media.AudioManager.FLAG_SHOW_UI);return "볼륨을 올렸습니다.";}
    if(q.contains("내려")||q.contains("줄여")||q.contains("낮춰")){am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,android.media.AudioManager.ADJUST_LOWER,android.media.AudioManager.FLAG_SHOW_UI);return "볼륨을 내렸습니다.";}
    if(q.contains("음소거")||q.contains("꺼")){am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,android.media.AudioManager.ADJUST_MUTE,android.media.AudioManager.FLAG_SHOW_UI);return "음소거했습니다.";}
   }
  }
  if(q.contains("손전등")||q.contains("플래시")){
   try{
    var cm=(android.hardware.camera2.CameraManager)service.getSystemService(Context.CAMERA_SERVICE);
    if(cm!=null&&cm.getCameraIdList().length>0){boolean on=q.contains("켜");cm.setTorchMode(cm.getCameraIdList()[0],on);return on?"손전등을 켰습니다.":"손전등을 껐습니다.";}
   }catch(Exception ignored){}
   return "손전등을 제어할 수 없습니다.";
  }
  if(q.contains("다음곡")||q.contains("이전곡")||q.contains("음악멈춰")||q.contains("일시정지")||q.contains("음악재생")){
   var am=(android.media.AudioManager)service.getSystemService(Context.AUDIO_SERVICE);
   if(am!=null){
    int code=q.contains("다음곡")?android.view.KeyEvent.KEYCODE_MEDIA_NEXT:q.contains("이전곡")?android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS:(q.contains("멈춰")||q.contains("일시정지"))?android.view.KeyEvent.KEYCODE_MEDIA_PAUSE:android.view.KeyEvent.KEYCODE_MEDIA_PLAY;
    am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN,code));
    am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP,code));
    return "미디어를 제어했습니다.";
   }
  }
  Integer sec=LocalTimer.seconds(raw);
  if(sec!=null){
   if(sec==0)return "타이머는 1초에서 24시간 사이로 말씀해 주세요.";
   Intent ti=new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH,sec).putExtra(AlarmClock.EXTRA_SKIP_UI,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   try{service.startActivity(ti);return "시계 앱에 타이머 설정을 요청했어요.";}
   catch(RuntimeException e){return "시계 앱을 열 수 없어요. 휴대폰의 시계 앱에서 타이머를 설정해 주세요.";}
  }
  if(q.matches(".*(닫아|종료해|홈으로|나가)(줘|주세요)?")){
   service.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
   return "홈 화면으로 이동했습니다.";
  }
  if(q.matches(".*(길|지도|내비|내비게이션)(찾아|열어|안내해)(줘|주세요)?$")){
   String dest=q.replaceFirst(".*(길|지도|내비|내비게이션).*(찾아|열어|안내해)(줘|주세요)?$","").trim();
   if(dest.isEmpty()){
     target=new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=My+Location"));
     label="현재 위치 지도 열기";
   }else{
     try{
       String encoded=java.net.URLEncoder.encode(dest,"UTF-8");
       target=new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q="+encoded));
       label=dest+" 내비게이션 시작";
     }catch(Exception e){
       target=new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q="+dest));
       label="지도 검색";
     }
   }
  }else if(q.matches(".*(찾아|검색해|검색)(줘|주세요)?$")){
   String key=q.replaceFirst("(을|를|은|는|이|가)?\\s*(찾아|검색해|검색)(줘|주세요)?$","").trim();
   if(key.isEmpty())return "무엇을 찾을지 말해 주세요.";
   android.util.Log.i("MaMaCmd","place search -> "+key);
   Intent s=new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com/maps/search/?api=1&query="+Uri.encode(key)));
   s.setPackage("com.google.android.apps.maps");
   service.startActivity(s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
   return "Google 지도에서 "+key+" 검색을 열었습니다.";
  }else if(q.matches("((스마트폰|휴대폰|폰|핸드폰)(으로)?)?(사진|카메라)(으로|로|을|를)?(찍어|열어|켜|촬영)(줘|주세요)?")){target=camera();label="폰 카메라 열기";}
  else if(q.matches(".+(켜|열어|실행시켜|실행해|실행|틀어|띄워|들어가)(줘|주세요|해줘)?")){
   String a=q.replaceFirst("(앱|어플)?(을|를)?(켜|열어|실행시켜|실행해|실행|틀어|띄워|들어가)(줘|주세요|해줘)?$","");
   if(a.equals("설정"))target=new Intent(Settings.ACTION_SETTINGS);
   else if(a.matches(".*(음악|뮤직|멜론|유튜브뮤직).*")){
     try{
       // 마마님 폰 맞춤형: 삼성 뮤직(com.sec.android.app.music) 최우선
       Intent im=new Intent();im.setComponent(new ComponentName("com.sec.android.app.music","com.sec.android.app.music.MusicActivity"));
       if(service.getPackageManager().resolveActivity(im,0)!=null){target=im;}
       else{
         Intent iy=new Intent();iy.setComponent(new ComponentName("com.google.android.apps.youtube.music","com.google.android.apps.youtube.music.MainActivity"));
         target=iy;
       }
       target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
       label="음악 앱 실행";
     }catch(Exception e){target=resolve(service,a);label="음악 앱 찾기";}
   }else{String saved=prefs(service).getString("app:"+a,null);
    if(saved!=null){var c=ComponentName.unflattenFromString(saved);if(c!=null)target=Intent.makeMainActivity(c);}
    if(target==null)target=resolve(service,a);
    if(target==null)return "'"+a+"'(을)를 찾지 못했어요. 이름을 짧게 말하거나 설정에서 앱 별칭을 등록하세요.";}
   label="앱 열기 · "+a;
  }else if(q.contains("전화")){
   String a=q.replaceFirst("(한테|에게|에)?전화(를)?(걸어|해|하기)?(줘|주세요)?$","");String n=prefs(service).getString("tel:"+a,null);
   if(n==null||a.equals(q))return "전화 별칭을 확인하세요.";
   target=new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",n,null));label="전화번호 확인 · 직접 발신";
  }else return null;
  if(target.getData() != null && target.getData().getScheme().equals("google.navigation")) {
   android.util.Log.i("MaMaCmd","navigate start -> "+target.getData());
   service.startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
   return label + "를 자동으로 시작합니다. 안내 음성과 함께 음악을 계속 즐기세요.";
  }
  String result=notifyAction(service,target,label);
  service.finishCommand=Intent.ACTION_DIAL.equals(target.getAction())&&result.startsWith("알림을");
  // 알림을 누르지 않아도 바로 열리면 그대로 실행한다.
  if(result.startsWith("알림을")){
   try{service.startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));result=label+" 실행";}
   catch(RuntimeException ignored){}
  }
  return service.finishCommand?"호출을 종료합니다. 알림을 눌러 번호를 확인하세요.":result;
 }
 static String notifyAction(Context service,Intent target,String label){
  var nm=service.getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("action","폰 명령",NotificationManager.IMPORTANCE_DEFAULT));
  if(!nm.areNotificationsEnabled()||nm.getNotificationChannel("action").getImportance()==NotificationManager.IMPORTANCE_NONE)return "폰 명령 알림을 허용하세요.";
  var pi=PendingIntent.getActivity(service,19,target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_ONE_SHOT|PendingIntent.FLAG_CANCEL_CURRENT);
  nm.cancel(19);
  nm.notify(19,new Notification.Builder(service,"action").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(label).setContentText("30초 내 눌러 실행 · 밀어서 취소").setVisibility(Notification.VISIBILITY_SECRET).setTimeoutAfter(30000).setAutoCancel(true).setContentIntent(pi).build());
  return "알림을 눌러 실행하세요.";
 }
}
