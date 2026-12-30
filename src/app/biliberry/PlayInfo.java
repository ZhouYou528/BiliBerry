package app.biliberry;

import java.io.*;

/** One anonymous MP4 for the selected part. Signed paths stay in memory and never enter logs. */
final class PlayInfo {
    private String code="",quality="",format="",codec="",size="";
    private boolean preview,dash;
    boolean reusable;
    int parts,bytes;
    MediaUrl primary,backup;
    void field(int level,String key,String value){
        if(level==1 && key.equals("code"))code=value;
        if(level==2){
            if(key.equals("quality"))quality=value;
            if(key.equals("format"))format=value;
            if(key.equals("video_codecid"))codec=value;
            if(key.equals("dash"))dash=true;
            if(key.equals("is_preview") && ("1".equals(value)||"true".equals(value)))preview=true;
        }
        if(level==7 && key.equals("size"))size=value;
        if((level==7 && key.equals("url"))||level==8){
            MediaUrl link=MediaUrl.parse(value);
            if(link!=null){
                if(primary==null)primary=link;
                else if(backup==null && !primary.host.equals(link.host))backup=link;
            }
        }
    }
    static PlayInfo parse(String json)throws IOException{
        PlayInfo p=new PlayInfo();
        new Fields(json,p).decode();
        VideoInfo.checkCode(p.code);
        if(p.preview)throw new IOException("PREVIEW");
        if(p.parts==0 && p.dash)throw new IOException("DASH");
        if(p.parts!=1 || !"mp4".equals(p.format) || !"16".equals(p.quality) ||
            !"7".equals(p.codec))throw new IOException("FORMAT");
        if(p.primary==null)throw new IOException("CDN HOST");
        if(!VideoInfo.digits(p.size)||p.size.length()>9)throw new IOException("MP4 SIZE");
        p.bytes=Integer.parseInt(p.size);
        if(p.bytes<32 || p.bytes>512*1024*1024)throw new IOException("MP4 SIZE");
        return p;
    }
    static String headers(String id){return headers(id,false);}
    private static String headers(String id,boolean reuse){
        return "\r\nUser-Agent: BiliBerry/"+BiliBerry.VERSION+"\r\nReferer: https://www.bilibili.com/video/"+id+
            "/\r\nAccept-Encoding: identity\r\nConnection: "+(reuse?"keep-alive":"close")+"\r\n\r\n";
    }
    static PlayInfo request(InputStream in,OutputStream out,VideoInfo v)throws IOException{
        return request(in,out,v,false);
    }
    static PlayInfo request(InputStream in,OutputStream out,VideoInfo v,boolean reuse)throws IOException{
        if(!v.id.equals(VideoInfo.normalize(v.id)) || !VideoInfo.digits(v.cid))throw new IOException("BV");
        String query="GET /x/player/playurl?bvid="+v.id+"&cid="+v.cid+
            "&qn=16&fnval=1&fnver=0&fourk=0 HTTP/1.1\r\nHost: "+ApiTLS.HOST+headers(v.id,reuse);
        out.write(query.getBytes("UTF-8"));out.flush();
        Reply reply=new Reply(in);
        PlayInfo info=parse(new String(reply.body(),"UTF-8"));
        info.reusable=reuse && reply.reusable();
        return info;
    }
}

final class MediaUrl {
    static final String AKAM="upos-hz-mirrorakam.akamaized.net";
    final String host,path;
    private MediaUrl(String h,String s){host=h;path=s;}
    static boolean allowed(String host){
        if(AKAM.equals(host))return true;
        if(!host.startsWith("upos-")||!host.endsWith(".bilivideo.com"))return false;
        int end=host.length()-14;
        if(end<6||end>63||host.charAt(end-1)=='-')return false;
        for(int i=0;i<end;i++){
            char c=host.charAt(i);
            if(!(c>='a'&&c<='z'||c>='0'&&c<='9'||c=='-'))return false;
        }
        return true;
    }
    static MediaUrl parse(String url){
        if(!url.startsWith("https://") || url.length()>4096)return null;
        int index=url.indexOf('/',8);
        if(index<0)return null;
        String host=url.substring(8,index);
        if(!allowed(host))return null;
        String path=url.substring(index);
        int q=path.indexOf('?');
        if(!(q<0?path:path.substring(0,q)).endsWith(".mp4"))return null;
        for(int i=0;i<path.length();i++){
            char c=path.charAt(i);
            if(c<33||c>126||c=='#'||c=='\\')return null;
        }
        return new MediaUrl(host,path);
    }
    void request(OutputStream out,String id,int offset)throws IOException{
        if(!id.equals(VideoInfo.normalize(id))||offset<0)throw new IOException("MP4 REQUEST");
        String get="GET "+path+" HTTP/1.1\r\nHost: "+host+"\r\nRange: bytes="+offset+"-"+PlayInfo.headers(id);
        out.write(get.getBytes("UTF-8"));out.flush();
    }
}

