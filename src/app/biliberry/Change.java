package app.biliberry;

import java.io.*;

/** Fixed routes and form fields. Only a foreground confirmation can submit one operation. */
final class Change {
    static final int LIKE=0,UNLIKE=1,ADD=2,REMOVE=3,QUEUE=4,UNQUEUE=5,COMMENT=6,COIN=7;
    private static final String[] titles={"点赞","取消点赞","加入收藏夹","移出收藏夹","加入稍后再看",
        "移出稍后再看","公开发布评论","投 1 枚硬币"};
    final int kind;
    final String aid,root,parent,name;
    private String message="";
    private boolean sent;
    Change(int type,String video,String first,String second,String label){
        kind=type;aid=video;root=first;parent=second;name=label;
    }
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
            case COIN:return "/x/web-interface/coin/add";
        }
        throw new IOException("route");
    }
    private String fields()throws IOException{
        if(!AuthData.id(aid))throw new IOException("video");
        String id="aid="+aid;
        if(kind==LIKE || kind==UNLIKE)return id+"&like="+(kind==LIKE?1:2);
        if(kind==COIN)return id+"&multiply=1&select_like=0";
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
        byte[] data=form(account,path(),fields());
        sent=true;return data;
    }
    // A separate fixed route for actual player positions. No arbitrary form or URL from the caller.
    static byte[] history(Account account,String aid,String cid,int second)throws IOException{
        if(!AuthData.id(aid) || !AuthData.id(cid) || second < -1 || second>99999999)
            throw new IOException("history fields");
        return form(account,"/x/v2/history/report","aid="+aid+"&cid="+cid+"&progress="+second);
    }
    private static byte[] form(Account account,String path,String fields)throws IOException{
        String token=account.token();
        String body=fields+"&csrf="+token;
        String request="POST "+path+" HTTP/1.1\r\nHost: "+ApiTLS.HOST+"\r\nUser-Agent: BiliBerry/"+BiliBerry.VERSION+
            "\r\nOrigin: https://www.bilibili.com\r\nReferer: https://www.bilibili.com/\r\nCookie: SESSDATA="+
            account.credential()+"; bili_jct="+token+"\r\nContent-Type: application/x-www-form-urlencoded"+
            "\r\nAccept-Encoding: identity\r\nContent-Length: "+body.length()+"\r\nConnection: close\r\n\r\n"+body;
        return request.getBytes("UTF-8");
    }
    static void response(InputStream stream)throws IOException{
        AuthData data=AuthData.read(stream,false);
        if(data.redirect)throw new IOException("redirect");
    }
}
