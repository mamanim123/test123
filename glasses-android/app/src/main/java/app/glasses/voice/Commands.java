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
  if(MapPlan.mapApp(name)){
   String pkg=switch(MapPlan.provider(name)){
    case GOOGLE -> MapPlan.GOOGLE_PACKAGE;
    case KAKAO -> "net.daum.android.map";
    default -> MapPlan.NAVER_PACKAGE;
   };
   return c.getPackageManager().getLaunchIntentForPackage(pkg);
  }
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
   if(MapPlan.GOOGLE_PACKAGE.equals(a.packageName))continue;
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
 static final String APP_VERB_SUFFIX="(?:앱|어플)?(?:을|를)?(?:실행시켜|실행해|실행|켜|열어|틀어|띄워|들어가)(?:줘|주세요|해줘)?$";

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
  var alias=m.field("앱 또는 전화 별칭 (한글/영문/숫자)");
  var number=m.field("전화 등록 시에만 번호 입력");number.setInputType(android.text.InputType.TYPE_CLASS_PHONE);number.setSaveEnabled(false);
  m.button("별칭에 설치 앱 지정",()->{
   String a=alias.getText().toString().trim();if(!a.matches("[가-힣a-zA-Z0-9 _-]{1,20}")){m.status.setText("별칭을 1~20자로 입력하세요");return;}
   chooseAlias(m,a);
  });
  m.button("별칭에 전화번호 저장 · 기존 번호 대체",()->{
   String a=alias.getText().toString().trim(),n=number.getText().toString().replaceAll("[- ]","");
   if(!a.matches("[가-힣a-zA-Z0-9 _-]{1,20}")||!n.matches("[+]?[0-9]{7,15}")){m.status.setText("별칭과 번호를 확인하세요");return;}
   prefs(m).edit().putString("tel:"+a,n).apply();number.setText("");m.status.setText(a+" 전화 등록 완료");
  });
  m.button("해당 별칭의 앱·전화 삭제",()->{String a=alias.getText().toString().trim();prefs(m).edit().remove("app:"+a).remove("tel:"+a).apply();m.getSystemService(NotificationManager.class).cancel(19);m.status.setText("별칭 삭제 요청 완료");});
  var question=m.field("다른 앱으로 공유할 질문 · 직접 전송");question.setSaveEnabled(false);
  m.button("질문 공유 · 대상 직접 선택",()->{if(question.length()>0)open(m,Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,question.getText().toString()),"질문 전달"));});
 }
 // '만 오천', '삼만', '1만5천' 같은 한국어 금액을 숫자로 바꿉니다.
 private static double koreanAmount(String raw){
  int[] digit={
   '영',0,'공',0,'일',1,'이',2,'삼',3,'사',4,'오',5,'육',6,'칠',7,'팔',8,'구',9};
  double total=0;boolean any=false;
  java.util.regex.Matcher t=java.util.regex.Pattern.compile("[0-9]+|[영공일이삼사오육칠팔구]|만|천|백|십").matcher(raw.replace(",",""));
  while(t.find()){
   String s=t.group();double v=-1;int unit=0;
   if(s.matches("[0-9]+"))v=Double.parseDouble(s);
   else if(s.length()==1&&s.charAt(0)>=0xAC00){
    char ch=s.charAt(0);
    for(int i=0;i<digit.length;i+=2)if(digit[i]==ch){v=digit[i+1];break;}
    if(v<0){unit=switch(ch){case '만'->10000;case '천'->1000;case '백'->100;case '십'->10;default->0;};}
   }
   if(unit>0){total+=(v<0?1:v)*unit;any=true;}
   else if(v>=0){total+=v;any=true;}
  }
  return any?total:-1;
 }
 static String handle(Listen service,String raw){
  String pending=PhoneTools.confirmPendingCall(service,raw);
  if(pending!=null)return pending;
  String q=raw.replace(" ","");Intent target=null;String label;
  android.util.Log.i("MaMaCmd","local command: "+raw);
  if(q.contains("배터리")){
   Intent bat=service.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
   int level=bat==null?-1:bat.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL,-1);
   int scale=bat==null?100:bat.getIntExtra(android.os.BatteryManager.EXTRA_SCALE,100);
   int pct=level<0?-1:(level*100/Math.max(1,scale));
   int glPct=Main.glassesBatteryPercent();
   if(q.contains("안경")){
    return glPct>=0?"안경 배터리는 "+glPct+"퍼센트입니다.":"안경 배터리 정보를 확인할 수 없습니다.";
   }
   String phoneMsg=pct<0?"휴대폰 배터리 정보를 확인할 수 없습니다.":"휴대폰 배터리는 "+pct+"퍼센트";
   if(glPct>=0)return phoneMsg+", 안경 배터리는 "+glPct+"퍼센트입니다.";
   return pct<0?phoneMsg:phoneMsg+"입니다.";
  }
  if(q.contains("스트리밍")||q.matches(".*(영상|안경카메라|안경화면).*(켜|틀어|시작|보여|꺼|끄|중지|정지|종료|멈춰).*")){
   boolean off=q.contains("꺼")||q.contains("끄")||q.contains("중지")||q.contains("정지")||q.contains("종료")||q.contains("멈춰");
   android.util.Log.i("MaMaCmd","local stream -> "+(off?"off":"on"));
   return Main.streamVoice(!off);
  }
  if(q.contains("착용감지")&&q.matches(".*(켜|꺼|끄|중지|종료|해제|시작).*")){
   boolean off=q.contains("꺼")||q.contains("끄")||q.contains("중지")||q.contains("종료")||q.contains("해제");
   android.util.Log.i("MaMaCmd","local wear -> "+(off?"off":"on"));
   return Main.wearVoice(!off);
  }
  if(q.contains("동시통역")&&(q.contains("켜")||q.contains("열어")||q.contains("시작"))){
   android.util.Log.i("MaMaCmd","local interpreter open");
   return Main.openInterpreterVoice();
  }
  if((q.contains("카톡")||q.contains("카카오톡"))&&(q.contains("보내")||q.contains("공유")||q.contains("전송"))){
   boolean isInterp=q.contains("통역")||q.contains("번역");
   android.util.Log.i("MaMaCmd","local share_kakao -> "+(isInterp?"interp":"talk"));
   return Main.shareChatVoice(isInterp);
  }
  if((q.contains("마이크")||q.contains("스피커")||q.contains("오디오")||q.contains("출력")||q.contains("이어폰"))
    &&q.matches(".*(바꿔|변경|전환|연결|선택|들려|써|사용|뭐야|어디).*")){
   if(q.contains("뭐야")||q.contains("어디"))return Main.audioDeviceStatus();
   String role=q.contains("마이크")&&!q.contains("스피커")?"mic":(q.contains("스피커")||q.contains("출력")||q.contains("들려"))&&!q.contains("마이크")?"speaker":"both";
   String devTarget=q.contains("안경")?"glasses":(q.contains("이어폰")||q.contains("버즈")||q.contains("에어팟"))?"earbuds":(q.contains("폰")||q.contains("휴대"))?"phone":"";
   if(!devTarget.isEmpty()){
    android.util.Log.i("MaMaCmd","local audio -> "+role+" "+devTarget);
    return Main.setAudioDeviceVoice(role,devTarget);
   }
  }
  if(q.contains("날씨")||q.contains("기온")||q.contains("더워")||q.contains("추워")||q.contains("춥")){
   android.util.Log.i("MaMaCmd","local weather");
   return PhoneTools.weather(service,VoiceRequest.weatherPlace(raw));
  }
  if(VoiceRequest.here(q)){
   android.util.Log.i("MaMaCmd","local location");
   return PhoneTools.location(service);
  }
  if(MapPlan.wantsResultsSaved(raw))return PhoneTools.savePlaces(service,service.places);
  if(!MapPlan.screenCommand(raw).isEmpty())return MapControl.perform(raw);
  String destName=MapPlan.destination(q);
  if(destName!=null)return PhoneTools.navigate(service,destName,raw,service.places);
  String appName=q.replaceFirst(APP_VERB_SUFFIX,"");
  if(MapPlan.mapApp(appName))return PhoneTools.showMap(service,raw,"",null,false);
  if(MapPlan.index(q)>=0)return PhoneTools.searchPlace(service,q,service.places);
  String mapQuery=MapPlan.mapSearch(raw);
  if(!mapQuery.isEmpty()){
   String result=PhoneTools.searchPlace(service,mapQuery,service.places);
   return PhoneTools.showMap(service,raw,mapQuery,null,false)+" "+result;
  }
  String place=VoiceRequest.place(raw);
  if(!place.isEmpty()){
   android.util.Log.i("MaMaCmd","local place search");
   return PhoneTools.searchPlace(service,place,service.places);
  }
  if(q.contains("환율")||q.contains("환전")||q.contains("원화로")||q.contains("원으로바\uAFD4")){
   String code=null;
   for(String[] pair:new String[][]{{"달러","USD"},{"엔","JPY"},{"위안","CNY"},{"유로","EUR"},{"텡게","KZT"},{"바트","THB"},{"동","VND"},{"파운드","GBP"}})
    if(q.contains(pair[0])){code=pair[1];break;}
   java.util.regex.Matcher num=java.util.regex.Pattern.compile("([0-9][0-9,]*)(\\.[0-9]+)?").matcher(q);
   double amount=-1;
   if(num.find()){
    try{amount=Double.parseDouble((num.group(1)+(num.group(2)==null?"":num.group(2))).replace(",",""));}catch(NumberFormatException ignored){}
   }
   if(code==null)return "어떤 통화인지 말해 주세요. 달러, 엔, 위안, 유로, 텡게처럼 말씀하시면 됩니다.";
   if(!(amount>0))amount=koreanAmount(raw);
   if(!(amount>0))return "얼마인지 말해 주세요. 예: 만 오천 텡게 원화로 바꿔줘.";
   android.util.Log.i("MaMaCmd","local convert_currency -> "+amount+" "+code);
   return PhoneTools.convertCurrency(service,amount,code);
  }
  if(q.contains("볼륨")||q.contains("소리")||q.contains("음량")){
   android.util.Log.i("MaMaCmd","local volume");
   return PhoneTools.volume(service,q,"");
  }
  if(q.contains("손전등")||q.contains("플래시")){
   try{
    var cm=(android.hardware.camera2.CameraManager)service.getSystemService(Context.CAMERA_SERVICE);
    if(cm!=null&&cm.getCameraIdList().length>0){boolean on=q.contains("켜");cm.setTorchMode(cm.getCameraIdList()[0],on);return on?"손전등을 켰습니다.":"손전등을 껐습니다.";}
   }catch(Exception ex){android.util.Log.w("MaMaCmd","torch failed "+ex.getClass().getSimpleName());}
   return "손전등을 제어할 수 없습니다.";
  }
  if(q.matches("(음악|노래|뮤직|삼성뮤직)(을|를)?(좀)?(틀어|들려|재생해|시작해)(줘|주세요)?")){
   android.util.Log.i("MaMaCmd","local music play");
   return PhoneTools.playMusic(service,"");
  }
  if(q.matches(".+(노래|음악)(을|를)?(틀어|들려|재생해)(줘|주세요)?")){
   String song=raw.replaceFirst("(노래|음악) *(을|를)? *(틀어|들려|재생해) *(줘|주세요)?$","").trim();
   return PhoneTools.playMusic(service,song);
  }
  if(StopWord.pauseMusic(q)||q.equals("일시정지"))return PhoneTools.pauseMusic(service);
  if(q.contains("다음곡")||q.contains("이전곡")||q.contains("음악멈춰")||q.contains("일시정지")||q.contains("음악재생")||q.contains("음악재개")){
   android.util.Log.i("MaMaCmd","local media_control");
   return PhoneTools.mediaAction(service,q);
  }
  if(q.matches(".*(유튜브|카카오맵|네이버지도|네이버맵|구글지도|구글맵|지도|설정|문자|메시지|브라우저).*(검색|찾아).*(줘|주세요|해줘)?$")){
   android.util.Log.i("MaMaCmd","local app_action search -> "+q);
   String app=q.replaceFirst("^.*?(유튜브|카카오맵|네이버지도|네이버맵|구글지도|구글맵|지도|설정|문자|메시지|브라우저).*","$1");
   String key=q.substring(q.indexOf(app)+app.length()).replaceFirst("^(에서|에|으로|로)","").replaceFirst("(을|를)?(검색|찾아)(해)?(줘|주세요)?$","").trim();
   if(!key.isEmpty()&&MapPlan.mapApp(app)){
    String result=PhoneTools.searchPlace(service,key,service.places);
    return PhoneTools.showMap(service,raw,key,null,false)+" "+result;
   }
   if(!key.isEmpty())return PhoneTools.appAction(service,app,"search",key);
  }
  var inApp=java.util.regex.Pattern.compile("^(.{1,24}?)에서(.+?)(?:을|를)?검색(?:해)?(?:줘|주세요)?$").matcher(q);
  if(inApp.matches())return PhoneTools.appAction(service,inApp.group(1),"search",inApp.group(2));
  LocalTimer.Reminder reminder=LocalTimer.parseReminder(raw);
  if(reminder!=null)return ReminderManager.schedule(service,reminder.seconds,reminder.message);
  Integer sec=LocalTimer.seconds(raw);
  if(sec!=null){
   if(sec==0)return "타이머는 1초에서 24시간 사이로 말씀해 주세요.";
   Intent ti=new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH,sec).putExtra(AlarmClock.EXTRA_SKIP_UI,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   try{service.startActivity(ti);return "시계 앱에 타이머 설정을 요청했어요.";}
   catch(RuntimeException e){return ReminderManager.schedule(service,sec,"설정한 타이머가 끝났습니다.");}
  }
  if(q.matches(".*(닫아|종료해|종료|홈으로|나가)(줘|주세요)?"))return PhoneTools.home(service);
  if(q.matches(".*(길|지도|내비|내비게이션)(찾아|열어|안내해)(줘|주세요)?$")){
   String dest=q.replaceFirst("(까지|으로|로)?(길|지도|내비|내비게이션).*(찾아|열어|안내해)(줘|주세요)?$","").trim();
   android.util.Log.i("MaMaCmd","local navigate -> "+(dest.isEmpty()?"현재위치":dest));
   return PhoneTools.navigate(service,dest,raw,service.places);
  }else if(q.matches(".*(찾아|검색해|검색)(줘|주세요)?$")){
   String key=q.replaceFirst("(을|를|은|는|이|가)?\\s*(찾아|검색해|검색)(줘|주세요)?$","").trim();
   if(key.isEmpty())return "무엇을 찾을지 말해 주세요.";
   android.util.Log.i("MaMaCmd","local place search -> "+key);
   return PhoneTools.searchPlace(service,key,service.places);
  }else if(q.matches("((스마트폰|휴대폰|폰|핸드폰)(으로)?)?(사진|카메라)(으로|로|을|를)?(찍어|열어|켜|촬영)(줘|주세요)?")){target=camera();label="폰 카메라 열기";}
  else if(q.matches(".+(켜|열어|실행시켜|실행해|실행|틀어|띄워|들어가)(줘|주세요|해줘)?")){
   String a=q.replaceFirst(APP_VERB_SUFFIX,"");
   if(a.equals("설정"))target=new Intent(Settings.ACTION_SETTINGS);
   else if(a.matches(".*(음악|뮤직|멜론|유튜브뮤직).*")){
     android.util.Log.i("MaMaCmd","local music play (resume) -> "+a);
     return PhoneTools.playMusic(service,"");
   }else{String saved=prefs(service).getString("app:"+a,null);
    if(saved!=null){var c=ComponentName.unflattenFromString(saved);if(c!=null&&!MapPlan.GOOGLE_PACKAGE.equals(c.getPackageName()))target=Intent.makeMainActivity(c);}
    if(target==null)target=resolve(service,a);
    if(target==null)return "'"+a+"'(을)를 찾지 못했어요. 이름을 짧게 말하거나 설정에서 앱 별칭을 등록하세요.";}
   label="앱 열기 · "+a;
  }else if(q.contains("전화")){
   String a=q.replaceFirst("(한테|에게|에)?전화(를)?(걸어|해|하기)?(줘|주세요|해줘)?$","").trim();
   if(a.isEmpty()||a.equals(q))return "전화할 상대나 별칭을 말해 주세요.";
   try{return PhoneTools.dial(service,Realtime.visible.get(),a,false,()->true);}
   catch(Exception ex){android.util.Log.w("MaMaCmd","dial failed "+ex.getClass().getSimpleName());return "전화를 연결할 수 없습니다.";}
  }else return null;
  Main screen=Realtime.visible.get();
  boolean dial=Intent.ACTION_DIAL.equals(target.getAction());
  if(!dial&&screen!=null&&screen.hasWindowFocus()){
   try{
    service.startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    Listen.voiceEvent("로컬 앱 실행 요청 · 전환 미확인");
    return label+" 요청을 보냈어요.";
   }catch(RuntimeException ignored){Listen.voiceEvent("로컬 앱 실행 요청 실패");}
  }
  String result=notifyAction(service,target,label);
  service.finishCommand=dial&&result.startsWith("알림을");
  Listen.voiceEvent("로컬 앱 실행 · 알림 경로");
  return service.finishCommand?"알림을 눌러 번호를 확인하세요.":result;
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
