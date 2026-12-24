package bbl21.bc.crypto.tls;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Link and construct each package-private building block without a connection.
 * In the two isolated constructor probes no owner is needed until a write. */
public final class LocalParts {
    private static void queue() throws IOException {
        ByteQueue q=new ByteQueue(0);
        q.addData(new byte[]{1,2},0,2);
        if(q.available()!=2 || new ByteQueue(2).available()!=0)throw new IOException("queue");
    }
    private static void compression(){new TlsNullCompression();}
    private static void sink(){new BBHashOutput(null);}
    private static void record(){
        new BBRecord(null,new ByteArrayInputStream(new byte[0]),new ByteArrayOutputStream());
    }
    private static void digest(){new DeferredHash();}
    private static void message() throws IOException {
        BBHandshakeMessage m=new BBHandshakeMessage(null,HandshakeType.client_hello);
        if(m.size()!=4)throw new IOException("message header");
    }
    private static void session(){new SessionParameters.Builder();}
    public static void check(int n)throws IOException{
        switch(n){
            case 4:queue();break;
            case 5:compression();break;
            case 6:sink();break;
            case 7:record();break;
            case 8:digest();break;
            case 9:message();break;
            case 10:session();break;
            default:throw new IOException("unknown check");
        }
    }
}
