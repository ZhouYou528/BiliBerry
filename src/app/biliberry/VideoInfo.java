package app.biliberry;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;

/** Public detail. Part selections share metadata, never a pending playback URL. */
final class VideoInfo {
    static final String ID="BV1ZDgD6iEyF";
    String picture="",title="", owner="", cid="", id="", code="", seconds="";
    int responseBytes;
    long detailTLS;
    String team="";
    private String creditName="",role="";
    private int credits;
    void credit(String key,String val){
        if(credits>=16 || val.length()==0 || "null".equals(val))return;
        if(!"title".equals(key) && !"name".equals(key))return;
        String s=Item.plain(val);
        if(s.length()>32)s=s.substring(0,31)+"…";
        if("name".equals(key))creditName=s;else role=s;
    }
    void finishCredit(){
        if(creditName.length()>0){
            team+=(credits++>0?"  ·  ":"")+(role.length()>0?role+" ":"")+creditName;
        }
        creditName=role="";
    }
    String aid="",description="",views="",likes="",replies="",favorites="";
    String authorMid="";
    int coinLimit=2;
    boolean downloadable;
    String localPath;
    Album album;
    boolean hasAlbum(){return album!=null && album.count>1;}
    int albumIndex(){return album==null?-1:album.index(id);}
    int nextPart(){return multipart && index+1<partCount?index+1:-1;}
    String nextEpisode(){
        if(!hasAlbum() || limited)return "";
        int i=albumIndex();
        return i>=0 && i+1<album.count?album.ids[i+1]:"";
    }
    int index,partCount;
    boolean limited;
    private Part[] parts;
    private Part incoming;
    static final class Part {
        String cid="",seconds="",name="";
    }
    void startPart(){
        if(partCount>=256){limited=true;incoming=null;}
        else incoming=new Part();
    }
    void partField(String key,String val){
        if(incoming==null)return;
        if(key.equals("cid"))incoming.cid=val;
        if(key.equals("duration"))incoming.seconds=val;
        if(key.equals("part")){
            int n=Math.min(80,val.length());
            if(n>0 && val.charAt(n-1)>=0xd800 && val.charAt(n-1)<=0xdbff)n--;
            incoming.name=val.substring(0,n).replace('\n',' ').replace('\r',' ').trim();
        }
    }
    void endPart()throws IOException{
        if(incoming==null)return;
        if(incoming.cid.length()>20 || !digits(incoming.cid) || incoming.seconds.length()>8 ||
            (incoming.seconds.length()>0 && !digits(incoming.seconds)))throw new IOException("JSON part");
        if(parts==null)parts=new Part[4];
        if(partCount==parts.length){
            Part[] grown=new Part[parts.length*2];
            System.arraycopy(parts,0,grown,0,partCount);parts=grown;
        }
        parts[partCount++]=incoming;incoming=null;
    }
    String partTitle(){return nameAt(index);}
    String nameAt(int i){
        return parts==null || parts[i].name.length()==0?title:parts[i].name;
    }
    String timeAt(int i){return parts==null?duration():clock(Integer.parseInt(parts[i].seconds));}
    VideoInfo select(int i){
        if(i<0 || i>=partCount)throw new IllegalArgumentException("part");
        if(i==index)return this;
        VideoInfo v=new VideoInfo();
        v.id=id;v.title=title;v.owner=owner;v.picture=picture;v.aid=aid;v.code=code;
        v.team=team;v.description=description;v.views=views;v.likes=likes;v.replies=replies;v.favorites=favorites;
        v.authorMid=authorMid;v.coinLimit=coinLimit;v.downloadable=downloadable;
        v.album=album;v.parts=parts;v.partCount=partCount;v.index=i;v.multipart=multipart;v.limited=limited;
        v.cid=parts[i].cid;v.seconds=parts[i].seconds;v.random=random;
        v.responseBytes=responseBytes;v.detailTLS=detailTLS;
        return v;
    }
    VideoInfo preferred(String preferred){
        if(parts!=null && preferred!=null)
            for(int i=0;i<partCount;i++)if(parts[i].cid.equals(preferred))return select(i);
        return this;
    }
    boolean multipart;
    boolean reusable;
    bbl21.me.security.SecureRandom random;
    private boolean pending;
    private long readyAt,pendingUntil;
    private PlayInfo prepared;
    private Catalog textPreview;

