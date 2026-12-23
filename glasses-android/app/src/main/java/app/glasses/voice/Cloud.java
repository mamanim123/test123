package app.glasses.voice;
import org.json.*;
import javax.net.ssl.HttpsURLConnection;
import java.net.URL;
import java.io.*;
import java.nio.charset.StandardCharsets;
final class Cloud {
 static final String[] names={"로컬 호출 시험","Gemini","GPT","뮤즈","Gemini Live","GPT Realtime"};
 volatile HttpsURLConnection active;
 static volatile String lastDetail="";
 void cancel(){var c=active;if(c!=null)c.disconnect();}
 String ask(int provider,String model,String key,String q)throws Exception{
  return ask(provider,model,key,q,null);
 }
 String ask(int provider,String model,String key,String q,String jpeg)throws Exception{
  return ask(provider,model,key,q,jpeg,null);
 }
 String audio(String model,String key,byte[] pcm)throws Exception{
  java.nio.ByteBuffer wav=java.nio.ByteBuffer.allocate(44+pcm.length).order(java.nio.ByteOrder.LITTLE_ENDIAN);
  wav.putInt(0x46464952).putInt(pcm.length+36).putInt(0x45564157).putInt(0x20746d66).putInt(16)
     .putShort((short)1).putShort((short)1).putInt(16000).putInt(32000).putShort((short)2).putShort((short)16)
     .putInt(0x61746164).putInt(pcm.length).put(pcm);
  return ask(1,model,key,"호출 이름은 제외하고 질문에 한국어로 짧게 답하세요. 답변만 작성하세요.",null,
    android.util.Base64.encodeToString(wav.array(),android.util.Base64.NO_WRAP));
 }
 private String ask(int provider,String model,String key,String q,String jpeg,String audio)throws Exception{
  if(provider==0)return "로컬에서 처리할 수 없는 명령입니다.";
  if(provider<1||provider>3)throw new IOException();
  boolean g=provider==1;
  var c=(HttpsURLConnection)new URL(g?"https://generativelanguage.googleapis.com/v1beta/models/"+model+":generateContent":provider==3?"https://api.meta.ai/v1/chat/completions":"https://api.openai.com/v1/responses").openConnection();active=c;
  try{
   c.setConnectTimeout(8000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(false);c.setDoOutput(true);c.setRequestMethod("POST");c.setRequestProperty("Content-Type","application/json");
   long tConnect=System.currentTimeMillis();
   c.setRequestProperty(g?"x-goog-api-key":"Authorization",g?key:"Bearer "+key);
   JSONObject body=new JSONObject();
   if(g){var part=new JSONObject().put("text",q);var parts=new JSONArray().put(part);
    if(audio!=null)parts.put(new JSONObject().put("inlineData",new JSONObject().put("mimeType","audio/wav").put("data",audio)));
    if(jpeg!=null){
     parts.put(new JSONObject().put("inlineData",new JSONObject().put("mimeType","image/jpeg").put("data",jpeg)));
    }
    // 사진 분석 시간이 매번 달라지지 않도록 출력 길이를 고정하고 사고(thinking)를 끈다.
    // thinkingBudget 이 없으면 같은 사진도 10초~30초로 튄다. 출력 상한이 없으면 답이 길어질 때 느려진다.
    JSONObject gen=new JSONObject().put("temperature",0);
    boolean caps=model.contains("2.5-flash")||model.contains("3-flash")||model.contains("2.0-flash")||model.contains("thinking");
    if(jpeg!=null||caps)gen.put("maxOutputTokens",jpeg!=null?1024:700);
    if(caps)gen.put("thinkingConfig",new JSONObject().put("thinkingBudget",0));
    body.put("generationConfig",gen);
    var content=new JSONObject().put("parts",parts);body.put("contents",new JSONArray().put(content));}
   else if(provider==3){
    body.put("model",model).put("messages",new JSONArray().put(new JSONObject().put("role","user").put("content",q)));
   }else {
    Object input=q;
    if(jpeg!=null){
     var parts=new JSONArray().put(new JSONObject().put("type","input_text").put("text",q))
      .put(new JSONObject().put("type","input_image").put("image_url","data:image/jpeg;base64,"+jpeg));
     input=new JSONArray().put(new JSONObject().put("role","user").put("content",parts));
    }
    body.put("model",model).put("input",input).put("store",false);
   }
   try(var out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
   int code=c.getResponseCode();
   if(code!=200){
    String detail="";
    try(var es=c.getErrorStream()){if(es!=null){StringBuilder e=new StringBuilder();try(var r=new BufferedReader(new InputStreamReader(es,StandardCharsets.UTF_8))){String l;while((l=r.readLine())!=null&&e.length()<1200)e.append(l);}detail=e.toString();}}catch(Exception ignored){}
    lastDetail=detail;
    android.util.Log.w("PhoneSetup","연결 오류 "+code+" · "+detail);
    return "연결 오류 "+code;
   }
   StringBuilder b=new StringBuilder();try(var in=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){String line;while((line=in.readLine())!=null)b.append(line);}
   android.util.Log.i("LiveTools","vision http "+(System.currentTimeMillis()-tConnect)+"ms · "+(jpeg==null?0:jpeg.length()/1024)+"KB · "+b.length()+"B");
   if(provider==3)return new JSONObject(b.toString()).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
   var rows=new JSONObject(b.toString()).getJSONArray(g?"candidates":"output");
   for(int i=0;i<rows.length();i++){var item=rows.getJSONObject(i);var parts=g?item.getJSONObject("content").optJSONArray("parts"):item.optJSONArray("content");if(parts==null)continue;
    for(int j=0;j<parts.length();j++){var part=parts.getJSONObject(j);if(!part.optBoolean("thought")&&part.has("text"))return part.getString("text");}}
   return "텍스트 응답이 없어요.";
  }finally{c.disconnect();active=null;}
 }
}
