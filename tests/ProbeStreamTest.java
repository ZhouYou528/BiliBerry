package app.biliberry;

import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Random;
import javax.microedition.media.protocol.SourceStream;

/** Desktop test of the exact fixture loader and read/seek implementation shipped in the COD. */
public final class ProbeStreamTest {
    private static int checks;
    private static void ok(boolean condition) {
        checks++;
        if (!condition) throw new AssertionError("case "+checks);
    }
    public static void main(String[] args) throws Exception {
        byte[] original=Fixture.load();
        ok(original.length>1024 && original.length<64000);
        String raw = new String(original,"ISO-8859-1");
        ok(raw.indexOf("ftyp")==4);
        ok(raw.indexOf("moov")>0 && raw.indexOf("moov")<raw.indexOf("mdat"));
        ok(raw.indexOf("avc1")>=0 && raw.indexOf("mp4a")>=0);
        ProbeStream stream=new ProbeStream(original);
        ok(stream.getSeekType()==SourceStream.RANDOM_ACCESSIBLE);
        ok(stream.getContentLength()==original.length);
        ok(stream.tell()==0);
        byte[] buffer=new byte[4097];
        for (int pass=0; pass<10; pass++) {
            ok(stream.seek(0)==0);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            int count;
            while ((count=stream.read(buffer,1,4096))!=-1) {
                ok(count>0 && count<=4096);
                out.write(buffer,1,count);
            }
            ok(Arrays.equals(out.toByteArray(),original));
            ok(stream.read(buffer,0,1)==-1);
            ok(stream.read(buffer,0,0)==0);
            ok(stream.tell()==original.length);
        }
        ok(stream.seek(Long.MAX_VALUE)==original.length);
        ok(stream.seek(Long.MIN_VALUE)==0);
        boolean bad=false;
        try { stream.read(buffer,1,Integer.MAX_VALUE); } catch (IndexOutOfBoundsException expected) { bad=true; }
        ok(bad && stream.tell()==0);
        Random picker = new Random(9900);
        for (int i=0;i<2000;i++) {
            int cursor=picker.nextInt(original.length+1), len=picker.nextInt(4097);
            int expected=len==0?0:cursor==original.length?-1:Math.min(len,original.length-cursor);
            ok(stream.seek(cursor)==cursor);
            Arrays.fill(buffer,(byte)22);
            int got=stream.read(buffer,1,len);
            ok(got==expected && buffer[0]==22);
            if (got>0) ok(Arrays.equals(Arrays.copyOfRange(original,cursor,cursor+got),
                                           Arrays.copyOfRange(buffer,1,1+got)));
            ok(stream.tell()==cursor+Math.max(0,got));
        }
        ProbeStream empty=new ProbeStream(new byte[0]);
        ok(empty.read(buffer,0,1)==-1 && empty.read(buffer,0,0)==0 && empty.seek(4)==0);
        System.out.println("PASS / "+checks+" checks / 10 sequential passes / 2000 random seeks");
    }
}