    // Only the selected part owns this one-shot, in-memory preview. Playback
    // may take a partial snapshot without joining the network worker.
    synchronized void preview(Catalog text){textPreview=text;}
    synchronized LiveSamples takeText(int n){
        Catalog text=textPreview;textPreview=null;
        long age=System.currentTimeMillis()-readyAt;
        if(text==null || text.page!=n || age<0 || age>=90000L || !text.query.equals(cid+"/"+seconds))return null;
        return text.live;
    }

    // A single short-lived result belongs to this exact selection.
    // A user pressing play immediately can join the request instead of racing it.
    // Inquiry and the joining player must use the same absolute deadline.
    synchronized long preparing(){
        pending=true;prepared=null;
        return pendingUntil=System.currentTimeMillis()+7000L;
    }
    synchronized boolean waiting(){
        long left=pendingUntil-System.currentTimeMillis();
        return pending && left>0 && left<=7000L;
    }
    synchronized void complete(PlayInfo result){
        if(!pending)return;
        prepared=waiting()?result:null;readyAt=System.currentTimeMillis();
        pending=false;notifyAll();
    }
    synchronized void forget(){
        pending=false;prepared=null;textPreview=null;notifyAll();
    }
    synchronized PlayInfo peek(){
        long age=System.currentTimeMillis()-readyAt;
        return age>=0 && age<90000L ? prepared:null;
    }
    synchronized boolean claim(PlayInfo link){
        if(link==null || pending || peek()!=link)return false;
        prepared=null;return true;
    }
    synchronized PlayInfo take(){
        while(pending){
            long left=pendingUntil-System.currentTimeMillis();
            if(left<=0 || left>7000L)break;
            try{wait(left);}catch(InterruptedException e){break;}
        }
        PlayInfo result=peek();
        pending=false;prepared=null;notifyAll();
        return result;
    }
    static String normalize(String input){
        String s=input.trim();
        if(s.length()!=12 || !s.substring(0,2).toUpperCase().equals("BV"))return null;
        for(int i=2;i<12;i++){
            char c=s.charAt(i);
            if(!(c>='0'&&c<='9'||c>='a'&&c<='z'||c>='A'&&c<='Z'))return null;
        }
        return "BV"+s.substring(2);
    }

    static VideoInfo request(InputStream in,OutputStream out,String id)throws IOException{
        if(!id.equals(normalize(id)))throw new IOException("BV");
        String get="GET /x/web-interface/view?bvid="+id+" HTTP/1.1\r\nHost: "+ApiTLS.HOST+
            "\r\nUser-Agent: BiliBerry/"+BiliBerry.VERSION+"\r\nAccept: application/json\r\nAccept-Encoding: identity\r\nConnection: keep-alive\r\n\r\n";
        out.write(get.getBytes("UTF-8"));out.flush();
        // A single video can include a large ugc_season catalog.
        // Bound wire bytes separately from the small retained detail fields.
        Reply reply=new Reply(in,2*1024*1024);
        reply.openBody();
        VideoInfo v=new VideoInfo();
        new Fields(reply,v).decode();
        validate(v,id);
        v.responseBytes=reply.received();
        v.reusable=reply.reusable();
        return v;
    }
    static VideoInfo parse(String text,String id)throws IOException{
        VideoInfo v=new VideoInfo();
        new Fields(text,v).decode();
        validate(v,id);
        return v;
    }
    private static void validate(VideoInfo v,String id)throws IOException{
        checkCode(v.code);
        if(v.partCount>0){
            v.multipart=v.partCount>1;
            v.cid=v.parts[0].cid;
            for(int i=0;i<v.partCount;i++)if(v.parts[i].seconds.length()==0)
                v.parts[i].seconds=v.multipart?"0":v.seconds;
            v.seconds=v.parts[0].seconds;
        }else v.partCount=1;
        if (!id.equals(v.id) || v.title.length()==0 || !digits(v.cid) || v.cid.length()>20 ||
            !digits(v.seconds) || v.seconds.length()>8) throw new IOException("JSON fields");
    }
    static void checkCode(String code)throws IOException{
        if (code.length()==0)throw new IOException("JSON code");
        if (!"0".equals(code)){
            String n=code.startsWith("-")?code.substring(1):code;
            if(n.length()>10 || !digits(n))throw new IOException("JSON code");
            throw new IOException("API "+code);
        }
    }
    static boolean digits(String s){
        if(s.length()==0)return false;
        for(int i=0;i<s.length();i++) if(s.charAt(i)<'0'||s.charAt(i)>'9')return false;
        return true;
    }
    String duration(){return clock(Integer.parseInt(seconds));}
    static String clock(int n){
        return (n/60)+":"+(n%60<10?"0":"")+(n%60);
    }
}

