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
 static volatile boolean automatic,streaming;
 static volatile String state="대기";
 private static String pending;
 static synchronized boolean reserve(String k){if(pending!=null)return false;pending=k;return true;}
 static synchronized boolean active(){return pending!=null;}
 static synchronized void release(){pending=null;automatic=false;streaming=false;}
 static boolean bluetooth(AudioDeviceInfo d){return d!=null&&(d.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_SCO||d.getType()==AudioDeviceInfo.TYPE_BLE_HEADSET);}
 // 호출어 대기용 문법. 전체 어휘 인식기와 별도로 쓰인다.
 static String wakeGrammar(String name){
  String n=name==null||name.isEmpty()?"마마":name;
  StringBuilder b=new StringBuilder("[");
  for(String w:new String[]{n,n+"야",n+"아","중지","멈춰","그만","취소"}){
   if(b.length()>1)b.append(',');
   b.append('"').append(w).append('"');
  }
  return b.append(']').toString();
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
 startForeground(18,notice(live?"실시간 연결 준비 중":"로컬 인식기 준비 중"));
 var init=new CompletableFuture<Integer>();if(!live)voice=new TextToSpeech(this,init::complete);
 main.postDelayed(()->stopSelf(),3600000);
 final String credential=pending;worker=new Thread(()->runLoop(intent,credential,init));worker.start();return START_NOT_STICKY;
 }
 @Override public void onDestroy(){stopped=true;if(realtime!=null)realtime.stop();main.removeCallbacksAndMessages(null);if(worker!=null){worker.interrupt();new Thread(cloud::cancel).start();}else release();super.onDestroy();}
 boolean finishCommand;
 boolean selected(AudioManager a,int id){var d=a.getCommunicationDevice();return d!=null&&d.getId()==id;}
 static class Lost extends Exception {}
 boolean routed(AudioManager a,int id,AudioRecord rec){var in=rec.getRoutedDevice();var out=a.getCommunicationDevice();if(in==null||out==null||out.getId()!=id)return false;if(out.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)return in.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC;if(!bluetooth(in)||!bluetooth(out))return false;return in.getAddress().isEmpty()||out.getAddress().isEmpty()||in.getAddress().equals(out.getAddress());}
 void say(String text,AudioManager audio,int id)throws Exception{
  if(!selected(audio,id))throw new Lost();
  CountDownLatch done=new CountDownLatch(1);voice.setOnUtteranceProgressListener(new UtteranceProgressListener(){public void onStart(String id){} public void onDone(String id){done.countDown();}public void onError(String id){done.countDown();}});
  if(voice.speak(text.substring(0,Math.min(1000,text.length())),TextToSpeech.QUEUE_FLUSH,null,"reply")<0)throw new Exception();
  for(int tick=0;tick<450;tick++){if(!selected(audio,id)){voice.stop();throw new Lost();}if(done.await(100,TimeUnit.MILLISECONDS))return;}voice.stop();
 }
 void runLoop(Intent intent,String key,CompletableFuture<Integer> init){
  var audio=getSystemService(AudioManager.class);var lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"glasses:listen");
  int old=audio.getMode();boolean changed=false;AudioRecord rec=null;String failure="음성 서비스 시작 실패";
  try{lock.acquire(3610000L);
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
   // 인식기는 하나만 쓴다. 두 인식기를 따로 돌리면 결과 도착 시점이 어긋나 문장이 깨진다.
   // 전체 어휘는 실측에서 "마마야"를 "말라 였다"로 오인식해 호출이 안 잡혔다. 문법을 쓴다.
   try(Recognizer decoder=needsWake?new Recognizer(model,16000f,StopWord.grammar(wakeName)):null){
    Recognizer full=decoder;
   if(stopped)return;
   // 로컬에서 이름만 불렀을 때 넘어갈 Live provider. 0이면 Live로 넘어가지 않는다.
   int liveProvider=intent.getIntExtra("live",0);
   outer:
   do{
   if(provider>=4){
    state="통화 장치 연결 중";failure="통화 장치 연결 실패 · 기기에서 마이크를 다시 선택하세요";
    int id=intent.getIntExtra("device",-1);
    var route=audio.getAvailableCommunicationDevices().stream().filter(d->d.getId()==id).findFirst().orElseThrow(Lost::new);
    audio.setMode(AudioManager.MODE_IN_COMMUNICATION);changed=true;
    if(!audio.setCommunicationDevice(route))throw new Lost();
    for(int i=0;i<50&&!selected(audio,id);i++)Thread.sleep(100);
    if(!selected(audio,id)||stopped)throw new Lost();
    do {
    String question="";
    if(automatic){
     failure="호출 마이크 초기화 실패 · 마이크 권한과 통화 연결 확인";
     decoder.reset();
     {
      String name=intent.getStringExtra("alias");
      int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
      rec=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(16000,min*2));
      if(rec.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException();
      rec.startRecording();
      failure="호출 마이크 연결 실패 · 기기에서 통화 마이크 확인";
      for(int i=0;i<30&&!routed(audio,id,rec);i++)Thread.sleep(100);
      if(!routed(audio,id,rec))throw new Lost();
      getSystemService(NotificationManager.class).notify(18,notice(name+"야 · 호출 대기"));
      byte[] bytes=new byte[3200];
      while(!stopped){
       failure="호출 마이크 입력 끊김";
       int n=rec.read(bytes,0,bytes.length);
       if(n<0)throw new IllegalStateException("read "+n);
       if(n==0){Thread.sleep(20);continue;}
       if(!routed(audio,id,rec))throw new Lost();
       failure="한국어 호출어 인식 실패";
       if(!decoder.acceptWaveForm(bytes,n)){
        if(!new JSONObject(decoder.getPartialResult()).optString("partial").isEmpty())state="호출어 인식 중";
        continue;
       }
       String raw=new JSONObject(decoder.getResult()).optString("text").trim();
       String heard=raw.replace(" ","");
       // 들린 그대로를 상태에 남긴다. 앱 기기 탭 이력과 알림에 표시된다.
       state=heard.isEmpty()?name+"야 · 호출 대기":"들림: "+raw;
       if(!heard.isEmpty())android.util.Log.i("VoiceService","호출어 후보: "+raw);
       // "마마야"가 문장 중간에 와도, 뒤에 조사가 붙어도 받아들인다.
       boolean called=heard.equals(name)||heard.contains(name+"야")||heard.contains(name+"아");
       if(!called)continue;
       android.util.Log.i("VoiceService","호출어 감지: "+raw);
       // "마마야"만 말하면 빈 질문으로 실시간 대화를 바로 시작한다.
       boolean bare=heard.equals(name);
       question=bare?"":raw.replaceFirst("^.*?"+String.join(" *",name.split(""))+" *[야아] *","");
       if(!bare&&question.isEmpty())android.util.Log.i("VoiceService","질문 없이 호출만 감지");
       break;
      }
      rec.stop();rec.release();rec=null;
     }
     if(stopped)return;
     failure="실시간 음성 연결 실패";
    }
    failure="실시간 대화 마이크 준비 실패";
    int rate=provider==5?24000:16000;
    int min=AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
    rec=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(rate,min*2));
    // 로컬로 시작한 뒤 Live로 넘어온 경우에는 Live 모델 이름을 따로 쓴다.
    String liveModel=intent.getStringExtra("liveModel");
    realtime=new Realtime(provider==5,liveModel==null||liveModel.isEmpty()?intent.getStringExtra("model"):liveModel);
    failure="실시간 대화 연결 또는 재생 실패";state="실시간 서버 연결 중";
    // Live 중에는 중지어 전용 문법으로만 판정한다. 전체 어휘는 오인식이 많다.
    Recognizer stop=null;boolean ownStop=false;
    try{
     // 실측: 중지어만 담은 좁은 문법은 어떤 문장이든 중지어로 매핑해 일반 문장까지 끊어 버렸다.
     // 전체 어휘(문법 없음)로 돌리고, 부분/최종 두 단계 판정으로 중지어를 가려낸다.
     stop=new Recognizer(model,provider==5?24000f:16000f);ownStop=true;
     state=realtime.run(this,audio,id,rec,key,camera,question,stop);
    }finally{
     if(ownStop&&stop!=null)stop.close();
     rec.release();rec=null;realtime=null;decoder.reset();
    }
    }while(false);
    // Live가 중지되거나 시간이 끝나면 Live 세션을 닫고 무조건 로컬 호출어 대기로 돌아간다.
    boolean stoppedLive="라이브 중지".equals(state);
    provider=0;decoder.reset();
    // 자동 대기를 켜 두어야 로컬 복귀 후 30초 뒤에 서비스가 스스로 끝나지 않는다.
    automatic=true;
    state=stoppedLive?"라이브 중지됨 · 로컬 호출 대기":"라이브 종료 · 로컬 호출 대기";
    if(voice==null){var tts=new CompletableFuture<Integer>();voice=new TextToSpeech(this,tts::complete);init=tts;}
   }
   failure="한국어 음성 합성 초기화 실패";
   if(init.get(10,TimeUnit.SECONDS)!=TextToSpeech.SUCCESS||voice.setLanguage(Locale.KOREAN)<0)throw new Exception();
   voice.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());

    int id=intent.getIntExtra("device",-1);String name=intent.getStringExtra("alias");failure="안경 통화 장치 선택 실패";
    if(stopped)return;audio.setMode(AudioManager.MODE_IN_COMMUNICATION);changed=true;
    int alternate=intent.getIntExtra("backup",-1),losses=0;long lastLoss=0;
    while(!stopped){try{
    final int requested=id;
    var route=audio.getAvailableCommunicationDevices().stream().filter(d->d.getId()==requested&&(bluetooth(d)||d.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)).findFirst().orElseThrow(Lost::new);
    if(!audio.setCommunicationDevice(route))throw new Lost();
    for(int i=0;i<50&&!selected(audio,id);i++)Thread.sleep(100);
    if(!selected(audio,id))throw new Lost();
    failure="블루투스 입력 확인 실패 또는 연결 끊김";
    int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
    rec=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(16000,min*2));
    byte[] frame=new byte[3200];long until=0;
    java.io.ByteArrayOutputStream utterance=new java.io.ByteArrayOutputStream();
    long deadline=SystemClock.elapsedRealtime()+30000;
    while(!stopped){if(!selected(audio,id))throw new Lost();rec.startRecording();for(int i=0;i<30&&!routed(audio,id,rec);i++)Thread.sleep(100);
     if(!routed(audio,id,rec))throw new Lost();
     if(stopped)break;getSystemService(NotificationManager.class).notify(18,notice(route.getProductName()+(!automatic?" · 질문을 말씀하세요":until>0?" · 후속 질문 대기":" · 호출 대기")));
     while(!stopped){if(until>0&&SystemClock.elapsedRealtime()>=until){until=0;if(automatic)state=name+"야 · 호출 대기";}int size=rec.read(frame,0,frame.length,AudioRecord.READ_NON_BLOCKING);if(size<0||!routed(audio,id,rec))throw new Lost();if(size==0){Thread.sleep(25);continue;}
      if(!automatic&&SystemClock.elapsedRealtime()>deadline){state="발화 대기 시간 초과";return;}
      // 호출어 판정과 명령 판정을 같은 결과 문자열로 처리한다.
      if(provider==1){
       if(utterance.size()+size>16000*2*12)utterance.reset();
       utterance.write(frame,0,size);
      }
      if(!decoder.acceptWaveForm(frame,size)){
       if(!new JSONObject(decoder.getPartialResult()).optString("partial").isEmpty())state="음성 인식 중";
       continue;
      }
      state=automatic?(until>SystemClock.elapsedRealtime()?"후속 질문 대기":name+"야 · 호출 대기"):"질문을 말씀하세요";
      byte[] pcm=utterance.toByteArray();utterance.reset();
      String raw=new JSONObject(decoder.getResult()).optString("text").trim();
      if(raw.isEmpty())continue;
      String compact=raw.replace(" ","");boolean called=compact.startsWith(name+"야")||compact.startsWith(name+"아");
      // 호출 후 12초가 지났어도 중지어는 반드시 처리한다.
      if(automatic&&!called&&SystemClock.elapsedRealtime()>=until&&!StopWord.match(raw))continue;
      String q=called?raw.replaceFirst("^"+String.join(" *",name.split(""))+" *[야아] *",""):raw;
      // 로컬에서 이름만 불렀으면 질문 없이 Live로 넘어간다. 중지하면 다시 로컬로 돌아온다.
      if(called&&q.trim().isEmpty()&&liveProvider>=4&&!once){
       try{rec.stop();}catch(Exception ignored){}
       rec.release();rec=null;utterance.reset();decoder.reset();
       provider=liveProvider;state="라이브 연결 중";
       continue outer;
      }
      // "중지·멈춰·그만·취소"는 질문으로 보내지 않고 로컬에서 즉시 끊는다.
      if(StopWord.match(q)){
       cloud.cancel();voice.stop();decoder.reset();utterance.reset();until=0;
       state="음성 중지 · "+name+"야 · 호출 대기";
       continue;
      }
      // Live 모드에서도 "기억해"를 먼저 처리한다.
      if(provider>=4&&!q.isEmpty()){
       String memo=Notebook.command(this,q);
       if(memo!=null){Main.echo(q,memo);rec.stop();decoder.reset();state=memo;say(memo,audio,id);continue;}
      }
      rec.stop();decoder.reset();String reply="네, 말씀하세요.";
      if(stopped)break;
      if(!q.isEmpty()){
       state="질문 처리 중";
       reply=Notebook.command(this,q);
       // 로컬 명령은 자동 대기가 아니어도 처리한다.
       if(reply==null)reply=Commands.handle(this,q);
       if(reply==null)reply=LocalAnswer.of(q);
       if(reply==null&&automatic)try{reply=provider==1?cloud.audio(intent.getStringExtra("model"),key,pcm):cloud.ask(provider,intent.getStringExtra("model"),key,q);}catch(Exception error){reply="연결에 실패했습니다.";}
       if(reply==null)reply="로컬에서 처리할 수 있는 말이 아니에요. 시간·날짜·앱 열기·기억을 말해 보세요.";
       Main.echo(q,reply);
      }
      if(stopped)return;
      if(finishCommand){state="전화 대기 · 호출 종료";return;}
      state="답변 재생 중";say(reply,audio,id);if(once){state="한 번 질문 완료";return;}deadline=SystemClock.elapsedRealtime()+30000;until=SystemClock.elapsedRealtime()+12000;break;
     }
    }
    }catch(Lost lost){
     long now=SystemClock.elapsedRealtime();if(now-lastLoss>20000)losses=0;lastLoss=now;
     failure="장치 전환 실패 · 새로고침 후 다시 시작하세요";
     if(stopped||alternate<0||++losses>3)throw lost;
     if(rec!=null){rec.release();rec=null;}voice.stop();decoder.reset();
     int previous=id;id=alternate;alternate=previous;
     getSystemService(NotificationManager.class).notify(18,notice("예비 장치로 전환 중"));Thread.sleep(600);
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
