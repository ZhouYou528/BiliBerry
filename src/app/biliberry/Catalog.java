package app.biliberry;

import java.io.IOException;

/** One bounded response. Only the visible fields survive JSON parsing. */
final class Catalog {
    static final int HOT=0,SEARCH=1,HISTORY=2,COMMENTS=3,LIMIT=10;
    final int mode,page;
    final String query;
    final Item[] items;
    int count;
    boolean more;
    private String code="",pages="",total="";
    private int seen;
    private Item current;
    Catalog(int mode,String query,int page){
        this.mode=mode;this.query=query;this.page=page;items=new Item[mode==SEARCH?20:LIMIT];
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
        if(mode==COMMENTS && VideoInfo.digits(query) && query.length()<=20)
            return "/x/v2/reply?type=1&sort=2&pn="+page+"&ps=10&oid="+query;
        throw new IOException("query");
    }
    void parse(String json)throws IOException{
        new Fields(json,this).decode();
        VideoInfo.checkCode(code);
        if(mode==SEARCH)more=VideoInfo.digits(pages)?number(pages)>page:seen>=items.length;
        if(mode==COMMENTS)more=VideoInfo.digits(total)?number(total)>page*LIMIT:seen>=items.length;
        more=more && count>0 && page<999;
    }
    private static long number(String s){
        return s.length()<=17 && VideoInfo.digits(s)?Long.parseLong(s):0L;
    }
    int child(int level,String key){
        if(level==1 && "data".equals(key))return 2;
        if(level==2){
            if((mode==HOT && "list".equals(key)) || (mode==SEARCH && "result".equals(key))
                || (mode==COMMENTS && "replies".equals(key)))return 10;
            if(mode==COMMENTS && "page".equals(key))return 12;
        }
        if(level==10 && seen<items.length){current=new Item();return 11;}
        if(level==11){
            if("owner".equals(key)||"member".equals(key))return 13;
            if("stat".equals(key))return 14;
            if("content".equals(key))return 15;
        }
        return 0;
    }
    boolean wants(int level,String k){
        if(level==1)return k.equals("code");
        if(level==2)return k.equals("no_more")||k.equals("numPages");
        if(level==11)return k.equals("bvid")||k.equals("title")||k.equals("author")||k.equals("duration")
            ||k.equals("pic")||k.equals("play")||k.equals("like")||k.equals("rcount");
        return level==12&&k.equals("count")||level==13&&(k.equals("name")||k.equals("uname"))
            ||level==14&&k.equals("view")||level==15&&k.equals("message");
    }
    void field(int level,String k,String v){
        if(level==1 && k.equals("code"))code=v;
        if(level==2){
            if(k.equals("no_more"))more="false".equals(v);
            if(k.equals("numPages"))pages=v;
        }
        if(level==12 && k.equals("count"))total=v;
        if(current==null)return;
        if(level==10){
            seen++;
            if(mode==COMMENTS?current.title.length()>0:current.bv.length()>0 && current.title.length()>0){
                boolean duplicate=false;
                if(mode!=COMMENTS)for(int i=0;i<count;i++)if(current.bv.equals(items[i].bv))duplicate=true;
                if(!duplicate)items[count++]=current;
            }
            current=null;
        }else if(level==13 && (k.equals("name")||k.equals("uname")))current.owner=Item.plain(v);
        else if(level==14 && k.equals("view"))current.stat=views(v);
        else if(level==15 && k.equals("message") && mode==COMMENTS)current.title=Item.plain(v);
        else if(level==11){
            if(k.equals("bvid") && v.equals(VideoInfo.normalize(v)))current.bv=v;
            if(k.equals("title") && mode!=COMMENTS)current.title=Item.title(v);
            if(k.equals("author"))current.owner=Item.plain(v);
            if(k.equals("duration"))current.time=Item.time(v);
            if(k.equals("pic"))current.picture=Item.picture(v);
            if(k.equals("play"))current.stat=views(v);
            if(k.equals("like"))current.stat=number(v)+" 赞";
            if(k.equals("rcount") && number(v)>0)current.time=v+" 回复";
        }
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
    String watchCid="",bv="",title="",owner="",stat="",time="",picture="";
    int titleBreak;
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
