package app.biliberry;

import java.io.*;

/** Fixed routes and form fields. Only a foreground confirmation can submit one operation. */
final class Change {
    static final int LIKE=0,UNLIKE=1,ADD=2,REMOVE=3,QUEUE=4,UNQUEUE=5,COMMENT=6,COIN=7,FOLLOW=8,UNFOLLOW=9,
        COIN_LIKE=10,TRIPLE=11;
    private static final String[] titles={"点赞","取消点赞","加入收藏夹","移出收藏夹","加入稍后再看",
        "移出稍后再看","公开发布评论","投 1 枚硬币","关注 UP 主","取消关注 UP 主","投币并点赞","一键三连"};
    final int kind;
    final String aid,root,parent,name;
    private String message="";
    private boolean sent;
    Change(int type,String video,String first,String second,String label){
        kind=type;aid=video;root=first;parent=second;name=label;
    }
    boolean combined(){return kind==COIN_LIKE || kind==TRIPLE;}
    boolean spends(){return kind==COIN || combined();}
    boolean follows(){return kind==FOLLOW || kind==UNFOLLOW;}
    String title(){return titles[kind];}
    String preview(){return message;}
    boolean prepare(String text){
        if(sent)return false;
        message=text.trim();
        return kind!=COMMENT || message.length()>0 && message.length()<=200;
    }
    String path()throws IOException{
        switch(kind){
            case LIKE:case UNLIKE:return "/x/web-interface/archive/like";
            case ADD:case REMOVE:return "/x/v3/fav/resource/deal";
            case QUEUE:return "/x/v2/history/toview/add";
            case UNQUEUE:return "/x/v2/history/toview/del";
            case COMMENT:return "/x/v2/reply/add";
            case FOLLOW:case UNFOLLOW:return "/x/relation/modify";
            case TRIPLE:return "/x/web-interface/archive/like/triple";
            case COIN:case COIN_LIKE:return "/x/web-interface/coin/add";
        }
        throw new IOException("route");
    }
    private String fields()throws IOException{
        if(!AuthData.id(aid))throw new IOException("video");
        if(follows())return "fid="+aid+"&act="+(kind==FOLLOW?1:2)+"&re_src=11";
        String id="aid="+aid;
        if(kind==LIKE || kind==UNLIKE)return id+"&like="+(kind==LIKE?1:2);
        if(kind==TRIPLE)return id;
        if(kind==COIN || kind==COIN_LIKE)return id+"&multiply=1&select_like="+(kind==COIN?0:1);
        if(kind==QUEUE || kind==UNQUEUE)return id;
        if((kind==ADD || kind==REMOVE) && AuthData.id(root))
            return "rid="+aid+"&type=2&add_media_ids="+(kind==ADD?root:"")+"&del_media_ids="+(kind==REMOVE?root:"");
        if(kind==COMMENT && message.length()>0 && message.length()<=200){
            String form="type=1&oid="+aid+"&message="+Catalog.encode(message)+"&plat=1";
            if(root.length()==0 && parent.length()==0)return form;
            if(AuthData.id(root) && AuthData.id(parent))return form+"&root="+root+"&parent="+parent;
        }
        throw new IOException("form");
    }
    synchronized byte[] request(Account account)throws IOException{
        if(sent)throw new IOException("duplicate");
        if(follows() && aid.equals(account.mid))throw new IOException("self");
        String visitor=spends()?account.visitor():null;
        if(spends() && visitor==null)throw new IOException("LOGIN visitor");
        byte[] data=form(account,path(),fields(),spends()?videoPage():"https://www.bilibili.com/",visitor);
        sent=true;return data;
    }
    String videoPage()throws IOException{
        if(!spends() || !AuthData.id(aid))throw new IOException("video");
        return "https://www.bilibili.com/video/av"+aid+"/";
    }
    // A separate fixed route for actual player positions. No arbitrary form or URL from the caller.
    static byte[] history(Account account,String aid,String cid,int second)throws IOException{
        if(!AuthData.id(aid) || !AuthData.id(cid) || second < -1 || second>99999999)
            throw new IOException("history fields");
        return form(account,"/x/v2/history/report","aid="+aid+"&cid="+cid+"&progress="+second,"https://www.bilibili.com/",null);
    }
    private static byte[] form(Account account,String path,String fields,String referer,String visitor)throws IOException{
        String token=account.token();
        String body=fields+"&csrf="+token;
        String request="POST "+path+" HTTP/1.1\r\nHost: "+ApiTLS.HOST+"\r\nUser-Agent: BiliBerry/"+BiliBerry.VERSION+
            "\r\nOrigin: https://www.bilibili.com\r\nReferer: "+referer+"\r\nAccept: application/json\r\nCookie: SESSDATA="+
            account.credential()+"; bili_jct="+token+(visitor==null?"":"; buvid3="+visitor)+"\r\nContent-Type: application/x-www-form-urlencoded"+
            "\r\nAccept-Encoding: identity\r\nContent-Length: "+body.length()+"\r\nConnection: close\r\n\r\n"+body;
        return request.getBytes("UTF-8");
    }
    static void response(InputStream stream)throws IOException{response(stream,null);}
    static void response(InputStream stream,Change action)throws IOException{
        // Do not retain cookies, arbitrary messages or challenge URLs from a write.
        Reply reply=new Reply(stream,65536);
        reply.openBody();
        AuthData data=new AuthData();
        data.actionReply=true;
        new Fields(reply,data).decode();
        if(data.verification && ("-401".equals(data.code)||"-403".equals(data.code)))throw new IOException("API "+data.code+" verify");
        VideoInfo.checkCode(data.code);
        if(action!=null && action.combined() && data.partial)throw new IOException("partial");
    }
}
