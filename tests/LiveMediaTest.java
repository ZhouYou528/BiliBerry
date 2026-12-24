package app.biliberry;
import java.io.*;
import java.net.*;
import bbl21.bc.crypto.tls.BBClient;
import bbl21.me.security.SecureRandom;

/** Desktop opt-in only. Exercise the shipped TLS client against short ranges
 * in the public MP4 header. No signed addresses or media data are printed. */
public final class LiveMediaTest {
    private static final SecureRandom random=ApiTLS.entropy();
    private static Socket socket;
    private static BBClient open(String host)throws Exception{
        socket=new Socket();socket.connect(new InetSocketAddress(host,443),12000);socket.setSoTimeout(15000);
        ApiTLS peer=new ApiTLS(host);
        BBClient client=peer.connect(socket.getInputStream(),socket.getOutputStream(),random);
        if(peer.trace().indexOf("C04 verified")<0)throw new AssertionError("certificate");
        return client;
    }
    private static void check(MediaUrl url,VideoInfo info,int size)throws Exception{
        byte[] first=new byte[256];
        for(int pass=0;pass<2;pass++){
            int offset=pass==0?0:32;
            try{
                BBClient c=open(url.host);
                url.request(c.getOutputStream(),info.id,offset);
                MediaReply r=new MediaReply(c.getInputStream(),offset,size,null);
                if(!r.ranges())throw new AssertionError("no ranges");
                byte[] v=pass==0?first:new byte[96];
                new DataInputStream(r).readFully(v);
                if(pass==0){
                    if(!"ftyp".equals(new String(v,4,4,"UTF-8")))throw new AssertionError("header");
                }else for(int i=0;i<v.length;i++)if(first[offset+i]!=v[i])throw new AssertionError("different data");
            }finally{socket.close();}
        }
        System.out.println("PASS / pinned CDN TLS, HTTP 206, MP4 ftyp, nonzero seek matches");
    }
    public static void main(String[] args)throws Exception{
        VideoInfo video;
        PlayInfo media;
        try{
            BBClient c=open(ApiTLS.HOST);
            video=VideoInfo.request(c.getInputStream(),c.getOutputStream(),VideoInfo.ID);
        }finally{socket.close();}
        try{
            BBClient c=open(ApiTLS.HOST);
            media=PlayInfo.request(c.getInputStream(),c.getOutputStream(),video);
        }finally{socket.close();}
        System.out.println("PASS / metadata + first part, 360p MP4 / "+media.bytes+" bytes");
        check(media.primary,video,media.bytes);
        if(media.backup!=null)check(media.backup,video,media.bytes);
    }
}
