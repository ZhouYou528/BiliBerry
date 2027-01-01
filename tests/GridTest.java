package app.biliberry;

import javax.microedition.rms.RecordStore;
import net.rim.device.api.system.Bitmap;
import net.rim.device.api.ui.Graphics;
import net.rim.device.api.ui.TouchEvent;

/** Exercise shipped feed handlers with the 640x480 desktop bindings. */
final class GridTest {
    private static int n;
    private static void ok(boolean state){if(!state)throw new AssertionError("grid "+n);n++;}
    private static int value(Home h,String key)throws Exception{return (Integer)KeyboardTest.read(h.field,key);}
    private static void press(Home h,String keys){KeyboardTest.press(h,keys);}
    private static void touch(Home h,int x,int y){ok(((FeedPanel)h.field).touchEvent(new TouchEvent(x,y)));}
    private static String rows(int count){return rows(0,count);}
    private static String rows(int start,int count){
        StringBuilder rows=new StringBuilder("{\"list\":[");
        for(int i=start;i<start+count;i++){
            if(i>start)rows.append(',');
            rows.append("{\"title\":\"演示视频 "+i+" 这是用于测试的加长标题\",\"duration\":124,\"bvid\":\"BV1234567"+(100+i)+
                "\",\"pic\":\"//i0.hdslb.com/bfs/archive/row"+i+".jpg\"}");
        }
        return rows.append("],\"no_more\":false}").toString();
    }
    private static final class BrandPaint extends Graphics {
        int bar,frame,inside,triangle,mark;
        public void fillRect(int x,int y,int w,int h){
            if(x==0 && y==0 && w==640)bar=color;
            if(x==38 && y==29 && w==1)triangle=color;
        }
        public void fillRoundRect(int x,int y,int w,int h,int a,int b){
            if(x==20 && y==19)frame=color;
            if(x==25 && y==24)inside=color;
        }
        public void drawBitmap(int x,int y,int w,int h,Bitmap b,int p,int q){
            if(x!=78 || y!=19)return;
            ok(w==131 && h==33 && p==0 && q==66);
            int ink=0;
            for(int i=0;i<h;i++){
                ok(b.pixel(w-1,q+i)==bar);
                for(int j=0;j<w;j++)if(b.pixel(j,q+i)==frame)ink++;
            }
            ok(ink>1000);mark++;
        }
        void check(){ok(mark==0 && frame==0 && inside==0 && triangle==0 && bar==0x22212B);}
    }
    private static void wordmark(){
        BiliBerry app=new BiliBerry();
        FeedPanel home=(FeedPanel)app.home.field;
        Graphics g=new Graphics();
        home.paint(g);home.paint(g);
        ((FeedPanel)new Home(app,"42").field).paint(g);
        ok(g.homeMarks==0 && g.pinkMarks==0 && g.labels==0);
        ((LoginPanel)new LoginScreen(app).field).paint(g);
        ((FeedPanel)new Home(app).field).paint(g);
        ok(Bitmap.loads==0 && g.homeMarks==0 && g.pinkMarks==0 && g.labels==0);
        Preferences.change(Preferences.THEME,1);
        BrandPaint dark=new BrandPaint();home.paint(dark);dark.check();
        dark=new BrandPaint();new ProgressPanel().paint(dark);dark.check();
        Preferences.change(Preferences.THEME,-1);
        home.paint(g);home.head(g,"Wi-Fi");
        ok(Bitmap.loads==0 && g.homeMarks==0 && g.pinkMarks==0);
        System.out.println("PASS / header without brand mark, dark bar colour and theme restoration");
    }
    private static void layout(BiliBerry app,String keys){
        press(app.home,"ML");
        SettingsScreen settings=app.preferences;
        for(char k:keys.toCharArray())ok(settings.keyChar(k,0,0));
        settings.list.paint(new Graphics());
        if(!keys.endsWith("\r"))settings.onClose();
        settings.onClose();ok(app.preferences==null);
    }
    private static void cells(){
        for(int style=1;style<=3;style++){
            int size=FeedLayout.size(style);
            ok(size==(style==1?4:style==2?6:9));
            for(int j=0;j<size;j++){
                int x=FeedLayout.left(style,j),y=FeedLayout.y(style,j);
                ok(FeedLayout.hit(style,x+20,y+20)==j);
                ok(FeedLayout.hit(style,x,y)==-1);
            }
            for(int count=1;count<size;count++){
                for(int i=0;i<count;i++){
                    int inset=FeedLayout.inset(style,i/FeedLayout.columns(style),count);
                    ok(FeedLayout.hit(style,FeedLayout.left(style,i)+inset+20,FeedLayout.y(style,i)+20,count)==i);
                }
            }
            for(int count=1;count<=100;count++)for(int i=0;i<count;i++){
                int top=FeedLayout.start(style,i,17,count);
                if(top<0 || top>i || top+size<=i || top%size!=0)throw new AssertionError();
                int down=FeedLayout.step(style,i,count,0,1);
                if(down<i || down>=count)throw new AssertionError();
            }
        }
        ok(FeedLayout.hit(3,0,120)<0 && FeedLayout.hit(3,620,441)<0);
        ok(FeedLayout.step(2,8,10,0,1)==9 && FeedLayout.step(2,9,10,0,1)==9);
        ok(FeedLayout.step(2,1,10,0,-1)==1 && FeedLayout.step(2,0,10,-1,0)==0);
    }
    private static void exercise(int style)throws Exception{
        ok(new FeedLayout().select(style));
        BiliBerry app=new BiliBerry();Home h=app.home;h.start();
        int size=FeedLayout.size(style);
        app.job.complete(rows(10));
        for(int page=0;page<50;page++){
            if(page>0)press(h," ");
            int at=page*size;
            if(app.job.paths==null){
                int from=(app.job.page.page-1)*10;
                if(page==1){
                    FeedTask old=app.job;
                    h.onObscured();h.onExposed();ok(old!=app.job);
                    old.complete(rows(0,10));ok(h.catalog().count==10);
                }
                app.job.complete(rows(from,10));
            }
            Catalog c=h.catalog();int top=value(h,"top");
            ok(value(h,"pageStart")==at && top+c.base==at && c.count<=80 && c.items.length<=80);
            for(int i=0;i<size;i++)ok(c.items[top+i].bv.equals("BV1234567"+(100+at+i)));
            if(page>0){
                press(h,"p");ok(value(h,"pageStart")==at-size);
                press(h," ");ok(value(h,"pageStart")==at && h.catalog()==c);
            }
        }
        ((FeedPanel)h.field).paint(new Graphics());
    }
    private static FeedTask active(Home h,String field)throws Exception{
        return (FeedTask)KeyboardTest.read(h.field,field);
    }
    private static void pictures(FeedTask t){
        for(String path:t.paths)if(path!=null)t.owner.cover(t,path,new Bitmap(128,72));
        t.owner.finish(t,t.page,true,null);
    }
    private static void settle(Home h)throws Exception{
        for(int tries=0;tries<6;tries++){
            FeedTask t=active(h,"warm");
            if(t==null)return;
            ok(t.speculative && !t.cancelled && active(h,"job")==null);
            if(t.paths==null)t.complete(rows((t.page.page-1)*10,10));
            else pictures(t);
        }
        throw new AssertionError("unbounded prefetch");
    }
    private static void warmScreens(int style)throws Exception{
        ok(new FeedLayout().select(style));
        BiliBerry app=new BiliBerry();Home h=app.home;h.start();
        int size=FeedLayout.size(style);
        app.job.complete(rows(10));
        FeedTask early=active(h,"warm");
        ok(!app.job.speculative && app.job==active(h,"job"));
        ok(size*2>10 ? early!=null && early.speculative && early.paths==null : early==null);
        pictures(app.job);
        for(int p=0;p<50;p++){
            if(p>0)press(h," ");
            ok(active(h,"job")==null);
            int focus=value(h,"selected")+h.catalog().base;
            settle(h);
            Catalog c=h.catalog();
            int first=Math.max(0,(p-1)*size),end=(p+2)*size;
            ok(value(h,"pageStart")==p*size && value(h,"top")+c.base==p*size);
            ok(focus==p*size && focus==value(h,"selected")+c.base && c.count<=80);
            ok(app.covers.capacity()==size*3 && app.covers.count()==end-first);
            for(int i=first;i<end;i++){
                Item item=c.items[i-c.base];
                ok(item.bv.equals("BV1234567"+(100+i)) && app.covers.get(item.picture)!=null);
            }
            if(p>0){
                press(h,"p");ok(active(h,"job")==null && value(h,"pageStart")==first);
                settle(h);
                press(h," ");ok(active(h,"job")==null && value(h,"pageStart")==p*size);
                settle(h);
            }
        }
    }
    private static String dynamic(int from,String cursor){
        StringBuilder rows=new StringBuilder("{\"items\":[");
        for(int i=0;i<3;i++){
            if(i>0)rows.append(",");
            rows.append(AccountTest.dynamic.replace(VideoInfo.ID,"BV1234567"+(100+from+i)));
        }
        return rows.append("],\"has_more\":true,\"offset\":\""+cursor+"\"}").toString();
    }
    private static void cursorPages()throws Exception{
        ok(new FeedLayout().select(0));
        BiliBerry app=new BiliBerry();app.account=new Account(AccountTest.nav(),AccountTest.session);
        app.avatar=new Bitmap(40,40);
        Home h=app.home;h.start();press(h,"d");
        app.job.complete(dynamic(0,"867"));
        FeedTask t=active(h,"warm");
        ok(t.page.query.equals("867") && t.page.page==2);
        t.complete(dynamic(3,"868"));
        ok(h.catalog().count==6 && value(h,"pageStart")==0);
        press(h," ");
        t=active(h,"warm");
        ok(t.page.query.equals("868") && t.page.page==3);
        t.complete(dynamic(6,"867"));
        ok(!h.catalog().more && h.catalog().count==9);
        press(h," P");
        ok(active(h,"job")==null && active(h,"warm")==null && value(h,"pageStart")==3);
    }
    private static void pressure()throws Exception{
        // Only the desktop test runner uses a fixed 24 MiB heap.
        Runtime vm=Runtime.getRuntime();
        if(vm.maxMemory()>24L*1024*1024)return;
        ok(new FeedLayout().select(3));
        BiliBerry app=new BiliBerry();Home h=app.home;h.start();
        app.job.complete(rows(10));pictures(app.job);settle(h);
        press(h," ");settle(h);
        ok(app.covers.count()==27);
        vm.gc();
        byte[][] hold=new byte[384][];
        int n=0;
        while(n<hold.length && CoverCache.room())hold[n++]=new byte[65536];
        ok(!CoverCache.room());
        press(h,"p");
        ok(app.covers.capacity()==9 && app.covers.count()==9 && active(h,"warm")==null && active(h,"job")==null);
        for(int i=0;i<9;i++)ok(app.covers.get(h.catalog().items[i].picture)!=null);
        ok(n>0 && hold[n-1].length==65536);
        hold=null;vm.gc();
        press(h," ");pictures(app.job);settle(h);
        ok(app.covers.count()==27);
        System.out.println("PASS / 24 MiB heap with 32-bit mock pixels, low memory trimmed 27 to 9, recovered to 27");
    }
    private static void concurrentCovers()throws Exception{
        ok(new FeedLayout().select(2));
        for(int which=0;which<3;which++){
            BiliBerry app=new BiliBerry();Home h=app.home;h.start();
            app.job.complete(rows(10));
            FeedTask visible=active(h,"job"),meta=active(h,"warm");
            ok(visible.paths!=null && meta.paths==null && meta.page.page==2);
            if(which==2){
                press(h," ");ok(visible.cancelled && !meta.cancelled && active(h,"job")==meta);
                pictures(visible);meta.complete(rows(10,10));
                ok(value(h,"pageStart")==6 && h.catalog().count==20);continue;
            }
            if(which==1)visible.owner.finish(visible,visible.page,true,"TIMEOUT");
            meta.complete(rows(10,10));
            if(which==0){
                ok(active(h,"job")==visible && active(h,"warm")==null);
                pictures(visible);
            }
            ok(h.catalog().count==20 && active(h,"warm").paths!=null);
            h.onObscured();
        }
        System.out.println("PASS / concurrent list + visible covers, slow/failing images and early promotion");
    }
    private static void interruptions()throws Exception{
        concurrentCovers();
        ok(new FeedLayout().select(2));
        BiliBerry app=new BiliBerry();Home h=app.home;h.start();
        app.job.complete(rows(10));pictures(app.job);
        FeedTask meta=active(h,"warm");
        ok(meta.page.page==2 && meta.paths==null && meta.speculative);
        press(h," ");ok(active(h,"job")==meta && !meta.speculative && !meta.cancelled);
        meta.complete(rows(10,10));pictures(app.job);
        FeedTask images=active(h,"warm");
        ok(images.paths.length==6 && images.speculative);
        images.owner.cover(images,images.paths[0],new Bitmap(128,72));
        press(h," ");ok(active(h,"job")==images && !images.speculative && !images.cancelled);
        pictures(images);
        FeedTask later=active(h,"warm");
        ok(later.page.page==3 && later.speculative);
        later.owner.finish(later,later.page,false,"HTTP 412");
        ok(active(h,"job")==null && value(h,"pageStart")==12 && KeyboardTest.read(h.field,"failed")==null);
        press(h," ");ok(app.job!=later && app.job.page.page==3 && !app.job.speculative);
        app.job.complete(rows(20,10));pictures(app.job);
        FeedTask stale=active(h,"warm");int count=app.covers.count();
        h.onObscured();ok(stale.cancelled);pictures(stale);
        ok(app.covers.count()==count && active(h,"warm")==null);
        h.onExposed();stale=active(h,"warm");
        press(h,"m");ok(stale.cancelled && active(h,"warm")==null);
        press(h,"m");stale=active(h,"warm");
        app.switchAccount(new Account(AccountTest.nav(),AccountTest.session));
        pictures(stale);ok(stale.cancelled && app.covers.count()==0 && h.catalog()==null);
        app.job.complete("{\"item\":[]}");
        press(h,"h");app.job.complete(rows(10));pictures(app.job);
        meta=active(h,"warm");
        press(h,"r");meta.complete(rows(10,10));
        ok(meta.cancelled && h.catalog().count==10 && app.job.page.page==1);
        app.job.complete(rows(10).replace("false","true"));
        ok(active(h,"job")==null && active(h,"warm").paths!=null);settle(h);
        ok(app.covers.count()==10);press(h," ");
        ok(value(h,"top")==4 && active(h,"job")==null && active(h,"warm")==null);
    }
    static void run()throws Exception{
        wordmark();cells();
        for(int i=0;i<=3;i++){exercise(i);warmScreens(i);}
        interruptions();cursorPages();pressure();
        System.out.println("PASS / 200 warmed screens across four layouts, reverse paging, promotion and cancellation");
        RecordStore.viewData=null;
        byte[] search=RecordStore.data,watch=RecordStore.watchData;
        BiliBerry app=new BiliBerry();Home h=app.home;h.start();
        app.job.complete(rows(10));Catalog original=h.catalog();
        FeedPanel panel=(FeedPanel)h.field;
        ok(app.job.paths.length==4);
        press(h,"jjjj");ok(value(h,"selected")==4 && value(h,"top")==3);
        ok(!h.keyChar('l',0,0));
        layout(app,"JJ\r");ok(value(h,"selected")==4 && value(h,"top")==0);
        ok(h.catalog()==original && app.job.paths.length==7 && new FeedLayout().style()==2);
        for(int i=0;i<6;i++)panel.cover(app.job,original.items[i].picture,new Bitmap(128,72));
        panel.paint(new Graphics());ok(app.covers.count()==6);
        press(h,"BKNJ\r");ok("BV1234567104".equals(app.opened));
        press(h,"j");ok(app.job.page.page==2 && app.job.paths==null);
        FeedTask broken=app.job;broken.owner.finish(broken,broken.page,false,"IO");
        press(h,"r");ok(app.job.page.page==2);
        app.job.complete(rows(10,10));ok(value(h,"top")==6 && value(h,"selected")==7);
        ok(h.catalog().items[11].bv.equals("BV1234567111"));
        touch(h,300,340);ok("BV1234567110".equals(app.opened));
        touch(h,90,339);ok("BV1234567109".equals(app.opened));
        press(h,"P");ok(value(h,"top")==0 && h.catalog().count==20);
        press(h,"  ");ok(value(h,"top")==12 && app.job.paths!=null);
        press(h," ");ok(app.job.page.page==3);
        app.job.complete(rows(20,0));ok(value(h,"top")==14 && value(h,"pageStart")==18);
        press(h,"  ");ok(value(h,"top")==14 && !h.catalog().more);
        press(h,"PP");ok(value(h,"top")==6 && value(h,"selected")==6);
        layout(app,"K");
        ok(new FeedLayout().style()==2);
        layout(app,"K\r");ok(new FeedLayout().style()==1 && app.job.paths.length==5);
        ok(value(h,"top")==4 && value(h,"selected")==6);
        touch(h,320,81);ok(new FeedLayout().style()==1);
        touch(h,602,30);ok("search".equals(app.opened));
        touch(h,62,30);ok("search".equals(app.opened));
        press(h,"M");touch(h,240,74+6*36+18);
        ok(app.preferences.list.touchEvent(new TouchEvent(240,166)));
        ok(app.preferences.list.touchEvent(new TouchEvent(260,390)));
        app.preferences.onClose();
        ok(new FeedLayout().style()==3 && app.covers.capacity()==27 && app.job.paths.length==10);
        for(int i=0;i<9;i++)panel.cover(app.job,h.catalog().items[i].picture,new Bitmap(128,72));
        panel.paint(new Graphics());ok(app.covers.count()==9);
        panel.navigationMovement(1,0,0,0);ok(value(h,"selected")==7);
        panel.navigationMovement(0,1,0,0);ok(value(h,"selected")==10 && value(h,"top")==9);
        layout(app,"KKK\r");ok(value(h,"top")==9 && app.covers.capacity()==9);
        layout(app,"JJJ\r");ok(new FeedLayout().style()==3 && value(h,"top")==9);
        h.onObscured();h.onExposed();panel.paint(new Graphics());
        ok(value(h,"selected")==10 && value(h,"top")==9);
        app.switchAccount(new Account(AccountTest.nav(),AccountTest.session));
        touch(h,610,30);ok(app.screen!=null);app.screen.onClose();
        press(h,"F");app.job.complete(AccountTest.folders);press(h,"J");
        ok(value(h,"selected")==1 && app.covers.capacity()==3);
        press(h,"O");app.job.complete(rows(10).replace("false","true"));press(h," ");
        ok(value(h,"top")==1 && value(h,"pageStart")==9 && value(h,"selected")==9);
        press(h,"P");ok(value(h,"selected")==0);
        Home child=new Home(app,"42");child.start();
        app.job.complete("{\"replies\":[{\"content\":{\"message\":\"test\"}},{\"content\":{\"message\":\"next\"}}]}");
        press(child,"j");ok(value(child,"selected")==1 && !child.keyChar('L',0,0));
        ok(RecordStore.data==search && RecordStore.watchData==watch && RecordStore.viewData.length==2);
        RecordStore.deny=true;
        FeedLayout temp=new FeedLayout();ok(temp.style()==0 && !temp.select(1) && temp.style()==1);
        RecordStore.deny=false;
        RecordStore.viewData=new byte[]{1,-1};ok(new FeedLayout().style()==0);
        RecordStore.viewData=null;
        System.out.println("PASS / "+n+" layout, touch, paging, focus, thumbnail and preference checks");
    }
}
