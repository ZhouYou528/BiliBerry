package app.biliberry;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import bbl21.bc.crypto.tls.HelloProbes;
import bbl21.me.security.SecureRandom;

/** Run isolated leaves first so a failure in either driver cannot stop them.
 * Use names (not class literals) to keep the loop independent of TLS linkage. */
final class StageChecks {
    private static final String[] classes={"BBClient","BBSetup","BBGreeting","BBOptions",
        "BBServerHello","BBHeader","BBChoice","BBExtensions","BBSessionChoice","BBSettings"};
    private static final int[] order={1,2,3,5,6,7,8,9,4,0};
    private final Inquiry task;
    private ApiTLS peer;
    StageChecks(Inquiry task){this.task=task;}

    void run(SecureRandom random){
        StringBuffer results=new StringBuffer("??????????");
        for(int index=0;index<order.length && !task.done();index++){
            int n=order[index];
            String id=n<4?"C"+n:"S"+(n-4);
            String target=classes[n];
            peer=null;
            boolean linked=false;
            long start=System.currentTimeMillis();
            task.probeAt=id+" "+target;
            task.progress(13+index);
            LogBook.note("LOCAL STEP "+task.probeAt+" begin");
            LogBook.save();
            try{
                Class.forName("bbl21.bc.crypto.tls."+target);
                linked=true;
                execute(n,random);
                results.setCharAt(n,'+');
            }catch(OutOfMemoryError e){throw e;}
            catch(Throwable e){
                if(task.done())return;
                results.setCharAt(n,linked?'E':'L');
                String where=linked?(peer==null?"fixture":peer.at()):"load";
                String type=e.getClass().getName();
                if(task.probeFailure.length()==0)
                    task.probeFailure=id+" "+where+" / "+type.substring(type.lastIndexOf('.')+1);
                LogBook.failure("LOCAL STEP "+task.probeAt+" "+where,e);
            }
            task.probes=results.toString();
            LogBook.note("LOCAL STEP "+id+results.charAt(n)+" "+target+" "+
                (System.currentTimeMillis()-start)+"ms"+(peer==null?"":" / "+peer.trace()));
        }
        if(!task.done()){
            LogBook.note("LOCAL STEPS C0-3 "+task.probes.substring(0,4)+" S0-5 "+task.probes.substring(4));
            LogBook.save();
        }
    }
    private void execute(int n,SecureRandom random)throws IOException{
        if(random==null)throw new IOException("no local random source");
        peer=new ApiTLS();
        if(n==0)replay(random);
        else HelloProbes.run(n,peer,random,peer);
    }

    // Exercise the real outbound client plus a local ServerHello and EOF.
    // A successful test must process H2, then abort with the expected alert.
    private void replay(SecureRandom random)throws IOException{
        ByteArrayOutputStream sent=new ByteArrayOutputStream();
        ByteArrayInputStream in=new ByteArrayInputStream(HelloProbes.greeting(true));
        try{
            peer.openProtocol(in,sent,random).connect(peer);
        }catch(IOException eof){
            if(!"H2 ok".equals(peer.at()) || in.available()!=0)throw eof;
            byte[] wire=sent.toByteArray();
            int end=wire.length-7;
            if(LocalChecks.hello(wire,end) && wire[end]==21 && wire[end+5]==2 && wire[end+6]==40)return;
        }
        throw new IOException("unexpected greeting result");
    }
}
