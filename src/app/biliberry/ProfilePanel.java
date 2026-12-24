package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.system.Bitmap;

/** Session data only. Keep one small avatar and cancel both lanes when leaving. */
final class ProfilePanel extends BerryField implements FeedTarget {
    private static final String[] LABEL={"稍后再看","我的收藏","关注动态","观看历史","个性推荐","退出登录"};
    private static final String KEYS="ofdygx";
    private static final int[] TAB={Catalog.LATER,Catalog.FOLDERS,Catalog.DYNAMIC,Catalog.HISTORY,Catalog.RECOMMEND};
    private final LoginScreen screen;
    private final BiliBerry app;
    private final Account owner;
    private int cursor;
    private FeedTask stats,photo;
    private Catalog data;
    private String note="";
    ProfilePanel(LoginScreen view,Account account){screen=view;app=view.app;owner=account;}
    void stop(){
        if(stats!=null)stats.cancel();
        if(photo!=null)photo.cancel();
        stats=photo=null;
    }
    void load(){
        if(app.account!=owner || stats!=null || app.background)return;
        Catalog c=new Catalog(Catalog.STATS,"",1);
        note="加载中";
        try{
            stats=new FeedTask(app,this,c,null);stats.start();
            if(app.avatar==null && owner.face.length()!=0 && photo==null){
                photo=new FeedTask(app,this,c,new String[]{owner.face});photo.start();
            }
        }catch(Throwable failure){stop();note="R 重试";}
        invalidate();
    }
    public void cover(FeedTask who,String path,Bitmap image){
        if(who==photo && app.account==owner && owner.face.equals(path)){app.avatar=image;invalidate();}
    }
    public void finish(FeedTask who,Catalog page,boolean image,String error){
        if(who==photo){photo=null;return;}
        if(who!=stats || owner!=app.account)return;
        stats=null;
        if("API -101".equals(error) || "HTTP 401".equals(error)){screen.logout();return;}
        if(error==null){
            data=page;
            if(page.balance!=null)owner.coins=page.balance;
        }
        note=error==null?"":"统计暂不可用";invalidate();
    }
    static void avatar(BerryField view,Graphics g,Account user,Bitmap face,int x,int y){
        if(face!=null){g.drawBitmap(x,y,40,40,face,0,0);return;}
        g.setColor(Pink.FOCUS);g.fillRoundRect(x,y,40,40,40,40);
        String s=user.name;
        if(s.length()==0 || s.charAt(0)>=0xd800 && s.charAt(0)<=0xdfff)s="B";
        s=s.substring(0,1);
        view.text(g,s,x+(40-view.key.getAdvance(s))/2,y+6,33,view.key,Pink.WINE);
    }
    boolean press(char k){
        if(k=='r'){load();return true;}
        if(k=='j'||k=='k'){move(k=='j'?1:-1);return true;}
        if(k==10||k==13){choose();return true;}
        int index=KEYS.indexOf(k);
        if(index<0)return false;
        cursor=index;choose();return true;
    }
    private void move(int step){cursor=Math.max(0,Math.min(5,cursor+step));invalidate();}
    private void choose(){if(cursor==5)screen.logout();else screen.go(TAB[cursor]);}
    protected boolean navigationMovement(int dx,int dy,int st,int time){
        if(dy!=0)move(dy>0?2:-2);else if(dx!=0)move(dx>0?1:-1);
        return true;
    }
    protected boolean navigationClick(int st,int time){choose();return true;}
    protected boolean touchEvent(TouchEvent e){
        if(e.getEvent()!=TouchEvent.CLICK)return super.touchEvent(e);
        int x=e.getX(1),y=e.getY(1);
        if(y<65)screen.onClose();
        else if(y>=237 && y<429 && (y-237)%64<55 && x>=20 && x<620 && (x-20)%305<295){
            cursor=2*((y-237)/64)+(x-20)/305;choose();
        }else if(y>=160 && y<228)load();
        return true;
    }
    protected void paint(Graphics g){
        int days=(int)Math.max(0L,(owner.created+Account.AGE-System.currentTimeMillis()+86399999L)/86400000L);
        head(g,owner.remembered?"个人主页   ·   剩余 "+days+" 天":"个人主页   ·   仅本次");
        card(g,20,80,600,143,Pink.WHITE,Pink.LINE);
        avatar(this,g,owner,app.avatar,39,98);
        text(g,owner.name,94,89,338,med,Pink.INK);
        text(g,"UID "+owner.mid,95,123,316,small,Pink.SECOND);
        right(g,(owner.level.length()==0?"":"LV"+owner.level+"  ")+owner.member,596,93,key,Pink.WINE);
        right(g,owner.coins.length()==0?"":owner.coins+" 硬币",596,124,small,Pink.SECOND);
        rect(g,38,156,560,1,Pink.LINE);
        text(g,"关注  "+(data==null?"—":data.following),41,176,175,key,Pink.INK);
        text(g,"粉丝  "+(data==null?"—":data.followers),232,176,181,key,Pink.INK);
        text(g,note.length()>0?note:"动态  "+(data==null?"—":data.posts),428,176,175,key,Pink.INK);
        for(int n=0;n<6;n++){
            int x=20+n%2*305,y=237+n/2*64;
            card(g,x,y,295,55,cursor==n?Pink.FOCUS:Pink.WHITE,cursor==n?Pink.MAIN:Pink.LINE);
            text(g,KEYS.substring(n,n+1).toUpperCase(),x+20,y+14,37,key,Pink.WINE);
            text(g,LABEL[n],x+66,y+14,215,key,n==5?Pink.WINE:Pink.INK);
        }
        foot(g,"J 下一个   K 上一个   回车 打开   R 刷新   Back 返回");
    }
}
