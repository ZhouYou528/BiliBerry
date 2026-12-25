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
    static void code(String payload,String expected)throws Exception{
        try{Change.response(body(payload));throw new AssertionError("accepted rejected write");}
        catch(IOException e){ok(expected.equals(e.getMessage()));}
    }
    static void episodes()throws Exception{
        String id=VideoInfo.ID, second="BV1234567890";
        String json="{\"code\":0,\"data\":{\"bvid\":\""+id+"\",\"title\":\"标题\",\"pages\":[{\"cid\":1,\"duration\":10},{\"cid\":2,\"duration\":20}],"+
            "\"ugc_season\":{\"sections\":[{\"episodes\":[{\"bvid\":\""+id+"\",\"title\":\"第一集\"},{\"bvid\":\"bad\"}]},"+
            "{\"episodes\":[{\"bvid\":\""+id+"\"},{\"arc\":{\"bvid\":\""+second+"\",\"title\":\"第二集\"}}]}]}}}";
        VideoInfo v=VideoInfo.parse(json.replace("\"pages\"","\"staff\":[{\"title\":\"主创\",\"name\":\"小莓\"},{\"name\":\"小蓝\",\"title\":\"配音\"}],\"pages\""),id);
        ok(v.team.equals("主创 小莓  ·  配音 小蓝") && v.team.equals(v.select(1).team));
        ok(v.hasAlbum() && v.album.count==2 && v.albumIndex()==0 && v.nextPart()==1);
        ok(v.select(1).album==v.album && v.select(1).nextPart()<0 && v.select(1).nextEpisode().equals(second));
        ok(v.album.names[1].equals("第二集"));
        v.id=second;ok(v.nextEpisode().length()==0);
        for(int i=0;i<145;i++){v.album.start();v.album.field(34,"bvid","BV2000000"+(100+i));v.album.finish();}
        ok(v.album.count==128 && v.album.limited);
        CaptionTrack sub=new CaptionTrack();
        ok(CaptionTrack.route(v).endsWith("bvid="+second+"&cid=1"));
        for(String bad:new String[]{"https://fake.invalid/test","//aisubtitle.hdslb.com.fake/x","http://aisubtitle.hdslb.com/a","//aisubtitle.hdslb.com/x\r\nCookie:test"})
            ok(CaptionTrack.checked(bad).equals(""));
        sub.read(body("{\"code\":0,\"data\":{\"subtitle\":{\"subtitles\":["+
            "{\"lan\":\"en\",\"subtitle_url\":\"//aisubtitle.hdslb.com/en\"},"+
            "{\"subtitle_url\":\"https://aisubtitle.hdslb.com/zh?q=1\",\"lan\":\"ai-zh\"}]}}}"),true);
        ok(sub.path().equals("/zh?q=1"));
        sub.read(body("{\"body\":[{\"from\":0.100,\"to\":1.25,\"content\":\"你\\n好\"},{\"from\":2,\"to\":3,\"content\":\"second\"},"+
            "{\"from\":3,\"to\":2,\"content\":\"ignore\"}]}"),false);
        ok(sub.at(99).equals("") && sub.at(100).equals("你 好") && sub.at(1250).equals(""));
        ok(sub.at(2500).equals("second") && sub.at(1249).equals("你 好") && sub.at(3000).equals(""));
        CaptionTrack empty=new CaptionTrack();
        empty.read(body("{\"code\":0,\"data\":{\"subtitle\":{\"subtitles\":[]}}}"),true);
        ok(empty.empty() && empty.path().equals(""));
        reject(()->empty.read(body("{\"code\":-101}"),true));
        System.out.println("PASS / album traversal, limits, per-part captions, host checks, timing boundaries and reverse seeks");
    }
    static void community()throws Exception{
        String image="http://i0.hdslb.com/bfs/new_dyn/abcd.jpg";
        String msg="{\"rpid_str\":\"789\",\"rcount\":3,\"like\":12,\"member\":{\"avatar\":\"https://i2.hdslb.com/bfs/face/test.png\",\"uname\":\"小莓\"},"+
            "\"reply_control\":{\"location\":\"IP属地：广东\"},\"content\":{\"message\":\"置顶消息\",\"pictures\":[{\"img_src\":\""+image+"\"},{\"img_src\":\""+image+"\"}]}}";
        String other="{\"rpid\":456,\"content\":{\"message\":\"普通评论\"},\"replies\":["+msg+"]}";
        String fixture="{\"code\":0,\"data\":{\"page\":{\"count\":12},\"replies\":["+other+","+msg+"],\"top_replies\":["+msg+"],\"upper\":{\"top\":"+msg+"}}}";
        Catalog comments=new Catalog(Catalog.COMMENTS,"123",1);comments.parse(fixture);
        ok(comments.more && comments.count==2 && comments.items[0].pinned && !comments.items[1].pinned);
        Item first=comments.items[0];
        ok(first.owner.equals("小莓") && Item.avatar(first.picture) && first.location.equals("IP属地：广东"));
        Catalog duplicate=new Catalog(Catalog.COMMENTS,"123",1);
        duplicate.parse(fixture.replace("\"replies\":["+other+","+msg,"\"replies\":["+other+","+msg.replace("IP属地：广东","")));
        ok(duplicate.items[0].location.equals("IP属地：广东"));
        ok(first.time.equals("3 回复") && first.stat.equals("12 赞") && first.photos.count==1);
        ok(Photos.valid(first.photos.large(0)) && Photos.valid(first.photos.thumb()));
        ok(!Photos.valid(first.photos.large(0)+"?x") && !Photos.valid("/bfs/face/123.jpg"+Photos.SIZE));
        for(String bad:new String[]{"https://i0.hdslb.com.other/bfs/album/a.jpg","http://i0.hdslb.com/bfs/new_dyn/../../a.jpg",image+"?x",image+"@0w",image+"\r\nX"})ok(Photos.path(bad).length()==0);
        for(int i=0;i<18;i++)first.addPhoto(image+i);
        ok(first.photos.count==9);
        ok(comments.items[1].photos==null && comments.items[1].location.length()==0);
        Catalog later=new Catalog(Catalog.COMMENTS,"123",2);later.parse(fixture);
        ok(!later.more && later.count==2 && !later.items[1].pinned);
        Catalog second=new Catalog(Catalog.THREAD,"17:456/789",1);second.parse(fixture);
        ok(second.path().contains("type=17&pn=1&ps=10&oid=456&root=789") && !second.items[1].pinned);
        reject(()->new Catalog(Catalog.COMMENTS,"0:42",1).path());
        reject(()->new Catalog(Catalog.THREAD,"17:42&oid=5/8",1).path());
        String draw="{\"id_str\":\"322\",\"type\":\"DYNAMIC_TYPE_DRAW\",\"basic\":{\"comment_type\":11,\"comment_id_str\":\"99\"},"+
            "\"modules\":{\"module_author\":{\"name\":\"作者\"},\"module_dynamic\":{\"desc\":{\"text\":\"看图\"},\"major\":{\"draw\":{\"items\":[{\"src\":\""+image+"\"}]}}}}}";
        String quote="{\"id_str\":\"323\",\"type\":\"DYNAMIC_TYPE_FORWARD\",\"orig\":"+draw+"}";
        Catalog feed=AccountTest.page(Catalog.DYNAMIC,"{\"items\":["+draw+","+quote+","+quote.replace("323","324").replace("\"orig\":{","\"orig\":{\"visible\":false,")+","+AccountTest.dynamic+"],\"offset\":\"777\",\"has_more\":true}");
        ok(feed.more && feed.count==4 && feed.items[0].discussion.equals("11:99") && feed.items[0].owner.startsWith("作者"));
        ok(feed.items[0].picture.endsWith("@128w_72h_1c.jpg") && feed.items[0].title.equals("看图"));
        ok(feed.items[1].photos.count==1 && feed.items[1].title.contains("原动态") && feed.items[1].discussion.length()==0);
        ok(feed.items[2].photos==null && !feed.items[2].title.contains("看图") && feed.items[3].bv.equals(VideoInfo.ID));
        System.out.println("PASS / pinned comment deduplication, locations, avatars, safe gallery, nested replies, mixed and hidden posts");
    }
    static void account()throws Exception{
        community();
        episodes();
        String key=AccountTest.key;
        AuthData nav=AccountTest.data("{\"isLogin\":true,\"mid\":701,\"uname\":\"测试\","
            +"\"face\":\"http://i0.hdslb.com/bfs/face/abcde.jpg\",\"level_info\":{\"current_level\":5},"
            +"\"money\":17.5,\"vipStatus\":1}","Set-Cookie: bili_jct="+key+"; Secure\r\n");
        Account user=new Account(nav,AccountTest.session,nav.token());
        Catalog restricted=new Catalog(Catalog.COMMENTS,"123",1);
        reject(()->user.path(restricted));
        restricted.signedDiscussion=true;
        ok(restricted.personal() && user.path(restricted).equals(restricted.path()));
        restricted.duringPlayback=true;ok(!restricted.personal());reject(()->user.path(restricted));
        Catalog invalidTarget=new Catalog(Catalog.COMMENTS,"17:43&cid=4",1);
        invalidTarget.signedDiscussion=true;reject(()->user.path(invalidTarget));
        ok(user.visitor()==null);
        reject(()->new Change(Change.COIN,"42","","","").request(user));
        for(String bad:new String[]{"",null,"x y","x;another=z","x\r\nCookie: name","a/b"})reject(()->user.rememberVisitor(bad));
        user.rememberVisitor("unit-visitor");
        ok(new Account(nav,AccountTest.session,key).visitor()==null);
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
            ok(req.contains("Cookie: SESSDATA="+AccountTest.session+"; bili_jct="+key+(i==Change.COIN?"; buvid3=unit-visitor":"")+"\r\n"));
            if(i==Change.COIN){
                ok(form.equals("aid=42&multiply=1&select_like=0&csrf="+key));
                ok(req.contains("\r\nReferer: https://www.bilibili.com/video/av42/\r\n"));
                ok(change.videoPage().equals("https://www.bilibili.com/video/av42/"));
            }
            reject(()->change.request(user));
        }
        for(int mode:new int[]{Change.COIN_LIKE,Change.TRIPLE}){
            Change act=new Change(mode,"42","","","test");
            String req=new String(act.request(user),"UTF-8");
            ok(req.contains("; buvid3=unit-visitor\r\n"));
            ok(act.spends() && act.combined() && req.contains("Referer: https://www.bilibili.com/video/av42/"));
            if(mode==Change.TRIPLE)ok(req.startsWith("POST /x/web-interface/archive/like/triple ") && req.endsWith("\r\n\r\naid=42&csrf="+key));
            else ok(req.startsWith("POST /x/web-interface/coin/add ") && req.endsWith("aid=42&multiply=1&select_like=1&csrf="+key));
            reject(()->act.request(user));
            reject(()->Change.response(body("{\"code\":0,\"data\":{\"like\":false,\"coin\":true}}"),act));
            Change.response(body("{\"code\":0,\"data\":{\"like\":true,\"coin\":true,\"fav\":true}}"),act);
        }
        for(int second:new int[]{0,36,-1}){
            String upload=new String(Change.history(user,"42","88",second),"UTF-8");
            ok(!upload.contains("buvid3"));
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
        code("{\"code\":-401,\"message\":\"private text\",\"data\":{\"url\":\"https://example.invalid/\"}}","API -401");
        code("{\"code\":-401,\"data\":{\"decisions\":[\"verify_captcha_level2\"]}}","API -401 verify");
        code("{\"code\":-401,\"message\":\"请进行安全验证\"}","API -401 verify");
        code("{\"code\":-401,\"data\":{\"other\":\"verify_captcha_level2\"}}","API -401");
        code("{\"code\":34004,\"message\":\"验证码\"}","API 34004");
        code("{\"code\":-101}","API -101");
        reject(()->new Change(Change.COIN,"1?token=x","","","").videoPage());
        code("{\"code\":-403,\"message\":\"请进行安全验证\"}","API -403 verify");
        code("{\"code\":-403,\"message\":\"private text\"}","API -403");
        user.clear();reject(()->user.token());reject(()->user.visitor());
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
