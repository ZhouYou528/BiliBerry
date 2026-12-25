package app.biliberry;

import java.io.*;
import bbl21.bc.crypto.digests.MD5Digest;
import bbl21.bc.util.encoders.Hex;

/** Live credentials are valid only for the fixed period starting at QR confirmation. */
final class Account {
    final String name,mid,face,level,member;
    String coins;
    private String session,csrf;
    // Only a buvid3 supplied by the pinned web origin for this account. Never persisted.
    private String webVisitor;
    synchronized String visitor()throws IOException{
        credential();
        return webVisitor;
    }
    synchronized void rememberVisitor(String value)throws IOException{
        credential();
        if(!AuthData.validVisitor(value))throw new IOException("LOGIN visitor");
        webVisitor=value;
    }
    private final String mix;
    private int fresh;
    final long created;
    boolean remembered;
    Account(AuthData nav,String value)throws IOException{this(nav,value,"");}
    Account(AuthData nav,String value,String token)throws IOException{
        this(nav,value,token,System.currentTimeMillis());
    }
    Account(AuthData nav,String value,String token,long created)throws IOException{
        this.created=created;
        if(expired())throw new IOException("API -101");
        csrf=AuthData.validToken(token)?token:"";
        if(!nav.logged || !AuthData.id(nav.mid) || !AuthData.cookie(value))throw new IOException("LOGIN verify");
        mid=nav.mid;name=nav.name.length()==0?"我的账号":Item.plain(nav.name);
        face=Item.face(nav.face);level=nav.level;coins=nav.coins;
        member=nav.vip?"大会员":"";
        session=value;mix=AuthData.mix(nav.image,nav.sub);
    }
    static final long AGE=30L*86400000L;
    static boolean valid(long then,long now){return then>0 && now>=then && now-then<AGE;}
    boolean expired(){return !valid(created,System.currentTimeMillis());}
    synchronized boolean remember(){
        remembered=session!=null && !expired() && SavedLogin.save(created,mid,session,csrf);
        return remembered;
    }
    synchronized void clear(){session=null;csrf="";webVisitor=null;}
    synchronized String token()throws IOException{
        credential();
        if(csrf.length()==0)throw new IOException("LOGIN token");
        return csrf;
    }
    synchronized String credential()throws IOException{
        if(session==null || expired())throw new IOException("API -101");
        return session;
    }
    // Only fixed read routes are allowed here. Writes have separate, fixed forms.
    synchronized String path(Catalog page)throws IOException{
        credential();
        if(page.page<1 || page.page>999)throw new IOException("page");
        switch(page.mode){
        case Catalog.FILTERS:
            if(page.page!=1 || page.duringPlayback || page.query.length()!=0)throw new IOException("route");
            return "/x/dm/filter/user";
        case Catalog.COMMENTS:case Catalog.THREAD:
            if(!page.signedDiscussion || page.duringPlayback)throw new IOException("route");
            return Discussion.path(page);
        case Catalog.MEMBER_CARD:
            if(page.page!=1)throw new IOException("page");
            return Discovery.card(page.query);
        case Catalog.RELATION:
            if(page.page!=1 || !AuthData.id(page.query))throw new IOException("video");
            return "/x/web-interface/archive/relation?aid="+page.query;
        case Catalog.FOLLOWING:
        case Catalog.FANS:
            if(page.query.length()!=0)throw new IOException("relation");
            return "/x/relation/"+(page.mode==Catalog.FANS?"fans":"followings")+
                "?vmid="+mid+"&pn="+page.page+"&ps=10";
        case Catalog.UPLOADS:
            String author=page.query.length()==0?mid:page.query;
            return uploads(page,author,mix);
        case Catalog.POSTS:
            if(page.page>100 || (page.page==1?page.query.length()!=0:!AuthData.id(page.query)))
                throw new IOException("offset");
            String timeline=page.author.length()==0?mid:page.author;
            if(!AuthData.id(timeline))throw new IOException("author");
            return "/x/polymer/web-dynamic/v1/feed/space?host_mid="+timeline+"&timezone_offset=-480"+
                (page.page==1?"":"&offset="+page.query);
        case Catalog.HISTORY:return CloudHistory.path(page);
        case Catalog.STATS:return "/x/web-interface/nav/stat";
        case Catalog.LATER:
            return "/x/v2/history/toview";
        case Catalog.RECOMMEND:
            if(mix.length()==0)throw new IOException("LOGIN feed");
            return recommendation(fresh++,System.currentTimeMillis()/1000L,mix);
        case Catalog.DYNAMIC:
            if(page.query.length()!=0 && !AuthData.id(page.query))throw new IOException("offset");
            return "/x/polymer/web-dynamic/v1/feed/all?type=all&offset="+page.query;
        case Catalog.FOLDERS:
            if(page.query.length()>0 && !AuthData.id(page.query))throw new IOException("folder target");
            return "/x/v3/fav/folder/created/list?up_mid="+mid+"&pn="+page.page+"&ps=10"+
                (page.query.length()>0?"&type=2&rid="+page.query:"");
        case Catalog.FAVORITES:
            if(!AuthData.id(page.query))throw new IOException("folder");
            return "/x/v3/fav/resource/list?media_id="+page.query+"&pn="+page.page+"&ps=10&order=mtime&platform=web";
        default:throw new IOException("route");
        }
    }
    // Callers supply fixed fields in WBI lexicographic order.
    private static String uploads(Catalog page,String author,String mix)throws IOException{
        if(!AuthData.id(author) || mix.length()!=32)
            throw new IOException("author");
        return signed("/x/space/wbi/arc/search","mid="+author+"&order="+Discovery.uploadOrder(page.sort)+"&pn="+page.page+
            "&ps=10&wts="+System.currentTimeMillis()/1000L,mix);
    }
    static String recommendation(int index,long seconds,String mix)throws IOException{
        String q="fresh_idx="+index+"&fresh_type=4&ps=10&wts="+seconds;
        return signed("/x/web-interface/wbi/index/top/feed/rcmd",q,mix);
    }
    private static String signed(String path,String q,String mix)throws IOException{
        byte[] bytes=(q+mix).getBytes("UTF-8");
        MD5Digest md=new MD5Digest();md.update(bytes,0,bytes.length);
        byte[] digest=new byte[md.getDigestSize()];md.doFinal(digest,0);
        return path+"?"+q+"&w_rid="+new String(Hex.encode(digest),"UTF-8");
    }
}

