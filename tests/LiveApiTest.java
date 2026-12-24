package app.biliberry;
import java.net.Socket;
import java.net.InetSocketAddress;
import bbl21.bc.crypto.tls.BBClient;
public final class LiveApiTest {
    public static void main(String[] args) throws Exception {
        Socket s=new Socket();
        try {
            s.connect(new InetSocketAddress(ApiTLS.HOST,443),12000);
            s.setSoTimeout(15000);
            ApiTLS client=new ApiTLS();
            BBClient tls=client.connect(s.getInputStream(),s.getOutputStream(),ApiTLS.entropy());
            System.out.println(client.trace());
            VideoInfo v=VideoInfo.request(tls.getInputStream(),tls.getOutputStream(),VideoInfo.ID);
            System.out.println("TLS 1.2 / HTTP 200 / "+v.id+" / "+v.title+" / "+v.owner+" / "+v.duration()+" / "+v.cid+" / "+v.responseBytes);
            tls.close();
        }finally{s.close();}
    }
}
