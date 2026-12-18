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
 static volatile String state="대기";
 private static final java.util.List<String> events=java.util.Collections.synchronizedList(new java.util.ArrayList<>());
 private static android.content.SharedPreferences journal;
 static void openJournal(android.content.Context c){
  synchronized(events){
   if(journal!=null)return;
   journal=c.getApplicationContext().getSharedPreferences("diagnostics_v1",0);
   String saved=journal.getString("lines","");
   if(!saved.isEmpty())java.util.Collections.addAll(events,saved.split("\n"));
  }
 }
 static void clearJournal(){synchronized(events){events.clear();if(journal!=null)journal.edit().clear().apply();}}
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
 static synchronized void release(){pending=null;automatic=false;streaming=false;waitingWake=false;}
 static boolean bluetooth(AudioDeviceInfo d){return d!=null&&(d.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_SCO||d.getType()==AudioDeviceInfo.TYPE_BLE_HEADSET);}
 static boolean allowedOutput(AudioDeviceInfo d){
  if(d==null)return false;
  int t=d.getType();
  return bluetooth(d)||t==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER||t==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
   ||t==AudioDeviceInfo.TYPE_BLE_SPEAKER||t==AudioDeviceInfo.TYPE_BLE_BROADCAST
   ||t==AudioDeviceInfo.TYPE_USB_DEVICE||t==AudioDeviceInfo.TYPE_WIRED_HEADSET||t==AudioDeviceInfo.TYPE_WIRED_HEADPHONES||t==AudioDeviceInfo.TYPE_USB_HEADSET;
 }
 int backupOut=-1;
 private AudioDeviceInfo chosenInput;
 private long nextReport;
 volatile int preferredMicId=-1;
 void applyMic(AudioManager a,AudioRecord rec){
  if(preferredMicId<0||rec==null)return;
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
 if(intent==null||"stop".equals(intent.getAction())||pending==null){stopSelf();return START_NOT_STICKY;}
 if(worker!=null)return START_NOT_STICKY;
 var manager=getSystemService(NotificationManager.class);manager.createNotificationChannel(new NotificationChannel("listen","안경 호출",NotificationManager.IMPORTANCE_LOW));
 automatic=intent.getBooleanExtra("auto",false);
 boolean live=intent.getIntExtra("provider",0)>=4;
 boolean useCamera=intent.getBooleanExtra("camera",false)&&checkSelfPermission(android.Manifest.permission.CAMERA)==0;
 int fgsType=android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE|(useCamera?android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA:0);
 startForeground(18,notice(live?"실시간 연결 준비 중":"로컬 인식기 준비 중"),fgsType);
 var init=new CompletableFuture<Integer>();if(!live)voice=new TextToSpeech(this,init::complete);
 main.postDelayed(()->stopSelf(),3600000);
 final String credential=pending;worker=new Thread(()->runLoop(intent,credential,init));worker.start();return START_NOT_STICKY;
 }
 @Override public void onDestroy(){stopped=true;if(realtime!=null)realtime.stop();main.removeCallbacksAndMessages(null);if(worker!=null){worker.interrupt();new Thread(cloud::cancel).start();}else release();super.onDestroy();}
 boolean finishCommand;
 boolean selected(AudioManager a,int id){var d=a.getCommunicationDevice();return d!=null&&d.getId()==id;}
 static class Lost extends Exception {}
 // 호출어 신뢰도 문턱. 평균이 낮아도(실기 0.52) 단어 하나라도 확실하거나 3초 안에 같은 후보가
 // 다시 나오면 받아 준다. 예전에는 평균 0.78 하나로 판정해서 진짜 호출이 전부 버려졌다.
 static final double WAKE_CONFIDENCE=0.55;
 static final double WAKE_WORD_CONFIDENCE=0.70;
 static final long WAKE_REPEAT_MS=3000;
 // 블루투스 경로가 끊겨도 서비스가 내려가지 않도록 재시도 여유를 둔다.
 static final int MAX_LOSSES=20;
 boolean routed(AudioManager a,int id,AudioRecord rec){
  var in=rec.getRoutedDevice();var out=a.getCommunicationDevice();
  boolean valid=preferredMicId<0?in!=null:AudioProbe.matches(chosenInput,in);
  if(SystemClock.elapsedRealtime()>=nextReport){
   nextReport=SystemClock.elapsedRealtime()+350;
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
  CountDownLatch done=new CountDownLatch(1);voice.setOnUtteranceProgressListener(new UtteranceProgressListener(){public void onStart(String id){} public void onDone(String id){done.countDown();}public void onError(String id){done.countDown();}});
  if(voice.speak(text.substring(0,Math.min(1000,text.length())),TextToSpeech.QUEUE_FLUSH,null,"reply")<0)throw new Exception();
  for(int tick=0;tick<450;tick++){if(!selected(audio,id)&&!reselect(audio,id)){voice.stop();throw new Lost();}if(done.await(100,TimeUnit.MILLISECONDS))return;}voice.stop();
 }
 void runLoop(Intent intent,String key,CompletableFuture<Integer> init){
  var audio=getSystemService(AudioManager.class);var lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"glasses:listen");
  int old=audio.getMode();boolean changed=false;AudioRecord rec=null;String failure="음성 서비스 시작 실패";
  try{lock.acquire(3610000L);
   AudioProbe.actual="장치 확인 중";
   backupOut=intent.getIntExtra("backup",-1);
   preferredMicId=intent.getIntExtra("micDevice",-1);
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
   // A single local listener consumes each wake phrase exactly once.
   if(automatic&&provider>=4)provider=0;
   outer:
   do{
   if(provider>=4){
    waitingWake=false;
    state="통화 장치 연결 중";failure="통화 장치 연결 실패 · 기기에서 마이크를 다시 선택하세요";
    int id=intent.getIntExtra("device",-1);
    var route=audio.getAvailableCommunicationDevices().stream().filter(d->d.getId()==id).findFirst().orElseThrow(Lost::new);
    audio.setMode(AudioManager.MODE_IN_COMMUNICATION);changed=true;
    if(!audio.setCommunicationDevice(route))throw new Lost();
    for(int i=0;i<100&&!stopped&&!selected(audio,id);i++)Thread.sleep(100);
    if(!selected(audio,id)||stopped)throw new Lost();
    String question=intent.getStringExtra("question");
    if(question==null)question="";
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
    if(vModel!=null&&!vModel.isEmpty()&&!vModel.contains("native-audio"))realtime.visionModel=vModel;
    failure="실시간 대화 연결 또는 재생 실패";state="실시간 서버 연결 중";
    decoder.reset();
    // 16kHz 라우트에서도 중지 판정기가 돌아야 한다. 예전에는 rate==16000이면 null을 넘겨
    // Realtime.stopWord()가 아예 호출되지 않아 "스톱"이 한 번도 잡히지 않았다.
    Recognizer stop24=rate==16000?null:new Recognizer(model,rate,StopWord.grammar(wakeName));
    // 종료 전용 문법과 호출어 대기 상태를 공유하지 않는다.
    Recognizer stopUse=stop24;
    if(stopUse==null)stopUse=new Recognizer(model,16000f,StopWord.grammar(wakeName));
    try{
     logEvent("Live 연결 시도");
     state=realtime.run(this,audio,id,rec,key,camera,question,stopUse);
     logEvent("라이브 중지".equals(state)?"Live 중지 명령":"대화 시간 종료".equals(state)?"Live 시간 종료":"Live 종료 · "+(state.contains("마이크")?"입력 확인":state.contains("출력")?"출력 확인":"세션 닫힘"));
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
    provider=0;
    // 자동 대기를 켜 두어야 로컬 복귀 후 30초 뒤에 서비스가 스스로 끝나지 않는다.
    automatic=true;
    state=stoppedLive?"라이브 중지됨 · "+localWakeName+"야 로컬 호출 대기":"라이브 종료 · "+localWakeName+"야 로컬 호출 대기";
   }
   if(voice==null){var tts=new CompletableFuture<Integer>();voice=new TextToSpeech(this,tts::complete);init=tts;}
   // Do not block the wake listener on the availability of a Korean TTS voice.


    int id=intent.getIntExtra("device",-1);String name=intent.getStringExtra("alias");String localName=intent.getStringExtra("localAlias");if(localName==null||localName.isEmpty())localName="비서";failure="안경 통화 장치 선택 실패";
    if(stopped)return;audio.setMode(AudioManager.MODE_IN_COMMUNICATION);changed=true;
    int alternate=intent.getIntExtra("backup",-1),losses=0;long lastLoss=0;
    long lastWakeTry=0;String lastWakeRaw="";
    while(!stopped){try{
    final int requested=id;
    var route=audio.getAvailableCommunicationDevices().stream().filter(d->d.getId()==requested&&allowedOutput(d)).findFirst().orElse(null);
    if(route==null){
     // 쓰던 블루투스 장치가 사라지면 같은 id만 계속 찾다가 서비스가 죽었다. 쓸 수 있는 다른 장치로 넘어간다.
     route=audio.getAvailableCommunicationDevices().stream().filter(Listen::allowedOutput).findFirst().orElseThrow(Lost::new);
     logEvent("요청 장치 없음 · 대체 장치로 전환 (id "+requested+" → "+route.getId()+")");
     id=route.getId();
    }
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
     if(stopped)break;waitingWake=automatic;getSystemService(NotificationManager.class).notify(18,notice(route.getProductName()+(!automatic?" · 질문을 말씀하세요":" · "+localName+"야 호출 대기")));
     while(!stopped){int size=rec.read(frame,0,frame.length,AudioRecord.READ_NON_BLOCKING);if(size<0)throw new Lost();
      if(!routed(audio,id,rec)){
       decoder.reset();utterance.reset();
       for(int i=0;i<15&&!stopped&&!routed(audio,id,rec);i++)Thread.sleep(100);
       if(!routed(audio,id,rec))throw new Lost();
       // Clear buffered samples from the interval with an unverified microphone.
       rec.stop();rec.startRecording();
       for(int i=0;i<30&&!stopped&&!routed(audio,id,rec);i++)Thread.sleep(100);
       if(!routed(audio,id,rec))throw new Lost();
       continue;
      }if(size==0){Thread.sleep(25);continue;}
      if(!automatic&&SystemClock.elapsedRealtime()>deadline){state="발화 대기 시간 초과";return;}
      // 호출어 판정과 명령 판정을 같은 결과 문자열로 처리한다.
      if(provider==1){
       if(utterance.size()+size>16000*2*12)utterance.reset();
       utterance.write(frame,0,size);
      }
      if(firstWakeFrame&&size>0){logEvent("로컬 호출어 인식기 · 마이크 입력 재개");firstWakeFrame=false;}
      if(!decoder.acceptWaveForm(frame,size)){
       if(!new JSONObject(decoder.getPartialResult()).optString("partial").isEmpty())state="음성 인식 중";
       continue;
      }
      state=automatic?localName+"야 · 로컬 호출 대기":"질문을 말씀하세요";
      byte[] pcm=utterance.toByteArray();utterance.reset();
      JSONObject decoded=new JSONObject(decoder.getResult());
      String raw=decoded.optString("text").trim();
      if(raw.isEmpty())continue;
      String compact=raw.replace(" ","");boolean called=StopWord.called(compact,name);boolean localCalled=StopWord.calledLocal(compact,localName);
      // 제한 문법 인식기는 주변 대화를 가장 가까운 호출어로 오인할 수 있다.
      // 자동 대기에서는 호출어 후보의 단어 신뢰도를 확인해 낮은 신뢰도의 가짜 호출을 버린다.
      // 평균만 보면 "마마" 같은 짧은 진짜 호출어가 버려지므로 단어별 최대값과 반복도 함께 본다.
      double wakeConfidence=1.0,maxWakeConfidence=1.0;String wordLog="";
      org.json.JSONArray words=decoded.optJSONArray("result");
      if(words!=null&&words.length()>0){
       double sum=0;int count=0;maxWakeConfidence=0;
       StringBuilder wl=new StringBuilder();
       for(int wi=0;wi<words.length();wi++){
        JSONObject word=words.optJSONObject(wi);
        if(word==null)continue;
        double c=word.optDouble("conf",0);
        sum+=c;count++;
        if(c>maxWakeConfidence)maxWakeConfidence=c;
        if(wl.length()>0)wl.append(' ');
        wl.append(word.optString("word","").trim()).append('(').append(String.format(Locale.US,"%.2f",c)).append(')');
       }
       if(count>0)wakeConfidence=sum/count;
       wordLog=wl.toString();
      }
      if(automatic&&(called||localCalled)){
       boolean confident=wakeConfidence>=WAKE_CONFIDENCE||maxWakeConfidence>=WAKE_WORD_CONFIDENCE;
       long wakeNow=SystemClock.elapsedRealtime();
       boolean repeat=(wakeNow-lastWakeTry<WAKE_REPEAT_MS)&&raw.equals(lastWakeRaw);
       if(!confident&&!repeat){
        logEvent("호출어 후보 무시 · 평균 "+String.format(Locale.US,"%.2f",wakeConfidence)
         +" · 최대 "+String.format(Locale.US,"%.2f",maxWakeConfidence)+" · "+raw
         +(wordLog.isEmpty()?"":" · 단어 "+wordLog));
        lastWakeTry=wakeNow;lastWakeRaw=raw;
        continue;
       }
       if(!confident)logEvent("호출어 반복 인정 · 평균 "+String.format(Locale.US,"%.2f",wakeConfidence)
        +" · 최대 "+String.format(Locale.US,"%.2f",maxWakeConfidence)+" · "+raw
        +(wordLog.isEmpty()?"":" · 단어 "+wordLog));
      }
      // 자동 대기에서는 Live 호출어 또는 사용자 지정 로컬 호출어가 없는 발화를 전부 무시한다.
      if(automatic&&!called&&!localCalled&&!StopWord.match(raw))continue;
      String compactLocal=localName.replace(" ","");
      String q=compact.equals(name)||compact.equals(compactLocal)?"":called?raw.replaceFirst("^"+String.join(" *",name.split(""))+" *[야아] *",""):localCalled?raw.replaceFirst("^"+String.join(" *",localName.split(""))+" *[야아] *",""):raw;
      // "중지·멈춰·그만·취소"는 질문으로 보내지 않고 로컬에서 즉시 끊는다.
      if(StopWord.match(q)){
       cloud.cancel();voice.stop();decoder.reset();utterance.reset();
       state="음성 중지 · "+localName+"야 · 로컬 호출 대기";
       continue;
      }
      // "마마야" 호출어가 감지되면 기존과 동일하게 즉시 Live로 연결한다.
      if(called&&liveProvider>=4&&!once){
       logEvent("호출어 감지 → Live");
       android.util.Log.i("VoiceService","wake accepted -> live");
       try{rec.stop();}catch(Exception ignored){}
       rec.release();rec=null;utterance.reset();decoder.reset();
       intent.putExtra("device",id);provider=liveProvider;waitingWake=false;state="라이브 연결 중";
       continue outer;
      }
      // 로컬 호출어가 없으면 로컬 명령으로 진입하지 않는다. 호출 한 번당 질문도 한 번만 처리한다.
      if(!localCalled)continue;
      try{rec.stop();}catch(Exception ignored){}
      rec.release();rec=null;utterance.reset();decoder.reset();
      if(stopped)break;
      waitingWake=false;
      if(q.trim().isEmpty()){
       state="로컬 비서 · 질문 1회 대기";
       Cue.ready();
       logEvent("로컬 호출어 감지 → 질문 1회 대기");
       if(init.getNow(TextToSpeech.ERROR)==TextToSpeech.SUCCESS&&voice.setLanguage(Locale.KOREAN)>=0){
        voice.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
        say("네",audio,id);
       }
       Thread.sleep(300); // TTS "네"의 여운이 마이크에 들어가지 않게 잠깐 쉰다.
       String heardText=AndroidSpeech.listen(this);
       if(!stopped&&(heardText==null||heardText.trim().isEmpty())){
        // 한 번 실패했다고 바로 포기하지 않는다. 실패 코드를 남겨 원인을 볼 수 있게 한다.
        logEvent("음성 인식 실패 · "+AndroidSpeech.lastError+" · 한 번 더 시도");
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
       waitingWake=automatic;
       deadline=SystemClock.elapsedRealtime()+30000;
       break;
      }
      if(StopWord.match(q)){
       state=localName+"야 · 로컬 호출 대기";
       waitingWake=automatic;
       deadline=SystemClock.elapsedRealtime()+30000;
       break;
      }
      state="로컬 명령 처리 중";
      String reply=null;
      String localCmd=q.replace(" ","");
      int mediaKey=localCmd.equals("다음곡")?87:localCmd.equals("이전곡")?88:localCmd.equals("음악재생")?126:localCmd.equals("음악일시정지해줘")?127:0;
      if(mediaKey!=0){
       audio.dispatchMediaKeyEvent(new android.view.KeyEvent(0,mediaKey));
       audio.dispatchMediaKeyEvent(new android.view.KeyEvent(1,mediaKey));
       if(mediaKey==127)PhoneTools.forgetMusic();
       reply="음악 앱에 요청했어요.";
      }
      if(reply==null)reply=Notebook.command(this,q);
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
      }
      if(once){state="한 번 질문 완료";return;}
      // 답변 뒤 후속 허용 시간을 열지 않고 즉시 사용자 지정 호출어 대기로 복귀한다.
      PhoneTools.resumeIfStopped(this);
      waitingWake=automatic;state=localName+"야 · 로컬 호출 대기";
      deadline=SystemClock.elapsedRealtime()+30000;break;
     }
    }
    }catch(Lost lost){
     long now=SystemClock.elapsedRealtime();if(now-lastLoss>20000)losses=0;lastLoss=now;
     failure="장치 전환 실패 · 새로고침 후 다시 시작하세요";
     logEvent("오디오 연결 끊김 · 복구 시도("+ (losses+1) +"/"+MAX_LOSSES+")");
     if(stopped){Cue.error();throw lost;}
     if(++losses>MAX_LOSSES){losses=1;logEvent("오디오 장치 반복 실패 · 호출 대기 계속 유지");}
     Cue.reconnect();
     if(rec!=null){rec.release();rec=null;}voice.stop();decoder.reset();
     if(alternate>=0){
      int previous=id;id=alternate;alternate=previous;
      getSystemService(NotificationManager.class).notify(18,notice("예비 장치로 전환 중"));
     }else{
      getSystemService(NotificationManager.class).notify(18,notice("오디오 장치 다시 연결 중"));
     }
     Thread.sleep(Math.min(600L*losses,3000L));
    }}
   }while(!stopped);
   }
   }
  }catch(LinkageError e){if(!stopped)state="한국어 음성 라이브러리 로드 실패 · "+e.getClass().getSimpleName();}
  catch(Exception e){
   if(!stopped){
    state=failure+" ("+e.getClass().getSimpleName()+")";
    android.util.Log.w("VoiceService",failure,e);
   }
  }
  finally{if(stopped)state="중지됨";if(rec!=null)rec.release();if(voice!=null)voice.shutdown();if(changed)try{audio.clearCommunicationDevice();audio.setMode(old);}catch(Exception ignored){}if(lock.isHeld())lock.release();stopSelf();release();}
 }
}
