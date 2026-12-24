package app.biliberry;
import java.io.*;
import java.net.*;
import java.util.zip.CRC32;
import bbl21.bc.crypto.tls.BBClient;
import bbl21.me.security.SecureRandom;

/** Desktop only. Never print or save the signed paths. Compare index, not media content. */
public final class RouteCheck {
 static final SecureRandom rng=ApiTLS.entropy();
 static Socket socket;
 static long begin,tls,first,ready;
 static long crc=-1;
 static long elapsed(){return (System.nanoTime()-begin)/1000000;}
 static void require(boolean ok)throws IOException {if(!ok)throw new IOException("validation");}
 static BBClient open(String host)throws Exception{
    begin=System.nanoTime();tls=-1;first=-1;ready=-1;
    socket=new Socket(); socket.connect(new InetSocketAddress(host,443),6000);socket.setSoTimeout(9000);
    ApiTLS peer=new ApiTLS(host);BBClient client=peer.connect(socket.getInputStream(),socket.getOutputStream(),rng);
    require(peer.trace().indexOf("C04 verified")>=0);tls=elapsed();return client;
 }
 static int video(BBClient c,MediaUrl u,int size)throws Exception{
    u.request(c.getOutputStream(),VideoInfo.ID,0);
    MediaReply r=new MediaReply(c.getInputStream(),0,size,null);
    require(r.ranges()); DataInputStream in=new DataInputStream(r);
    byte[] first40=new byte[40];in.readFully(first40);first=elapsed();
    require("ftyp".equals(new String(first40,4,4,"UTF-8")) && "moov".equals(new String(first40,36,4,"UTF-8")));
    int len=new DataInputStream(new ByteArrayInputStream(first40,32,4)).readInt();
    require(len>=32768 && len<450000);
    byte[] index=new byte[len+32];System.arraycopy(first40,0,index,0,40);
    in.readFully(index,40,32768-40);ready=elapsed();
    in.readFully(index,32768,index.length-32768);
    CRC32 sum=new CRC32();sum.update(index);
    if(crc<0)crc=sum.getValue();require(crc==sum.getValue());
    return index.length;
 }
 static int image(BBClient c,String host,String path)throws Exception{
    OutputStream out=c.getOutputStream();
    String head="GET "+path+" HTTP/1.1\r\nHost: "+host+"\r\nUser-Agent: BiliBerry/"+BiliBerry.VERSION+"\r\nReferer: https://www.bilibili.com/\r\nAccept-Encoding: identity\r\nConnection: keep-alive\r\n\r\n";
    out.write(head.getBytes("UTF-8"));out.flush();
    byte[] bytes=new Reply(c.getInputStream(),32768).body();
    require(FeedWire.thumbnail(bytes));return bytes.length;
 }
 static void probe(int i,String label,String host,MediaUrl url,int size,String pic){
    try {
       BBClient c=open(host);
       int n=url!=null?video(c,url,size):image(c,host,pic);
       System.out.println(i+" "+label+" "+host+" OK "+tls+" "+first+" "+ready+" "+elapsed()+" "+n);
    } catch(Exception e){
       System.out.println(i+" "+label+" "+host+" "+e.getClass().getSimpleName()+" "+tls+" "+first+" "+ready+" "+elapsed()+" 0");
    }finally{try{socket.close();}catch(Exception ignored){}}
 }
 public static void main(String[] args)throws Exception{
    BBClient c=open(ApiTLS.HOST);
    VideoInfo v=VideoInfo.request(c.getInputStream(),c.getOutputStream(),VideoInfo.ID);
    if(!v.reusable){socket.close();c=open(ApiTLS.HOST);}
    PlayInfo p=PlayInfo.request(c.getInputStream(),c.getOutputStream(),v);
    socket.close();
    String pic=Item.picture("http://i0.hdslb.com/bfs/archive/e6f6cc4ad620c68ad9d492a82cdb4baba5b68b14.jpg");
    System.out.println("trial role host status connectedTLS first40 first32KiB complete bytes");
    MediaUrl[] routes={p.primary,p.backup};
    String[] images={ApiTLS.IMAGES,ApiTLS.IMAGE_ALT};
    for(int round=0;round<5;round++){
        for(int j=0;j<2;j++){
            int k=(round+j)%2;MediaUrl u=routes[k];
            if(u!=null)probe(round+1,k==0?"primary":"backup",u.host,u,p.bytes,null);
        }
        for(int j=0;j<2;j++){
            int k=(round+j)%2;probe(round+1,"pic"+(1+k),images[k],null,0,pic);
        }
    }
 }
}
