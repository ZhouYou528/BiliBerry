package app.biliberry;

import java.io.*;
import java.nio.file.*;

public final class AccountTest {
    static int checks;
    static void ok(boolean value){if(!value)throw new AssertionError("account "+checks);checks++;}
    static AuthData read(String raw,boolean exchange)throws Exception{
        return AuthData.read(new ByteArrayInputStream(raw.getBytes("UTF-8")),exchange);
    }
    static AuthData data(String json,String extra)throws Exception{
        String raw="{\"code\":0,\"data\":"+json+"}";
        return read("HTTP/1.1 200 OK\r\n"+extra+"Content-Length: "+raw.getBytes("UTF-8").length+"\r\n\r\n"+raw,false);
    }
    static final String key="0123456789abcdef0123456789abcdef";
    static final String image="https://i0.hdslb.com/bfs/wbi/"+key+".png";
    static final String session="sample%2Bfixture%3D";
    static AuthData nav()throws Exception{
        return data("{\"isLogin\":true,\"mid\":701,\"uname\":\"测试账号\",\"wbi_img\":{\"img_url\":\""+image+"\",\"sub_url\":\""+image+"\"}}","");
    }
    static AuthData ticket()throws Exception{
        return data("{\"url\":\"https://account.bilibili.com/h5/account-h5/auth/scan-web?navhide=1&callback=close&qrcode_key="+key+"\",\"qrcode_key\":\""+key+"\"}","");
    }
    static Catalog page(int mode,String data)throws Exception{
        Catalog c=new Catalog(mode,"",1);
        new Fields(new ByteArrayInputStream(("{\"code\":0,\"data\":"+data+"}").getBytes("UTF-8")),c).decode();
        c.finish();return c;
    }
    static void login()throws Exception{
        AuthData qr=ticket();qr.checkQR();
        for(String bad:new String[]{qr.url+"#fragment",qr.url+"&qrcode_key=bad",qr.url.replace("account.bilibili.com","account.bilibili.com.invalid"),
                qr.url.replace("callback=close","callback=bad"),qr.url.replace(key,"wrong")}){
            AuthData test=ticket();test.url=bad;
            try{test.checkQR();throw new AssertionError();}catch(IOException e){checks++;}
        }
        for(String state:new String[]{"86101","86090","86038","0"}){
            AuthData a=data("{\"code\":"+state+",\"refresh_token\":\"ignored\",\"url\":\"\"}","");
            ok(a.state.equals(state) && a.credential().length()==0);
        }
        String header="Set-Cookie: "+"SESSDATA"+"="+session+"; Domain=.bilibili.com; Path=/; Secure\r\n";
        AuthData success=data("{\"code\":0}","set-cookie: unused=ignore; Path=/\r\n"+header);
        ok(success.credential().equals(session));
        AuthData cross=read("HTTP/1.1 302 Found\r\nLocation: https://www.bilibili.com/\r\n"+header+"\r\n",true);
        ok(cross.redirect && cross.credential().equals(session));
        ok(data("{\"code\":0}",header.replace("Secure","Max-Age=0")).credential().equals(""));
        String target="https://passport.biligame.com"+AuthData.CROSS+"ticket=example";
        ok(AuthData.exchangeHost(target).equals(ApiTLS.GAME));
        for(String bad:new String[]{target.replace(".com/",".com.bad/"),target.replace("ticket","token"),target.replace("https","http"),target+"\r\nHeader: x"}){
            try{AuthData.exchangeHost(bad);throw new AssertionError();}catch(IOException e){checks++;}
        }
        for(String bad:new String[]{"","x\r\nFoo: x","x y","x;another=z","x,z"})ok(!AuthData.cookie(bad));
        Account account=new Account(nav(),success.credential());
        ok(account.name.equals("测试账号") && account.mid.equals("701"));
        ok(account.path(new Catalog(Catalog.FOLDERS,"",2)).contains("up_mid=701&pn=2&ps=10"));
        ok(account.path(new Catalog(Catalog.FAVORITES,"23",1)).contains("media_id=23&pn=1"));
        ok(account.path(new Catalog(Catalog.DYNAMIC,"123456",2)).endsWith("type=video&offset=123456"));
        String mix=AuthData.mix(image,image);
        ok(Account.recommendation(0,1720000000L,mix).endsWith("w_rid=afaab4961b9c98041d83347db7f3c318"));
        for(int mode:new int[]{0,1,2,3,5,7,8}){
            try{account.path(new Catalog(mode,"123&x=y",1));throw new AssertionError();}catch(IOException e){checks++;}
        }
        account.clear();
        try{account.credential();throw new AssertionError();}catch(IOException e){ok("API -101".equals(e.getMessage()));}
        try{new Account(new AuthData(),session);throw new AssertionError();}catch(IOException e){checks++;}
    }
    static final String video="\"title\":\"示例视频\",\"bvid\":\""+VideoInfo.ID+"\"";
    static final String dynamic="{\"visible\":true,\"modules\":{\"module_author\":{\"name\":\"UP主\"},\"module_dynamic\":{\"major\":{\"type\":\"MAJOR_TYPE_ARCHIVE\",\"archive\":{"+video+",\"duration_text\":\"3:01\",\"stat\":{\"play\":\"231\"}}}}}}";
    static final String folders="{\"has_more\":true,\"list\":[{\"id\":234,\"fid\":2,\"title\":\"默认收藏夹\",\"media_count\":45},{\"id\":235,\"title\":\"收藏夹二\"}]}";
    static final String favorites="{\"has_more\":false,\"medias\":[{\"type\":12,"+video+"},{\"type\":2,"+video+",\"upper\":{\"name\":\"作者\"},\"cnt_info\":{\"play\":132},\"duration\":110}]}";
    static void feeds()throws Exception{
        Catalog rec=page(Catalog.RECOMMEND,"{\"mid\":701,\"item\":[{\"goto\":\"ad\","+video+"},{\"goto\":\"av\","+video+",\"owner\":{\"name\":\"作者\"}}]}");
        ok(rec.viewer.equals("701") && rec.count==1 && rec.items[0].owner.equals("作者") && rec.more);
        Catalog d=page(Catalog.DYNAMIC,"{\"has_more\":true,\"offset\":\"9999\",\"items\":["+dynamic.replace("true","false")+","+dynamic.replace("MAJOR_TYPE_ARCHIVE","MAJOR_TYPE_DRAW")+","+dynamic+"]}");
        ok(d.count==1 && d.more && d.offset.equals("9999") && d.items[0].time.equals("3:01"));
        ok(d.items[0].owner.equals("UP主") && d.items[0].stat.equals("231 播放"));
        ok(!page(Catalog.DYNAMIC,"{\"has_more\":true,\"offset\":\"bad&x\",\"items\":[]}").more);
        ok(page(Catalog.DYNAMIC,"{\"has_more\":true,\"offset\":\"111\",\"items\":[]}").more);
        Catalog f=page(Catalog.FOLDERS,folders);
        ok(f.count==2 && f.more && f.items[0].folder.equals("234") && f.items[0].stat.equals("45 个内容"));
        Catalog v=page(Catalog.FAVORITES,favorites);
        ok(v.count==1 && !v.more && v.items[0].owner.equals("作者") && v.items[0].time.equals("1:50"));
        ok(!page(Catalog.FAVORITES,"{\"medias\":null,\"has_more\":false}").more);
        ok(page(Catalog.FAVORITES,favorites.replace("示例视频","已失效视频")).count==0);
    }
    static final String person="{\"mid\":42,\"uname\":\"小明\",\"face\":\"https://i1.hdslb.com/bfs/face/test.jpg\",\"sign\":\"签名\",\"attribute\":6}";
    static final String spaceVideo="{\"id_str\":\"901\",\"type\":\"DYNAMIC_TYPE_AV\",\"modules\":{\"module_author\":{\"pub_time\":\"昨天\"},"
        +"\"module_dynamic\":{\"major\":{\"archive\":{"+video+"}},\"desc\":{\"text\":\"新作\"}}}}";
    static final String spaceText="{\"id_str\":\"902\",\"type\":\"DYNAMIC_TYPE_WORD\",\"modules\":{\"module_dynamic\":{\"desc\":{\"text\":\"日常\"}}}}";
    static final String videoForward="{\"type\":\"DYNAMIC_TYPE_FORWARD\",\"id_str\":\"911\",\"orig\":"+
        spaceVideo.replace(VideoInfo.ID,"BV1234567890").replace("\"archive\":{","\"archive\":{\"cover\":\"https://i1.hdslb.com/bfs/archive/abc.jpg\",")+"}";
    static final String uploads="{\"page\":{\"count\":12},\"list\":{\"vlist\":[{"+video+",\"author\":\"小明\",\"length\":\"3:10\"}]}}";
    static void profile()throws Exception{
        Account user=new Account(nav(),session);
        for(int mode:new int[]{Catalog.FOLLOWING,Catalog.FANS,Catalog.UPLOADS,Catalog.POSTS,Catalog.RELATION}){
            Catalog invalid=new Catalog(mode,"42&mid=100",2);
            ok(invalid.personal());
            try{user.path(invalid);throw new AssertionError();}catch(IOException good){checks++;}
            try{invalid.path();throw new AssertionError();}catch(IOException good){checks++;}
        }
        for(int mode:new int[]{Catalog.FOLLOWING,Catalog.FANS}){
            Catalog data=page(mode,"{\"total\":11,\"list\":["+person+","+person+","+person.replace("42","43")+",{\"uname\":\"missing\"}]}");
            ok(data.count==2 && data.more && data.items[0].entryId.equals("42") && data.items[1].entryId.equals("43"));
            ok(data.items[0].title.equals("小明") && data.items[0].owner.equals("签名") && Item.avatar(data.items[0].picture));
            ok(user.path(data).equals("/x/relation/"+(mode==Catalog.FOLLOWING?"followings":"fans")+"?vmid=701&pn=1&ps=10"));
            Catalog second=new Catalog(mode,"",2);
            second.parse("{\"code\":0,\"data\":{\"total\":11,\"list\":["+person+","+person.replace("42","44")+"]}}");
            ok(!second.more && FeedPages.join(data,second).count==3);
            ok(!page(mode,"{\"total\":1001,\"list\":[]}").more);
        }
        Catalog videos=page(Catalog.UPLOADS,uploads);
        ok(videos.count==1 && videos.more && videos.items[0].time.equals("3:10"));
        ok(user.path(videos).matches("/x/space/wbi/arc/search\\?mid=701&order=pubdate&pn=1&ps=10&wts=[0-9]+&w_rid=[a-f0-9]{32}"));
        ok(user.path(new Catalog(Catalog.UPLOADS,"42",2)).contains("mid=42&order=pubdate&pn=2&ps=10"));
        try{page(Catalog.UPLOADS,"{\"is_risk\":true}");throw new AssertionError();}catch(IOException ex){ok("API -352".equals(ex.getMessage()));}
        String forward="{\"type\":\"DYNAMIC_TYPE_FORWARD\",\"id_str\":\"904\",\"orig\":"+spaceText+"}";
        Catalog items=page(Catalog.POSTS,"{\"offset\":\"779\",\"has_more\":true,\"items\":["+spaceText+","+spaceVideo+","+
            spaceText.replace("902","903").replace("WORD","DRAW")+","+forward+","+spaceText+","+
            spaceText.replace("\"902\"","\"909\",\"visible\":false")+"]}");
        ok(items.more && items.count==4 && items.items[0].title.equals("日常"));
        ok(items.items[1].stat.equals("昨天") && items.items[1].bv.equals(VideoInfo.ID) && items.items[1].title.equals("新作 · 示例视频"));
        ok(items.items[2].owner.equals("图文") && items.items[3].title.equals("原动态  日常"));
        String hidden=videoForward.substring(0,videoForward.length()-2).replace("911","912")+",\"visible\":false}}";
        String broken=videoForward.replace("911","913").replace("BV1234567890","bad");
        Catalog quoted=page(Catalog.POSTS,"{\"items\":["+videoForward+","+hidden+","+broken+","+forward+"]}");
        ok(quoted.count==4 && quoted.items[0].bv.equals("BV1234567890") && Item.validPicture(quoted.items[0].picture));
        ok(quoted.items[0].title.equals("原动态  新作 · 示例视频") && quoted.items[1].title.equals("转发动态"));
        for(int i=1;i<4;i++)ok(quoted.items[i].bv.length()==0 && quoted.items[i].picture.length()==0);
        ok(user.path(items).contains("feed/space?host_mid=701&") && user.path(new Catalog(Catalog.POSTS,items.offset,2)).endsWith("&offset=779"));
        ok(!page(Catalog.POSTS,"{\"offset\":\"bad&x\",\"has_more\":true,\"items\":[]}").more);
        Catalog rel=page(Catalog.RELATION,"{\"like\":true,\"coin\":2}");
        VideoInfo repost=VideoInfo.parse("{\"code\":0,\"data\":{"+video+",\"copyright\":2,\"owner\":{\"mid\":701},"
            +"\"pages\":[{\"cid\":1,\"duration\":42},{\"cid\":2,\"duration\":33}]}}",VideoInfo.ID);
        ok(repost.select(1).coinLimit==1 && "701".equals(repost.select(1).authorMid));
        ok(rel.liked==1 && rel.coins==2 && user.path(new Catalog(Catalog.RELATION,"123",1)).equals("/x/web-interface/archive/relation?aid=123"));
        for(String bad:new String[]{"{}","{\"like\":null,\"coin\":0}","{\"like\":true,\"coin\":3}","{\"like\":0}"}){
            try{page(Catalog.RELATION,bad);throw new AssertionError();}catch(IOException good){checks++;}
        }
        System.out.println("PASS / personal routes, people IDs, uploads, space timeline, quoted posts and relation validation");
    }
    public static void main(String[] args)throws Exception{
        login();feeds();profile();
        byte[] api=Files.readAllBytes(Paths.get(args[0],"api-checked.der"));
        byte[] game=Files.readAllBytes(Paths.get(args[0],"login-game-checked.der"));
        ok(ApiTLS.trusted(ApiTLS.PASSPORT,api) && !ApiTLS.trusted(ApiTLS.GAME,api));
        ok(ApiTLS.trusted(ApiTLS.GAME,game) && !ApiTLS.trusted(ApiTLS.HOST,game));
        System.out.println("PASS / "+checks+" login, ticket, origin, account, cursor and folder checks");
    }
}
