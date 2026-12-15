package app.glasses.voice;

import android.media.*;
import android.os.SystemClock;
import android.util.Base64;
import java.util.concurrent.*;
import okhttp3.*;
import okio.ByteString;
import org.json.*;

/** 개인 테스트용. 키는 실행 중에만 보유하고, 연결이 끝나면 자동 재접속하지 않는다. */
final class Realtime extends WebSocketListener {
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false).pingInterval(15,TimeUnit.SECONDS).build();
    private final boolean gpt;
    private final String model;
    private final BlockingQueue<byte[]> output = new ArrayBlockingQueue<>(80);
    private volatile boolean ready, done, interrupt;
    private volatile String result = "대화 종료";
    private volatile long activity;
    private volatile WebSocket socket;
    static volatile java.lang.ref.WeakReference<Main> visible=new java.lang.ref.WeakReference<>(null);
    private static final ConcurrentMap<String,CompletableFuture<String>> photos=new ConcurrentHashMap<>();
    private boolean camera;
    private final StringBuilder heard=new StringBuilder(),said=new StringBuilder();

    static void frame(String token,String data){
        var request=photos.remove(token);
        if(request!=null)request.complete(data.length()<3000000?data:"");
    }
    private void takePhoto(WebSocket ws,JSONObject call)throws Exception {
        JSONArray responses=new JSONArray();
        JSONArray functions=call.getJSONArray("functionCalls");
        for(int i=0;i<functions.length();i++){
            JSONObject function=functions.getJSONObject(i);
            String name=function.getString("name");
            String jpeg="";
            Main screen=visible.get();
            if(camera&&!done&&screen!=null&&name.equals("take_photo")){
                String token=java.util.UUID.randomUUID().toString();
                CompletableFuture<String> future=new CompletableFuture<>();
                photos.put(token,future);
                try{
                    screen.runOnUiThread(()->{if(!done&&visible.get()==screen)screen.capture(token);});
                    jpeg=future.get(8,TimeUnit.SECONDS);
                }catch(TimeoutException ignored){}finally{photos.remove(token);}
            }
            if(done)return;
            boolean sent=!jpeg.isEmpty()&&screen!=null&&screen==visible.get()&&
                ws.send(obj("realtimeInput",obj("video",obj("mimeType","image/jpeg","data",jpeg))).toString());
            // 사진을 보낸 직후 toolResponse를 보내면 서버가 사진을 처리하기 전에 답을 만들어
            // "아무것도 보이지 않는다"고 답한다. PC 경로(live-talk.js)와 같이 잠시 기다린다.
            if(sent)Thread.sleep(1200);
            if(done)return;
            JSONObject result=sent?obj("result","방금 전송한 사진만 보고 답하세요."):obj("error","사진을 받지 못했습니다. 화면과 권한을 확인하세요.");
            responses.put(obj("id",function.opt("id"),"name",name,"response",result));
        }
        ws.send(obj("toolResponse",obj("functionResponses",responses)).toString());
    }

    Realtime(boolean gpt, String model) {
        this.gpt = gpt;
        this.model = model;
    }

    private static JSONObject obj(Object... fields) throws JSONException {
        JSONObject o = new JSONObject();
        for (int i=0; i<fields.length; i+=2) o.put((String)fields[i], fields[i+1]);
        return o;
    }

    @Override public void onOpen(WebSocket ws, Response response) {
        try {
            String prompt = "한국어로 간결하게 답하세요. 눈앞에 있는 것을 물으면 take_photo를 호출해 사진을 받은 뒤 답하세요. 사진이 없으면 없다고 말하세요.";
            JSONObject setup = gpt
                ? obj("type","session.update","session",obj("type","realtime","instructions",prompt,
                    "output_modalities",new JSONArray().put("audio")))
                : obj("setup",obj("model","models/"+model,
                    "generationConfig",obj("responseModalities",new JSONArray().put("AUDIO")),
                    "outputAudioTranscription",new JSONObject(),"inputAudioTranscription",new JSONObject(),
                    "systemInstruction",obj("parts",new JSONArray().put(obj("text",prompt)))));
            if(camera&&!gpt){
                JSONObject config=setup.getJSONObject("setup");
                config.put("systemInstruction",obj("parts",new JSONArray().put(obj("text","한국어로 답하세요. 눈앞에 있는 것을 물으면 take_photo를 호출하고 사진이 도착한 뒤에만 설명하세요. 사진이 없으면 없다고 말하세요."))));
                JSONObject tool=obj("name","take_photo","description","현재 눈앞의 장면을 한 장 촬영합니다.");
                config.put("tools",new JSONArray().put(obj("functionDeclarations",new JSONArray().put(tool))));
            }
            ws.send(setup.toString());
        } catch (JSONException e) { fail("초기화 실패"); }
    }

    private void fail(String message) { result=message; done=true; }
    void stop() { done=true; WebSocket ws=socket; if(ws!=null) ws.cancel(); }
    @Override public void onFailure(WebSocket ws, Throwable error, Response response) {
        if(!done) fail("연결 실패 · 네트워크, 모델 및 키 확인"+(response==null?"":" ("+response.code()+")"));
    }
    @Override public void onClosing(WebSocket ws,int code,String reason) {
        if(!done) fail("서버 연결 종료 ("+code+")");
        ws.close(1000,null);
    }
    @Override public void onMessage(WebSocket ws, ByteString data) { onMessage(ws,data.utf8()); }
    @Override public void onMessage(WebSocket ws,String text) {
        if(done)return;
        try {
            JSONObject event=new JSONObject(text);
            String type=event.optString("type");
            if(event.has("error")||type.equals("error")) { fail("API 오류 · 모델, 키와 할당량 확인"); return; }
            android.util.Log.i("LiveText","이벤트: "+type);
            if(event.has("setupComplete")||type.equals("session.updated")) ready=true;
            if(event.has("toolCall"))takePhoto(ws,event.getJSONObject("toolCall"));
            JSONObject content=event.optJSONObject("serverContent");
            if(type.equals("input_audio_buffer.speech_started")||content!=null&&content.optBoolean("interrupted")){
                output.clear(); interrupt=true; heard.setLength(0); said.setLength(0);
            }
            // 서버가 돌려주는 전사문을 대화 화면에 남긴다.
            if(content!=null){
                JSONObject in=content.optJSONObject("inputTranscription");
                if(in!=null&&in.has("text")){heard.append(in.optString("text"));android.util.Log.i("LiveText","내말: "+heard);
                    // said를 빈 값으로 보내면 live-talk이 누적된 AI 답변을 지운다. 지금까지의 답변을 같이 보낸다.
                    Main.echo(heard.toString(),said.toString());}
                JSONObject out=content.optJSONObject("outputTranscription");
                if(out!=null&&out.has("text")){said.append(out.optString("text"));android.util.Log.i("LiveText","AI말: "+said);Main.echo(heard.toString(),said.toString());}
                if(content.optBoolean("turnComplete")){heard.setLength(0);said.setLength(0);}
            }
            if(type.equals("response.output_audio.delta")) audio(event.getString("delta"));
            if(content==null)return;
            JSONObject turn=content.optJSONObject("modelTurn");
            if(turn==null)return;
            JSONArray parts=turn.getJSONArray("parts");
            for(int i=0;i<parts.length();i++){
                JSONObject part=parts.getJSONObject(i).optJSONObject("inlineData");
                if(part!=null&&part.optString("mimeType").startsWith("audio/")) audio(part.getString("data"));
            }
        } catch(Exception e) { fail("음성 응답 해석 실패"); }
    }
    private void audio(String data) {
        activity=SystemClock.elapsedRealtime();
        if(!output.offer(Base64.decode(data,Base64.DEFAULT))) fail("오디오 재생 지연");
    }

    private Request request(String key){
        Request.Builder req=new Request.Builder();
        if(gpt) req.url("wss://api.openai.com/v1/realtime?model="+model).header("Authorization","Bearer "+key);
        else req.url("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent")
                .header("x-goog-api-key",key);
        return req.build();
    }

    String test(String key) throws InterruptedException {
        try{
            socket=CLIENT.newWebSocket(request(key),this);
            long end=SystemClock.elapsedRealtime()+15000;
            while(!ready&&!done&&SystemClock.elapsedRealtime()<end)Thread.sleep(50);
            if(done)return result;
            return ready?"실시간 세션 연결 성공":"서버 준비 시간 초과";
        }finally{stop();}
    }

    String run(Listen service, AudioManager manager, int id, AudioRecord mic, String key, boolean enableCamera,String question) throws Exception {
        camera=enableCamera;
        AudioTrack speaker=new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(Math.max(9600,AudioTrack.getMinBufferSize(24000,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT))).build();
        try {
            long start=SystemClock.elapsedRealtime();
            socket=CLIENT.newWebSocket(request(key),this);
            while(!ready&&!done&&!service.stopped) {
                if(SystemClock.elapsedRealtime()-start>15000) return "서버 준비 시간 초과";
                Thread.sleep(30);
            }
            if(done||service.stopped)return result;
            if(!question.isEmpty()){
                if(gpt){
                    socket.send(obj("type","conversation.item.create","item",obj("type","message","role","user","content",new JSONArray().put(obj("type","input_text","text",question)))).toString());
                    socket.send(obj("type","response.create").toString());
                }else socket.send(obj("realtimeInput",obj("text",question)).toString());
            }
            mic.startRecording();
            for(int i=0;i<30&&!service.routed(manager,id,mic);i++) Thread.sleep(100);
            speaker.play();
            service.getSystemService(android.app.NotificationManager.class).notify(18,
                service.notice((gpt?"GPT Realtime":"Gemini Live")+" · 음성 전송 중"));
            activity=SystemClock.elapsedRealtime();
            byte[] frame=new byte[gpt?4800:3200], playing=null;
            Listen.streaming=true;
            long heard=0,spoken=0;
            int offset=0;
            while(!done&&!service.stopped){
                if(!service.routed(manager,id,mic)) return "선택한 장치 연결 끊김";
                long now=SystemClock.elapsedRealtime();
                if(now-start>=300000||now-activity>=20000) return "대화 시간 종료";
                if(interrupt){interrupt=false;playing=null;speaker.pause();speaker.flush();speaker.play();}
                if(playing==null){playing=output.poll();offset=0;}
                if(playing!=null){
                    int count=speaker.write(playing,offset,playing.length-offset,AudioTrack.WRITE_NON_BLOCKING);
                    if(count<0)return "재생 오류";
                    if(count>0)spoken=now;
                    offset+=count;
                    if(offset==playing.length)playing=null;
                }
                int size=mic.read(frame,0,frame.length,AudioRecord.READ_NON_BLOCKING);
                if(size<0)return "녹음 오류";
                if(size>0){
                    for(int i=1;i<size;i+=2)if(Math.abs((frame[i]<<8)|(frame[i-1]&255))>1400){heard=activity=now;break;}
                    String data=Base64.encodeToString(frame,0,size,Base64.NO_WRAP);
                    JSONObject packet=gpt?obj("type","input_audio_buffer.append","audio",data)
                        :obj("realtimeInput",obj("audio",obj("mimeType","audio/pcm;rate=16000","data",data)));
                    if(socket.queueSize()>256000||!socket.send(packet.toString())) return "전송 지연";
                }
                Listen.state=now-spoken<350?"대화 중 · 답변 재생 중":now-heard<650?"대화 중 · 음성 입력 중":"대화 중 · 듣는 중";
                Thread.sleep(20);
            }
            return result;
        } finally { Listen.streaming=false;stop();speaker.release(); }
    }
}
