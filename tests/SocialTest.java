package app.biliberry;
import java.io.*;

/** Fixtures only. Never submit a request to a real account. */
public final class SocialTest {
    static int checks;
    static void ok(boolean pass){if(!pass)throw new AssertionError("social "+checks);checks++;}
    interface Trial {void run()throws Exception;}
    static void reject(Trial trial)throws Exception{
        try{trial.run();throw new AssertionError("accepted "+checks);}
        catch(IOException expected){checks++;}
    }
    static ByteArrayInputStream body(String text)throws Exception{
        String msg="HTTP/1.1 200 OK\r\nContent-Length: "+text.getBytes("UTF-8").length+"\r\n\r\n"+text;
        return new ByteArrayInputStream(msg.getBytes("UTF-8"));
    }
    static void account()throws Exception{
        String key=AccountTest.key;
        AuthData nav=AccountTest.data("{\"isLogin\":true,\"mid\":701,\"uname\":\"测试\","
            +"\"face\":\"http://i0.hdslb.com/bfs/face/abcde.jpg\",\"level_info\":{\"current_level\":5},"
            +"\"money\":17.5,\"vipStatus\":1}","Set-Cookie: bili_jct="+key+"; Secure\r\n");
        Account user=new Account(nav,AccountTest.session,nav.token());
        ok(user.face.endsWith("@40w_40h_1c.jpg") && Item.avatar(user.face));
        ok(user.coins.equals("17.5") && user.member.equals("大会员") && user.level.equals("5"));
        ok(Item.face("https://other.example/bfs/face/test.png").length()==0);
        ok(Item.face("https://i0.hdslb.com/bfs/face/../1.jpg").length()==0);
        ok(Item.face("https://i0.hdslb.com/bfs/face/test.jpg?x=1").length()==0);
        Catalog stats=AccountTest.page(Catalog.STATS,"{\"following\":3,\"follower\":5,\"dynamic_count\":0}");
        ok("3".equals(stats.following) && "5".equals(stats.followers) && "0".equals(stats.posts));
        ok(user.path(stats).equals("/x/web-interface/nav/stat"));
        ok(user.path(new Catalog(Catalog.FOLDERS,"42",3)).endsWith("&type=2&rid=42"));
        reject(()->user.path(new Catalog(Catalog.FOLDERS,"3&rid=5",1)));
        String item="{\"history\":{\"bvid\":\""+VideoInfo.ID+"\",\"business\":\"archive\",\"cid\":88,\"page\":2,\"part\":\"Part\"},"
            +"\"title\":\"Title\",\"author_name\":\"UP\",\"duration\":120,\"progress\":36}";
        String page="{\"list\":["+item+","+item.replace("\"cid\":88","\"cid\":89").replace(":36}",":-1}")+","
            +item.replace("archive","live")+"],\"cursor\":{\"max\":83,\"business\":\"archive\",\"view_at\":12345}}";
        Catalog hist=AccountTest.page(Catalog.HISTORY,page);
        ok(hist.count==2 && hist.more && hist.items[0].title.startsWith("P2") && hist.items[0].second==36);
        ok(hist.items[0].watchCid.equals("88") && hist.items[0].owner.equals("UP"));
        ok(hist.items[1].second==0 && hist.items[1].stat.equals("已看完"));
        ok(hist.personal() && user.path(hist).equals("/x/web-interface/history/cursor?type=archive&ps=10"));
        ok(user.path(new Catalog(Catalog.HISTORY,hist.offset,2)).endsWith("&max=83&view_at=12345&business=archive"));
        reject(()->user.path(new Catalog(Catalog.HISTORY,"83/1/other&flag=1",2)));
        reject(()->user.path(new Catalog(Catalog.HISTORY,"",2)));
        reject(()->hist.path());
        Catalog loop=new Catalog(Catalog.HISTORY,hist.offset,2);
        loop.parse("{\"code\":0,\"data\":"+page+"}");ok(!loop.more);
        ok(!AccountTest.page(Catalog.HISTORY,"{\"list\":[]}").more);
        Catalog later=AccountTest.page(Catalog.LATER,"{\"list\":[{\"aid\":42,"+AccountTest.video+"}]}");
        ok(later.count==1 && later.items[0].aid.equals("42") && user.path(later).equals("/x/v2/history/toview"));
        Catalog thread=AccountTest.page(Catalog.THREAD,"{\"page\":{\"count\":40},\"replies\":[{\"rpid_str\":\"1234567890123456\","
            +"\"member\":{\"uname\":\"AB\"},\"content\":{\"message\":\"yes\"}}]}");
        ok(thread.count==1 && thread.more && thread.items[0].rpid.equals("1234567890123456"));
        ok(new Catalog(Catalog.THREAD,"5/6",2).path().endsWith("&oid=5&root=6"));
        reject(()->new Catalog(Catalog.THREAD,"5/6&oid=7",2).path());
        Catalog rel=AccountTest.page(Catalog.RELATED,"[{"+AccountTest.video+"}]");
        ok(rel.count==1 && !rel.more);
        String[] fragments={"aid=42&like=1","aid=42&like=2","&add_media_ids=9&del_media_ids=",
            "&add_media_ids=&del_media_ids=9","aid=42","aid=42","&message=%E4%B8%AD%20%26&plat=1&root=9&parent=8",
            "aid=42&multiply=1&select_like=0"};
        for(int i=0;i<8;i++){
            Change change=new Change(i,"42","9","8","sample");
            ok(change.prepare(" 中 & "));
            String req=new String(change.request(user),"UTF-8");
            String form=req.substring(req.indexOf("\r\n\r\n")+4);
            ok(req.startsWith("POST "+change.path()+" HTTP/1.1\r\nHost: api.bilibili.com\r\n"));
            ok(req.contains("Content-Length: "+form.length()+"\r\n") && form.contains(fragments[i]) && form.endsWith("&csrf="+key));
            ok(req.contains("Cookie: SESSDATA="+AccountTest.session+"; bili_jct="+key+"\r\n"));
            reject(()->change.request(user));
        }
        for(int second:new int[]{0,36,-1}){
            String upload=new String(Change.history(user,"42","88",second),"UTF-8");
            ok(upload.startsWith("POST /x/v2/history/report HTTP/1.1\r\nHost: api.bilibili.com\r\n"));
            ok(upload.endsWith("\r\n\r\naid=42&cid=88&progress="+second+"&csrf="+key));
            ok(upload.contains("Cookie: SESSDATA="+AccountTest.session+"; bili_jct="+key+"\r\n"));
        }
        reject(()->Change.history(user,"42","8&csrf=bad",56));
        reject(()->Change.history(user,"0","88",10));
        reject(()->Change.history(user,"42","88",-2));
        reject(()->Change.history(new Account(nav,"test",""),"42","88",0));
        Change comment=new Change(Change.COMMENT,"42","","","");
        ok(!comment.prepare("   ") && !comment.prepare(new String(new char[201]).replace('\0','a')));
        reject(()->comment.request(user));
        reject(()->new Change(Change.COIN,"1&aid=2","","","").request(user));
        reject(()->new Change(Change.ADD,"1","2&3","","").request(user));
        reject(()->new Change(Change.LIKE,"1","","","").request(new Account(nav,"test","bad")));
        Change.response(body("{\"code\":0,\"data\":null}"));
        reject(()->Change.response(body("{\"code\":-111}")));
        reject(()->Change.response(body("{}")));
        user.clear();reject(()->user.token());
    }
    static void route(){
        CdnPreference p=new CdnPreference();
        String a="upos-one.bilivideo.com",b="upos-two.bilivideo.com";
        ok(!p.preferBackup(a,b,1));
        p.record(a,3123,10);ok(p.preferBackup(a,b,11));
        p.record(b,2900,12);ok(!p.preferBackup(a,b,13));
        p.record(b,600,15);ok(p.preferBackup(a,b,16));
        p.record(b,-1,17);ok(!p.preferBackup(a,b,18));
        ok(p.preferBackup(a,b,120018) && !p.preferBackup(a,b,900011));
        p.record(a,-1,900020);ok(p.preferBackup(a,b,900030) && !p.preferBackup(a,b,900010));
        ok(!p.preferBackup(a,"other.invalid",900040) && !p.preferBackup(a,a,900040));
    }
    static void var(ByteArrayOutputStream out,int v){
        while((v&~127)!=0){out.write((v&127)|128);v>>>=7;}out.write(v);
    }
    static void segment()throws Exception{
        Catalog c=new Catalog(Catalog.DANMAKU,"55/720",2);
        ok(c.path().endsWith("&oid=55&segment_index=2") && !c.more);
        reject(()->new Catalog(Catalog.DANMAKU,"55/720",3).path());
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        for(int i=359;i>=-1;i--){
            ByteArrayOutputStream row=new ByteArrayOutputStream();
            row.write(16);var(row,(360+i)*1000);row.write(58);row.write(1);row.write('a');
            row.write(24);row.write(1);out.write(10);var(out,row.size());row.writeTo(out);
        }
        Danmaku.read(new ByteArrayInputStream(out.toByteArray()),c);
        ok(c.count==36 && c.items[0].owner.equals(VideoInfo.clock(369)) && c.items[35].owner.equals(VideoInfo.clock(719)));
        Catalog stream=new Catalog(Catalog.DANMAKU,"55/720",2,120);
        stream.live=new LiveSamples(120);
        final Catalog snapshot=new Catalog(Catalog.DANMAKU,"55/720",2,120);
        Danmaku.read(new ByteArrayInputStream(out.toByteArray()){
            public int read(){
                if(pos>count/2 && snapshot.count==0){
                    ok(stream.live.copyTo(snapshot) && snapshot.count>0 && snapshot.count<120);
                    ok(!stream.live.copyTo(snapshot));
                }
                return super.read();
            }
        },stream);
        ok(snapshot.count>0 && stream.live.copyTo(snapshot) && snapshot.count==120);
        for(int i=0;i<120;i++)ok(snapshot.items[i]==stream.items[i]);
        ok(stream.count==120 && stream.items[0].second==362 && stream.items[119].second==719);
        for(int i=1;i<stream.count;i++)ok(stream.items[i].second>stream.items[i-1].second);
        Catalog empty=new Catalog(Catalog.DANMAKU,"42/800",1);empty.path();
        Danmaku.read(new ByteArrayInputStream(new byte[]{10,5,24,7,58,1,'x'}),empty);
        ok(empty.count==0 && empty.more);
        ByteArrayOutputStream colours=new ByteArrayOutputStream();
        int[] values={0x0066FF,0,0xFFFFFF,0xFF0000,-1};
        for(int i=0;i<values.length;i++){
            ByteArrayOutputStream row=new ByteArrayOutputStream();
            row.write(16);var(row,i*10000);row.write(58);row.write(1);row.write('b');
            row.write(40);var(row,values[i]);colours.write(10);var(colours,row.size());row.writeTo(colours);
        }
        Danmaku.read(new ByteArrayInputStream(colours.toByteArray()),empty);
        ok(empty.count==5 && c.items[0].color==0xFFFFFF);
        for(int i=0;i<values.length;i++)ok(empty.items[i].color==(i==4?0xFFFFFF:values[i]));
        for(byte[] bad:new byte[][]{{10,8,16},{10,2,58,10},{0},{10,-1,-1,-1,-1,9},{123,125}})
            reject(()->Danmaku.read(new ByteArrayInputStream(bad),empty));
    }
    public static void main(String[] args)throws Exception{
        account();route();segment();
        System.out.println("PASS / "+checks+" profile, actions, route and timed text checks");
    }
}
