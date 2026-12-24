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
    static void run()throws Exception{
        cells();
        for(int i=0;i<=3;i++)exercise(i);
        RecordStore.viewData=null;
        byte[] search=RecordStore.data,watch=RecordStore.watchData;
        BiliBerry app=new BiliBerry();Home h=app.home;h.start();
        app.job.complete(rows(10));Catalog original=h.catalog();
        FeedPanel panel=(FeedPanel)h.field;
        ok(app.job.paths.length==4);
        press(h,"jjjj");ok(value(h,"selected")==4 && value(h,"top")==3);
        ok(!h.keyChar('l',0,0));
        press(h,"MLJJ\r");ok(value(h,"selected")==4 && value(h,"top")==0);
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
        press(h,"MLK");panel.paint(new Graphics());h.onClose();h.onClose();
        ok(new FeedLayout().style()==2);
        press(h,"MLK\r");ok(new FeedLayout().style()==1 && app.job.paths.length==5);
        ok(value(h,"top")==4 && value(h,"selected")==6);
        touch(h,320,81);ok(new FeedLayout().style()==1);
        touch(h,602,30);ok("search".equals(app.opened));
        touch(h,62,30);touch(h,240,295);touch(h,260,390);
        ok(new FeedLayout().style()==3 && app.covers.capacity()==9 && app.job.paths.length==10);
        for(int i=0;i<9;i++)panel.cover(app.job,h.catalog().items[i].picture,new Bitmap(128,72));
        panel.paint(new Graphics());ok(app.covers.count()==9);
        panel.navigationMovement(1,0,0,0);ok(value(h,"selected")==7);
        panel.navigationMovement(0,1,0,0);ok(value(h,"selected")==10 && value(h,"top")==9);
        press(h,"MLKKK\r");ok(value(h,"top")==9 && app.covers.capacity()==6);
        press(h,"MLJJJ\r");ok(new FeedLayout().style()==3 && value(h,"top")==9);
        h.onObscured();h.onExposed();panel.paint(new Graphics());
        ok(value(h,"selected")==10 && value(h,"top")==9);
        app.switchAccount(new Account(AccountTest.nav(),AccountTest.session));
        touch(h,610,30);ok(app.screen!=null);app.screen.onClose();
        press(h,"F");app.job.complete(AccountTest.folders);press(h,"J");
        ok(value(h,"selected")==1 && app.covers.capacity()==6);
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
