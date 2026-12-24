package app.biliberry;

import java.io.IOException;

/** One bounded response. Only the visible fields survive JSON parsing. */
final class Catalog {
    static final int HOT=0,SEARCH=1,HISTORY=2,COMMENTS=3,LIMIT=10;
    static final int RECOMMEND=4,DYNAMIC=5,FOLDERS=6,FAVORITES=7;
    static final int THREAD=8,RELATED=9,LATER=10,DANMAKU=11,STATS=12;
    String balance=null;
    String following="—",followers="—",posts="—";
    String offset="",viewer="";
    private boolean visible,video;
    private String kind="";
    static boolean personal(int m){return m==HISTORY || m==STATS || m==LATER || m>=RECOMMEND && m<=FAVORITES;}
    boolean personal(){return personal(mode);}
    boolean discussion(){return mode==COMMENTS || mode==THREAD;}
    final int mode,page;
    private final CloudHistory history;
    final String query;
    final Item[] items;
    LiveSamples live; // Only set for an in-flight player segment.
    int count,base;
    boolean more;
    private String code="",pages="",total="";
    private int seen;
    private Item current;
    Catalog(int mode,String query,int page){
        this(mode,query,page,mode==LATER?100:mode==DANMAKU?36:mode==SEARCH||mode==DYNAMIC||mode==RELATED?20:LIMIT);
    }
    Catalog(int mode,String query,int page,int size){
        history=mode==HISTORY?new CloudHistory():null;
        this.mode=mode;this.query=query;this.page=page;items=new Item[size];
    }
    static String encode(String text)throws IOException{
        byte[] bytes=text.getBytes("UTF-8");
        String hex="0123456789ABCDEF";
        StringBuffer result=new StringBuffer();
        for(int i=0;i<bytes.length;i++){
            int c=bytes[i]&255;
            if(c>='A'&&c<='Z'||c>='a'&&c<='z'||c>='0'&&c<='9'||"-_.~".indexOf(c)>=0)
                result.append((char)c);
            else result.append('%').append(hex.charAt(c>>4)).append(hex.charAt(c&15));
        }
        return result.toString();
    }
    String path()throws IOException{
        if(page<1 || page>999)throw new IOException("page");
        if(mode==HOT)return "/x/web-interface/popular?pn="+page+"&ps=10";
        if(mode==SEARCH && query.trim().length()>0 && query.length()<=48)
            return "/x/web-interface/search/type?search_type=video&page="+page+"&page_size=20&keyword="+encode(query);
        if(mode==RELATED && query.equals(VideoInfo.normalize(query)) && page==1)
            return "/x/web-interface/archive/related?bvid="+query;
        if(mode==DANMAKU){
            int sep=query.indexOf('/');
            if(sep>0 && AuthData.id(query.substring(0,sep))){
                long duration=number(query.substring(sep+1));
                if(duration>(page-1)*360){
                    more=page<999 && duration>page*360;
                    return "/x/v2/dm/web/seg.so?type=1&oid="+query.substring(0,sep)+"&segment_index="+page;
                }
            }
        }
        if(mode==THREAD){
            int sep=query.indexOf('/');
            if(sep>0 && AuthData.id(query.substring(0,sep)) && AuthData.id(query.substring(sep+1)))
                return "/x/v2/reply/reply?type=1&pn="+page+"&ps=10&oid="+query.substring(0,sep)+"&root="+query.substring(sep+1);
        }
        if(mode==COMMENTS && VideoInfo.digits(query) && query.length()<=20)
            return "/x/v2/reply?type=1&sort=2&pn="+page+"&ps=10&oid="+query;
        throw new IOException("query");
    }
    void parse(String json)throws IOException{
        new Fields(json,this).decode();
        finish();
    }
    void finish()throws IOException{
        VideoInfo.checkCode(code);
        if(mode==RECOMMEND)more=seen>0;
        if(mode==LATER)more=false;
        if(history!=null){
            offset=history.cursor();
            more=seen>0 && page<100 && CloudHistory.valid(offset) && !offset.equals(query);
        }
        if(mode==DYNAMIC)more=more && AuthData.id(offset) && !offset.equals(query) && page<100;
        if(mode==SEARCH)more=VideoInfo.digits(pages)?number(pages)>page:seen>=items.length;
        if(discussion())more=VideoInfo.digits(total)?number(total)>page*LIMIT:seen>=items.length;
        more=more && (count>0 || personal()) && page<999;
    }
    private static long number(String s){
        return s.length()<=17 && VideoInfo.digits(s)?Long.parseLong(s):0L;
    }
    int child(int level,String key){
        if(level==1 && "data".equals(key))return mode==RELATED?10:2;
        if(history!=null){
            if(level==2 && "cursor".equals(key))return 22;
            if(level==11 && "history".equals(key))return 23;
        }
        if(level==2){
            if((mode==RECOMMEND && "item".equals(key)) || (mode==DYNAMIC && "items".equals(key))
                || (mode==FAVORITES && "medias".equals(key)) || (mode==FOLDERS && "list".equals(key)))return 10;
            if(((mode==HOT || mode==LATER || mode==HISTORY) && "list".equals(key)) || (mode==SEARCH && "result".equals(key))
                || (discussion() && "replies".equals(key)))return 10;
            if(discussion() && "page".equals(key))return 12;
        }
        if(level==10 && count<items.length){
            if(history!=null)history.start();
            current=new Item();visible=mode!=DYNAMIC;video=false;kind="";return 11;
        }
        if(mode==DYNAMIC){
            if(level==11 && "modules".equals(key))return 16;
            if(level==16 && "module_author".equals(key))return 13;
            if(level==16 && "module_dynamic".equals(key))return 17;
            if(level==17 && "major".equals(key))return 18;
            if(level==18 && "archive".equals(key))return 19;
            if(level==19 && "stat".equals(key))return 14;
            return 0;
        }
        if(level==11){
            if("owner".equals(key)||"member".equals(key)||"upper".equals(key))return 13;
            if("stat".equals(key)||"cnt_info".equals(key))return 14;
            if("content".equals(key))return 15;
        }
        return 0;
    }
    boolean wants(int level,String k){
        if(level==1)return k.equals("code");
        if(history!=null)return history.wants(level,k);
        if(level==2 && mode==STATS)return k.equals("following")||k.equals("follower")||k.equals("dynamic_count");
        if(level==2)return k.equals("no_more")||k.equals("numPages")||k.equals("has_more")||k.equals("offset")||k.equals("mid");
        if(level==18)return k.equals("type");
        if(level==11 && mode==DYNAMIC)return k.equals("visible");
        if(level==11 || level==19)return k.equals("aid")||k.equals("id")||k.equals("cover")||k.equals("duration_text")||
            k.equals("fav_state")||k.equals("media_count")||k.equals("type")||k.equals("goto")||k.equals("bv_id")||k.equals("bvid")||k.equals("title")||k.equals("author")||k.equals("duration")
            ||k.equals("pic")||k.equals("play")||k.equals("like")||k.equals("rcount")||k.equals("rpid_str")||k.equals("rpid");
        return level==12&&k.equals("count")||level==13&&(k.equals("name")||k.equals("uname"))
            ||level==14&&(k.equals("view")||k.equals("play"))||level==15&&k.equals("message");
    }
    void field(int level,String k,String v){
        if(level==1 && k.equals("code"))code=v;
        if(history!=null && level!=10){history.field(level,k,v,current);return;}
        if(level==2){
            if(mode==STATS && v.length()<=12 && VideoInfo.digits(v)){
                if(k.equals("following"))following=v;
                if(k.equals("follower"))followers=v;
                if(k.equals("dynamic_count"))posts=v;
            }
            if(k.equals("no_more"))more="false".equals(v);
            if(k.equals("numPages"))pages=v;
            if(k.equals("has_more"))more="true".equals(v)||"1".equals(v);
            if(mode==DYNAMIC && k.equals("offset"))offset=v;
            if(mode==RECOMMEND && k.equals("mid") && VideoInfo.digits(v))viewer=v;
        }
        if(level==12 && k.equals("count"))total=v;
        if(current==null)return;
        if(level==10){
            seen++;
            if(accepted()){
                boolean duplicate=false;
                if(!discussion() && mode!=FOLDERS)for(int i=0;i<count;i++)if(current.bv.equals(items[i].bv) &&
                    (history==null || current.watchCid.equals(items[i].watchCid)))duplicate=true;
                if(!duplicate)items[count++]=current;
            }
            current=null;
        }else if(level==13 && (k.equals("name")||k.equals("uname")))current.owner=Item.plain(v);
        else if(level==14 && (k.equals("view") || k.equals("play")))current.stat=views(v);
        else if(level==18 && k.equals("type"))video="MAJOR_TYPE_ARCHIVE".equals(v);
        else if(level==15 && k.equals("message") && discussion())current.title=Item.plain(v);
        else if(level==11 || level==19){
            if(k.equals("visible"))visible="true".equals(v);
            if((mode==RECOMMEND && k.equals("goto")) || (mode==FAVORITES && k.equals("type")))kind=v;
            if(mode==FOLDERS && k.equals("id") && AuthData.id(v))current.folder=v;
            if(mode==FOLDERS && k.equals("fav_state") && "1".equals(v))current.owner="已收藏";
            if(mode==FOLDERS && k.equals("media_count"))current.stat=number(v)+" 个内容";
            if(k.equals("aid") && AuthData.id(v))current.aid=v;
            if(k.equals("cover"))current.picture=Item.picture(v);
            if(k.equals("duration_text"))current.time=Item.time(v);
            if((k.equals("bvid")||k.equals("bv_id")) && v.equals(VideoInfo.normalize(v)))current.bv=v;
            if(k.equals("title") && !discussion())current.title=Item.title(v);
            if(k.equals("author"))current.owner=Item.plain(v);
            if(k.equals("duration"))current.time=Item.time(v);
            if(k.equals("pic"))current.picture=Item.picture(v);
            if(k.equals("play"))current.stat=views(v);
            if(k.equals("like"))current.stat=number(v)+" 赞";
            if(discussion() && (k.equals("rpid") || k.equals("rpid_str")) && AuthData.id(v))current.rpid=v;
            if(k.equals("rcount") && number(v)>0)current.time=v+" 回复";
        }
    }
    private boolean accepted(){
        if(history!=null)return history.accept(current);
        if(current.title.length()==0)return false;
        if(discussion())return true;
        if(mode==RELATED && current.bv.equals(query))return false;
        if(mode==FOLDERS)return current.folder.length()>0;
        if(mode==RECOMMEND && !kind.equals("av"))return false;
        if(mode==DYNAMIC && (!visible || !video))return false;
        if(mode==FAVORITES && (!kind.equals("2") || current.title.equals("已失效视频")))return false;
        return current.bv.length()>0;
    }
    static String views(String s){
        if(!VideoInfo.digits(s))return "";
        long v=number(s);
        if(v<10000)return v+" 播放";
        int unit=v>=100000000L?100000000:10000;
        long decimal=v/(unit/10)%10;
        return ""+(v/unit)+(decimal==0?"":"."+decimal)+(unit==10000?" 万":" 亿")+"播放";
    }
}

