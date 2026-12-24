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
    private static String rows(int count){
        StringBuilder rows=new StringBuilder("{\"list\":[");
        for(int i=0;i<count;i++){
            if(i>0)rows.append(',');
            rows.append("{\"title\":\"演示视频 "+i+" 这是用于测试的加长标题\",\"duration\":124,\"bvid\":\"BV123456789"+i+
                "\",\"pic\":\"//i0.hdslb.com/bfs/archive/row"+i+".jpg\"}");
        }
        return rows.append("],\"no_more\":false}").toString();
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
    static void run()throws Exception{
        cells();
        RecordStore.viewData=null;
        byte[] search=RecordStore.data,watch=RecordStore.watchData;
        BiliBerry app=new BiliBerry();Home h=app.home;h.start();
        app.job.complete(rows(10));Catalog original=h.catalog();
        FeedPanel panel=(FeedPanel)h.field;
        ok(app.job.paths.length==4);
        press(h,"jjjjL");ok(value(h,"selected")==4 && value(h,"top")==0);
        ok(h.catalog()==original && app.job.paths.length==7 && new FeedLayout().style()==2);
        for(int i=0;i<6;i++)panel.cover(app.job,original.items[i].picture,new Bitmap(128,72));
        panel.paint(new Graphics());ok(app.covers.count()==6);
        press(h,"BKNJ\r");ok("BV1234567894".equals(app.opened));
        press(h," ");ok(value(h,"top")==6 && value(h,"selected")==6);
        press(h,"NNJ");ok(value(h,"selected")==9);
        app.opened=null;touch(h,300,340);ok(app.opened==null);
        touch(h,90,339);ok("BV1234567899".equals(app.opened));
        press(h,"P");ok(value(h,"top")==0 && h.catalog()==original);
        press(h,"  ");ok(app.job.page.page==2);
        app.job.complete(rows(4));ok(value(h,"top")==0);
        press(h,"P");ok(app.job.page.page==1);
        app.job.complete(rows(10));ok(value(h,"top")==6 && value(h,"selected")==6);
        press(h,"MLK");panel.paint(new Graphics());h.onClose();h.onClose();
        ok(new FeedLayout().style()==2);
        press(h,"MLK\r");ok(new FeedLayout().style()==1 && app.job.paths.length==5);
        ok(value(h,"top")==4 && value(h,"selected")==6);
        touch(h,320,81);ok(new FeedLayout().style()==0 && value(h,"selected")==6);
        touch(h,320,81);ok(new FeedLayout().style()==1);
        touch(h,602,30);touch(h,240,310);touch(h,260,390);
        ok(new FeedLayout().style()==3 && app.covers.capacity()==9 && app.job.paths.length==10);
        for(int i=0;i<9;i++)panel.cover(app.job,h.catalog().items[i].picture,new Bitmap(128,72));
        panel.paint(new Graphics());ok(app.covers.count()==9);
        panel.navigationMovement(1,0,0,0);ok(value(h,"selected")==7);
        panel.navigationMovement(0,1,0,0);ok(value(h,"selected")==9 && value(h,"top")==9);
        press(h,"L");ok(value(h,"top")==7 && app.covers.capacity()==6 && new FeedLayout().toggle()==3);
        press(h,"L");ok(new FeedLayout().style()==3 && value(h,"top")==9);
        h.onObscured();h.onExposed();panel.paint(new Graphics());
        ok(value(h,"selected")==9 && value(h,"top")==9);
        app.switchAccount(new Account(AccountTest.nav(),AccountTest.session));
        press(h,"F");app.job.complete(AccountTest.folders);press(h,"J");
        ok(value(h,"selected")==1 && app.covers.capacity()==6);
        press(h,"O");app.job.complete(rows(10));press(h," ");ok(value(h,"top")==9);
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