/** Expose one bounded HTTP body. UTF-8 sequences may span arbitrary chunks. */
final class Reply extends InputStream {
    private final InputStream in;
    private final int limit;
    private final byte[] buf=new byte[4096];
    private int pos, count, headerBytes;
    private boolean persistent,chunks,finished;
    private int remaining,total;
    int received(){return total;}
    boolean reusable(){return finished && persistent && pos==count;}
    Reply(InputStream in){this(in,256*1024);}
    Reply(InputStream in,int cap){this.in=in;limit=cap;}
    private int next() throws IOException{
        if(pos>=count){
            count=in.read(buf,0,buf.length);pos=0;
            if(count<=0)throw new IOException("HTTP short read");
        }
        return buf[pos++] & 255;
    }
    private String line()throws IOException{
        StringBuffer text=new StringBuffer();
        while(++headerBytes<=32768){
            int b=next();
            if(b==13){
                if(next()!=10)throw new IOException("HTTP header");
                return text.toString();
            }
            if(b==10 || text.length()>=4096)throw new IOException("HTTP header");
            text.append((char)b);
        }
        throw new IOException("HTTP header limit");
    }
    private int size(String value,int radix)throws IOException{
        int n;
        try {n=Integer.parseInt(value.trim(),radix);}
        catch(NumberFormatException e){throw new IOException("HTTP length");}
        if(n<0 || n>limit)throw new IOException("HTTP size limit");
        return n;
    }
    // Read only headers from the pinned web origin. Never follow a redirect,
    // accept login credentials, or retain arbitrary server-provided fields.
    String visitor()throws IOException{
        String status=line();
        if(!status.startsWith("HTTP/1.") || status.length()<12)throw new IOException("HTTP status");
        String code=status.substring(9,12);
        if(!"200".equals(code) && !"301".equals(code) && !"302".equals(code))
            throw new IOException("HTTP visitor");
        String header;
        while((header=line()).length()>0){
            int colon=header.indexOf(':');
            if(colon<1 || !"set-cookie".equalsIgnoreCase(header.substring(0,colon)))continue;
            String cookie=header.substring(colon+1).trim();
            if(!cookie.startsWith("buvid3="))continue;
            int end=cookie.indexOf(';');
            if(end<9 || end>135)continue;
            String value=cookie.substring(7,end);
            boolean valid=AuthData.validVisitor(value),domain=false;
            while(end>=0){
                int start=end+1;end=cookie.indexOf(';',start);
                String attr=cookie.substring(start,end<0?cookie.length():end).trim().toLowerCase();
                if(attr.startsWith("domain="))domain=attr.equals("domain=.bilibili.com")||attr.equals("domain=bilibili.com");
                if(attr.startsWith("path=")&&!attr.equals("path=/") || attr.equals("max-age=0"))valid=false;
            }
            if(valid && domain)return value;
        }
        throw new IOException("HTTP visitor");
    }
    void openBody()throws IOException{openBody(null);}
    // Only login responses opt into credential extraction. Never follow a redirect here.
    void openBody(AuthData auth)throws IOException{
        String s=line();
        if(s.length()<12 || !s.startsWith("HTTP/1."))throw new IOException("HTTP status");
        for(int i=9;i<12;i++)if(s.charAt(i)<'0'||s.charAt(i)>'9')throw new IOException("HTTP status");
        String status=s.substring(9,12);
        boolean redirect=auth!=null && (status.equals("302") || status.equals("303") || status.equals("307"));
        if(!"200".equals(status) && !redirect)throw new IOException("HTTP "+status);
        persistent=s.startsWith("HTTP/1.1 ");
        int length=-1;
        while((s=line()).length()>0){
            int i=s.indexOf(':');
            if(i<1)throw new IOException("HTTP header");
            String k=s.substring(0,i).trim().toLowerCase();
            if(auth!=null && k.equals("set-cookie")){auth.acceptCookie(s.substring(i+1).trim());continue;}
            if(auth!=null && redirect && k.equals("location")){auth.url=s.substring(i+1).trim();continue;}
            if(redirect)continue;
            String v=s.substring(i+1).trim().toLowerCase();
            if(k.equals("connection")){
                if(!"keep-alive".equals(v))persistent=false;
            }else if(k.equals("transfer-encoding")){
                if(!"chunked".equals(v) || chunks)throw new IOException("HTTP transfer");
                chunks=true;
            }else if(k.equals("content-length")){
                if(length!=-1)throw new IOException("HTTP length");
                length=size(v,10);
            }else if(k.equals("content-encoding") && !"identity".equals(v))
                throw new IOException("HTTP compression");
        }
        if(redirect){auth.redirect=true;finished=true;return;}
        if(chunks==(length>=0))throw new IOException("HTTP framing");
        if(!chunks)remaining=length;
    }
    private boolean more()throws IOException{
        if(remaining>0)return true;
        if(finished)return false;
        if(chunks){
            if(total>0 && (next()!=13 || next()!=10))throw new IOException("HTTP chunk");
            String line=line();
            int semi=line.indexOf(';');
            remaining=size(semi<0?line:line.substring(0,semi),16);
            if(remaining>limit-total)throw new IOException("HTTP size limit");
            if(remaining>0)return true;
            while(line().length()>0){}
        }
        finished=true;return false;
    }
    public int read()throws IOException{
        if(!more())return -1;
        int b=next();remaining--;total++;return b;
    }
    public int read(byte[] dst,int off,int len)throws IOException{
        if(off<0 || len<0 || len>dst.length-off)throw new IndexOutOfBoundsException();
        if(len==0)return 0;
        if(!more())return -1;
        if(pos>=count){next();pos--;}
        int n=Math.min(len,Math.min(remaining,count-pos));
        System.arraycopy(buf,pos,dst,off,n);
        pos+=n;remaining-=n;total+=n;return n;
    }
    byte[] body()throws IOException{
        openBody();
        ByteArrayOutputStream dst=new ByteArrayOutputStream(chunks?8192:remaining);
        while(more()){
            if(pos>=count){next();pos--;}
            int n=Math.min(remaining,count-pos);
            dst.write(buf,pos,n);
            pos+=n;remaining-=n;total+=n;
        }
        return dst.toByteArray();
    }
}

