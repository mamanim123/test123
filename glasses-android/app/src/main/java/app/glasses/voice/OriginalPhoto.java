package app.glasses.voice;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.InetAddresses;
import android.provider.MediaStore;
import android.util.Base64;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/** Single file session. Never search the phone gallery for the newest picture. */
final class OriginalPhoto {
    private final Context context;
    private final String host;
    private volatile HttpURLConnection active;
    private volatile boolean cancelled;
    private byte[] jpeg;
    private String fingerprint;
    private String name;

    OriginalPhoto(Context context,String ip) throws IOException {
        this.context=context;
        if(!InetAddresses.isNumericAddress(ip) || !InetAddresses.parseNumericAddress(ip).isSiteLocalAddress())
            throw new IOException("안경 IP 확인 실패");
        host="http://"+ip;
    }
    void cancel(){
        cancelled=true;
        HttpURLConnection c=active;
        if(c!=null)new Thread(c::disconnect).start();
    }
    private void check() throws IOException {
        if(cancelled)throw new InterruptedIOException();
    }
    private byte[] read(String path,int max) throws IOException {
        check();
        if(!path.startsWith("/")||path.startsWith("//"))throw new IOException("잘못된 파일 경로");
        HttpURLConnection c=(HttpURLConnection)new URL(host+path).openConnection();
        active=c;
        try {
            check();
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Accept-Encoding","identity");
            if(c.getResponseCode()!=200)throw new IOException("HTTP 응답 오류");
            long expected=c.getContentLengthLong();
            if(expected>max)throw new IOException("파일 크기 초과");
            try(InputStream in=c.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[16384];
                for(int n;(n=in.read(buf))!=-1;){
                    check();
                    if(out.size()+n>max)throw new IOException("파일 크기 초과");
                    out.write(buf,0,n);
                }
                if(expected>=0 && expected!=out.size())throw new IOException("불완전한 응답");
                return out.toByteArray();
            }
        } finally {active=null;c.disconnect();}
    }
    List<String> list(String path) throws IOException {
        return GlassesFrames.parseMediaConfig(new String(read(path,512*1024),StandardCharsets.UTF_8));
    }
    void fetch(String path,String file) throws Exception {
        jpeg=read(path+URLEncoder.encode(file,"UTF-8").replace("+","%20"),12*1024*1024);
        int n=jpeg.length;
        if(n<5 || jpeg[0]!=-1 || jpeg[1]!=(byte)0xd8 || jpeg[2]!=-1 ||
                jpeg[n-2]!=-1 || jpeg[n-1]!=(byte)0xd9)throw new IOException("JPEG 마커 오류");
        BitmapFactory.Options opt=new BitmapFactory.Options();
        opt.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(jpeg,0,n,opt);
        if(opt.outWidth<1 || opt.outHeight<1 || (long)opt.outWidth*opt.outHeight>32000000)
            throw new IOException("사진 크기 오류");
        fingerprint=Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(jpeg),Base64.NO_WRAP);
        if(context.getSharedPreferences("autoPhotos",0).contains(fingerprint))
            throw new IOException("이미 처리한 사진");
        name=file;
        Listen.logEvent("버튼 사진 원본 "+opt.outWidth+"×"+opt.outHeight+" · "+n+"바이트");
    }
    // Decode once with orientation applied. Re-encoding omits EXIF including location.
    String saveAndPrepare() throws IOException {
        check();
        Bitmap image=ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(jpeg)),(decoder,info,source)->{
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            int w=info.getSize().getWidth(),h=info.getSize().getHeight();
            int longest=Math.max(w,h);
            if(longest>2048)decoder.setTargetSize(Math.max(1,w*2048/longest),Math.max(1,h*2048/longest));
        });
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try{
            if(!image.compress(Bitmap.CompressFormat.JPEG,92,bytes))throw new IOException("사진 변환 오류");
            Listen.logEvent("버튼 사진 분석용 "+image.getWidth()+"×"+image.getHeight());
        } finally {image.recycle();}
        check();
        var values=new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
        values.put(MediaStore.MediaColumns.MIME_TYPE,"image/jpeg");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,"Pictures/MaMa-AI");
        values.put(MediaStore.MediaColumns.IS_PENDING,1);
        var resolver=context.getContentResolver();
        var item=resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
        if(item==null)throw new IOException("갤러리 저장 실패");
        boolean saved=false;
        try{
            try(OutputStream out=resolver.openOutputStream(item)){
                if(out==null)throw new IOException("저장 실패");
                out.write(jpeg);
            }
            check();
            values.clear();
            values.put(MediaStore.MediaColumns.IS_PENDING,0);
            if(resolver.update(item,values,null,null)!=1)throw new IOException("저장 완료 실패");
            saved=true;
            context.getSharedPreferences("autoPhotos",0).edit().putBoolean(fingerprint,true).apply();
            Listen.logEvent("버튼 사진 원본 갤러리 저장 완료");
        } finally {if(!saved)resolver.delete(item,null,null);}
        jpeg=null;
        return Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
    }
}