/** A single open-ended range, strict framing, no redirects or chunked media.
 * Buffering wraps both header and body so no prefetched body bytes are lost. */
final class MediaReply extends InputStream {
    private final InputStream in;
    private final byte[] head=new byte[4096];
    private int pos,limit,remaining;
    private boolean ranged;
    private String tag;
    private int next()throws IOException{
        if(pos>=limit){
            limit=in.read(head,0,head.length);pos=0;
            if(limit<=0)throw new IOException("CDN HEADER");
        }
        return head[pos++]&255;
    }
    private int budget=32768;
    private String line()throws IOException{
        StringBuffer s=new StringBuffer();
        while(--budget>0 && s.length()<4096){
            int c=next();
            if(c==13 && next()==10)return s.toString();
            if(c<32 && c!=9)throw new IOException("CDN HEADER");
            s.append((char)c);
        }
        throw new IOException("CDN HEADER");
    }
    MediaReply(InputStream in,int start,int total,String previous)throws IOException{
        this.in=in;
        if(start<0 || start>=total)throw new IOException("RANGE");
        String status=line();
        if(!status.startsWith("HTTP/1.")||status.length()<12||status.charAt(8)!=' '||
            (status.length()>12 && status.charAt(12)!=' '))throw new IOException("CDN HTTP");
        String code=status.substring(9,12);
        if(!VideoInfo.digits(code))throw new IOException("CDN HTTP");
        ranged="206".equals(code);
        if(!ranged && !"200".equals(code))throw new IOException("CDN "+code);
        if(!ranged && start!=0)throw new IOException("RANGE");
        String range=null,length=null;
        String s;
        while((s=line()).length()!=0){
            int i=s.indexOf(':');
            if(i<1)throw new IOException("CDN HEADER");
            String key=s.substring(0,i).toLowerCase(),v=s.substring(i+1).trim();
            if(key.equals("content-range") && range==null)range=v;
            else if(key.equals("content-length") && length==null)length=v;
            else if(key.equals("etag") && tag==null)tag=v;
            else if(key.equals("content-range")||key.equals("content-length")||key.equals("etag")
                ||key.equals("transfer-encoding")||key.equals("content-encoding")&&!"identity".equals(v.toLowerCase()))
                throw new IOException("CDN FRAMING");
        }
        remaining=total-start;
        if(!String.valueOf(remaining).equals(length) ||
           (ranged?!("bytes "+start+"-"+(total-1)+"/"+total).equals(range):range!=null))
            throw new IOException("RANGE");
        if(previous!=null && !previous.equals(tag))throw new IOException("MP4 CHANGED");
    }
    boolean ranges(){return ranged;}
    // A valid 206 can arrive long before the first payload byte. Keep it
    // in the existing header block so the producer still sees byte zero.
    void awaitBody()throws IOException{
        if(pos==limit){next();pos--;}
    }
    String etag(){return tag;}
    public int read()throws IOException{
        if(remaining==0)return -1;
        int b=next();remaining--;return b;
    }
    public int read(byte[] b,int off,int n)throws IOException{
        if(n==0)return 0;
        if(remaining==0)return -1;
        n=Math.min(n,remaining);
        if(pos<limit){
            n=Math.min(n,limit-pos);
            System.arraycopy(head,pos,b,off,n);pos+=n;
        }else n=in.read(b,off,n);
        if(n<=0)throw new IOException("CDN SHORT");
        remaining-=n;
        return n;
    }
}