/** Retain the requested fields and bounded part list. Keep numeric IDs as text. */
final class Album {
    // Keep only public BV numbers and short labels. Never retain the nested arc trees.
    static final int LIMIT=128;
    final String[] ids=new String[LIMIT],names=new String[LIMIT];
    int count;
    boolean limited;
    private String bv,label;
    void start(){bv=label="";}
    void field(int level,String key,String value){
        if("bvid".equals(key) && (level==34 || bv.length()==0)){
            String id=VideoInfo.normalize(value);
            if(id!=null)bv=id;
        }
        if("title".equals(key) && value.length()>0 && !"null".equals(value) && (level==34 || label.length()==0)){
            int n=Math.min(80,value.length());
            if(value.charAt(n-1)>=0xd800 && value.charAt(n-1)<=0xdbff)n--;
            label=value.substring(0,n).replace('\n',' ').replace('\r',' ').trim();
        }
    }
    int index(String id){
        for(int i=0;i<count;i++)if(ids[i].equals(id))return i;
        return -1;
    }
    void finish(){
        if(bv.length()==0 || index(bv)>=0)return;
        if(count>=LIMIT){limited=true;return;}
        ids[count]=bv;names[count++]=label.length()>0?label:bv;
    }
}

final class Fields {
    private final String text;
    private final VideoInfo video;
    private final PlayInfo play;
    private Catalog catalog;
    private AuthData auth;
    private CaptionTrack captions;
    private boolean listing;
    Fields(InputStream in,CaptionTrack t,boolean list)throws IOException{
        this(in,(VideoInfo)null);captions=t;listing=list;
    }
    Fields(InputStream stream,AuthData data)throws IOException{
        this(stream,(VideoInfo)null);auth=data;
    }
    Fields(InputStream stream,Catalog page)throws IOException{
        this(stream,(VideoInfo)null);catalog=page;
    }
    private int p,used;
    private InputStreamReader reader;
    private char[] block;
    Fields(InputStream stream,VideoInfo v)throws IOException{
        text=null;video=v;play=null;
        reader=new InputStreamReader(stream,"UTF-8");block=new char[2048];
    }
    Fields(String s,Catalog c){text=s;video=null;play=null;catalog=c;}
    Fields(String s, VideoInfo v){text=s;video=v;play=null;}
    Fields(String s, PlayInfo v){text=s;video=null;play=v;}
    private int current()throws IOException{
        if(text!=null)return p<text.length()?text.charAt(p):-1;
        if(p>=used){
            if(used<0)return -1;
            used=reader.read(block,0,block.length);p=0;
            if(used<=0)return -1;
        }
        return block[p];
    }
    private char consume()throws IOException{
        int c=current();
        if(c<0)throw new IOException("JSON end");
        p++;return (char)c;
    }
    private int nonSpace()throws IOException{
        int c=current();
        while(c>=0 && c<=32){p++;c=current();}
        return c;
    }
    private char peek()throws IOException{
        int c=nonSpace();
        if(c<0)throw new IOException("JSON end");
        return (char)c;
    }
    private void expect(char c)throws IOException{
        if(peek()!=c)throw new IOException("JSON syntax");
        p++;
    }
    private String string(boolean take)throws IOException{
        expect('"');
        StringBuffer b=take?new StringBuffer():null;
        for(;;){
            char c=consume();
            if(c=='"')return take?b.toString():"";
            if(c<32)throw new IOException("JSON control");
            if(c=='\\'){
                c=consume();
                if(c=='u'){
                    int n=0;
                    for(int j=0;j<4;j++){
                        int digit=Character.digit(consume(),16);
                        if(digit<0)throw new IOException("JSON unicode");
                        n=n*16+digit;
                    }
                    c=(char)n;
                }else{
                    int i="\"\\/bfnrt".indexOf(c);
                    if(i<0)throw new IOException("JSON escape");
                    c="\"\\/\b\f\n\r\t".charAt(i);
                }
            }
            if(take){
                if(play!=null && b.length()>=4096)throw new IOException("JSON limit");
                if(b.length()<4096 && (play!=null || b.length()<(auth!=null || captions!=null?3072:catalog==null?512:1024)))b.append(c);
            }
        }
    }
    private String value(int depth,int level,boolean take)throws IOException{
        if(depth>32)throw new IOException("JSON depth");
        char c=peek();
        if(catalog!=null && catalog.filters!=null && (level==60 && c!='[' || level==61 && c!='{'))throw new IOException("JSON rules");
        if(c=='"')return string(take);
        if(c=='{'||c=='['){
            p++;
            char end=c=='{'?'}':']';
            int count=0;
            if((level==4||level==6||level==8 || level==10) && c!='[')throw new IOException("JSON list");
            if(peek()!=end) for(;;){
                String key="";
                if(c=='{'){key=string(level>0);expect(':');}
                int nested=0;
                if(level==1 && "data".equals(key))nested=2;
                if(captions!=null)nested=captions.child(level,key,listing);
                else if(auth!=null){
                    if(auth.actionReply && (level==1 || level==2) && "decisions".equals(key))nested=22;
                    if(level==2 && "wbi_img".equals(key))nested=3;
                    if(level==2 && "level_info".equals(key))nested=21;
                }else if(catalog!=null)nested=catalog.child(level,key);
                else if(video!=null){
                    if(level==2 && "rights".equals(key))nested=38;
                    if(level==2 && "owner".equals(key))nested=3;
                    if(level==2 && "stat".equals(key))nested=20;
                    if(level==2 && "staff".equals(key))nested=36;
                    if(level==36 && c=='[')nested=37;
                    if(level==2 && "pages".equals(key))nested=4;
                    if(level==4){video.startPart();nested=5;}
                    if(level==2 && "ugc_season".equals(key))nested=30;
                    if(level==30 && "sections".equals(key))nested=31;
                    if(level==31 && c=='[')nested=32;
                    if(level==32 && "episodes".equals(key))nested=33;
                    if(level==33 && c=='['){
                        if(video.album==null)video.album=new Album();
                        video.album.start();nested=34;
                    }
                    if(level==34 && "arc".equals(key))nested=35;
                }else{
                    if(level==2 && "durl".equals(key))nested=6;
                    if(level==6)nested=7;
                    if(level==7 && "backup_url".equals(key))nested=8;
                }
                String val=value(depth+1,nested,level>0 && nested==0 && (captions!=null?captions.wants(level,key):auth!=null?auth.wants(level,key):catalog==null || catalog.wants(level,key)));
                if(captions!=null)captions.field(level,key,val);
                else if(auth!=null)auth.field(level,key,val);
                else if(catalog!=null)catalog.field(level,key,val);
                else if(play!=null)play.field(level,key,val);
                else if(level==1 && "code".equals(key))video.code=val;
                else if(level==2){
                    if("copyright".equals(key) && "2".equals(val))video.coinLimit=1;
                    if("bvid".equals(key))video.id=val;
                    if("aid".equals(key)&&VideoInfo.digits(val) && val.length()<=20)video.aid=val;
                    if("cid".equals(key))video.cid=val;
                    if("duration".equals(key))video.seconds=val;
                    if("title".equals(key))video.title=val;
                    if("desc".equals(key) && !"null".equals(val))video.description=Item.plain(val);
                    if("pic".equals(key))video.picture=Item.picture(val);
                }else if(level==38 && "download".equals(key))video.downloadable="1".equals(val);
                else if(level==3 && "name".equals(key))video.owner=val;
                else if(level==3 && "mid".equals(key) && AuthData.id(val))video.authorMid=val;
                else if(level==20 && VideoInfo.digits(val) && val.length()<=17){
                    if("view".equals(key))video.views=Catalog.views(val);
                    if("like".equals(key))video.likes=val;
                    if("reply".equals(key))video.replies=val;
                    if("favorite".equals(key))video.favorites=val;
                }else if(level==5)video.partField(key,val);
                else if(level==34 || level==35)video.album.field(level,key,val);
                else if(level==37)video.credit(key,val);
                if(level==36 && c=='[')video.finishCredit();
                if(level==33 && c=='[')video.album.finish();
                if(level==4)video.endPart();
                count++;
                if(level==6)play.parts++;
                if(peek()==end)break;
                expect(',');
            }
            expect(end);return "";
        }
        StringBuffer token=take?new StringBuffer():null;
        int n=0,ch;
        while((ch=current())>=0 && ",}] \r\n\t".indexOf(ch)<0){
            if(++n>64)throw new IOException("JSON token");
            if(take)token.append((char)ch);
            p++;
        }
        if(n==0)throw new IOException("JSON token");
        return take?token.toString():"";
    }
    void decode()throws IOException{
        if(peek()!='{')throw new IOException("JSON content");
        value(0,1,false);
        if(nonSpace()>=0)throw new IOException("JSON trailing");
    }
}
