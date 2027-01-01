package app.biliberry;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import javax.imageio.ImageIO;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.LuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.Encoder;
import com.google.zxing.qrcode.encoder.QRCode;
import net.rim.device.api.system.Display;
import net.rim.device.api.ui.Graphics;
import net.rim.device.api.ui.TouchEvent;

/** Desktop layout checks for the raster adaptation at 480x360, 640x480 and both portrait rotations. */
public final class Adapt480Test {
    static File dir;
    static int checks;
    static final String LOGIN_URL="https://account.bilibili.com/h5/account-h5/auth/scan-web?navhide=1&callback=close&qrcode_key=0123456789abcdef0123456789abcdef";
    static void ok(boolean value,String why){
        if(!value)throw new AssertionError(why);
        checks++;
    }
    static Object read(Object owner,String name)throws Exception{
        Field f=owner.getClass().getDeclaredField(name);
        f.setAccessible(true);return f.get(owner);
    }
    static void render(Object panel,Graphics g)throws Exception{
        Method m=panel.getClass().getDeclaredMethod("paint",Graphics.class);
        m.setAccessible(true);m.invoke(panel,g);
    }
    static boolean touch(Object field,TouchEvent e)throws Exception{
        Class c=field.getClass();
        while(c!=null){
            try{
                Method m=c.getDeclaredMethod("touchEvent",TouchEvent.class);
                m.setAccessible(true);
                Object r=m.invoke(field,e);
                return r instanceof Boolean && ((Boolean)r).booleanValue();
            }catch(NoSuchMethodException missing){c=c.getSuperclass();}
        }
        throw new NoSuchMethodException("touchEvent");
    }
    static void layout(Object field,int w,int h)throws Exception{
        Class c=field.getClass();
        while(c!=null){
            try{
                Method m=c.getDeclaredMethod("layout",int.class,int.class);
                m.setAccessible(true);m.invoke(field,new Object[]{new Integer(w),new Integer(h)});return;
            }catch(NoSuchMethodException missing){c=c.getSuperclass();}
        }
        throw new NoSuchMethodException("layout");
    }
    static void shot(Graphics g,String name)throws Exception{
        List v=g.violations;
        if(!v.isEmpty())throw new AssertionError(name+" out of bounds: "+v);
        String tag=Layout.sw()+"x"+Layout.sh();
        ImageIO.write(g.image,"png",new File(dir,name+"-"+tag+".png"));
        System.out.println("  rendered "+name+"-"+tag+" draws="+g.draws);
    }
    static byte[][] encode(String value)throws Exception{
        QRCode qr=new QRCode();
        Encoder.encode(value,ErrorCorrectionLevel.Q,qr);
        int n=qr.getMatrixWidth();
        byte[][] px=new byte[n][n];
        for(int y=0;y<n;y++)for(int x=0;x<n;x++)px[y][x]=(byte)qr.at(x,y);
        return px;
    }
    static String decode(Graphics g)throws Exception{
        int W=g.W,H=g.H;
        final byte[] lum=new byte[W*H];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int rgb=g.image.getRGB(x,y);
            int r=(rgb>>16)&255,gg=(rgb>>8)&255,b=rgb&255;
            lum[y*W+x]=(byte)((r*77+gg*150+b*29)>>8);
        }
        LuminanceSource source=new LuminanceSource(W,H){
            public byte[] getMatrix(){return lum;}
            public byte[] getRow(int y,byte[] row){
                if(row==null || row.length<W)row=new byte[W];
                System.arraycopy(lum,y*W,row,0,W);
                return row;
            }
        };
        Result result=new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source)));
        return result.getText();
    }
    static int[] darkBox(Graphics g,int x0,int y0,int x1,int y1){
        int minX=99999,minY=99999,maxX=-1,maxY=-1;
        for(int y=Math.max(0,y0);y<=Math.min(g.H-1,y1);y++)for(int x=Math.max(0,x0);x<=Math.min(g.W-1,x1);x++){
            int rgb=g.image.getRGB(x,y);
            int r=(rgb>>16)&255,gg=(rgb>>8)&255,b=rgb&255;
            if(r<90 && gg<90 && b<90){
                if(x<minX)minX=x;if(x>maxX)maxX=x;if(y<minY)minY=y;if(y>maxY)maxY=y;
            }
        }
        return new int[]{minX,minY,maxX,maxY};
    }
    static boolean hasLabel(Graphics g,String part){
        for(int i=0;i<g.labels.size();i++)if(g.labels.get(i).indexOf(part)>=0)return true;
        return false;
    }
    static void checkQr(Graphics g,LoginPanel panel,byte[][] qr,String where)throws Exception{
        int[] qrect=panel.qrRect();
        ok(qrect[2]>=260 && qrect[2]==qrect[3],"QR box size "+qrect[2]+"x"+qrect[3]+" "+where);
        ok(qrect[0]>=0 && qrect[1]>=0 && qrect[0]+qrect[2]<=g.W && qrect[1]+qrect[3]<=g.H,"QR box inside screen "+where);
        int[] box=darkBox(g,qrect[0],qrect[1],qrect[0]+qrect[2]-1,qrect[1]+qrect[3]-1);
        ok(box[2]>box[0] && box[3]>box[1],"login QR not drawn "+where);
        int n=qr.length,bw=box[2]-box[0]+1,bh=box[3]-box[1]+1;
        ok(bw==bh && bw%n==0,"login QR square/modules "+bw+"x"+bh+" n="+n+" "+where);
        int scale=bw/n;
        ok(scale>=5,"QR module "+scale+"px too small "+where);
        int marginL=box[0]-qrect[0],marginR=(qrect[0]+qrect[2])-(box[2]+1),marginT=box[1]-qrect[1],marginB=(qrect[1]+qrect[3])-(box[3]+1);
        int quiet=Math.min(Math.min(marginL,marginR),Math.min(marginT,marginB));
        ok(quiet>=4*scale-2,"QR quiet zone "+quiet+"px < 4 modules "+where);
        int cx=qrect[0]+qrect[2]/2,cy=qrect[1]+qrect[3]/2;
        ok(Math.abs((box[0]+box[2]+1)/2-cx)<=1 && Math.abs((box[1]+box[3]+1)/2-cy)<=1,"QR not centred "+where);
    }

    static VideoInfo video(String id)throws Exception{
        String first=VideoInfo.ID;
        return VideoInfo.parse("{\"code\":0,\"data\":{\"bvid\":\""+id+"\",\"title\":\"一天的旅行，从城市到海边\","+
            "\"pages\":[{\"cid\":1,\"part\":\"出发\",\"duration\":20},{\"cid\":2,\"part\":\"抵达\",\"duration\":30}],"+
            "\"ugc_season\":{\"sections\":[{\"episodes\":[{\"bvid\":\""+first+"\",\"title\":\"上集\"},"+
            "{\"bvid\":\"BV1234567890\",\"title\":\"下集\"}]}]}}}",id);
    }

    static void login()throws Exception{
        BiliBerry app=new BiliBerry();
        LoginScreen screen=new LoginScreen(app);
        LoginPanel panel=(LoginPanel)read(screen,"panel");
        byte[][] qr=encode(LOGIN_URL);
        panel.pixels=qr;
        Graphics g=new Graphics();
        panel.paint(g);
        ok(LOGIN_URL.equals(decode(g)),"login QR did not decode at "+g.W+"x"+g.H);
        checkQr(g,panel,qr,"login");
        ok(hasLabel(g,"保持登录") && hasLabel(g,"刷新"),"login labels");
        ok(!hasLabel(g,"BiliBerry"),"login header has no brand mark");
        if(!Layout.compact())ok(hasLabel(g,"扫码登录"),"login caption");
        int[] keep=panel.keepRect();
        boolean keep0=screen.keep;
        ok(touch(panel,new TouchEvent(keep[0]+keep[2]/2,keep[1]+keep[3]/2)),"keep box tap");
        ok(screen.keep!=keep0,"keep box did not toggle");
        Graphics g2=new Graphics();
        panel.paint(g2);
        ok(hasLabel(g2,"仅本次登录"),"keep toggle not repainted");
        panel.set(3,"扫码已暂停");
        Graphics g3=new Graphics();
        panel.paint(g3);
        ok(hasLabel(g3,"扫码已暂停"),"paused state");
        int[] qrect=panel.qrRect();
        ok(touch(panel,new TouchEvent(qrect[0]+qrect[2]/2,qrect[1]+qrect[3]/2)),"paused QR tap");
        int[] back=panel.backRect();
        ok(back!=null,"back hit area missing");
        ok(touch(panel,new TouchEvent(back[0]+back[2]/2,back[1]+back[3]/2)),"back tap");
        shot(g,"login");
        System.out.println("PASS / login QR decode, module/quiet/centring and touch at "+g.W+"x"+g.H);
    }

    static String homeData(){
        StringBuilder data=new StringBuilder("{\"list\":[");
        for(int i=0;i<10;i++){
            if(i!=0)data.append(',');
            data.append("{\"title\":\"").append(i==1?"这是一条非常长的视频标题，用来检查在较小屏幕上换行和省略是否正常，不应该溢出卡片":"示例视频 "+i)
                .append("\",\"bvid\":\"BV123456789").append(i)
                .append("\",\"owner\":{\"name\":\"测试UP主\"},\"stat\":{\"view\":12345},\"duration\":\"3:01\"}");
        }
        data.append("]}");
        return data.toString();
    }
    static void home()throws Exception{
        BiliBerry app=new BiliBerry();
        Home h=app.home;
        h.start();
        String data=homeData();
        app.job.complete(data);
        ok(h.catalog().count==10,"home feed count");
        FeedPanel panel=(FeedPanel)h.field;
        Graphics g=new Graphics();
        render(panel,g);
        ok(hasLabel(g,"示例视频 0") && hasLabel(g,"测试UP主"),"home labels");
        ok(!hasLabel(g,"BiliBerry") && hasLabel(g,"搜索视频或 BV 号"),"home header is search only");
        if(Layout.tall())ok(hasLabel(g,"示例视频 5") && !hasLabel(g,"示例视频 6"),"portrait shows 6 rows");
        else ok(!hasLabel(g,"示例视频 3"),"landscape shows 3 rows");
        ok(g.maxBottom<=g.H && g.maxRight<=g.W,"home bounds");
        shot(g,"home-list");
        int wx=Layout.sx(300),wy=Layout.sy(276);
        ok(touch(panel,new TouchEvent(wx,wy)),"row tap consumed");
        ok("BV1234567891".equals(app.opened),"row tap opened "+app.opened);
        ok(h.layout().select(2),"select grid");
        h.keyChar('r',0,0);
        app.job.complete(data);
        Graphics grid=new Graphics();
        render(panel,grid);
        ok(hasLabel(grid,"示例视频 2"),"grid labels");
        if(Layout.tall())ok(hasLabel(grid,"示例视频 9") && !hasLabel(grid,"示例视频 10"),"portrait grid shows up to 12 cells");
        else ok(hasLabel(grid,"示例视频 5") && !hasLabel(grid,"示例视频 6"),"landscape grid shows 2 rows");
        ok(grid.maxBottom<=grid.H && grid.maxRight<=grid.W,"grid bounds");
        shot(grid,"home-grid");
        h.layout().select(0);
        h.keyChar('r',0,0);
        app.job.complete(data);
        h.keyChar('m',0,0);
        Graphics menu=new Graphics();
        render(panel,menu);
        ok(hasLabel(menu,"检查更新") && hasLabel(menu,"设置"),"menu labels");
        shot(menu,"home-menu");
        int mh=(Layout.dh()-118)/10;
        int menuTapY=74+6*mh+mh/2;
        ok(touch(panel,new TouchEvent(Layout.sx(30),Layout.sy(menuTapY))),"menu tap");
        ok("settings".equals(app.opened),"menu tap opened "+app.opened);
        System.out.println("PASS / home list, grid, menu paint and touch at "+g.W+"x"+g.H);
    }

    static void detail()throws Exception{
        BiliBerry app=new BiliBerry();
        VideoInfo first=video(VideoInfo.ID);
        NetScreen n=new NetScreen(app,first.id,"","");
        ProgressPanel p=(ProgressPanel)n.field;
        Graphics loading=new Graphics();
        render(p,loading);
        ok(hasLabel(loading,"视频详情") || hasLabel(loading,"正在准备"),"detail loading");
        shot(loading,"detail-loading");
        p.info=first;p.more=false;p.picking=false;p.local=false;p.playStatus="";
        Graphics g=new Graphics();
        render(p,g);
        ok(hasLabel(g,"一天的旅行，从城市到海边") || hasLabel(g,"一天的旅行"),"detail title");
        ok(g.maxBottom<=g.H && g.maxRight<=g.W,"detail bounds");
        shot(g,"detail");
        p.more=true;p.intro=false;
        Graphics more=new Graphics();
        render(p,more);
        ok(hasLabel(more,"更多操作"),"more title");
        shot(more,"detail-more");
        p.intro=true;p.more=true;
        p.describe();
        Graphics intro=new Graphics();
        render(p,intro);
        ok(hasLabel(intro,"视频简介"),"intro title");
        shot(intro,"detail-intro");
        p.intro=false;p.more=false;
        int playTapY=Layout.tall()?700:340;
        ok(touch(p,new TouchEvent(Layout.sx(100),Layout.sy(playTapY))),"play tap");
        ok(first.cid.equals(app.opened),"play tap opened "+app.opened);
        p.toggleParts();
        ok(p.picking && p.rows()==2,"parts picker");
        Graphics parts=new Graphics();
        render(p,parts);
        shot(parts,"detail-parts");
        ok(touch(p,new TouchEvent(Layout.sx(100),Layout.sy(172))),"part tap");
        ok(!p.picking && p.info.index==1,"part selected");
        System.out.println("PASS / detail loading, loaded, more, intro, parts and touch at "+g.W+"x"+g.H);
    }

    static void settings()throws Exception{
        BiliBerry app=new BiliBerry();
        SettingsScreen s=new SettingsScreen(app,app.home.layout());
        Graphics g=new Graphics();
        render(s.list,g);
        ok(hasLabel(g,"外观与首页") && hasLabel(g,"缓存与存储"),"settings labels");
        if(Layout.tall()){
            // the last row sits near the bottom of the portrait page
            ok(((Integer)read(s.list,"page")).intValue()==0,"settings root");
            ok(touch(s.list,new TouchEvent(Layout.sx(100),Layout.sy(760))),"settings last row tap");
            ok(((Integer)read(s.list,"page")).intValue()==8,"settings last row opened storage");
            method(s.list,"back").invoke(s.list);
        }
        shot(g,"settings");
        ok(touch(s.list,new TouchEvent(Layout.sx(100),Layout.sy(125))),"settings row tap");
        ok(((Integer)read(s.list,"page")).intValue()==1,"settings opened page");
        Graphics theme=new Graphics();
        render(s.list,theme);
        ok(hasLabel(theme,"主题") && hasLabel(theme,"界面语言"),"theme page labels");
        shot(theme,"settings-appearance");
        method(s.list,"back").invoke(s.list);
        ok(((Integer)read(s.list,"page")).intValue()==0,"settings back to root");
        s.keyChar('L',0,0);
        ok(((Integer)read(s.list,"page")).intValue()==2,"layout page");
        Graphics lay=new Graphics();
        render(s.list,lay);
        ok(hasLabel(lay,"2 列 × 2 行"),"layout labels");
        shot(lay,"settings-layout");
        System.out.println("PASS / settings list, appearance, layout and touch at "+g.W+"x"+g.H);
    }

    static void discovery()throws Exception{
        BiliBerry app=new BiliBerry();
        DiscoveryScreen d=new DiscoveryScreen(app,"");
        DiscoveryPanel dp=(DiscoveryPanel)read(d,"panel");
        Graphics g=new Graphics();
        render(dp,g);
        ok(hasLabel(g,"全站排行榜") && hasLabel(g,"实时热搜"),"discover labels");
        shot(g,"discover");
        int zoneY=Layout.tall()?327:237;
        ok(touch(dp,new TouchEvent(Layout.sx(90),Layout.sy(zoneY))),"zone tap");
        ok(app.opened!=null && app.opened.startsWith(Catalog.REGION+"/"),"zone opened "+app.opened);
        DiscoveryScreen space=new DiscoveryScreen(app,"42");
        DiscoveryPanel sp=(DiscoveryPanel)read(space,"panel");
        sp.resume();
        Catalog card=new Catalog(Catalog.CARD,"42",1);
        card.parse("{\"code\":0,\"data\":{\"card\":{\"mid\":\"42\",\"name\":\"UP\",\"attention\":6,\"level_info\":{\"current_level\":4}},\"follower\":123,\"like_num\":89,\"archive_count\":8}}");
        sp.data=card;
        sp.note="";
        sp.task=null;
        Graphics sg=new Graphics();
        render(sp,sg);
        ok(hasLabel(sg,"UP") && hasLabel(sg,"视频投稿"),"space labels");
        shot(sg,"space");
        int tileY=Layout.tall()?518:320;
        ok(touch(sp,new TouchEvent(Layout.sx(100),Layout.sy(tileY))),"space tile tap");
        ok(app.opened!=null && app.opened.endsWith("/42"),"space opened "+app.opened);
        System.out.println("PASS / discover, space panel paint and touch at "+g.W+"x"+g.H);
    }

    static void profile()throws Exception{
        BiliBerry app=new BiliBerry();
        Account account=new Account(AccountTest.nav(),AccountTest.session,AccountTest.key);
        app.account=account;
        LoginScreen s=new LoginScreen(app);
        ProfilePanel pp=(ProfilePanel)read(s,"profile");
        Graphics g=new Graphics();
        render(pp,g);
        ok(hasLabel(g,"测试账号") && hasLabel(g,"关注"),"profile labels");
        shot(g,"profile");
        ok(touch(pp,new TouchEvent(Layout.sx(240),Layout.sy(180))),"profile tab tap");
        System.out.println("PASS / profile panel paint and touch at "+g.W+"x"+g.H);
    }

    static void playerMenu()throws Exception{
        BiliBerry app=new BiliBerry();
        PlayerMenu menu=new PlayerMenu(app,app.playerPrefs);
        Object options=menu.field;
        Graphics g=new Graphics();
        method(options,"paint",Graphics.class).invoke(options,g);
        ok(hasLabel(g,"弹幕样式") && hasLabel(g,"不透明度"),"player menu labels");
        shot(g,"player-menu");
        int before=app.playerPrefs.alpha();
        ok(touch(options,new TouchEvent(Layout.sx(350),Layout.sy(195))),"player menu tap");
        ok(app.playerPrefs.alpha()!=before,"player menu adjust");
        System.out.println("PASS / player menu paint and touch at "+g.W+"x"+g.H);
    }
    static Method method(Object owner,String name,Class... types)throws Exception{
        Class c=owner.getClass();
        while(c!=null){
            try{Method m=c.getDeclaredMethod(name,types);m.setAccessible(true);return m;}
            catch(NoSuchMethodException missing){c=c.getSuperclass();}
        }
        throw new NoSuchMethodException(name);
    }

    static void actionCard()throws Exception{
        Change coin=new Change(Change.COIN,"1234567890","","","测试视频");
        ActionCard card=new ActionCard(null,coin,"测试账号");
        int availW=Math.min(Layout.sx(ActionCard.WIDTH),Layout.sw()-Layout.sx(40));
        int availH=Layout.sh()-Layout.sy(48);
        layout(card,availW,availH);
        ok(card.getWidth()==Layout.sx(ActionCard.WIDTH),"card width "+card.getWidth());
        Graphics g=new Graphics();
        render(card,g);
        ok(hasLabel(g,"确认投币") || hasLabel(g,"投币"),"card ask labels");
        ok(g.maxRight<=card.getWidth()+2 && g.maxBottom<=card.getHeight()+2,
            "card ask overflow "+g.maxRight+"x"+g.maxBottom+" vs "+card.getWidth()+"x"+card.getHeight());
        shot(g,"action-ask");
        card.sending();layout(card,availW,availH);
        Graphics sending=new Graphics();render(card,sending);shot(sending,"action-sending");
        card.end(true,"已投 1 枚硬币",null);layout(card,availW,availH);
        Graphics done=new Graphics();render(card,done);shot(done,"action-done");
        String page=coin.videoPage();
        card.end(false,"B 站拒绝了投币请求（-401）",encode(page));layout(card,availW,availH);
        Graphics qr=new Graphics();render(card,qr);
        String decoded=decode(qr);
        ok(page.equals(decoded),"action QR decode");
        ok(qr.maxRight<=card.getWidth()+2 && qr.maxBottom<=card.getHeight()+2,"action QR overflow");
        shot(qr,"action-qr");
        // Comment sheet: preview wrapping and write dialog surface.
        Change comment=new Change(Change.COMMENT,"1234567890","","","视频评论");
        ActionCard sheet=new ActionCard(null,comment,"测试账号");
        sheet.review();layout(sheet,availW,availH);
        Graphics ask=new Graphics();render(sheet,ask);
        ok(ask.maxRight<=sheet.getWidth()+2 && ask.maxBottom<=sheet.getHeight()+2,
            "comment sheet overflow "+ask.maxRight+"x"+ask.maxBottom+" vs "+sheet.getWidth()+"x"+sheet.getHeight());
        shot(ask,"comment-ask");
        BiliBerry app=new BiliBerry();
        app.account=new Account(AccountTest.nav(),AccountTest.session,AccountTest.key);
        WriteScreen ws=new WriteScreen(app,comment);
        method(ws,"sublayout",int.class,int.class).invoke(ws,new Object[]{new Integer(Layout.sw()),new Integer(Layout.sh())});
        Graphics surface=new Graphics();
        ws.surface.draw(surface,new net.rim.device.api.ui.XYRect());
        shot(surface,"write-surface");
        System.out.println("PASS / action card + write sheet at "+g.W+"x"+g.H);
    }

    static void suggestions()throws Exception{
        BiliBerry app=new BiliBerry();
        VideoEntry entry=new VideoEntry(app,true,new Catalog(Catalog.SEARCH,"",1));
        Object sug=read(entry,"suggestions");
        Graphics g=new Graphics();
        render(sug,g);
        ok(hasLabel(g,"试试这些关键词或 BV 号"),"suggestion title");
        shot(g,"suggestions");
        ok(touch(sug,new TouchEvent(Layout.sx(100),Layout.sy(60))),"suggestion tap");
        System.out.println("PASS / search suggestions at "+g.W+"x"+g.H);
    }

    static void update()throws Exception{
        BiliBerry app=new BiliBerry();
        UpdateScreen up=new UpdateScreen(app);
        UpdatePanel panel=(UpdatePanel)read(up,"panel");
        Graphics g=new Graphics();
        render(panel,g);
        ok(hasLabel(g,"软件更新") && hasLabel(g,"正式版"),"update labels");
        shot(g,"update");
        System.out.println("PASS / update panel paints at "+g.W+"x"+g.H);
    }

    static void downloads()throws Exception{
        BiliBerry app=new BiliBerry();
        DownloadScreen screen=new DownloadScreen(app,null);
        Object list=read(screen,"list");
        Graphics g=new Graphics();
        render(list,g);
        ok(hasLabel(g,"离线视频"),"downloads title");
        shot(g,"downloads");
        System.out.println("PASS / downloads panel paints at "+g.W+"x"+g.H);
    }

    static void videoGeometry()throws Exception{
        int w=Playback.videoWidth();
        int normal=Playback.videoHeight(false,w);
        int full=Playback.videoHeight(true,w);
        if(Layout.tall()){
            ok(w==Layout.sw(),"portrait video width "+w);
            ok(normal==Layout.sh()-Layout.sy(PlayerBar.NORMAL_HEIGHT),"portrait video area "+normal);
            ok(full==Layout.sh(),"portrait fullscreen area "+full);
        }else if(Layout.sw()==480){
            ok(w==480 && normal==270,"480x360 video area "+w+"x"+normal);
            ok(full==Layout.sh(),"480x360 fullscreen area "+full);
        }else{
            ok(w==640 && normal==360,"640x480 video area "+w+"x"+normal);
            ok(full==480,"640x480 fullscreen area "+full);
        }
        shotVideo(640,360,w,normal);
        System.out.println("PASS / video area "+w+"x"+normal+" full "+full+" at "+Layout.sw()+"x"+Layout.sh());
    }
    // Mirror VideoSurface.fit's aspect math to check the letterboxed picture size.
    static void shotVideo(int sw,int sh,int width,int room){
        int w=width,h=room;
        if(sw>0 && sh>0){
            if((long)sw*room>(long)sh*width)h=(int)((long)width*sh/sw);
            else w=(int)((long)room*sw/sh);
            w=Math.max(2,w&~1);h=Math.max(2,h&~1);
        }
        if(Layout.tall()){
            ok(w<=Layout.sw() && h<=room,"portrait picture fits: "+w+"x"+h+" in "+room);
            ok(w==Layout.sw() || h==room,"portrait picture uses full axis: "+w+"x"+h);
        }
        int left=(width-w)/2,top=(room-h)/2;
        ok(left>=0 && top>=0 && left+w<=width && top+h<=room,"picture centred "+w+"x"+h);
    }

    static void rotation()throws Exception{
        if(!(Layout.sw()==480 && Layout.sh()==360))return;
        BiliBerry app=new BiliBerry();
        LoginScreen screen=new LoginScreen(app);
        LoginPanel panel=(LoginPanel)read(screen,"panel");
        byte[][] qr=encode(LOGIN_URL);
        panel.pixels=qr;
        BiliBerry hApp=new BiliBerry();
        Home h=hApp.home;
        h.start();
        hApp.job.complete(homeData());
        FeedPanel fp=(FeedPanel)h.field;
        int[][] sizes={{640,480},{480,640},{360,480},{480,360},{360,480},{480,360}};
        for(int i=0;i<sizes.length;i++){
            int w=sizes[i][0],hh=sizes[i][1];
            Display.set(w,hh);
            panel.layout(w,hh);
            Graphics g=new Graphics();
            panel.paint(g);
            ok(g.W==w && g.H==hh,"display switch "+w+"x"+hh);
            ok(LOGIN_URL.equals(decode(g)),"rotated login QR "+w+"x"+hh);
            checkQr(g,panel,qr,"rotated "+w+"x"+hh);
            shot(g,"rotate-login");
            fp.layout(w,hh);
            Graphics hg=new Graphics();
            render(fp,hg);
            ok(hasLabel(hg,"示例视频 0"),"rotated home labels "+w+"x"+hh);
            shot(hg,"rotate-home");
        }
        Display.set(480,360);
        System.out.println("PASS / live rotation reflow login QR + home at 640x480,480x640,360x480,480x360");
    }

    public static void main(String[] args)throws Exception{
        dir=new File(args[0]);
        System.out.println("Adapt480Test screen "+Layout.sw()+"x"+Layout.sh()+" scaled="+Layout.scaled()+" compact="+Layout.compact()+" portrait="+Layout.portrait());
        login();
        home();
        detail();
        settings();
        discovery();
        profile();
        playerMenu();
        actionCard();
        suggestions();
        update();
        downloads();
        videoGeometry();
        rotation();
        System.out.println("PASS / "+checks+" layout checks at "+Layout.sw()+"x"+Layout.sh());
    }
}
