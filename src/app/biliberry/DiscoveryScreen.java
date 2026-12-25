package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.container.MainScreen;
import net.rim.device.api.system.Bitmap;

/** The local channel picker does not request the hot list until it is opened. */
final class DiscoveryScreen extends MainScreen {
    private final BiliBerry app;
    private final DiscoveryPanel panel;
    DiscoveryScreen(BiliBerry a,String mid){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        app=a;
        if(mid.length()==0)panel=new ExplorePanel(a,this);
        else panel=new SpacePanel(a,this,mid);
        add(panel);
    }
    void resume(){if(!app.background && app.getActiveScreen()==this)panel.resume();}
    void stop(){panel.stop();}
    protected void onExposed(){super.onExposed();resume();}
    protected void onObscured(){stop();super.onObscured();}
    protected void onUndisplay(){stop();super.onUndisplay();}
    protected boolean onSavePrompt(){return true;}
    protected boolean keyChar(char c,int flags,int time){
        return panel.press(Character.toLowerCase(c)) || super.keyChar(c,flags,time);
    }
    public boolean onClose(){
        if(!panel.back()){
            stop();
            if(panel instanceof SpacePanel)app.spaces--;
            app.popScreen(this);
        }
        return true;
    }
    void search(String term){
        stop();app.results(term);app.popScreen(this);app.resumeResults();
    }
}

abstract class DiscoveryPanel extends BerryField implements FeedTarget {
    final BiliBerry app;
    final DiscoveryScreen screen;
    Catalog data;
    String note="";
    Bitmap avatar;
    FeedTask task,photo;
    int focus;
    DiscoveryPanel(BiliBerry a,DiscoveryScreen s){app=a;screen=s;}
    void stop(){
        if(task!=null)task.cancel();
        if(photo!=null)photo.cancel();
        task=photo=null;
    }
    void read(int mode,String query){
        stop();data=null;avatar=null;note="正在加载…";
        try{
            task=new FeedTask(app,this,new Catalog(mode,query,1),null);
            task.start();
        }catch(Throwable low){task=null;note="暂时无法加载，按 R 重试";}
        invalidate();
    }
    public void finish(FeedTask who,Catalog page,boolean cover,String error){
        if(who==null || app.background || app.getActiveScreen()!=screen)return;
        if(who==photo){photo=null;return;}
        if(who!=task)return;
        task=null;
        if(error!=null){
            note="API -352".equals(error)||"HTTP 412".equals(error)?"访问受限，请稍后按 R 重试":"加载失败，按 R 重试";
            if(("API -101".equals(error)||"HTTP 401".equals(error)) && page.mode==Catalog.MEMBER_CARD){
                app.switchAccount(null);note="登录已失效，按 R 查看公开资料";
            }
        }else{
            data=page;note="";
            if(page.creator!=null && page.creator.face.length()>0){
                try{
                    photo=new FeedTask(app,this,page,new String[]{page.creator.face});
                    photo.start();
                }catch(Throwable low){photo=null;}
            }
            if(page.mode==Catalog.TRENDS){
                focus=0;
                if(page.count==0)note="暂无热搜，按 R 刷新";
            }
        }
        invalidate();
    }
    public void cover(FeedTask who,String path,Bitmap image){
        if(who==photo){avatar=image;invalidate();}
    }
    abstract void resume();
    abstract boolean press(char k);
    abstract void choose();
    abstract void move(int dx,int dy);
    boolean back(){return false;}
    protected boolean navigationMovement(int dx,int dy,int status,int time){
        move(dx==0?0:dx>0?1:-1,dy==0?0:dy>0?1:-1);return true;
    }
    protected boolean navigationClick(int status,int time){choose();return true;}
    void tile(Graphics g,int i,String label,int x,int y,int w,int h){
        boolean on=focus==i;
        card(g,x,y,w,h,on?Pink.FOCUS:Pink.WHITE,on?Pink.MAIN:Pink.LINE);
        text(g,label,x+14,y+(h-26)/2,w-27,key,on?Pink.WINE:Pink.INK);
    }
    boolean pressMove(char k){
        if(k=='j'||k=='k')move(0,k=='j'?1:-1);
        else if(k=='b'||k=='n')move(k=='b'?-1:1,0);
        else if(k==10||k==13)choose();
        else return false;
        return true;
    }
}

