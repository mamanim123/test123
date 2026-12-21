package app.glasses.voice;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Vosk 전사 결과와 이름 신뢰도를 앱의 실제 호출어 분기에 넣는다. */
public class WakeReplay {
    public static void main(String[] args) throws IOException {
        if(args.length==0){
            System.out.print(StopWord.grammar());
            return;
        }
        int hits=0,misses=0,falseCalls=0,quiet=0;
        try(var in=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8))){
            for(String row;(row=in.readLine())!=null;){
                String[] fields=row.split("\\t",-1);
                int phrase=Integer.parseInt(fields[0]);
                String raw=fields[1], compact=raw.replace(" ","");
                String question=StopWord.wakeQuestion(raw,"마마");
                boolean local=StopWord.calledLocal(compact,"비서");
                boolean accepted=(question!=null||local)&&new StopWord.WakeGate().accept(
                    local?"비서":"마마",Double.parseDouble(fields[2]),Double.parseDouble(fields[3]),1000);
                if(phrase>=8&&phrase<=15){
                    if(accepted)falseCalls++;else quiet++;
                }else if(accepted&&local==(phrase==5||phrase==6))hits++;
                else misses++;
            }
        }
        System.out.printf("hits=%d misses=%d falseCalls=%d quiet=%d%n",hits,misses,falseCalls,quiet);
        if(hits+misses!=40||quiet+falseCalls!=32||hits<37||falseCalls!=0)throw new AssertionError();
    }
}
