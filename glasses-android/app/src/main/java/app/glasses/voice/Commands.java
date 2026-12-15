package app.glasses.voice;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.provider.*;

final class Commands {
 static Intent camera(){return new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);}
 // 설치된 실행 가능 앱을 이름으로 찾는다. 별칭 등록 없이도 "유튜브 열어"가 되게 한다.
 static Intent resolve(Context c,String name){
  String want=normalized(name);
  if(want.isEmpty())return null;
  String saved=prefs(c).getString("app:"+want,prefs(c).getString("app:"+name,null));
  var pm=c.getPackageManager();
  ComponentName preferred=saved==null?null:ComponentName.unflattenFromString(saved);
  var list=pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0);
  ComponentName best=null;
  int bestScore=0;
  boolean ambiguous=false;
  for(var info:list){
   var a=info.activityInfo;
   if(!a.exported||!a.enabled||a.packageName.equals(c.getPackageName()))continue;
   ComponentName component=new ComponentName(a.packageName,a.name);
   if(component.equals(preferred))return Intent.makeMainActivity(component);
   String label=normalized(info.loadLabel(pm).toString());
   String app=normalized(a.applicationInfo.loadLabel(pm).toString());
   String pkg=a.packageName.toLowerCase(java.util.Locale.ROOT);
   int score=label.equals(want)||pkg.equals(want)?4:app.equals(want)?3:
       pkg.endsWith("."+want)?2:want.length()>=2&&label.startsWith(want)?1:0;
   if(score>bestScore){bestScore=score;best=component;ambiguous=false;}
   else if(score>0&&score==bestScore&&!component.equals(best))ambiguous=true;
  }
  if(best==null||ambiguous)return null;
  return Intent.makeMainActivity(best);
 }
 static String normalized(String name){
  return name.toLowerCase(java.util.Locale.ROOT).replaceAll("[ _·-]","").trim();
 }
 static String appRequest(String text){
  var match=java.util.regex.Pattern.compile("(?i)^open +([a-z0-9._ -]{1,60})$|^(.{1,40}?)(?: 앱)?(?:을|를)? *(?:실행해|열어|켜)(?: *줘| *주세요)?[.!]?$").matcher(text.trim());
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
  if(q.matches("((스마트폰|휴대폰|폰|핸드폰)(으로)?)?(사진|카메라)(으로|로|을|를)?(찍어|열어|켜|촬영)(줘|주세요)?")){target=camera();label="폰 카메라 열기";}
  else if(q.contains("전화")){
   String a=q.replaceFirst("(한테|에게|에)?전화(를)?(걸어|해|하기)?(줘|주세요)?$","");String n=prefs(service).getString("tel:"+a,null);
   if(n==null||a.equals(q))return "전화 별칭을 확인하세요.";
   target=new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",n,null));label="전화번호 확인 · 직접 발신";
  }else if(q.matches(".+(켜|열어|실행해|실행|틀어)(줘|주세요)?")){
   String a=q.replaceFirst("(켜|열어|실행해|실행|틀어)(줘|주세요)?$","");
   if(a.equals("설정"))target=new Intent(Settings.ACTION_SETTINGS);
   else{String saved=prefs(service).getString("app:"+a,null);
    if(saved!=null){var c=ComponentName.unflattenFromString(saved);if(c!=null)target=Intent.makeMainActivity(c);}
    // 별칭이 없으면 실행 가능한 앱을 이름으로 직접 찾는다.
    if(target==null)target=resolve(service,a);
    if(target==null)return "'"+a+"'(을)를 찾지 못했어요. 이름을 짧게 말하거나 설정에서 앱 별칭을 등록하세요.";}
   label="앱 열기 · "+a;
  }else return null;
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
