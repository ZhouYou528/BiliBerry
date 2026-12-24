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
    public static void main(String[] args)throws Exception{
        login();feeds();
        byte[] api=Files.readAllBytes(Paths.get(args[0],"api-checked.der"));
        byte[] game=Files.readAllBytes(Paths.get(args[0],"login-game-checked.der"));
        ok(ApiTLS.trusted(ApiTLS.PASSPORT,api) && !ApiTLS.trusted(ApiTLS.GAME,api));
        ok(ApiTLS.trusted(ApiTLS.GAME,game) && !ApiTLS.trusted(ApiTLS.HOST,game));
        System.out.println("PASS / "+checks+" login, ticket, origin, account, cursor and folder checks");
    }
}