/** Parse only the values needed for QR login and account verification. No refresh credentials. */
final class AuthData {
    static final String QR="/x/passport-login/web/qrcode/";
    static final String CROSS="/x/passport-login/web/crossDomain?";
    static final String NAV="/x/web-interface/nav";
    private static final String SCAN="https://account.bilibili.com/h5/account-h5/auth/scan-web?";
    String code="",state="",url="",key="",session="",name="",mid="",image="",sub="";
    boolean logged,redirect,vip,actionReply,verification,partial;
    String face="",level="",coins="";
    private String csrf="";
    static boolean validVisitor(String value){
        if(value==null || value.length()<2 || value.length()>128)return false;
        for(int i=0;i<value.length();i++){
            char c=value.charAt(i);
            if(!(c>='0'&&c<='9'||c>='a'&&c<='z'||c>='A'&&c<='Z'||c=='_'||c=='-'))return false;
        }
        return true;
    }
    static boolean validToken(String s){
        if(s==null || s.length()!=32)return false;
        for(int i=0;i<s.length();i++)if("0123456789abcdefABCDEF".indexOf(s.charAt(i))<0)return false;
        return true;
    }
    String token(){
        if(csrf.length()>0)return csrf;
        if(printable(url) && (url.startsWith("https://passport.bilibili.com/") || url.startsWith("https://www.bilibili.com/"))){
            String v=param(url,"bili_jct");if(validToken(v))return v;
        }
        return "";
    }
    static boolean id(String s){return s.length()<=20 && VideoInfo.digits(s) && !s.equals("0");}
    static boolean printable(String s){
        if(s.length()==0 || s.length()>3000)return false;
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
            if(c<33 || c>126 || c=='#' || c=='\\' || c=='"')return false;
        }
        return true;
    }
    static boolean cookie(String s){
        return s!=null && s.length()<=1024 && printable(s) && s.indexOf(';')<0 && s.indexOf(',')<0;
    }
    static String param(String url,String name){
        int start=url.indexOf('?');
        if(start<0)return "";
        String prefix=name+"=",found=null;
        while(start>=0){
            int end=url.indexOf('&',start+1);
            if(url.startsWith(prefix,start+1)){
                if(found!=null)return "";
                found=url.substring(start+1+prefix.length(),end<0?url.length():end);
            }
            start=end;
        }
        return found==null?"":found;
    }
    void checkQR()throws IOException{
        if(!printable(url) || url.length()>384 || !url.startsWith(SCAN) ||
            !key.equals(param(url,"qrcode_key")) || !"close".equals(param(url,"callback")) ||
            key.length()<16 || key.length()>96)throw new IOException("LOGIN format");
        for(int i=0;i<key.length();i++){
            char c=key.charAt(i);
            if(!(c>='0'&&c<='9'||c>='a'&&c<='z'||c>='A'&&c<='Z'||c=='-'||c=='_'))
                throw new IOException("LOGIN format");
        }
    }
    static String exchangeHost(String link)throws IOException{
        if(printable(link) && param(link,"ticket").length()>0){
            if(link.startsWith("https://"+ApiTLS.PASSPORT+CROSS))return ApiTLS.PASSPORT;
            if(link.startsWith("https://"+ApiTLS.GAME+CROSS))return ApiTLS.GAME;
        }
        throw new IOException("LOGIN exchange");
    }
    void acceptCookie(String value)throws IOException{
        if(value.startsWith("bili_jct=")){
            int stop=value.indexOf(';');
            String token=value.substring(9,stop<0?value.length():stop);
            csrf=validToken(token) && value.toLowerCase().indexOf("max-age=0")<0?token:"";
            return;
        }
        if(!value.startsWith("SESSDATA="))return;
        int end=value.indexOf(';');
        String v=value.substring(9,end<0?value.length():end);
        if(v.length()==0 || value.toLowerCase().indexOf("max-age=0")>=0){session="";return;}
        if(!cookie(v))throw new IOException("LOGIN cookie");
        session=v;
    }
    String credential(){
        if(session.length()>0)return session;
        if(printable(url) && (url.startsWith("https://passport.bilibili.com/") ||
            url.startsWith("https://www.bilibili.com/"))){
            String value=param(url,"SESSDATA");
            if(cookie(value))return value;
        }
        return "";
    }
    static AuthData read(InputStream in,boolean exchange)throws IOException{
        Reply reply=new Reply(in,65536);
        AuthData data=new AuthData();reply.openBody(data);
        if(!data.redirect && !exchange){
            new Fields(reply,data).decode();
            VideoInfo.checkCode(data.code);
        }
        return data;
    }
    boolean wants(int level,String k){
        if(actionReply)return level==1 && (k.equals("code") || k.equals("message") || k.equals("msg")) ||
            level==22 && k.length()==0 || level==2 && (k.equals("like") || k.equals("coin") || k.equals("fav"));
        if(level==1)return k.equals("code");
        if(level==21)return k.equals("current_level");
        if(level==2)return k.equals("face")||k.equals("vipStatus")||k.equals("money")||k.equals("url")||k.equals("qrcode_key")||k.equals("code")||
            k.equals("isLogin")||k.equals("uname")||k.equals("mid");
        return level==3 && (k.equals("img_url")||k.equals("sub_url"));
    }
    void field(int level,String k,String v){
        if(level==1 && k.equals("code"))code=v;
        if(actionReply){
            if(level==2 && wants(level,k) && ("false".equals(v)||"0".equals(v)))partial=true;
            if(level==22 && v.startsWith("verify_captcha") ||
                level==1 && (k.equals("message") || k.equals("msg")) &&
                (v.indexOf("验证码")>=0 || v.indexOf("人机验证")>=0 || v.indexOf("安全验证")>=0))
                verification=true;
            return;
        }
        if(level==2){
            if(k.equals("url"))url=v;
            if(k.equals("qrcode_key"))key=v;
            if(k.equals("code"))state=v;
            if(k.equals("face"))face=v;
            if(k.equals("vipStatus"))vip=v.equals("1");
            if(k.equals("money") && v.length()<=15){
                int point=v.indexOf('.');
                if(VideoInfo.digits(v) || point>0 && VideoInfo.digits(v.substring(0,point)) && VideoInfo.digits(v.substring(point+1)))coins=v;
            }
            if(k.equals("isLogin"))logged=v.equals("true");
            if(k.equals("uname"))name=v;
            if(k.equals("mid"))mid=v;
        }
        if(level==21 && k.equals("current_level") && v.length()<=2 && VideoInfo.digits(v))this.level=v;
        if(level==3 && k.equals("img_url"))image=v;
        if(level==3 && k.equals("sub_url"))sub=v;
    }
    private static String stem(String url){
        int start=url.lastIndexOf('/')+1,end=url.indexOf('.',start);
        return end-start==32?url.substring(start,end):"";
    }
    static String mix(String image,String sub){
        String both=stem(image)+stem(sub);
        if(both.length()!=64)return "";
        int[] order={46,47,18,2,53,8,23,32,15,50,10,31,58,3,45,35,27,43,5,49,33,9,42,19,29,28,14,39,12,38,41,13};
        StringBuffer b=new StringBuffer();
        for(int i=0;i<order.length;i++)b.append(both.charAt(order[i]));
        return b.toString();
    }
}
