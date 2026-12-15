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
        System.out.println("AudioChoice OK");
    }
}
