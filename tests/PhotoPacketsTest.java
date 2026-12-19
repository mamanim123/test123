package app.glasses.voice;

import java.util.Arrays;

public class PhotoPacketsTest {
    public static void main(String[] args)throws Exception{
        PhotoPackets p=new PhotoPackets(77);
        byte[] a=p.packet(1,new byte[]{0,2,0,0,0,-1,-40,77});
        byte[] b=p.packet(1,new byte[]{0,2,0,1,0,1,-1,-39});
        p.feed(Arrays.copyOf(a,a.length-1),f->{throw new AssertionError();});
        p.feed(new byte[]{77},f->{assert p.append(f)==null;});
        assert p.nextPage()==1;
        p.feed(b,f->{assert Arrays.equals(p.append(f),new byte[]{-1,-40,77,1,-1,-39});});
        assert p.nextPage()==2;
        try{p.append(b);throw new AssertionError();}catch(Exception expected){}
        a[6]^=1;
        try{p.feed(a,f->{});throw new AssertionError();}catch(Exception expected){}
        byte[] partial=p.packet(1,new byte[]{0,1,0,0,0,-1,-40,1,2});
        try{new PhotoPackets(77).append(partial);throw new AssertionError();}catch(Exception expected){}
        System.out.println("PhotoPackets OK");
    }
}