final class ExplorePanel extends DiscoveryPanel {
    boolean trends;
    ExplorePanel(BiliBerry a,DiscoveryScreen s){super(a,s);}
    void resume(){if(trends && data==null && task==null)read(Catalog.TRENDS,"");}
    boolean back(){
        if(!trends)return false;
        stop();trends=false;data=null;focus=1;note="";invalidate();return true;
    }
    boolean press(char k){
        if(pressMove(k))return true;
        if(!trends && k=='u'){findUsers();return true;}
        if(k=='r' && trends)read(Catalog.TRENDS,"");
        else if(!trends && (k=='t'||k=='r')){focus=k=='t'?1:0;choose();}
        else return false;
        return true;
    }
    private void findUsers(){
        screen.onClose();app.search(true);
    }
    void move(int dx,int dy){
        if(trends){
            if(data==null)return;
            focus=Math.max(0,Math.min(data.count-1,focus+(dy!=0?dy:dx*5)));
        }else if(dy==0){
            focus=Math.max(0,Math.min(Discovery.IDS.length+1,focus+dx));
        }else if(focus<2){
            if(dy>0)focus=2+focus*2;
        }else if(focus<6 && dy<0)focus=(focus-2)/2;
        else if(focus+dy*4<Discovery.IDS.length+2)focus+=dy*4;
        invalidate();
    }
    void choose(){
        if(trends){
            if(data!=null && focus<data.count)screen.search(data.items[focus].title);
            else if(task==null)read(Catalog.TRENDS,"");
        }else if(focus==0)app.browse(Catalog.RANK,"");
        else if(focus==1){trends=true;focus=0;resume();}
        else app.browse(Catalog.REGION,Discovery.IDS[focus-2]);
    }
    protected boolean touchEvent(TouchEvent e){
        if(e.getEvent()!=TouchEvent.CLICK)return super.touchEvent(e);
        int x=e.getX(1)-20,y=e.getY(1);
        if(y<66){screen.onClose();return true;}
        if(!trends && y>=155 && y<201 && x>370){findUsers();return true;}
        if(trends && y>=437){read(Catalog.TRENDS,"");return true;}
        if(x<0 || x>=600)return true;
        if(trends){
            if(y<85 || y>=420 || x%305>=295 || (y-85)%67>=56)return true;
            int n=x/305*5+(y-85)/67;
            if(data==null || n>=data.count)return true;
            focus=n;
        }else if(y>=84 && y<148 && x%305<295)focus=x/305;
        else if(y>=207 && y<423 && (y-207)%72<60 && x%153<141)
            focus=2+x/153+4*((y-207)/72);
        else return true;
        choose();return true;
    }
    protected void paint(Graphics g){
        head(g,trends?"‹  实时热搜":"‹  发现");
        if(trends){
            if(note.length()>0)text(g,note,25,204,590,key,Pink.SECOND);
            if(data!=null)for(int i=0;i<data.count;i++){
                int x=20+i/5*305,y=85+i%5*67;
                card(g,x,y,295,56,i==focus?Pink.FOCUS:Pink.WHITE,i==focus?Pink.MAIN:Pink.LINE);
                text(g,""+(i+1),x+13,y+15,35,key,i<3?Pink.WINE:Pink.SECOND);
                text(g,data.items[i].title,x+53,y+16,228,small,Pink.INK);
            }
            foot(g,"J / K 选择   B / N 换列   回车 搜索   R 刷新   Back 返回");
            return;
        }
        tile(g,0,"R    全站排行榜",20,84,295,64);
        tile(g,1,"T    实时热搜",325,84,295,64);
        text(g,"分区新作",23,166,300,key,Pink.INK);
        right(g,"U   搜 UP 主  ›",612,166,small,Pink.WINE);
        for(int n=0;n<Discovery.ZONES.length;n++)
            tile(g,n+2,Discovery.ZONES[n],20+n%4*153,207+n/4*72,141,60);
        foot(g,"B / N 左右   J / K 上下   回车 打开   Back 返回");
    }
}
