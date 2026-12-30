package app.biliberry;

import java.io.IOException;

/** One bounded response. Only the visible fields survive JSON parsing. */
final class Catalog {
    static final int HOT=0,SEARCH=1,HISTORY=2,COMMENTS=3,LIMIT=10;
    static final int RECOMMEND=4,DYNAMIC=5,FOLDERS=6,FAVORITES=7;
    static final int THREAD=8,RELATED=9,LATER=10,DANMAKU=11,STATS=12;
    static final int FOLLOWING=13,FANS=14,UPLOADS=15,POSTS=16;
    static final int RELATION=17;
    static final int REGION=18,RANK=19,TRENDS=20,USERS=21,CARD=22,MEMBER_CARD=23,
        LIBRARY=24,SEASON=25,SERIES=26,PUBLIC_VIDEOS=27,PUBLIC_POSTS=28,EXPLORE=29,FILTERS=30;
    FilterList filters;
    int sort;
    String author="";
    final CreatorInfo creator;
    static boolean uploads(int m){return m==UPLOADS || m==PUBLIC_VIDEOS;}
    static boolean discoveryList(int m){
        return m==REGION || m==RANK || m==USERS || m==LIBRARY || m==SEASON || m==SERIES ||
            m==PUBLIC_VIDEOS || m==PUBLIC_POSTS;
    }
    static boolean videoList(int m){return m==REGION || m==RANK || m==SEASON || m==SERIES || uploads(m);}
    int liked=-1,coins=-1;
    static boolean profile(int m){return m>=FOLLOWING && m<=POSTS;}
    static boolean people(int m){return m==FOLLOWING || m==FANS || m==USERS;}
    static boolean cursor(int m){return m==HISTORY || m==DYNAMIC || m==POSTS || m==PUBLIC_POSTS;}
    String balance=null;
    String following="—",followers="—",posts="—";
    String offset="",viewer="";
    private final Discussion replies;
    private String kind="";
    static boolean personal(int m){return m==FILTERS || profile(m) || m==MEMBER_CARD || m==RELATION || m==HISTORY || m==STATS || m==LATER || m>=RECOMMEND && m<=FAVORITES;}
    boolean signedDiscussion;
    boolean personal(){return personal(mode) || signedDiscussion && discussion() && !duringPlayback;}
    boolean discussion(){return mode==COMMENTS || mode==THREAD;}
    final int mode,page;
    private final CloudHistory history;
    private final SpacePost post;
    private boolean restricted;
    final String query;
    final Item[] items;
    boolean duringPlayback;
    LiveSamples live; // Only set for an in-flight player segment.
    int count,base;
    boolean more;
    private String code="",pages="",total="";
    private int seen;
    private Item current;
    Catalog(int mode,String query,int page){
        this(mode,query,page,mode==LATER||mode==RANK?100:mode==DANMAKU?36:mode==SEARCH||mode==USERS||mode==DYNAMIC||mode==POSTS||mode==PUBLIC_POSTS||mode==RELATED?20:mode==COMMENTS && page==1?LIMIT+3:LIMIT);
    }
    Catalog(int mode,String query,int page,int size){
        history=mode==HISTORY?new CloudHistory():null;
        post=mode==POSTS || mode==PUBLIC_POSTS || mode==DYNAMIC?new SpacePost():null;
        replies=mode==COMMENTS || mode==THREAD?new Discussion():null;
        creator=mode==CARD || mode==MEMBER_CARD?new CreatorInfo():null;
        if(mode==FILTERS)filters=new FilterList();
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
        if(mode==SEARCH || mode==USERS)return Discovery.search(this);
        if(mode>=REGION)return Discovery.path(this);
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
        if(discussion())return Discussion.path(this);
        throw new IOException("query");
    }
    void parse(String json)throws IOException{
        new Fields(json,this).decode();
        finish();
    }
    void finish()throws IOException{
        VideoInfo.checkCode(code);
        if(mode==RELATION && (liked<0 || coins<0))throw new IOException("JSON relation");
        if(restricted)throw new IOException("API -352");
        if(creator!=null && (!query.equals(creator.mid) || creator.name.length()==0))throw new IOException("JSON creator");
        if(people(mode) || uploads(mode) || mode==LIBRARY || mode==SEASON || mode==SERIES)
            more=seen>0 && (VideoInfo.digits(total)?number(total)>page*LIMIT:seen>=LIMIT);
        // Newlist reports count=0 even on full pages.
        if(mode==REGION)more=seen>=LIMIT;
        if(mode==RECOMMEND)more=seen>0;
        if(mode==LATER || mode==RANK || mode==TRENDS)more=false;
        if(history!=null){
            offset=history.cursor();
            more=seen>0 && page<100 && CloudHistory.valid(offset) && !offset.equals(query);
        }
        if(post!=null)more=more && AuthData.id(offset) && !offset.equals(query) && page<100;
        if(mode==SEARCH || mode==USERS)more=VideoInfo.digits(pages)?number(pages)>page:seen>=items.length;
        if(replies!=null)more=replies.more(page);
        more=more && (count>0 || personal(mode) || post!=null) && page<999;
    }
    private static long number(String s){
        return s.length()<=17 && VideoInfo.digits(s)?Long.parseLong(s):0L;
    }
    int child(int level,String key){
        if(level==1 && "data".equals(key))return mode==RELATED?10:2;
        if(filters!=null){
            if(level==2 && "rule".equals(key)){filters.seen=true;return 60;}
            return level==60?61:0;
        }
        if(replies!=null)return replies.child(this,level,key);
        if(creator!=null)return creator.child(level,key);
        if(mode==TRENDS){
            if(level==2 && key.equals("trending"))return 43;
            if(level==43 && key.equals("list"))return 10;
        }
        if(mode==LIBRARY){
            if(level==2 && key.equals("items_lists"))return 44;
            if(level==44 && key.equals("page"))return 12;
            if(level==44 && (key.equals("seasons_list")||key.equals("series_list")))return 10;
            if(level==11 && key.equals("meta"))return 45;
        }
        if(level==2 && (mode==REGION || mode==SEASON || mode==SERIES)){
            if(key.equals("archives"))return 10;
            if(key.equals("page"))return 12;
        }
        if(uploads(mode)){
            if(level==2 && "list".equals(key))return 24;
            if(level==24 && "vlist".equals(key))return 10;
            if(level==2 && "page".equals(key))return 12;
        }
        if(history!=null){
            if(level==2 && "cursor".equals(key))return 22;
            if(level==11 && "history".equals(key))return 23;
        }
        if(level==2){
            if((mode==RECOMMEND && "item".equals(key)) || ((post!=null) && "items".equals(key))
                || (mode==FAVORITES && "medias".equals(key)) || ((mode==FOLDERS || people(mode)) && "list".equals(key)))return 10;
            if(((mode==HOT || mode==RANK || mode==LATER || mode==HISTORY) && "list".equals(key)) || ((mode==SEARCH || mode==USERS) && "result".equals(key)))return 10;
        }
        if(level==10 && count<items.length){
            if(history!=null)history.start();
            if(post!=null)post.start();
            current=new Item();kind="";return 11;
        }
        if(post!=null)return post.child(level,key);
        if(people(mode))return 0;
        if(level==11){
            if("owner".equals(key)||"member".equals(key)||"upper".equals(key))return 13;
            if("stat".equals(key)||"cnt_info".equals(key))return 14;
        }
        return 0;
    }
    boolean wants(int level,String k){
        if(level==1)return k.equals("code");
        if(filters!=null)return level==61 && ("filter".equals(k) || "type".equals(k));
        if(replies!=null)return replies.wants(level,k);
        if(creator!=null)return creator.wants(level,k);
        if(mode==TRENDS)return level==11 && k.equals("keyword");
        if(level==12 && k.equals("total"))return true;
        if(mode==LIBRARY)return level==45 && (k.equals("name")||k.equals("season_id")||
            k.equals("series_id")||k.equals("total")||k.equals("cover"));
        if(mode==USERS && (level==2 && k.equals("numPages") || level==11 &&
            (k.equals("usign") || k.equals("upic") || k.equals("fans"))))return true;
        if(mode==RELATION)return level==2 && (k.equals("like") || k.equals("coin"));
        if(people(mode))return level==2?k.equals("total"):level==11 && (k.equals("mid")||
            k.equals("uname")||k.equals("sign")||k.equals("face")||k.equals("attribute"));
        if(uploads(mode) && (level==11 && k.equals("length") || level==2 && k.equals("is_risk")))return true;
        if(post!=null && level!=2)return post.wants(level,k);
        if(history!=null)return history.wants(level,k);
        if(level==2 && mode==STATS)return k.equals("following")||k.equals("follower")||k.equals("dynamic_count");
        if(level==2)return k.equals("no_more")||k.equals("numPages")||k.equals("has_more")||k.equals("offset")||k.equals("mid");
        if(level==11)return k.equals("aid")||k.equals("id")||k.equals("cover")||k.equals("duration_text")||
            k.equals("fav_state")||k.equals("media_count")||k.equals("type")||k.equals("goto")||k.equals("bv_id")||k.equals("bvid")||k.equals("title")||k.equals("author")||k.equals("duration")
            ||k.equals("pic")||k.equals("play")||k.equals("like")||k.equals("rcount");
        return level==12&&k.equals("count")||level==13&&(k.equals("name")||k.equals("uname"))
            ||level==14&&(k.equals("view")||k.equals("play"));
    }
    void field(int level,String k,String v){
        if(level==1 && k.equals("code"))code=v;
        if(filters!=null){filters.field(level,k,v);return;}
        if(replies!=null){replies.field(this,level,k,v);return;}
        if(creator!=null){creator.field(level,k,v);return;}
        if(history!=null && level!=10){history.field(level,k,v,current);return;}
        if(level==2){
            if(mode==RELATION){
                if(k.equals("like"))liked="true".equals(v)||"1".equals(v)?1:"false".equals(v)||"0".equals(v)?0:-1;
                if(k.equals("coin"))coins=v.length()==1?"012".indexOf(v):-1;
                return;
            }
            if(people(mode) && k.equals("total"))total=v;
            if(uploads(mode) && k.equals("is_risk"))restricted="true".equals(v)||"1".equals(v);
            if(mode==STATS && v.length()<=12 && VideoInfo.digits(v)){
                if(k.equals("following"))following=v;
                if(k.equals("follower"))followers=v;
                if(k.equals("dynamic_count"))posts=v;
            }
            if(k.equals("no_more"))more="false".equals(v);
            if(k.equals("numPages"))pages=v;
            if(k.equals("has_more"))more="true".equals(v)||"1".equals(v);
            if((post!=null) && k.equals("offset"))offset=v;
            if(mode==RECOMMEND && k.equals("mid") && VideoInfo.digits(v))viewer=v;
        }
        if(level==12 && (k.equals("count") || k.equals("total")))total=v;
        if(current==null)return;
        if(level==10){
            seen++;
            if(accepted()){
                boolean duplicate=false;
                if(mode!=FOLDERS)for(int i=0;i<count;i++)if(current.same(items[i],mode))duplicate=true;
                if(!duplicate){
                    if(mode==RANK)current.title=seen+"  "+current.title;
                    items[count++]=current;
                }
            }
            current=null;
        }else if(mode==TRENDS && level==11 && k.equals("keyword") && !v.equals("null") && v.length()<=48){
            current.title=Item.plain(v);current.entryId=current.title;
        }else if(mode==LIBRARY && level==45){
            if(k.equals("name"))current.title=Item.plain(v);
            if(k.equals("cover"))current.picture=Item.picture(v);
            if(k.equals("total"))current.stat=number(v)+" 个视频";
            if((k.equals("season_id") || k.equals("series_id")) && AuthData.id(v)){
                boolean season=k.equals("season_id");
                current.entryId=(season?"s":"r")+v;
                current.owner=season?"合集":"系列";
            }
        }else if(post!=null)post.field(level,k,v,current);
        else if(people(mode)){
            if(level!=11)return;
            if(k.equals("mid") && AuthData.id(v))current.entryId=v;
            if(k.equals("uname"))current.title=Item.title(v);
            if(k.equals("usign") && !v.equals("null"))current.owner=Item.plain(v);
            if(k.equals("upic"))current.picture=Item.face(v);
            if(k.equals("fans") && VideoInfo.digits(v))current.stat=number(v)+" 粉丝";
            if(k.equals("face"))current.picture=Item.face(v);
            if(k.equals("sign") && !v.equals("null"))current.owner=Item.plain(v);
            if(k.equals("attribute") && v.equals("6"))current.stat="互相关注";
        }else if(level==13 && (k.equals("name")||k.equals("uname")))current.owner=Item.plain(v);
        else if(level==14 && (k.equals("view") || k.equals("play")))current.stat=views(v);
        else if(level==11){
            if((mode==RECOMMEND && k.equals("goto")) || (mode==FAVORITES && k.equals("type")))kind=v;
            if(mode==FOLDERS && k.equals("id") && AuthData.id(v))current.folder=v;
            if(mode==FOLDERS && k.equals("fav_state") && "1".equals(v))current.owner="已收藏";
            if(mode==FOLDERS && k.equals("media_count"))current.stat=number(v)+" 个内容";
            if(k.equals("aid") && AuthData.id(v))current.aid=v;
            // Search may return an empty cover after pic. Keep a valid pic in either field order.
            if(k.equals("pic") || (k.equals("cover") && current.picture.length()==0)){
                String picture=Item.picture(v);
                if(picture.length()>0)current.picture=picture;
            }
            if(k.equals("duration_text"))current.time=Item.time(v);
            if((k.equals("bvid")||k.equals("bv_id")) && v.equals(VideoInfo.normalize(v)))current.bv=v;
            if(k.equals("title"))current.title=Item.title(v);
            if(k.equals("author"))current.owner=Item.plain(v);
            if(k.equals("duration"))current.time=Item.time(v);
            if(uploads(mode) && k.equals("length"))current.time=Item.time(v);
            if(k.equals("play"))current.stat=views(v);
            if(k.equals("like"))current.stat=number(v)+" 赞";
            if(k.equals("rcount") && number(v)>0)current.time=v+" 回复";
        }
    }
    private boolean accepted(){
        if(history!=null)return history.accept(current);
        if(post!=null)return post.accept(current,mode==DYNAMIC);
        if(current.title.length()==0)return false;
        if(people(mode) || mode==LIBRARY || mode==TRENDS)return current.entryId.length()>0;
        if(mode==RELATED && current.bv.equals(query))return false;
        if(mode==FOLDERS)return current.folder.length()>0;
        if(mode==RECOMMEND && !kind.equals("av"))return false;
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
    String entryId="",location="",discussion="";
    boolean pinned;
    Photos photos;
    void addPhoto(String url){
        String path=Photos.path(url);
        if(path.length()==0)return;
        if(photos==null)photos=new Photos();
        photos.add(path);
    }
    boolean same(Item other,int mode){
        if(Catalog.people(mode) || mode==Catalog.DYNAMIC || mode==Catalog.POSTS || mode==Catalog.PUBLIC_POSTS || mode==Catalog.LIBRARY || mode==Catalog.TRENDS)return entryId.equals(other.entryId);
        return bv.equals(other.bv) && (mode!=Catalog.HISTORY || watchCid.equals(other.watchCid));
    }
    String aid="",rpid="",folder="",watchCid="",bv="",title="",owner="",stat="",time="",picture="";
    int dmMode=1;
    int titleBreak,gridBreak,second,color=0xFFFFFF;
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
        if(!host.equals("i0.hdslb.com")&&!host.equals("i1.hdslb.com")&&!host.equals("i2.hdslb.com")&&!host.equals("archive.biliimg.com"))return "";
        String p=url.substring(slash);
        if(!p.startsWith("/bfs/archive/") || p.indexOf("..")>=0)return "";
        for(int i=13;i<p.length();i++){
            char c=p.charAt(i);
            if(!(c>='0'&&c<='9'||c>='a'&&c<='z'||c>='A'&&c<='Z'||c=='.'||c=='_'||c=='-'))return "";
        }
        return p+"@128w_72h_1c.jpg";
    }
}
