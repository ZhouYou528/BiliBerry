package app.biliberry;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import bbl21.bc.crypto.tls.LocalParts;
import bbl21.bc.crypto.tls.NamedCurve;
import bbl21.bc.crypto.tls.BBClient;
import bbl21.me.security.SecureRandom;

/** Independent probes. Nothing in this class opens a socket or writes packet contents. */
final class LocalChecks {
    static final int COUNT=12;
    private static final String[] names={"","X509","P256","P384","ByteQueue","Compression",
        "HashOutput","RecordStream","DeferredHash","Message","Session","Protocol","ClientHello"};
    private final Inquiry task;
    private volatile ApiTLS client;
    private SecureRandom random;
    private volatile String label="start";
    private String failed="",first="",firstType="",detail="";
    private int errors;
    LocalChecks(Inquiry task){this.task=task;}

    String where(){
        ApiTLS c=client;
        return label+(c==null?"":" "+c.at());
    }
    String result(){
        if(errors==0)return null;
        return failed+"  ["+first+" / "+firstType+"]"+detail;
    }
    void run(){
        StringBuffer report=new StringBuffer("LOCAL ");
        for(int i=1;i<=COUNT;i++){
            if(task.done())return;
            client=null;
            String id=(i<10?"D0":"D")+i;
            label=id+" "+names[i];
            task.progress(i);
            try{
                verify(i);
                report.append(id+"+ ");
            }catch(Throwable e){
                if(task.done())return;
                errors++;
                String location=where();
                if(errors==1){
                    first=location;
                    String type=e.getClass().getName();
                    firstType=type.substring(type.lastIndexOf('.')+1);
                }
                failed+=(errors==1?"":" ")+id;
                report.append(id+"- ");
                LogBook.failure("LOCAL "+location,e);
                if(e instanceof OutOfMemoryError)throw (OutOfMemoryError)e;
            }
        }
        if(!task.done()){
            LogBook.note(report.toString());
            LogBook.save();
            // Preserve cold-start results, even if a diagnostic itself cannot link.
            try{new StageChecks(task).run(random);}
            catch(OutOfMemoryError e){throw e;}
            catch(Throwable e){LogBook.failure("LOCAL stage runner",e);}
            if(task.done())return;
            task.probeAt="inventory";
            try{
                ProtocolAudit audit=new ProtocolAudit();
                String names=audit.inspect();
                task.links=audit.stats;
                if(errors!=0)detail="\n"+names;
            }catch(OutOfMemoryError e){throw e;}
            catch(Throwable e){LogBook.failure("LOCAL inventory",e);}
        }
    }
    private void verify(int n)throws IOException{
        if(n>=4 && n<=10){LocalParts.check(n);return;}
        client=new ApiTLS();
        if(n==1){client.checkCertificate();return;}
        if(n==2 || n==3){
            client.verifyGroup(n==2?NamedCurve.secp256r1:NamedCurve.secp384r1);
            return;
        }
        client.mark("random");
        if(random==null)random=ApiTLS.entropy();
        ByteArrayOutputStream output=new ByteArrayOutputStream();
        EndOfInput input=new EndOfInput(output);
        BBClient protocol=client.openProtocol(input,output,random);
        if(n==11)return;
        client.mark("T09 connect");
        try{
            protocol.connect(client);
        }catch(IOException end){
            // The in-memory peer intentionally has no server reply. A failure
            // before the first read, or an incomplete ClientHello, never passes.
            if(!input.readStarted || !"T13 wait".equals(client.at()))throw end;
            client.mark("D12 framing");
            if(!hello(output.toByteArray(),input.firstSize))throw new IOException("ClientHello incomplete");
            return;
        }
        throw new IOException("unexpected offline connection");
    }
    static boolean hello(byte[] b,int written){
        if(written<44 || written>b.length || b[0]!=22 || b[1]!=3 || b[5]!=1 ||
           b[9]!=3 || b[10]!=3)return false;
        int record=((b[3]&255)<<8)+(b[4]&255);
        int size=((b[6]&255)<<16)+((b[7]&255)<<8)+(b[8]&255);
        return record+5==written && size+4==record;
    }
}

/** EOF only, never an actual server. Capture the pre-read length, not the data. */
final class EndOfInput extends InputStream {
    private final ByteArrayOutputStream output;
    boolean readStarted;
    int firstSize;
    EndOfInput(ByteArrayOutputStream output){this.output=output;}
    public int read(){
        if(!readStarted)firstSize=output.size();
        readStarted=true;
        return -1;
    }
    public int read(byte[] b,int off,int len){return len==0?0:read();}
}
