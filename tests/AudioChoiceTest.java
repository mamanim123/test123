package app.glasses.voice;
import java.util.List;
public class AudioChoiceTest {
    public static void main(String[] args){
        if(AudioChoice.select(List.of(),4,-1,-1,-1)!=4)throw new AssertionError();
        if(AudioChoice.select(List.of(12),4,-1,4,4)!=12)throw new AssertionError();
        if(AudioChoice.select(List.of(12,15),4,-1,15,12)!=15)throw new AssertionError();
        if(AudioChoice.select(List.of(12),4,4,12,12)!=4)throw new AssertionError();
        if(AudioChoice.select(List.of(19),4,12,19,12)!=19)throw new AssertionError();
        if(AudioChoice.select(List.of(),-1,-1,-1,19)!=-1)throw new AssertionError();
        // Primary 12, backup 15, built-in speaker 4. Reconnection assigns new IDs.
        if(AudioChoice.recover(List.of(15),4,-1,15,12,false,false)!=15)throw new AssertionError();
        if(AudioChoice.recover(List.of(),4,-1,-1,15,false,false)!=4)throw new AssertionError();
        if(AudioChoice.recover(List.of(51),4,-1,51,4,true,false)!=51)throw new AssertionError();
        if(AudioChoice.recover(List.of(51,42),4,42,51,51,true,false)!=42)throw new AssertionError();
        if(AudioChoice.recover(List.of(51),4,-1,-1,4,true,true)!=4)throw new AssertionError();
        if(AudioChoice.recover(List.of(63),4,-1,-1,4,true,false)!=63)throw new AssertionError();
        if(AudioChoice.recover(List.of(63,51),4,-1,-1,51,true,false)!=51)throw new AssertionError();
        if(AudioChoice.recover(List.of(),-1,-1,-1,51,false,false)!=-1)throw new AssertionError();
        AudioChoice.Stable timer=new AudioChoice.Stable();
        if(timer.observe(42,4,0)!=-1||timer.observe(4,4,800)!=-1||
           timer.observe(42,4,1500)!=-1||timer.observe(42,4,2300)!=-1||
           timer.observe(42,4,3000)!=42)throw new AssertionError();
        System.out.println("AudioChoice OK");
    }
}
