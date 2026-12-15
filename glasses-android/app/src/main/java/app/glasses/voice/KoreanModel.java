package app.glasses.voice;

import android.content.Context;
import java.io.*;
import java.util.Properties;
import java.util.zip.*;
import org.vosk.Model;

final class KoreanModel {
    private static final String ARCHIVE="vosk-model-small-ko-0.22.zip";
    private static String verifiedPath;

    private static boolean valid(File root,Properties files,boolean checksum)throws IOException{
        if(files.isEmpty())return false;
        byte[] buffer=new byte[65536];
        for(String name:files.stringPropertyNames()){
            File file=new File(root,name);
            String[] expected=files.getProperty(name).split(",");
            if(!file.isFile()||file.length()!=Long.parseLong(expected[0]))return false;
            if(!checksum)continue;
            CRC32 crc=new CRC32();
            try(InputStream in=new FileInputStream(file)){
                for(int n;(n=in.read(buffer))!=-1;){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    crc.update(buffer,0,n);
                }
            }
            if(crc.getValue()!=Long.parseLong(expected[1]))return false;
        }
        return true;
    }

    private static void extract(Context c,File root,Properties files)throws IOException{
        try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(c.getAssets().open(ARCHIVE)))){
            byte[] buffer=new byte[65536];
            for(ZipEntry entry;(entry=zip.getNextEntry())!=null;){
                if(entry.isDirectory())continue;
                String path=entry.getName();
                String name=path.substring(path.indexOf('/')+1);
                if(!files.containsKey(name))continue;
                File out=new File(root,name);
                if(!out.getCanonicalPath().startsWith(root.getCanonicalPath()+File.separator))throw new IOException();
                File dir=out.getParentFile();
                if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
                try(FileOutputStream stream=new FileOutputStream(out)){
                    for(int n;(n=zip.read(buffer))!=-1;){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                        stream.write(buffer,0,n);
                    }
                }
            }
        }
    }

    static synchronized Model open(Context c)throws IOException{
        Properties files=new Properties();
        try(InputStream input=c.getAssets().open("ko-files.properties")){files.load(input);}
        File root=new File(c.getNoBackupFilesDir(),"ko-0.22");
        if(!valid(root,files,!root.getPath().equals(verifiedPath))){
            verifiedPath=null;
            File storage=c.getExternalFilesDir(null);
            if(storage!=null){
                File external=new File(storage,"ko");
                try{
                    if(valid(external,files,true))return new Model(external.getPath());
                }catch(InterruptedIOException e){throw e;}
                catch(IOException|SecurityException ignored){} // Fall back to the bundled copy.
            }
            Listen.state="한국어 모델 복원 중 · 첫 실행에는 시간이 걸립니다";
            extract(c,root,files);
            if(!valid(root,files,true))throw new ZipException("model checksum");
        }
        verifiedPath=root.getPath();
        Listen.state="한국어 모델 불러오는 중";
        try{return new Model(verifiedPath);}
        catch(IOException e){verifiedPath=null;throw e;}
    }
}
