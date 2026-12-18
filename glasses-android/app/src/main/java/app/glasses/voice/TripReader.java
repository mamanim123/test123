package app.glasses.voice;
import android.app.*;
import android.os.*;
import android.content.*;
import android.widget.*;
import android.speech.RecognizerIntent;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

public class TripReader extends Activity {
 EditText text,lang; TextView result; boolean reverse; Button direction;
 int generation;
 void add(LinearLayout root,String name,Runnable action){Button b=new Button(this);b.setText(name);root.addView(b);b.setOnClickListener(v->{try{action.run();}catch(Exception e){result.setText("지원 앱과 권한을 확인하세요.");}});}
 public void onCreate(Bundle state){super.onCreate(state);
  ScrollView scroll=new ScrollView(this);LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(32,96,32,96);scroll.addView(root);setContentView(scroll);
  lang=new EditText(this);lang.setHint("상대 언어 코드 en, ja, ru 등");lang.setText("en");root.addView(lang);
  text=new EditText(this);text.setHint("원문 입력 또는 사진에서 읽기");root.addView(text);
  result=new TextView(this);result.setTextSize(19);result.setTextIsSelectable(true);result.setText("첫 번역 시 언어 모델 다운로드 필요 · 이후 기기 내 번역");root.addView(result);
  add(root,"휴대폰 사진 OCR · 한글 / 라틴 문자",()->{if(checkSelfPermission(android.Manifest.permission.CAMERA)!=0)requestPermissions(new String[]{android.Manifest.permission.CAMERA},1);else camera();});
  add(root,"앨범 OCR · 한글 / 라틴 문자",()->startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"),2));
  add(root,"외국어 → 한국어",()->translate(false));add(root,"한국어 → 외국어",()->translate(true));
  add(root,"상대방 말 듣고 번역",()->listen(false));add(root,"내 말 듣고 번역",()->listen(true));
  add(root,"닫기",this::finish);
 }
 void camera(){startActivityForResult(new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE),1);}
 public void onRequestPermissionsResult(int code,String[] p,int[] r){super.onRequestPermissionsResult(code,p,r);if(r.length>0&&r[0]==0)try{camera();}catch(Exception e){result.setText("촬영 불가");}}
 void listen(boolean rev){startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,rev?"ko-KR":lang.getText().toString().trim()).putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true),rev?4:3);}
 protected void onActivityResult(int code,int status,Intent data){super.onActivityResult(code,status,data);if(status!=RESULT_OK||data==null)return;
  try{if(code==3||code==4){text.setText(data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).get(0));translate(code==4);return;}
   InputImage image=code==1?InputImage.fromBitmap((android.graphics.Bitmap)data.getExtras().get("data"),0):InputImage.fromFilePath(this,data.getData());
   TextRecognizer reader=TextRecognition.getClient(new KoreanTextRecognizerOptions.Builder().build());int id=++generation;result.setText("인식 중…");
   reader.process(image).addOnCompleteListener(t->{reader.close();if(id!=generation||isDestroyed())return;String s=t.isSuccessful()?t.getResult().getText():"";text.setText(s);result.setText(s.isEmpty()?"인식 실패 · 선명한 앨범 사진으로 시도하세요.":"원문 확인 후 번역 방향을 선택하세요.");});
  }catch(Exception e){result.setText("입력을 확인하세요.");}
 }
 void translate(boolean rev){int id=++generation;String other=TranslateLanguage.fromLanguageTag(lang.getText().toString().trim()),src=text.getText().toString().trim();
  if(src.isEmpty()||other==null||other.equals("ko")){result.setText("외국어 코드와 원문을 확인하세요.");return;}
  Translator tr=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(rev?"ko":other).setTargetLanguage(rev?other:"ko").build());result.setText("언어 모델 준비 중…");
  tr.downloadModelIfNeeded().onSuccessTask(v->tr.translate(src)).addOnCompleteListener(t->{tr.close();if(id==generation&&!isDestroyed())result.setText(t.isSuccessful()?t.getResult():"번역 실패 · 언어 모델과 연결을 확인하세요.");});
 }
}
