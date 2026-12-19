package app.glasses.voice;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.util.Base64;
import android.widget.*;
import java.io.ByteArrayOutputStream;

/** 시스템 선택기에서 선택한 한 장만 전송. 원본 위치 등 EXIF 정보는 제외한다. */
final class PhotoQuestion {
    static void choose(Main m){
        String[] labels={"폰 카메라 열기","사물 설명","글자 읽기","제품과 부품 표기","식재료로 요리","설명서 번역","조립 과정 기록","원본 사진 정보 · 전송 없음"};
        boolean glasses=Main.glassesSelected(m);
        if(glasses)labels[0]="안경으로 촬영해 설명 듣기";
        new AlertDialog.Builder(m).setTitle("촬영하거나 저장된 사진 선택").setItems(labels,(d,i)->{
            if(i==0){
                if(!glasses){Commands.open(m,Commands.camera());return;}
                new AlertDialog.Builder(m).setMessage("안경으로 한 장 촬영해 갤러리에 저장하고 선택한 AI에 전송합니다.")
                    .setNegativeButton("취소",null).setPositiveButton("촬영 및 전송",(dialog,which)->{
                        m.status.setText("안경으로 촬영 중…");
                        HeyCyanSdk.takeSelected().whenComplete((jpeg,error)->m.runOnUiThread(()->{
                            if(m.isDestroyed())return;
                            if(error!=null)m.status.setText(error.getMessage());
                            else ask(m,"사진에 보이는 내용을 한국어로 설명하세요.",jpeg,System.nanoTime());
                        }));
                    }).show();
                return;
            }
            m.photoPrompt=labels[i]+" 요청입니다. 보이는 내용만 한국어로 설명하고 판독하지 못한 정보나 추정은 따로 표시하세요.";
            try{m.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),i==7?52:51);}
            catch(Exception e){m.status.setText("사진 선택기를 열 수 없습니다.");}
        }).show();
    }
    static void inspect(Main m,Uri uri){
        new Thread(()->{
            StringBuilder report=new StringBuilder();
            try(var file=m.getContentResolver().openFileDescriptor(uri,"r")){
                BitmapFactory.Options info=new BitmapFactory.Options();
                info.inJustDecodeBounds=true;
                BitmapFactory.decodeFileDescriptor(file.getFileDescriptor(),null,info);
                if(info.outWidth<=0)throw new java.io.IOException();
                report.append("파일 픽셀 ").append(info.outWidth).append(" × ").append(info.outHeight)
                    .append("\n형식 ").append(info.outMimeType);
                if(file.getStatSize()>=0)report.append("\n크기 ").append(file.getStatSize()).append(" bytes");
                try(var stream=m.getContentResolver().openInputStream(uri)){
                    var exif=new android.media.ExifInterface(stream);
                    for(String tag:new String[]{"Make","Model","Software","FocalLength","ExposureTime","ISOSpeedRatings"}){
                        String value=exif.getAttribute(tag);
                        if(value!=null)report.append("\nEXIF ").append(tag).append(" · ").append(value);
                    }
                }catch(Exception ignored){}
                report.append("\n파일 기록만으로 센서 모델이나 보간 여부를 확정할 수 없습니다.");
            }catch(Exception e){report.append("사진 정보를 읽을 수 없습니다.");}
            m.runOnUiThread(()->{
                if(!m.isDestroyed()&&!m.isFinishing())new AlertDialog.Builder(m)
                    .setTitle("원본 사진 정보").setMessage(report.toString()).setNegativeButton("닫기",null)
                    .setPositiveButton("내 기억에 저장",(d,w)->Toast.makeText(m,Notebook.save(m,report.toString()),Toast.LENGTH_SHORT).show()).show();
            });
        }).start();
    }
    static void writing(Main m){
        String[] modes={"한국어 번역","회의록 요약 · 결정과 할 일","작업 보고서 작성","메시지 초안 작성"};
        new AlertDialog.Builder(m).setTitle("글로 요청하기").setItems(modes,(d,i)->{
            var input=new EditText(m);input.setHint("원문이나 메모를 입력하세요.");input.setSaveEnabled(false);
            new AlertDialog.Builder(m).setTitle(modes[i]).setView(input).setNegativeButton("취소",null)
                .setPositiveButton("다음",(a,b)->{
                    if(!input.getText().toString().trim().isEmpty())confirm(m,modes[i]+"\n"+input.getText(),null);
                }).show();
        }).show();
    }
    /** 이미 찍어 둔 사진(base64 JPEG)을 질문과 함께 보낸다. 결과는 대화 화면(Phone.answer)으로 돌려준다. */
    static void ask(Main m,String prompt,String base64){
        ask(m,prompt,base64,0);
    }
    private static void ask(Main m,String prompt,String base64,long turnId){
        if(prompt==null||base64==null||base64.isEmpty())return;
        int id=m.provider;String model=m.model,key=m.key;
        if((id!=1&&id!=2)||!model.matches("[a-zA-Z0-9._-]+")||key.isEmpty()){
            m.answer("설정에서 일반 Gemini 또는 GPT를 연결하세요.");return;
        }
        if(turnId!=0)Main.liveText(turnId,"안경 사진 설명","",false,"data:image/jpeg;base64,"+base64);
        m.status.setText(turnId==0?"사진 번역 중…":"안경 사진 분석 중…");
        new Thread(()->{
            String answer;
            try{answer=m.photoClient.ask(id,model,key,prompt,base64);}
            catch(Exception e){answer="요청 실패 · 사진 형식, 키와 모델을 확인하세요.";}
            m.runOnUiThread(()->{if(!m.isDestroyed()&&!m.isFinishing())m.status.setText("요청 종료");});
            if(turnId!=0)Main.liveText(turnId,"안경 사진 설명",answer,true);
            else m.answer(answer);
            // 사진 번역 결과는 소리로도 읽어 준다. 실패 문구는 읽지 않는다.
            if(answer!=null&&!answer.startsWith("요청 실패"))m.speak(answer);
        }).start();
    }
    static void confirm(Main m,String prompt,Uri uri){
        if(prompt==null)return;
        int id=m.provider;
        String model=m.model;
        String key=m.key;
        if((id!=1&&id!=2)||!model.matches("[a-zA-Z0-9._-]+")||key.isEmpty()){
            new AlertDialog.Builder(m).setMessage("설정에서 일반 Gemini 또는 GPT를 고르고 이미지나 글을 지원하는 모델 ID와 키를 입력한 뒤 다시 선택하세요.").setPositiveButton("확인",null).show();
            return;
        }
        new AlertDialog.Builder(m).setTitle(Cloud.names[id]+" · "+model)
            .setMessage((uri==null?"입력한 글":"선택한 사진 한 장과 질문")+"을 전송합니다. 요금이 발생할 수 있습니다.")
            .setNegativeButton("취소",null).setPositiveButton("전송",(d,i)->{
                m.status.setText("답변을 기다리는 중…");
                new Thread(()->{
                    String answer;
                    try{
                        String image=null;
                        if(uri!=null){
                            Bitmap bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(m.getContentResolver(),uri),(decoder,info,source)->{
                                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                                double scale=Math.min(1,1536.0/Math.max(w,h));
                                decoder.setTargetSize(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)));
                            });
                            var out=new ByteArrayOutputStream();
                            bitmap.compress(Bitmap.CompressFormat.JPEG,85,out);bitmap.recycle();
                            image=Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);
                        }
                        answer=m.photoClient.ask(id,model,key,prompt,image);
                    }catch(Exception e){answer="요청 실패 · 사진 형식, 키와 모델을 확인하세요.";}
                    String message=answer;
                    if(message!=null&&!message.startsWith("요청 실패"))m.speak(message);
                    m.runOnUiThread(()->{
                        if(m.isDestroyed()||m.isFinishing())return;
                        m.status.setText("요청 종료");
                        new AlertDialog.Builder(m).setTitle("결과").setMessage(message).setNegativeButton("닫기",null)
                            .setPositiveButton("내 기억에 저장",(a,b)->Toast.makeText(m,Notebook.save(m,message),Toast.LENGTH_SHORT).show()).show();
                    });
                }).start();
            }).show();
    }
}
