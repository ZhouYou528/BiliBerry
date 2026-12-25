package app.biliberry;

import java.io.IOException;
import java.io.InputStream;

/** Optional, CID-scoped Bilibili JSON subtitles. No local storage or redirected requests. */
final class CaptionTrack {
    static final String HOST="aisubtitle.hdslb.com";
    private static final int MAX=1500;
    private String code="",url="",language="",line="",path="";
    private int best,from,to,count,characters;
    private int[] starts,ends;
    private String[] lines;
    boolean limited;

    static String route(VideoInfo video)throws IOException{
        if(!video.id.equals(VideoInfo.normalize(video.id)) || !AuthData.id(video.cid))throw new IOException("video");
        return "/x/player/v2?bvid="+video.id+"&cid="+video.cid;
    }
    String path(){return path;}
    static String checked(String link){
        if(link.startsWith("https://"))link=link.substring(6);
        String prefix="//"+HOST;
        if(!link.startsWith(prefix+"/") || link.length()>2048)return "";
        String tail=link.substring(prefix.length());
        if(!AuthData.printable(tail) || tail.indexOf('\\')>=0 || tail.indexOf("..")>=0 ||
            tail.indexOf("//")>=0 || tail.indexOf(' ')>=0)return "";
        return tail;
    }
    void read(InputStream in,boolean list)throws IOException{
        Reply reply=new Reply(in,list?131072:524288);
        reply.openBody();
        new Fields(reply,this,list).decode();
        if(list)VideoInfo.checkCode(code);
    }
    int child(int level,String key,boolean list){
        if(list){
            if(level==1 && "data".equals(key))return 2;
            if(level==2 && "subtitle".equals(key))return 41;
            if(level==41 && "subtitles".equals(key))return 42;
            if(level==42){language=url="";return 43;}
        }else{
            if(level==1 && "body".equals(key))return 44;
            if(level==44){from=to=-1;line="";return 45;}
        }
        return 0;
    }
    boolean wants(int level,String key){
        return level==1 && "code".equals(key) ||
            level==43 && ("lan".equals(key)||"subtitle_url".equals(key)) ||
            level==45 && count<MAX && ("from".equals(key)||"to".equals(key)||"content".equals(key));
    }
    void field(int level,String k,String value){
        if(level==1 && "code".equals(k))code=value;
        if(level==43){
            if("lan".equals(k))language=value;
            if("subtitle_url".equals(k))url=value;
        }
        if(level==42){
            String candidate=checked(url);
            int score=language.startsWith("zh")?3:language.equals("ai-zh")?2:1;
            if(candidate.length()>0 && score>best){path=candidate;best=score;}
        }
        if(level==45){
            if("from".equals(k))from=millis(value);
            if("to".equals(k))to=millis(value);
            if("content".equals(k))line=value.replace('\n',' ').replace('\r',' ').trim();
        }
        if(level==44)add();
    }
    private static int millis(String v){
        int split=v.indexOf('.');
        String sec=split<0?v:v.substring(0,split);
        if(sec.length()>6 || !VideoInfo.digits(sec))return -1;
        int n=Integer.parseInt(sec)*1000;
        if(split>=0){
            String f=v.substring(split+1);
            if(!VideoInfo.digits(f))return -1;
            n+=Integer.parseInt((f+"000").substring(0,3));
        }
        return n;
    }
    private void add(){
        if(count>=MAX || characters>=48000){limited=true;return;}
        if(from<0 || to<=from || line.length()==0 || "null".equals(line) || count>0 && starts[count-1]>from)return;
        if(lines==null || count==lines.length){
            int n=count==0?64:Math.min(MAX,count*2);
            String[] text=new String[n];int[] a=new int[n],b=new int[n];
            if(count>0){
                System.arraycopy(lines,0,text,0,count);System.arraycopy(starts,0,a,0,count);System.arraycopy(ends,0,b,0,count);
            }
            lines=text;starts=a;ends=b;
        }
        if(line.length()>144)line=line.substring(0,144);
        starts[count]=from;ends[count]=to;characters+=line.length();lines[count++]=line;
    }
    boolean empty(){return count==0;}
    String at(long ms){
        int l=0,r=count;
        while(l<r){
            int i=(l+r)/2;
            if(starts[i]<=ms)l=i+1;else r=i;
        }
        return l==0 || ends[l-1]<=ms?"":lines[l-1];
    }
}

/** One explicit request per attempt. Only the API connection can receive a session. */
final class CaptionTask implements Runnable {
    private final BiliBerry app;
    private final VideoInfo video;
    private final PlayerBar owner;
    private final Account account;
    private volatile boolean stopped;
    private volatile FeedSocket wire;
    CaptionTask(BiliBerry app,PlayerBar owner,VideoInfo video){
        this.app=app;this.owner=owner;this.video=video;account=app.account;
    }
    void stop(){stopped=true;FeedSocket s=wire;if(s!=null)s.cancel();}
    private void fetch(CaptionTrack track,boolean list)throws IOException{
        FeedSocket s=new FeedSocket(list?ApiTLS.HOST:CaptionTrack.HOST,false);
        wire=s;if(stopped)return;
        try{
            s.start();
            s.subtitles(track,list?video:null,list?account:null);
        }finally{s.cancel();}
    }
    public void run(){
        String failure="";CaptionTrack data=null;
        try{
            data=new CaptionTrack();
            fetch(data,true);
            if(!stopped && data.path().length()>0)fetch(data,false);
            if(data.empty())failure=account==null?"暂无公开字幕，可登录后重试":"当前分 P 未提供可用字幕";
        }catch(Throwable e){failure="字幕加载失败，可按 S 重试";}
        if(stopped)return;
        final String error=failure;
        final CaptionTrack result=data;
        app.invokeLater(new Runnable(){public void run(){
            if(!stopped)owner.loaded(CaptionTask.this,app.account==account?result:null,
                app.account==account?error:"账号已更改，请重新开启字幕");
        }});
    }
}
