package app.glasses.voice;
import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.speech.tts.*;
import org.json.JSONObject;
import org.vosk.*;
import java.util.Locale;
import java.util.concurrent.*;
public class Listen extends Service {
 static volatile boolean automatic,streaming,waitingWake;
 private static volatile Listen current;
 private volatile int[] activePorts;
 static JSONObject showActivePorts(JSONObject data) throws org.json.JSONException {
  Listen owner=current;
  int[] ports=owner==null?null:owner.activePorts;
  if(ports!=null&&active())data.put("device",ports[0]).put("micDevice",ports[1]);
  return data;
 }
 final MapPlan places=new MapPlan();
 volatile int musicMode;
 static boolean classicHeadset(AudioDeviceInfo d){
  return d!=null&&d.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_SCO;
 }
 private AudioRecord musicMic(AudioManager audio,int min){
  AudioRecord r=null;
  try{
   for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_INPUTS)){
    if(d.getType()!=AudioDeviceInfo.TYPE_BUILTIN_MIC)continue;
    r=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,
       AudioFormat.ENCODING_PCM_16BIT,Math.max(16000,min*2));
    if(!r.setPreferredDevice(d))break;
    r.startRecording();
    for(int i=0;i<10&&!stopped;i++){
     if(r.getRoutedDevice()!=null&&r.getRoutedDevice().getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC)return r;
     SystemClock.sleep(50);
    }
    break;
   }
  }catch(RuntimeException ignored){}
  if(r!=null)r.release();
  return null;
 }

 private volatile CountDownLatch reading;
 static void stopReading(){
  Listen owner=current;
  if(owner==null)return;
  CountDownLatch latch=owner.reading;
  if(latch!=null&&owner.voice!=null){
   owner.voice.stop();
   latch.countDown();
   Main.speakingUi(false);
  }
 }
 private static final java.util.List<String> voiceEvents=new java.util.ArrayList<>();
 static java.util.List<String> recentVoice(){synchronized(events){return new java.util.ArrayList<>(voiceEvents);}}
 static void voiceEvent(String message){
  logEvent(message);
  synchronized(events){
   voiceEvents.add(0,new java.text.SimpleDateFormat("MM-dd HH:mm:ss",Locale.KOREA).format(new java.util.Date())+"  "+message);
   if(voiceEvents.size()>80)voiceEvents.remove(voiceEvents.size()-1);
   if(journal!=null)journal.edit().putString("voice",String.join("\n",voiceEvents)).apply();
  }
 }
 static volatile String state="대기";
 private static final java.util.List<String> events=java.util.Collections.synchronizedList(new java.util.ArrayList<>());
 private static android.content.SharedPreferences journal;
 static void openJournal(android.content.Context c){
  synchronized(events){
   if(journal!=null)return;
   journal=c.getApplicationContext().getSharedPreferences("diagnostics_v1",0);
   String history=journal.getString("voice","");
   if(!history.isEmpty())java.util.Collections.addAll(voiceEvents,history.split("\n"));
   String saved=journal.getString("lines","");
   if(!saved.isEmpty())java.util.Collections.addAll(events,saved.split("\n"));
  }
 }
 static void clearJournal(){synchronized(events){events.clear();voiceEvents.clear();if(journal!=null)journal.edit().clear().apply();}}
 static void logEvent(String msg){
  String line=new java.text.SimpleDateFormat("MM-dd HH:mm:ss",Locale.KOREA).format(new java.util.Date())+"  "+msg;
  // 진단 기록은 앱 화면에만 남아 logcat에서 보이지 않았다. logcat에도 같이 남긴다.
  android.util.Log.i("MaMaDiag",msg);
  synchronized(events){events.add(0,line);while(events.size()>120)events.remove(events.size()-1);
   if(journal!=null)journal.edit().putString("lines",String.join("\n",events)).apply();
  }
 }
 static java.util.List<String> recentEvents(){synchronized(events){return new java.util.ArrayList<>(events);}}
 private static String pending;
 static synchronized boolean reserve(String k){if(pending!=null)return false;pending=k;return true;}
 static synchronized boolean active(){return pending!=null;}
 static synchronized void release(){if(pending!=null)voiceEvent("음성 서비스 해제");current=null;pending=null;automatic=false;streaming=false;waitingWake=false;}
 static boolean bluetooth(AudioDeviceInfo d){return d!=null&&(d.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_SCO||d.getType()==AudioDeviceInfo.TYPE_BLE_HEADSET);}
 static boolean allowedOutput(AudioDeviceInfo d){
  if(d==null)return false;
  int t=d.getType();
  return bluetooth(d)||t==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER||t==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
   ||t==AudioDeviceInfo.TYPE_BLE_SPEAKER||t==AudioDeviceInfo.TYPE_BLE_BROADCAST
   ||t==AudioDeviceInfo.TYPE_USB_DEVICE||t==AudioDeviceInfo.TYPE_WIRED_HEADSET||t==AudioDeviceInfo.TYPE_WIRED_HEADPHONES||t==AudioDeviceInfo.TYPE_USB_HEADSET;
 }
 AudioRecovery recovery;
 Intent routeIntent;
 static final class RouteChange extends Lost {
  final AudioDeviceInfo next;
  RouteChange(AudioDeviceInfo next){this.next=next;}
 }
 void follow(AudioManager audio,AudioDeviceInfo route){
  activePorts=null;
  if(recovery.paired){
   preferredMicId=recovery.inputId();
   chosenInput=null;
  }else{
   chooseMicFor(audio,route);
   int explicit=recovery.selectedMic(audio);
   if(explicit>=0)preferredMicId=explicit;
  }
  routeIntent.putExtra("device",route.getId()).putExtra("micDevice",preferredMicId);
 }
 private AudioDeviceInfo chosenInput;
 private long nextReport;
 private boolean inputSilenced;
 private AudioRecord checkedRecorder;
 private long nextSilenceCheck;
 boolean silenced(AudioRecord rec){
  long now=SystemClock.elapsedRealtime();
  if(checkedRecorder!=rec||now>=nextSilenceCheck){
   checkedRecorder=rec;nextSilenceCheck=now+400;
   var config=rec.getActiveRecordingConfiguration();
   boolean muted=config!=null&&config.isClientSilenced();
   if(muted!=inputSilenced)logEvent(muted?"마이크 사용 불가 · 다른 앱의 녹음 또는 시스템 설정 확인":"마이크 무음 처리 해제");
   inputSilenced=muted;
  }
  return inputSilenced;
 }
 volatile int preferredMicId=-1;
 void applyMic(AudioManager a,AudioRecord rec){
  if(rec==null)return;
  if(recovery.paired&&rec.getPreferredDevice()!=null)rec.setPreferredDevice(null);
  if(preferredMicId<0)return;
  chosenInput=AudioProbe.input(a,preferredMicId);
  if(chosenInput!=null&&!rec.setPreferredDevice(chosenInput))logEvent("마이크 선택 거부 · 실제 입력 확인 중");
 }
 volatile Realtime realtime;
 volatile boolean stopped;Thread worker;final Cloud cloud=new Cloud();TextToSpeech voice;
 final Handler main=new Handler(Looper.getMainLooper());
 @Override public IBinder onBind(Intent i){return null;}
 Notification notice(String text){state=text;var intent=new Intent(this,Listen.class).setAction("stop");var action=PendingIntent.getService(this,1,intent,PendingIntent.FLAG_IMMUTABLE);
 return new Notification.Builder(this,"listen").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("MaMa-AI · 마이크 사용 중").setContentText(text).setOngoing(true).addAction(new Notification.Action.Builder(android.R.drawable.ic_delete,"중지",action).build()).build();}
 @Override public int onStartCommand(Intent intent,int flags,int startId){
 if(intent==null||"stop".equals(intent.getAction())||pending==null){android.util.Log.i("VoiceService","음성 서비스 시작 안 됨 · "+(intent==null?"인텐트 없음":"stop".equals(intent.getAction())?"중지 요청":"시작 예약 없음"));stopSelf();return START_NOT_STICKY;}
 if(worker!=null){android.util.Log.i("VoiceService","음성 서비스 이미 실행 중");return START_NOT_STICKY;}
 android.util.Log.i("VoiceService","음성 서비스 시작 · 자동 대기="+intent.getBooleanExtra("auto",false));
 var manager=getSystemService(NotificationManager.class);manager.createNotificationChannel(new NotificationChannel("listen","안경 호출",NotificationManager.IMPORTANCE_LOW));
 automatic=intent.getBooleanExtra("auto",false);
 boolean live=intent.getIntExtra("provider",0)>=4;
 boolean useCamera=intent.getBooleanExtra("camera",false)&&!Main.glassesSelected(this)&&checkSelfPermission(android.Manifest.permission.CAMERA)==0;
 int fgsType=android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE|(useCamera?android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA:0);
 startForeground(18,notice(live?"실시간 연결 준비 중":"로컬 인식기 준비 중"),fgsType);
 var init=new CompletableFuture<Integer>();if(!live)voice=new TextToSpeech(this,init::complete);
 current=this;
 voiceEvent(automatic?"자동 호출 대기 준비":"음성 시작 요청");
 // 단발 작업만 제한한다. Live가 끝나 대기로 복귀한 경우 계속 듣는다.
 main.postDelayed(()->{if(!automatic)stopSelf();},3600000);
 final String credential=pending;worker=new Thread(()->runLoop(intent,credential,init));worker.start();return START_NOT_STICKY;
 }
 @Override public void onDestroy(){stopped=true;if(current==this){waitingWake=false;stopReading();}if(realtime!=null)realtime.stop();main.removeCallbacksAndMessages(null);if(worker!=null){worker.interrupt();new Thread(cloud::cancel).start();}else release();super.onDestroy();}
 boolean finishCommand;
 boolean selected(AudioManager a,int id){var d=a.getCommunicationDevice();return d!=null&&d.getId()==id;}
 static class Lost extends Exception {}
 // 블루투스 경로가 끊겨도 서비스가 내려가지 않도록 재시도 여유를 둔다.
 boolean routed(AudioManager a,int id,AudioRecord rec){
  var in=rec.getRoutedDevice();var out=a.getCommunicationDevice();
  boolean valid=preferredMicId<0?in!=null:AudioProbe.matches(chosenInput,in);
  if(recovery.paired&&valid){
   valid=in!=null&&out!=null&&in.getId()==preferredMicId&&
       (bluetooth(out)?bluetooth(in)&&(!AudioPairs.valid(out.getAddress())||!AudioPairs.valid(in.getAddress())
         ||out.getAddress().equalsIgnoreCase(in.getAddress())):in.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC);
  }
  if(SystemClock.elapsedRealtime()>=nextReport){
   nextReport=SystemClock.elapsedRealtime()+350;
   if(valid&&in!=null&&out!=null&&out.getId()==id){
    int[] ports=activePorts;
    if(ports==null||ports[0]!=id||ports[1]!=in.getId())activePorts=new int[]{id,in.getId()};
   }else activePorts=null;
   AudioProbe.actual=(valid&&out!=null&&out.getId()==id?"":"경로 불일치 · ")+"입력: "+AudioProbe.name(in)+" / 통화 출력: "+AudioProbe.name(out);
  }
  if(!valid||out==null||out.getId()!=id)return false;
  if(preferredMicId>=0)return true;
  int ot=out.getType();
  if(ot==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER||ot==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP||ot==AudioDeviceInfo.TYPE_BLE_SPEAKER||ot==AudioDeviceInfo.TYPE_BLE_BROADCAST||ot==AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
   return in.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC||in.getType()==AudioDeviceInfo.TYPE_WIRED_HEADSET||in.getType()==AudioDeviceInfo.TYPE_USB_HEADSET;
  if(ot==AudioDeviceInfo.TYPE_WIRED_HEADSET||ot==AudioDeviceInfo.TYPE_USB_HEADSET)
   return in.getType()==AudioDeviceInfo.TYPE_WIRED_HEADSET||in.getType()==AudioDeviceInfo.TYPE_USB_HEADSET||in.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC;
  if(!bluetooth(in)||!bluetooth(out))return in.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC;
  return in.getAddress().isEmpty()||out.getAddress().isEmpty()||in.getAddress().equals(out.getAddress());
 }
 boolean reselect(AudioManager audio,int id)throws InterruptedException{
  if(selected(audio,id))return true;
  var route=audio.getAvailableCommunicationDevices().stream().filter(d->d.getId()==id&&allowedOutput(d)).findFirst().orElse(null);
  if(route==null||!audio.setCommunicationDevice(route))return false;
  for(int i=0;i<15&&!stopped&&!selected(audio,id);i++)Thread.sleep(100);
  boolean ok=selected(audio,id);
  if(ok){Cue.reconnect();logEvent("오디오 장치 재연결 성공");}
  else logEvent("오디오 장치 재연결 실패");
  return ok;
 }
 void chooseMicFor(AudioManager audio,AudioDeviceInfo route){
  AudioDeviceInfo fallback=null,onlyWireless=null;
  int wirelessCount=0;
  for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_INPUTS)){
   if(d.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC&&fallback==null)fallback=d;
   if(bluetooth(d)){onlyWireless=d;wirelessCount++;}
   if(bluetooth(route)&&bluetooth(d)&&!route.getAddress().isEmpty()&&
      route.getAddress().equalsIgnoreCase(d.getAddress())){
    preferredMicId=d.getId();chosenInput=d;return;
   }
  }
  if(bluetooth(route)&&wirelessCount==1&&(route.getAddress().isEmpty()||onlyWireless.getAddress().isEmpty())){
   preferredMicId=onlyWireless.getId();chosenInput=onlyWireless;return;
  }
  if(fallback!=null){preferredMicId=fallback.getId();chosenInput=fallback;}
  else {preferredMicId=-1;chosenInput=null;}
 }
 String voskListen(Model model,AudioManager audio,int id){
  if(model==null||stopped)return "";
  AudioRecord localRec=null;
  try(Recognizer free=new Recognizer(model,16000f)){
   if(!reselect(audio,id))return "";
   int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
   localRec=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(16000,min*2));
   applyMic(audio,localRec);
   localRec.startRecording();
   for(int i=0;i<20&&!stopped&&!routed(audio,id,localRec);i++)Thread.sleep(100);
   if(!routed(audio,id,localRec))return "";
   byte[] frame=new byte[3200];
   long end=SystemClock.elapsedRealtime()+4500;
   while(!stopped&&SystemClock.elapsedRealtime()<end){
    int size=localRec.read(frame,0,frame.length,AudioRecord.READ_NON_BLOCKING);
    if(size<0)break;
    if(size==0){Thread.sleep(25);continue;}
    if(free.acceptWaveForm(frame,size)){
     String t=new JSONObject(free.getResult()).optString("text").trim();
     if(!t.isEmpty())return t;
    }
   }
   String tail=new JSONObject(free.getFinalResult()).optString("text").trim();
   return tail;
  }catch(Exception e){
   return "";
  }finally{
   if(localRec!=null)try{localRec.stop();localRec.release();}catch(Exception ignored){}
  }
 }
 void say(String text,AudioManager audio,int id)throws Exception{
  if(!reselect(audio,id))throw new Lost();
  CountDownLatch done=new CountDownLatch(1);
  String utteranceId="reply-"+SystemClock.elapsedRealtimeNanos();
  reading=done;
  try{
   voice.setOnUtteranceProgressListener(new UtteranceProgressListener(){
    public void onStart(String id){if(utteranceId.equals(id)&&reading==done&&done.getCount()>0)Main.speakingUi(true);}
    public void onDone(String id){if(utteranceId.equals(id))done.countDown();}
    public void onError(String id){onDone(id);}
    public void onStop(String id,boolean interrupted){onDone(id);}
   });
   if(stopped||done.getCount()==0)return;
   if(voice.speak(text.substring(0,Math.min(1000,text.length())),TextToSpeech.QUEUE_FLUSH,null,utteranceId)<0)throw new Exception();
   for(int tick=0;tick<450&&!stopped;tick++){
    if(done.await(100,TimeUnit.MILLISECONDS))return;
    if(!selected(audio,id)&&!reselect(audio,id))throw new Lost();
   }
  }finally{reading=null;voice.stop();Main.speakingUi(false);}
 }
 static void announce(Context c,String text){
  if(text==null||text.trim().isEmpty())return;
  voiceEvent(text);
  Listen owner=current;
  if(owner!=null&&!owner.stopped&&owner.voice!=null){
   try{
    owner.voice.speak(text.substring(0,Math.min(500,text.length())),TextToSpeech.QUEUE_ADD,null,"notice-"+SystemClock.elapsedRealtimeNanos());
    return;
   }catch(RuntimeException ex){
    android.util.Log.w("MaMaDiag","Listen announce failed "+ex.getClass().getSimpleName());
   }
  }
  Main m=Realtime.visible.get();
  if(m!=null)m.runOnUiThread(()->m.speak(text));
 }
 // 셔터 대기와 패킷 수신을 모두 포함한다. Live 전체 제한 60초 중 분석에 15초 이상을 남긴다.
 static String awaitGlassesPhoto() throws InterruptedException, java.util.concurrent.ExecutionException, java.util.concurrent.TimeoutException {
  try{return HeyCyanSdk.takeSelected().get(45,TimeUnit.SECONDS);}
  catch(java.util.concurrent.TimeoutException e){logEvent("안경 사진 수신 대기 시간 초과 · 45초");throw e;}
 }
 void runLoop(Intent intent,String key,CompletableFuture<Integer> init){
  var audio=getSystemService(AudioManager.class);var lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"glasses:listen");
  int old=audio.getMode();boolean changed=false;AudioRecord rec=null;String failure="음성 서비스 시작 실패";
  try{lock.setReferenceCounted(false);lock.acquire(3610000L);
   main.postDelayed(new Runnable(){public void run(){
    if(stopped||current!=Listen.this||!lock.isHeld())return;
    lock.acquire(3610000L);
    main.postDelayed(this,3300000L);
   }},3300000L);
   AudioProbe.actual="장치 확인 중";
   musicMode=intent.getIntExtra("musicMode",1);
   routeIntent=intent;
   recovery=new AudioRecovery(this,audio,intent);
   preferredMicId=intent.getIntExtra("micDevice",-1);
   if(recovery.paired){
    musicMode=2;
    var initial=recovery.initial(audio);
    if(initial==null){state="사용 가능한 통화 장치 없음";return;}
    follow(audio,initial);
   }
   int provider=intent.getIntExtra("provider",0);
   boolean once=intent.getBooleanExtra("once",false);
   boolean camera=intent.getBooleanExtra("camera",false);
   // Live가 끝나면 로컬로 돌아가므로 모델은 항상 준비한다. 없으면 로컬 복귀 시 인식기가 null이 된다.
   boolean needsWake=true;
   failure="한국어 모델 파일 확인 실패 · 저장 공간 확인";
   if(needsWake)state="한국어 모델 검사 중";
   try(Model model=needsWake?KoreanModel.open(this):null){
   failure="한국어 인식기 초기화 실패";
   String wakeName=intent.getStringExtra("alias");
   String localWakeName=intent.getStringExtra("localAlias");
   if(localWakeName==null||localWakeName.isEmpty())localWakeName="비서";
   // 인식기는 하나만 쓴다. 두 인식기를 따로 돌리면 결과 도착 시점이 어긋나 문장이 깨진다.
   // Live 호출어와 로컬 호출어를 한 문법에 넣되 실제 동작은 서로 분리한다.
   try(Recognizer decoder=needsWake?new Recognizer(model,16000f,StopWord.grammar(wakeName,localWakeName)):null){
   if(decoder!=null)decoder.setWords(true);

   if(stopped)return;
   // 로컬에서 이름만 불렀을 때 넘어갈 Live provider. 0이면 Live로 넘어가지 않는다.
   int liveProvider=intent.getIntExtra("live",0);
   String nextQuestion=intent.getStringExtra("question");
   // A single local listener consumes each wake phrase exactly once.
   if(automatic&&provider>=4)provider=0;
   outer:
   do{
   if(provider>=4){
    waitingWake=false;
    state="통화 장치 연결 중";failure="통화 장치 연결 실패 · 기기에서 마이크를 다시 선택하세요";
    int id=intent.getIntExtra("device",-1);
    AudioDeviceInfo route=null;
    for(AudioDeviceInfo d:audio.getAvailableCommunicationDevices())if(d.getId()==id){route=d;break;}
    // 안경이 꺼졌거나 배터리가 나가면 다른 무선 장치 → 폰 스피커/마이크로 대체한다.
    if(route==null){AudioDeviceInfo alt=recovery.target(audio,id,true);if(alt==null)throw new Lost();id=alt.getId();route=alt;follow(audio,alt);logEvent("Live 장치 대체 · "+alt.getProductName());}
    audio.setMode(AudioManager.MODE_IN_COMMUNICATION);changed=true;
    if(recovery.paired){
     boolean connected=false;
     for(int attempt=0;attempt<3&&!stopped;attempt++){
      if(reselect(audio,id)){connected=true;break;}
      var alt=recovery.target(audio,id,true);
      if(alt==null)break;
      id=alt.getId();follow(audio,alt);
     }
     if(!connected||stopped)throw new Lost();
    }else{
     if(!audio.setCommunicationDevice(route))throw new Lost();
     for(int i=0;i<100&&!stopped&&!selected(audio,id);i++)Thread.sleep(100);
     if(!selected(audio,id)||stopped)throw new Lost();
    }
    String question=nextQuestion==null?"":nextQuestion;
    nextQuestion="";
    failure="실시간 대화 마이크 준비 실패";
    int rate=provider==5?24000:16000;
    int min=AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
    rec=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(rate,min*2));
    applyMic(audio,rec);
    // 로컬로 시작한 뒤 Live로 넘어온 경우에는 Live 모델 이름을 따로 쓴다.
    String liveModel=intent.getStringExtra("liveModel");
    String chatModel=intent.getStringExtra("model");
    String vModel=intent.getStringExtra("visionModel");
    realtime=new Realtime(provider==5,liveModel==null||liveModel.isEmpty()?chatModel:liveModel);
    // 통역 전용 세션 · 상대 언어가 지정되면 번역 모델(translationConfig)로 연결한다.
    String interp=intent.getStringExtra("interpreter");
    if(interp!=null&&!interp.isEmpty())realtime.interpreter=interp;
    // 통역 목소리 고정 · 값이 있으면 speechConfig.voiceName 으로 전송한다.
    String interpVoice=intent.getStringExtra("interpreterVoice");
    if(interpVoice!=null&&!interpVoice.isEmpty())realtime.interpreterVoice=interpVoice;
    if(vModel!=null&&!vModel.isEmpty()&&!vModel.contains("native-audio"))realtime.visionModel=vModel;
    failure="실시간 대화 연결 또는 재생 실패";state="실시간 서버 연결 중";
    decoder.reset();
    // 16kHz 라우트에서도 중지 판정기가 돌아야 한다. 예전에는 rate==16000이면 null을 넘겨
    // Realtime.stopWord()가 아예 호출되지 않아 "스톱"이 한 번도 잡히지 않았다.
    Recognizer stop24=rate==16000?null:new Recognizer(model,rate,StopWord.grammar(wakeName));
    // 종료 전용 문법과 호출어 대기 상태를 공유하지 않는다.
    Recognizer stopUse=stop24;
    if(stopUse==null)stopUse=new Recognizer(model,16000f,StopWord.grammar(wakeName));
    stopUse.setWords(true);
    try{
     voiceEvent("Live 연결 시도");
     state=realtime.run(this,audio,id,rec,key,camera,question,stopUse);
     if(!realtime.connectedOnce()&&!stopped)logEvent("Live 연결 실패 · 호출어 대기 복귀");
     voiceEvent("라이브 중지".equals(state)?"Live 중지 명령":"대화 시간 종료".equals(state)?"Live 시간 종료":"Live 종료 · "+(state.contains("마이크")?"입력 확인":state.contains("출력")?"출력 확인":"세션 닫힘"));
    }finally{
     // 호출어 인식기(decoder)는 계속 쓰므로 새로 만든 것만 닫는다.
     if(stopUse!=stop24&&stopUse!=decoder)try{stopUse.close();}catch(Exception ignored){}
     if(stop24!=null)try{stop24.close();}catch(Exception ignored){}
     try{rec.stop();}catch(IllegalStateException ignored){}
     rec.release();rec=null;realtime=null;
     if(decoder!=null)decoder.reset();
     logEvent("Live 마이크 해제 · 로컬 입력 복귀 준비");
     // Live가 닫히면서 통화 오디오로 돌아가면 재생 중이던 음악이 멈춘다. 다시 재생한다.
     try{Thread.sleep(400);}catch(InterruptedException ignored){}
     PhoneTools.resumeIfStopped(this);
    }
    if(stopped)return;
    // Live가 중지되거나 시간이 끝나면 Live 세션을 닫고 무조건 로컬 호출어 대기로 돌아간다.
    boolean stoppedLive="라이브 중지".equals(state);
    boolean timedOutLive="대화 시간 종료".equals(state);
    String exitPrompt=stoppedLive?"네, 들어갈게요.":timedOutLive?"대화 시간이 끝나 대기할게요.":"대화를 종료하고 대기할게요.";
    provider=0;
    // 자동 대기를 켜 두어야 로컬 복귀 후 30초 뒤에 서비스가 스스로 끝나지 않는다.
    automatic=true;
    state=stoppedLive?"라이브 중지 · 마이크 복귀 중":"라이브 종료 · 마이크 복귀 중";
    voiceEvent(state);
    if(voice==null){var tts=new CompletableFuture<Integer>();voice=new TextToSpeech(this,tts::complete);init=tts;}
    try{
     if(init!=null&&init.get(1200,java.util.concurrent.TimeUnit.MILLISECONDS)==TextToSpeech.SUCCESS&&voice.setLanguage(Locale.KOREAN)>=0){
      voice.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
      say(exitPrompt,audio,id);
      Thread.sleep(200);
     }
    }catch(Exception ignored){}
   }
   if(voice==null){var tts=new CompletableFuture<Integer>();voice=new TextToSpeech(this,tts::complete);init=tts;}
   // Do not block the wake listener on the availability of a Korean TTS voice.


    int id=intent.getIntExtra("device",-1);String name=intent.getStringExtra("alias");String localName=intent.getStringExtra("localAlias");if(localName==null||localName.isEmpty())localName="비서";failure="안경 통화 장치 선택 실패";
    if(stopped)return;audio.setMode(AudioManager.MODE_IN_COMMUNICATION);changed=true;
    StopWord.WakeGate wakeGate=new StopWord.WakeGate();
    // 호출어 대기 중 무슨 일이 있었는지 주기적으로 요약한다.
    // 예전에는 승인/후보무시만 로그가 남아 "아예 못 들었다"와 "들었는데 버렸다"를 구분할 수 없었다.
    int wakeAccepted=0,wakeRejected=0,wakeEmpty=0,wakeOther=0,wakeZero=0,wakeBlip=0,wakeZeroStreak=0,wakeRevive=0;
    MusicGate gate=new MusicGate();
    long nextMusicCheck=0;
    boolean musicBreak=false;
    long wakeBytes=0,digitalSilence=0,lastRestart=0;
    int wakePeak=0,routeFailStreak=0;
    long wakeReportAt=SystemClock.elapsedRealtime()+60000;
    while(!stopped){try{
    if(!changed){audio.setMode(AudioManager.MODE_IN_COMMUNICATION);changed=true;}
    final int requested=id;
    var route=audio.getAvailableCommunicationDevices().stream().filter(d->d.getId()==requested&&allowedOutput(d)).findFirst().orElse(null);
    // 안경이 없어도 프로그램이 멈추지 않게 다른 무선 → 폰 스피커로 대체해 계속 듣는다.
    if(route==null){AudioDeviceInfo alt=recovery.target(audio,requested,true);if(alt==null)throw new Lost();id=alt.getId();route=alt;follow(audio,alt);logEvent("호출어 장치 대체 · "+alt.getProductName());}
    if(!audio.setCommunicationDevice(route))throw new Lost();
    for(int i=0;i<100&&!stopped&&!selected(audio,id);i++)Thread.sleep(100);
    if(!selected(audio,id))throw new Lost();
    failure="블루투스 입력 확인 실패 또는 연결 끊김";
    int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
    rec=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(16000,min*2));
    applyMic(audio,rec);
    byte[] frame=new byte[3200];
    java.io.ByteArrayOutputStream utterance=new java.io.ByteArrayOutputStream();
    long deadline=SystemClock.elapsedRealtime()+30000;
    while(!stopped){
     if(!selected(audio,id)){audio.setCommunicationDevice(route);for(int i=0;i<30&&!stopped&&!selected(audio,id);i++)Thread.sleep(100);}
     if(!selected(audio,id))throw new Lost();
     if(rec==null){rec=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(16000,min*2));applyMic(audio,rec);}
     rec.startRecording();for(int i=0;i<30&&!routed(audio,id,rec);i++)Thread.sleep(100);
     if(rec.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new Lost();
     boolean firstWakeFrame=true;
     if(!routed(audio,id,rec))throw new Lost();
     routeFailStreak=0;
     if(stopped)break;waitingWake=false;getSystemService(NotificationManager.class).notify(18,notice(route.getProductName()+" · 마이크 준비 중"));
     while(!stopped){int size=rec.read(frame,0,frame.length,AudioRecord.READ_NON_BLOCKING);if(size<0){android.util.Log.w("VoiceService","마이크 읽기 실패 · 코드="+size);throw new Lost();}
      if(SystemClock.elapsedRealtime()>=wakeReportAt){
       wakeReportAt=SystemClock.elapsedRealtime()+60000;
       logEvent("호출어 대기 상태 · 승인 "+wakeAccepted+" · 후보무시 "+wakeRejected+" · 텍스트없음 "+wakeEmpty+" · 비호출어 "+wakeOther+" · 입력0 "+wakeZero+" · 흔들림 "+wakeBlip+" · 재생성 "+wakeRevive+" · PCM "+wakeBytes+"B · 피크 "+wakePeak);
       wakeBytes=0;wakePeak=0;
      }
      long checkTime=SystemClock.elapsedRealtime();
      if(rec!=null&&!musicBreak&&silenced(rec)){
       if(waitingWake){decoder.reset();utterance.reset();}
       waitingWake=false;firstWakeFrame=true;activePorts=null;
       state="마이크 무음 처리 · 다른 앱의 녹음을 종료하세요";
       rec.read(frame,0,frame.length,AudioRecord.READ_NON_BLOCKING);
       Thread.sleep(40);continue;
      }
      if(waitingWake&&!musicBreak){
       AudioDeviceInfo next=recovery.target(audio,id,false);
       if(next!=null)throw new RouteChange(next);
      }
      // 블루투스 헤드셋뿐 아니라 휴대폰 내장 스피커에서도 음악 재생 중에는 통화 모드를 풀어 고음질을 지킨다.
      boolean musicProtect=classicHeadset(route)||route.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER||route.getType()==AudioDeviceInfo.TYPE_BUILTIN_EARPIECE;
      if(automatic&&musicProtect&&checkTime>=nextMusicCheck){
       nextMusicCheck=checkTime+300;
       boolean suspend=gate.update(audio.isMusicActive(),checkTime);
       if(suspend!=musicBreak){
        waitingWake=false;firstWakeFrame=true;
        rec.release();rec=null;decoder.reset();utterance.reset();
        digitalSilence=0;wakeZeroStreak=0;
        if(suspend){
         audio.clearCommunicationDevice();audio.setMode(AudioManager.MODE_NORMAL);changed=false;
         voiceEvent("음악 음질 우선 · 통화 경로 해제");
         if(musicMode!=0)rec=musicMic(audio,min);
         musicBreak=rec!=null;
         state=musicBreak?"음악 재생 중 · 휴대폰 마이크 호출 대기":"음악 재생 중 · 호출 일시정지";
         AudioProbe.actual=state;
         getSystemService(NotificationManager.class).notify(18,notice(state));
         if(musicBreak)continue;
         while(!stopped&&gate.update(audio.isMusicActive(),SystemClock.elapsedRealtime()))Thread.sleep(400);
        }
        if(stopped)return;
        if(rec!=null){rec.release();rec=null;}
        voiceEvent("음악 종료 · 선택 장치 호출 대기 복귀");
        continue outer;
       }
      }
      if(musicBreak){
       AudioDeviceInfo actual=rec.getRoutedDevice();
       if(actual==null||actual.getType()!=AudioDeviceInfo.TYPE_BUILTIN_MIC){
        rec.release();rec=null;waitingWake=false;state="음악 재생 중 · 호출 일시정지";
        while(!stopped&&gate.update(audio.isMusicActive(),SystemClock.elapsedRealtime()))Thread.sleep(400);
        continue outer;
       }
      }else if(!routed(audio,id,rec)){
       wakeBlip++;
       android.util.Log.w("VoiceService","마이크 경로 불일치 · 입력 재확인 및 인식기 초기화");
       waitingWake=false;firstWakeFrame=true;decoder.reset();utterance.reset();
       for(int i=0;i<15&&!stopped&&!routed(audio,id,rec);i++)Thread.sleep(100);
       if(!routed(audio,id,rec))throw new Lost();
       // Clear buffered samples from the interval with an unverified microphone.
       rec.stop();rec.startRecording();
       for(int i=0;i<30&&!stopped&&!routed(audio,id,rec);i++)Thread.sleep(100);
       if(!routed(audio,id,rec))throw new Lost();
       continue;
      }
      // 비차단 읽기의 0바이트와 실제로 도착한 디지털 무음을 구분한다.
      if(size>0&&automatic){
       int peak=0;
       for(int i=1;i<size;i+=2)peak=Math.max(peak,Math.abs((frame[i]<<8)|(frame[i-1]&255)));
       wakeBytes+=size;wakePeak=Math.max(wakePeak,peak);
       digitalSilence=peak==0?digitalSilence+size:0;
      }
      // 내장 마이크의 통화용 DSP 노이즈 게이트는 조용한 방에서 정상적으로 0을 출력하므로 먹통 재시작 대상에서 제외한다.
      boolean builtinRoute=route.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER||route.getType()==AudioDeviceInfo.TYPE_BUILTIN_EARPIECE;
      boolean stalled=automatic&&!musicBreak&&!builtinRoute&&digitalSilence>=32000*20&&SystemClock.elapsedRealtime()-lastRestart>=60000
        &&!audio.isMicrophoneMute()&&!audio.isMusicActive();
      if(size==0||stalled){
       if(size==0){wakeZero++;wakeZeroStreak++;}
       if(musicBreak&&wakeZeroStreak>=8){rec.release();rec=null;continue outer;}
       if(wakeZeroStreak>=8||stalled){
        lastRestart=SystemClock.elapsedRealtime();digitalSilence=0;
        if(stalled)logEvent("호출어 디지털 무음 12초 · 같은 장치에서 마이크 재시작");
        wakeZeroStreak=0;wakeRevive++;
        android.util.Log.w("VoiceService","호출어 마이크 무응답 · 레코더 재생성 "+wakeRevive+"회 (입력0 "+wakeZero+")");
        try{rec.stop();}catch(Exception ignored){}
        try{rec.release();}catch(Exception ignored){}
        rec=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(16000,min*2));
        applyMic(audio,rec);rec.startRecording();
        for(int i=0;i<30&&!stopped&&!routed(audio,id,rec);i++)Thread.sleep(100);
        if(rec.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING||!routed(audio,id,rec))throw new Lost();
        decoder.reset();utterance.reset();
       }else Thread.sleep(25);
       continue;
      }
      wakeZeroStreak=0;
      if(!automatic&&SystemClock.elapsedRealtime()>deadline){state="발화 대기 시간 초과";return;}
      // 호출어 판정과 명령 판정을 같은 결과 문자열로 처리한다.
      if(provider==1){
       if(utterance.size()+size>16000*2*12)utterance.reset();
       utterance.write(frame,0,size);
      }
      if(firstWakeFrame&&size>0){
       waitingWake=automatic;
       getSystemService(NotificationManager.class).notify(18,notice(musicBreak?"음악 재생 중 · 휴대폰 마이크 호출 대기":automatic?
        (liveProvider>=4?name+"야 Live / ":"")+localName+"야 로컬 호출 대기":"질문을 말씀하세요"));
       voiceEvent("로컬 호출어 인식기 · 마이크 입력 재개");firstWakeFrame=false;
      }
      if(!decoder.acceptWaveForm(frame,size)){
       if(!new JSONObject(decoder.getPartialResult()).optString("partial").isEmpty())state="음성 인식 중";
       continue;
      }
      state=musicBreak?"음악 재생 중 · 휴대폰 마이크 호출 대기":automatic?(liveProvider>=4?name+"야 Live / ":"")+localName+"야 로컬 호출 대기":"질문을 말씀하세요";
      byte[] pcm=utterance.toByteArray();utterance.reset();
      JSONObject decoded=new JSONObject(decoder.getResult());
      String raw=decoded.optString("text").trim();
      if(raw.isEmpty()){wakeEmpty++;continue;}
      String compact=raw.replace(" ","");
      String liveQuery=StopWord.wakeQuestion(raw,name);
      boolean called=liveQuery!=null;
      boolean localCalled=StopWord.calledLocal(compact,localName);
      // 제한 문법 인식기는 주변 대화를 가장 가까운 호출어로 오인할 수 있다.
      // 자동 대기에서는 호출어 후보의 단어 신뢰도를 확인해 낮은 신뢰도의 가짜 호출을 버린다.
      // 이름 뒤의 야/아나 명령어 신뢰도가 낮은 호출어 점수를 덮지 않게 한다.
      double wakeConfidence=0,maxWakeConfidence=0;
      org.json.JSONArray words=decoded.optJSONArray("result");
      if(words!=null&&words.length()>0){
       double sum=0;int count=0;maxWakeConfidence=0;
       String wakeToken=(called?name:localName).replace(" ","");
       StringBuilder prefix=new StringBuilder();
       int startWord=called&&compact.startsWith("아니"+wakeToken+"야")&&"아니".equals(words.optJSONObject(0).optString("word"))?1:0;
       for(int wi=startWord;wi<words.length();wi++){
        JSONObject word=words.optJSONObject(wi);
        if(word==null)continue;
        double c=word.optDouble("conf",0);
        if(prefix.length()>=wakeToken.length())break;
        prefix.append(word.optString("word","").replace(" ",""));
        sum+=c;count++;
        maxWakeConfidence=Math.max(maxWakeConfidence,c);
       }
       if(count>0&&prefix.toString().startsWith(wakeToken))wakeConfidence=sum/count;
       else maxWakeConfidence=0;
      }
      if(automatic&&(called||localCalled)){
       String score=String.format(Locale.US,"%.2f",wakeConfidence);
       if(!wakeGate.accept(called?name:localName,wakeConfidence,maxWakeConfidence,SystemClock.elapsedRealtime())){
        wakeRejected++;
        voiceEvent("호출어 후보 무시 · 이름 신뢰도 "+score);
        continue;
       }
       wakeAccepted++;
       voiceEvent("호출어 승인 · "+(called?"Live":"로컬")+" · 이름 신뢰도 "+score);
       playWakeBeep();
      }
      // 자동 대기에서는 Live 호출어 또는 사용자 지정 로컬 호출어가 없는 발화를 전부 무시한다.
      if(automatic&&!called&&!localCalled&&!StopWord.match(raw)){wakeOther++;continue;}
      String compactLocal=localName.replace(" ","");
      String q=called?liveQuery:compact.equals(compactLocal)?"":localCalled?raw.replaceFirst("^"+String.join(" *",localName.split(""))+" *[야아] *",""):raw;
      // "중지·멈춰·그만·취소"는 질문으로 보내지 않고 로컬에서 즉시 끊는다.
      if(StopWord.match(q)){
       cloud.cancel();voice.stop();decoder.reset();utterance.reset();
       state="음성 중지 · "+localName+"야 · 로컬 호출 대기";
       continue;
      }
      // "마마야" 호출어가 감지되면 기존과 동일하게 즉시 Live로 연결한다.
      if(called&&liveProvider>=4&&!once){
       nextQuestion=q.trim();
       if(!nextQuestion.isEmpty())voiceEvent("Live 첫 질문 전달 · "+nextQuestion.length()+"자");
       logEvent("호출어 감지 → Live");
       android.util.Log.i("VoiceService","wake accepted -> live");
       try{rec.stop();}catch(Exception ignored){}
       rec.release();rec=null;utterance.reset();decoder.reset();
       intent.putExtra("device",id);provider=liveProvider;waitingWake=false;state="라이브 연결 중";
       // 음악 휴지 상태에서 Live로 넘어가면 Live 종료 뒤에도 같은 상태로 남지 않게 초기화한다.
       musicBreak=false;gate=new MusicGate();
       continue outer;
      }
      // 로컬 호출어가 없으면 로컬 명령으로 진입하지 않는다. 호출 한 번당 질문도 한 번만 처리한다.
      if(called&&liveProvider<4&&!localCalled){
       state="Live 호출 불가 · API 키 설정 또는 "+localName+"야 사용";
       voiceEvent("Live 호출 불가 · 제공자 또는 키 확인");
       continue;
      }
      if(!localCalled)continue;
      if(musicBreak){
       audio.setMode(AudioManager.MODE_IN_COMMUNICATION);changed=true;
       if(!reselect(audio,id))throw new Lost();
       musicBreak=false;gate=new MusicGate();
      }
      try{rec.stop();}catch(Exception ignored){}
      rec.release();rec=null;utterance.reset();decoder.reset();
      if(stopped)break;
      waitingWake=false;
      if(q.trim().isEmpty()){
       state="로컬 비서 · 질문 1회 대기";
       Cue.ready();
       voiceEvent("로컬 호출어 감지 → 질문 1회 대기");
       if(init.getNow(TextToSpeech.ERROR)==TextToSpeech.SUCCESS&&voice.setLanguage(Locale.KOREAN)>=0){
        voice.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
        say("네",audio,id);
       }
       Thread.sleep(300); // TTS "네"의 여운이 마이크에 들어가지 않게 잠깐 쉰다.
       String heardText=AndroidSpeech.listen(this);
       if(!stopped&&(heardText==null||heardText.trim().isEmpty())){
        // 한 번 실패했다고 바로 포기하지 않는다. 실패 코드를 남겨 원인을 볼 수 있게 한다.
        voiceEvent("음성 인식 실패 · "+AndroidSpeech.lastError+" · 한 번 더 시도");
        Thread.sleep(250);
        heardText=AndroidSpeech.listen(this);
       }
       if(!stopped&&(heardText==null||heardText.trim().isEmpty())&&model!=null){
        logEvent("음성 인식 무응답 → 오프라인 인식 전환 · "+AndroidSpeech.lastError);
        heardText=voskListen(model,audio,id);
       }
       if(!stopped&&!selected(audio,id)){reselect(audio,id);}
       q=heardText==null?"":heardText.trim();
      }else logEvent("로컬 호출어+명령 감지");
      if(q.isEmpty()){
       state=localName+"야 · 로컬 호출 대기";
       waitingWake=false;
       deadline=SystemClock.elapsedRealtime()+30000;
       break;
      }
      if(StopWord.match(q)){
       if(init!=null&&init.getNow(TextToSpeech.ERROR)==TextToSpeech.SUCCESS&&voice.setLanguage(Locale.KOREAN)>=0){
        voice.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
        say("네, 중지할게요.",audio,id);
        Thread.sleep(200);
       }
       state=localName+"야 · 로컬 호출 대기";
       waitingWake=false;
       deadline=SystemClock.elapsedRealtime()+30000;
       break;
      }
      state="로컬 명령 처리 중";
      String reply=null;
      // 음악 제어도 Commands에서 처리해 실행 확인과 재생 상태를 Live와 공유한다.
      if(!MapPlan.wantsResultsSaved(q))reply=Notebook.command(this,q);
      if(reply==null)reply=Commands.handle(this,q);
      if(reply==null)reply=LocalAnswer.of(q);
      if(reply==null)reply=Notebook.recall(this,q);
      if(reply==null)reply="로컬에서 처리할 수 있는 말이 아니에요. 앱 실행·닫기·볼륨·손전등·타이머·배터리·시간·기억을 말해 보세요.";
      Main.echo(q,reply);
      if(stopped)return;
      if(finishCommand){state="전화 대기 · 호출 종료";return;}
      state="답변 재생 중";
      if(init.getNow(TextToSpeech.ERROR)==TextToSpeech.SUCCESS&&voice.setLanguage(Locale.KOREAN)>=0){
       voice.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
       say(reply,audio,id);
       logEvent("로컬 명령 음성 안내 재생 완료");
      }
      if(once){state="한 번 질문 완료";return;}
      // 답변 뒤 후속 허용 시간을 열지 않고 즉시 사용자 지정 호출어 대기로 복귀한다.
      PhoneTools.resumeIfStopped(this);
      waitingWake=automatic;state=localName+"야 · 로컬 호출 대기";
      deadline=SystemClock.elapsedRealtime()+30000;break;
     }
    }
    }catch(Lost lost){
     if(stopped)return;
     waitingWake=false;
     if(!(lost instanceof RouteChange))android.util.Log.w("VoiceService","음성 입력 경로 실패 · "+failure);
     if(rec!=null){rec.release();rec=null;}
     if(voice!=null)voice.stop();
     if(decoder!=null)decoder.reset();
     if(changed){try{audio.clearCommunicationDevice();audio.setMode(AudioManager.MODE_NORMAL);}catch(Exception ignored){}changed=false;}
     AudioDeviceInfo backupRoute=lost instanceof RouteChange change?change.next:recovery.target(audio,id,true);
     if(backupRoute==null){
      if(recovery.wantsWireless()){
       routeFailStreak=0;
       state="무선 기기 연결 끊김 · 일시 중지 (재연결 시 자동 복귀 · 폰 사용은 직접 선택)";
       logEvent("무선 기기 연결 끊김 · 폰 전환 없이 일시 중지");
       getSystemService(NotificationManager.class).notify(18,notice("무선 연결 끊김 · 일시 중지 (재연결 대기)"));
       while(!stopped){
        AudioDeviceInfo back=recovery.preferredWireless(audio);
        if(back!=null){
         id=back.getId();follow(audio,back);
         logEvent("무선 기기 재연결 감지 · 자동 복귀 · "+back.getProductName());
         getSystemService(NotificationManager.class).notify(18,notice("무선 재연결 · "+back.getProductName()));
         break;
        }
        Thread.sleep(2500);
       }
       continue;
      }
      routeFailStreak++;
      if(routeFailStreak>=5){
       state="오디오 경로 복구 실패 · 다시 시작해 주세요";
       logEvent("오디오 경로 연속 실패 5회 · 재시도 중단");
       break;
      }
      state="오디오 연결 해제 · 장치 재확인 중 ("+routeFailStreak+"/5)";
      Thread.sleep(Math.min(15000L,2000L*routeFailStreak));
      continue;
     }
     routeFailStreak++;
     if(!(lost instanceof RouteChange)&&routeFailStreak>=5){
      state="오디오 경로 복구 실패 · 다시 시작해 주세요";
      logEvent("오디오 경로 연속 실패 5회 · 재시도 중단");
      break;
     }
     id=backupRoute.getId();follow(audio,backupRoute);
     logEvent((lost instanceof RouteChange?"호출어 장치 재선택 · ":"오디오 연결 끊김 · 예비 장치로 전환 · ")+backupRoute.getProductName());
     getSystemService(NotificationManager.class).notify(18,notice("예비 장치로 전환 · "+backupRoute.getProductName()));
     if(!(lost instanceof RouteChange)&&routeFailStreak>1)Thread.sleep(Math.min(10000L,2000L*routeFailStreak));
    }
    // 라우팅 실패로 곧바로 재시작하면 setCommunicationDevice 요청이 27ms 간격으로 폭주한다.
    // 잠시 쉬어 시스템 오디오 서비스가 장치를 정리할 틈을 준다.
    try{Thread.sleep(300);}catch(InterruptedException ie){if(stopped)return;}}
   }while(!stopped);
   }
   }
  }catch(LinkageError e){if(!stopped){state="한국어 음성 라이브러리 로드 실패 · "+e.getClass().getSimpleName();android.util.Log.e("VoiceService",state,e);}}
  catch(Exception e){
   if(!stopped){
    state=failure+" ("+e.getClass().getSimpleName()+")";
    android.util.Log.w("VoiceService",failure,e);
   }
  }
  finally{if(stopped)state="중지됨";if(rec!=null)rec.release();if(voice!=null)voice.shutdown();if(changed)try{audio.clearCommunicationDevice();audio.setMode(old);}catch(Exception ignored){}if(lock.isHeld())lock.release();stopSelf();release();}
 }
 /** 호출어 승인 직후 짧은 확인음(80ms)을 울려 화면을 보지 않아도 인식 여부를 알 수 있게 한다. */
 private static void playWakeBeep(){
  new Thread(()->{
   android.media.ToneGenerator tg=null;
   try{
    tg=new android.media.ToneGenerator(AudioManager.STREAM_NOTIFICATION,45);
    tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP,80);
    Thread.sleep(110);
   }catch(Throwable ignored){}
   finally{if(tg!=null)try{tg.release();}catch(Throwable ignored){}}
  },"wake-beep").start();
 }
}