final class Item {
    String aid="",rpid="",folder="",watchCid="",bv="",title="",owner="",stat="",time="",picture="";
    int titleBreak,gridBreak,second;
    static String plain(String s){
        return s.replace('\n',' ').replace('\r',' ').replace('\t',' ').trim();
    }
    static String title(String s){
        StringBuffer out=new StringBuffer();
        for(int i=0;i<s.length();i++){
            if(s.startsWith("<em ",i)||s.startsWith("<em>",i)||s.startsWith("</em>",i)){
                int end=s.indexOf('>',i);if(end>=0){i=end;continue;}
            }
            if(s.startsWith("&amp;",i)){out.append('&');i+=4;}
            else if(s.startsWith("&quot;",i)){out.append('"');i+=5;}
            else if(s.startsWith("&#39;",i)){out.append('\'');i+=4;}
            else if(s.startsWith("&lt;",i)){out.append('<');i+=3;}
            else if(s.startsWith("&gt;",i)){out.append('>');i+=3;}
            else out.append(s.charAt(i));
        }
        return plain(out.toString());
    }
    static String time(String v){
        if(v.length()>9)return "";
        if(VideoInfo.digits(v)){
            int n=Integer.parseInt(v);
            return (n/60)+":"+(n%60<10?"0":"")+(n%60);
        }
        int at=v.indexOf(':');
        if(at<=0 || !VideoInfo.digits(v.substring(0,at)) || !VideoInfo.digits(v.substring(at+1)))return "";
        return v.length()-at==2?v.substring(0,at)+":0"+v.substring(at+1):v;
    }
    // Only small public archive thumbnails, always requested over pinned HTTPS.
    static String face(String url){
        String start="//";
        if(url.startsWith("https://"))start="https://";
        else if(url.startsWith("http://"))start="http://";
        if(!url.startsWith(start) || url.length()>160)return "";
        int slash=url.indexOf('/',start.length());
        if(slash<0)return "";
        String host=url.substring(start.length(),slash);
        if(!host.equals("i0.hdslb.com") && !host.equals("i1.hdslb.com") && !host.equals("i2.hdslb.com"))return "";
        String p=url.substring(slash);
        if(!p.startsWith("/bfs/face/") || p.length()<15 || p.indexOf("..")>=0)return "";
        for(int i=10;i<p.length();i++){
            char c=p.charAt(i);
            if(!(c>='a'&&c<='z'||c>='A'&&c<='Z'||c>='0'&&c<='9'||c=='-'||c=='_'||c=='.'))return "";
        }
        return p+"@40w_40h_1c.jpg";
    }
    static boolean avatar(String path){
        int at=path.indexOf('@');
        return at>0 && path.startsWith("/bfs/face/") && path.equals(face("https://"+ApiTLS.IMAGES+path.substring(0,at)));
    }
    static boolean validPicture(String path){
        int at=path.indexOf('@');
        return at>0 && path.equals(picture("https://"+ApiTLS.IMAGES+path.substring(0,at)));
    }
    static String picture(String url){
        int offset=url.startsWith("https://")?8:url.startsWith("http://")?7:url.startsWith("//")?2:0;
        int slash=url.indexOf('/',offset);
        if(offset==0 || slash<0 || url.length()>210)return "";
        String host=url.substring(offset,slash);
        if(!host.equals("i0.hdslb.com")&&!host.equals("i1.hdslb.com")&&!host.equals("i2.hdslb.com"))return "";
        String p=url.substring(slash);
        if(!p.startsWith("/bfs/archive/") || p.indexOf("..")>=0)return "";
        for(int i=13;i<p.length();i++){
            char c=p.charAt(i);
            if(!(c>='0'&&c<='9'||c>='a'&&c<='z'||c>='A'&&c<='Z'||c=='.'||c=='_'||c=='-'))return "";
        }
        return p+"@128w_72h_1c.jpg";
    }
}
