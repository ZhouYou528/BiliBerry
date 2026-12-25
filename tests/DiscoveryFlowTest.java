package app.biliberry;

import net.rim.device.api.ui.Graphics;
import net.rim.device.api.ui.TouchEvent;

/** Real screen stack, keyboard and touch routing. FeedTask and FeedSocket are fixtures. */
final class DiscoveryFlowTest {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static void press(Home h,String keys){KeyboardTest.press(h,keys);}
    static FeedTask pending(int mode){
        FeedTask q=FeedTask.last;
        if(q.page.mode!=mode)throw new AssertionError("expected "+mode+" got "+q.page.mode);
        return q;
    }
    static Catalog deliver(int mode,String data)throws Exception{
        FeedTask q=pending(mode);
        q.page.parse("{\"code\":0,\"data\":"+data+"}");
        q.owner.finish(q,q.page,false,null);
        return q.page;
    }
    static String card(String id,String relation){
        return "{\"card\":{\"mid\":\""+id+"\",\"name\":\"UP\",\"attention\":6,\"level_info\":{\"current_level\":4}},"+
            "\"follower\":123,\"like_num\":89,\"archive_count\":8"+relation+"}";
    }
    static final String video="{\"title\":\"原视频\",\"bvid\":\"BV1234567890\"}";
    static final String people="{\"result\":[{\"uname\":\"<em>小明</em>\",\"mid\":42,\"fans\":123}],\"numPages\":1}";
    static void routes()throws Exception{
        Account a=new Account(AccountTest.nav(),AccountTest.session,AccountTest.key);
        String[] order={"","click","pubdate","dm","stow"};
        for(int i=0;i<order.length;i++){
            Catalog search=new Catalog(Catalog.SEARCH,"A & B",3);search.sort=i;
            ok(search.path().contains("page=3&page_size=20&keyword=A%20%26%20B"));
            ok(i==0?!search.path().contains("&order="):search.path().endsWith("&order="+order[i]));
        }
        String[] uploads={"pubdate","click","stow"};
        for(int i=0;i<uploads.length;i++){
            Catalog user=new Catalog(Catalog.UPLOADS,"42",2);user.sort=i;
            Catalog guest=new Catalog(Catalog.PUBLIC_VIDEOS,"42",2);guest.sort=i;
            String params="mid=42&order="+uploads[i]+"&pn=2&ps=10";
            ok(a.path(user).contains(params+"&wts=") && guest.path().endsWith(params));
            ok(user.personal() && !guest.personal());
        }
        for(String id:Discovery.IDS)
            ok(new Catalog(Catalog.REGION,id,1).path().endsWith("rid="+id+"&pn=1&ps=10"));
        for(Catalog invalid:new Catalog[]{new Catalog(Catalog.REGION,"-1",1),new Catalog(Catalog.SEASON,"42/5?x",1),
            new Catalog(Catalog.SERIES,"42/5/6",1),new Catalog(Catalog.CARD,"1&mid=2",1),
            new Catalog(Catalog.MEMBER_CARD,"42",1),new Catalog(Catalog.PUBLIC_VIDEOS,"42&ps=100",1),
            new Catalog(Catalog.PUBLIC_POSTS,"",2),new Catalog(Catalog.RANK,"",2)}){
            try{invalid.path();throw new AssertionError();}catch(java.io.IOException expected){}
        }
        try{new Catalog(Catalog.CARD,"42",1).parse("{\"code\":0,\"data\":"+card("43","")+"}");
            throw new AssertionError();}catch(java.io.IOException expected){}
        try{new Change(Change.FOLLOW,a.mid,"","","self").request(a);throw new AssertionError();}
        catch(java.io.IOException expected){}
        StringBuilder list=new StringBuilder();
        for(int i=0;i<10;i++){
            if(i>0)list.append(',');
            list.append(video.replace("90",""+(50+i)));
        }
        Catalog region=AccountTest.page(Catalog.REGION,"{\"page\":{\"count\":0},\"archives\":["+list+"]}");
        ok(region.count==10 && region.more);
        Catalog post=new Catalog(Catalog.PUBLIC_POSTS,"",1);post.author="42";
        post.parse("{\"code\":0,\"data\":{\"items\":["+AccountTest.spaceVideo+"],\"has_more\":true,\"offset\":\"323\"}}");
        ok(post.more && post.count==1 && post.offset.equals("323"));
        Catalog next=new Catalog(Catalog.PUBLIC_POSTS,post.offset,2);next.author=post.author;
        next.parse("{\"code\":0,\"data\":{\"items\":["+AccountTest.spaceText+"],\"has_more\":true,\"offset\":\"323\"}}");
        ok(next.path().contains("host_mid=42&timezone_offset=-480&offset=323") && !next.more);
        Catalog joined=FeedPages.join(post,next);ok(joined.count==2 && joined.author.equals("42"));
        Catalog member=new Catalog(Catalog.POSTS,"323",2);member.author="42";
        ok(a.path(member).equals(next.path()));
        System.out.println("PASS / channel routes, sort options, malformed IDs, cursor continuity and visibility");
    }
    static void detail(BiliBerry app)throws Exception{
        NetScreen n=new NetScreen(app,VideoInfo.ID,"","");
        app.pushScreen(n);
        ProgressPanel panel=(ProgressPanel)n.field;
        panel.info=new VideoInfo();n.keyChar('u',0,0);ok(app.getActiveScreen()==n);
        panel.info.authorMid="42";n.keyChar('U',0,0);
        ok(pending(Catalog.CARD).page.query.equals("42"));
        ((DiscoveryScreen)app.getActiveScreen()).onClose();
        panel.touchEvent(new TouchEvent(355,238));
        DiscoveryScreen first=(DiscoveryScreen)app.getActiveScreen();
        app.browse(Catalog.CARD,"12");app.browse(Catalog.CARD,"24");
        ok(pending(Catalog.CARD).page.query.equals("12") && app.spaces==2);
        ((DiscoveryScreen)app.getActiveScreen()).onClose();first.onClose();
        ok(app.spaces==0 && app.getActiveScreen()==n);
        app.popScreen(n);
        System.out.println("PASS / detail to creator by touch and keyboard, bounded stack and return");
    }
    static void guest(BiliBerry app)throws Exception{
        Home h=(Home)app.getActiveScreen();
        press(h,"me");
        DiscoveryScreen d=(DiscoveryScreen)app.getActiveScreen();
        ExplorePanel e=(ExplorePanel)d.field;e.paint(new Graphics());
        d.keyChar('j',0,0);d.keyChar('\r',0,0);
        ok(pending(Catalog.REGION).page.query.equals("188"));
        app.popScreen((Home)app.getActiveScreen());
        e.touchEvent(new TouchEvent(60,98));
        Catalog rank=deliver(Catalog.RANK,"{\"list\":["+video+"],\"no_more\":false}");
        ok(!rank.more && rank.items[0].title.startsWith("1  "));
        app.popScreen((Home)app.getActiveScreen());
        d.keyChar('T',0,0);
        FeedTask stale=pending(Catalog.TRENDS);
        d.onClose();stale.owner.finish(stale,stale.page,false,null);
        ok(!e.trends && e.data==null);
        d.keyChar('t',0,0);
        Catalog trends=deliver(Catalog.TRENDS,"{\"trending\":{\"list\":[{\"keyword\":\"黑莓\"},{\"keyword\":\"黑莓\"}]}}");
        ok(trends.count==1);
        e.paint(new Graphics());e.touchEvent(new TouchEvent(90,103));
        ok(app.getActiveScreen()==h && pending(Catalog.SEARCH).page.query.equals("黑莓"));
        String results="{\"result\":["+video+"],\"numPages\":1}";
        deliver(Catalog.SEARCH,results);
        press(h,"tj\r");
        ok(pending(Catalog.SEARCH).page.path().endsWith("&order=click"));
        deliver(Catalog.SEARCH,results);
        press(h,"a");
        Home users=(Home)app.getActiveScreen();
        ok(pending(Catalog.USERS).page.query.equals("黑莓"));
        ok(deliver(Catalog.USERS,people).items[0].entryId.equals("42"));
        press(users,"\r");
        DiscoveryScreen space=(DiscoveryScreen)app.getActiveScreen();
        SpacePanel p=(SpacePanel)space.field;
        CreatorInfo u=deliver(Catalog.CARD,card("42","")).creator;
        ok(u.relation<0 && u.level.equals("LV4") && u.following.equals("6") && u.fans.equals("123"));
        p.paint(new Graphics());p.touchEvent(new TouchEvent(444,320));
        Home library=(Home)app.getActiveScreen();
        Catalog both=deliver(Catalog.LIBRARY,"{\"items_lists\":{\"page\":{\"total\":2},"+
            "\"seasons_list\":[{\"meta\":{\"name\":\"合集\",\"season_id\":5}}],"+
            "\"series_list\":[{\"meta\":{\"name\":\"系列\",\"series_id\":5}}]}}");
        ok(both.count==2 && !both.more);
        press(library,"\r");ok(pending(Catalog.SEASON).page.query.equals("42/5"));
        app.popScreen((Home)app.getActiveScreen());
        press(library,"j\r");ok(pending(Catalog.SERIES).page.query.equals("42/5"));
        app.popScreen((Home)app.getActiveScreen());app.popScreen(library);
        p.press('t');ok(pending(Catalog.PUBLIC_POSTS).page.author.equals("42"));
        app.popScreen((Home)app.getActiveScreen());
        p.press('v');Home videos=(Home)app.getActiveScreen();
        Catalog old=deliver(Catalog.PUBLIC_VIDEOS,"{\"list\":{\"vlist\":["+video+"]},\"page\":{\"count\":10}}");
        press(videos,"tjj\r");
        FeedTask sorted=pending(Catalog.PUBLIC_VIDEOS);ok(sorted.page.path().indexOf("&order=stow")>=0);
        sorted.owner.finish(sorted,sorted.page,false,"API -799");
        videos.onClose();ok(videos.catalog()==old && app.getActiveScreen()==videos);
        app.popScreen(videos);space.onClose();ok(app.spaces==0);
        app.popScreen(users);ok(h.catalog().sort==1);
        press(h,"e");d=(DiscoveryScreen)app.getActiveScreen();d.keyChar('u',0,0);
        ((VideoEntry)app.getActiveScreen()).submit("黑莓");
        ok(pending(Catalog.USERS).page.query.equals("黑莓"));
        app.popScreen((Home)app.getActiveScreen());ok(app.getActiveScreen()==h);
        System.out.println("PASS / discovery, hot search, sorting rollback, guest space, collections and series");
    }
    static void loggedIn(BiliBerry app)throws Exception{
        Account a=new Account(AccountTest.nav(),AccountTest.session,AccountTest.key);
        app.switchAccount(a);
        app.browse(Catalog.CARD,"42");
        DiscoveryScreen d=(DiscoveryScreen)app.getActiveScreen();
        SpacePanel p=(SpacePanel)d.field;
        deliver(Catalog.MEMBER_CARD,card("42",""));
        p.press('f');ok(app.getActiveScreen()==d);
        deliver(Catalog.MEMBER_CARD,card("42",",\"following\":false"));
        p.press('v');ok(pending(Catalog.UPLOADS).page.query.equals("42"));
        app.popScreen((Home)app.getActiveScreen());
        p.press('t');ok(pending(Catalog.POSTS).page.author.equals("42"));
        app.popScreen((Home)app.getActiveScreen());
        p.press('f');WriteScreen confirm=(WriteScreen)app.getActiveScreen();
        ok(((Change)KeyboardTest.read(confirm,"change")).kind==Change.FOLLOW);
        confirm.keyChar('y',0,0);confirm.keyChar('\r',0,0);ok(FeedSocket.submits==0);
        confirm.keyChar('y',0,0);confirm.keyChar('y',0,0);app.process();
        ok(FeedSocket.submits==1);confirm.onClose();
        deliver(Catalog.MEMBER_CARD,card("42",",\"following\":true"));
        p.touchEvent(new TouchEvent(445,390));confirm=(WriteScreen)app.getActiveScreen();
        Change un=(Change)KeyboardTest.read(confirm,"change");
        ok(un.kind==Change.UNFOLLOW);
        confirm.onClose();ok(FeedSocket.submits==1);
        ok(new String(un.request(a),"UTF-8").indexOf("fid=42&act=2&re_src=11&csrf=")>=0);
        deliver(Catalog.MEMBER_CARD,card("42",",\"following\":true"));
        p.press('f');confirm=(WriteScreen)app.getActiveScreen();
        FeedSocket.failChange=true;
        confirm.keyChar('\r',0,0);confirm.keyChar('y',0,0);app.process();
        confirm.keyChar('y',0,0);confirm.onClose();FeedSocket.failChange=false;
        ok(FeedSocket.submits==2 && p.data==null);
        deliver(Catalog.MEMBER_CARD,card("42",",\"following\":true"));
        ok(p.data.creator.relation==1);
        d.onClose();app.browse(Catalog.CARD,a.mid);d=(DiscoveryScreen)app.getActiveScreen();
        deliver(Catalog.MEMBER_CARD,card(a.mid,",\"following\":false"));
        d.keyChar('F',0,0);ok(app.getActiveScreen()==d);
        app.switchAccount(null);d.keyChar('F',0,0);pending(Catalog.CARD);
        ok(app.getActiveScreen()==d && FeedSocket.submits==2);d.onClose();
        System.out.println("PASS / signed-in space, follow confirmation, refresh, cancellation, self and account change guards");
    }
    static ActionCard draw(WriteScreen screen)throws Exception{
        ActionCard card=(ActionCard)KeyboardTest.read(screen,"card");
        screen.sublayout(640,480);
        ok(screen.surface.isTransparent() && screen.getWidth()==640 && screen.getHeight()==480);
        ok(screen.panelX*2+screen.getDelegate().getWidth()==640);
        ok(Math.abs(screen.panelY*2+screen.getDelegate().getHeight()-480)<=1 && screen.panelY>=24);
        final int[] calls=new int[3];
        Graphics g=new Graphics(){
            public void fillRoundRect(int x,int y,int w,int h,int a,int b){
                if(getGlobalAlpha()<100)calls[0]++;
                if(getColor()==0xffffff && getGlobalAlpha()==255 && a>=30)calls[1]++;
            }
            public void fillRect(int x,int y,int w,int h){
                if(w==640 && h==480 && getGlobalAlpha()>50 && getGlobalAlpha()<140)calls[2]++;
            }
        };
        g.setColor(0x123456);
        screen.surface.draw(g,new net.rim.device.api.ui.XYRect());
        ok(calls[0]>=3 && calls[1]==1 && calls[2]==1 && g.getColor()==0x123456 && g.getGlobalAlpha()==255);
        card.paint(g);
        return card;
    }
    static void gallery(BiliBerry app)throws Exception{
        Photos images=new Photos();
        images.add("/bfs/album/1.jpg");images.add("/bfs/new_dyn/2.jpg");
        PhotoScreen screen=new PhotoScreen(app,images);
        screen.panel.load();FeedTask first=FeedTask.last;
        screen.keyChar('n',0,0);FeedTask next=FeedTask.last;
        ok(first!=next && first.cancelled);
        net.rim.device.api.system.Bitmap image=new net.rim.device.api.system.Bitmap(544,344);
        screen.panel.cover(first,images.large(0),image);ok(KeyboardTest.read(screen.panel,"photo")==null);
        screen.panel.cover(next,images.large(1),image);ok(KeyboardTest.read(screen.panel,"photo")==image);
        screen.panel.paint(new Graphics());
        screen.panel.stop();ok(next.cancelled && KeyboardTest.read(screen.panel,"photo")==null);
        screen.keyChar('b',0,0);screen.onClose();ok(FeedTask.last.cancelled);
        System.out.println("PASS / gallery switches, stale cover ignored, single bitmap, suspend and close");
    }
    static void dialogs(BiliBerry app)throws Exception{
        Account a=new Account(AccountTest.nav(),AccountTest.session,AccountTest.key);
        app.switchAccount(a);
        int before=FeedSocket.submits,revision=app.savedRevision();
        for(int type=Change.LIKE;type<=Change.TRIPLE;type++){
            app.write(type,"42","9","8","测试标题");
            WriteScreen w=(WriteScreen)app.getActiveScreen();
            ActionCard card=draw(w);
            if(type==Change.COMMENT){
                net.rim.device.api.ui.component.EditField edit=(net.rim.device.api.ui.component.EditField)KeyboardTest.read(w,"input");
                String text=new String(new char[200]).replace('\0','文');
                edit.setText(text);
                card.touchEvent(new TouchEvent(400,card.getHeight()-45));draw(w);
                card.touchEvent(new TouchEvent(400,card.getHeight()-81));
                ok((Boolean)KeyboardTest.read(w,"preview") && !(Boolean)KeyboardTest.read(w,"busy"));
                w.keyChar('j',0,0);draw(w);ok((Integer)KeyboardTest.read(card,"first")==1);
                card.touchEvent(new TouchEvent(60,card.getHeight()-81));
                ok(edit.getText().equals(text) && !(Boolean)KeyboardTest.read(w,"preview"));
                w.onClose();
            }else{
                w.keyChar('y',0,0);w.keyChar('\r',0,0);
                ok(card.primary() && !(Boolean)KeyboardTest.read(w,"busy"));
                card.navigationMovement(-1,0,0,0);draw(w);ok(card.cancelSelected());
                card.navigationClick(0,0);
            }
            ok(app.getActiveScreen()!=w && FeedSocket.submits==before);
        }
        for(String error:new String[]{"API -401","API -401 verify","API -403","API -403 verify","HTTP 403","API 34005","TIMEOUT"}){
            FeedSocket.rejected=error;
            int operation=error.equals("API -403")?Change.TRIPLE:error.equals("HTTP 403")?Change.COIN_LIKE:Change.COIN;
            app.write(operation,"42","","","测试投币");
            WriteScreen w=(WriteScreen)app.getActiveScreen();
            ActionCard card=draw(w);
            int y=card.getHeight()-81;
            card.touchEvent(new TouchEvent(card.getWidth()/2,y));card.touchEvent(new TouchEvent(412,30));
            ok(!(Boolean)KeyboardTest.read(w,"busy"));
            card.touchEvent(new TouchEvent(412,y));card.touchEvent(new TouchEvent(412,y));
            app.process();draw(w);
            if(operation!=Change.COIN)revision++;
            ok(FeedSocket.submits==++before && app.savedRevision()==revision && app.account==a);
            ok((KeyboardTest.read(card,"qr")!=null)==(error.startsWith("API -401") || error.indexOf("403")>=0));
            String msg=(String)KeyboardTest.read(card,"message");
            ok(msg.contains("额外验证")==error.endsWith("verify"));
            if(error.startsWith("API -401"))ok(msg.contains("-401") && msg.length()<=12);
            w.keyChar('Y',0,0);w.onClose();ok(FeedSocket.submits==before);
        }
        FeedSocket.rejected=null;
        app.write(Change.QUEUE,"42","","","测试稍后再看");
        WriteScreen w=(WriteScreen)app.getActiveScreen();ActionCard card=draw(w);
        w.keyChar('n',0,0);card.navigationClick(0,0);card.navigationClick(0,0);
        app.process();draw(w);ok(FeedSocket.submits==++before && app.savedRevision()==revision+1);
        card.touchEvent(new TouchEvent(245,card.getHeight()-45));ok(app.getActiveScreen()!=w);
        app.write(Change.COIN,"42","","","测试账号变更");
        w=(WriteScreen)app.getActiveScreen();w.keyChar('\r',0,0);app.switchAccount(null);
        w.keyChar('y',0,0);ok((Boolean)KeyboardTest.read(w,"finished") && FeedSocket.submits==before);
        w.onClose();
        System.out.println("PASS / all 12 dialogs, comment preview, double taps, trackpad, account change, coin refusal and timeout");
    }
    public static void main(String[] args)throws Exception{
        routes();BiliBerry app=BootTest.boot();guest(app);detail(app);loggedIn(app);gallery(app);dialogs(app);
    }
}
