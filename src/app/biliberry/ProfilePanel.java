package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.system.Bitmap;

/** Session data only. Keep one small avatar and cancel both lanes when leaving. */
final class ProfilePanel extends BerryField implements FeedTarget {
    private static final String[] LABEL={"关注","粉丝","我的动态","我的投稿","稍后再看","我的收藏","关注动态","观看历史","个性推荐","退出登录"};
    private static final String KEYS="uatvofdygx";
    private static final int[] TAB={Catalog.FOLLOWING,Catalog.FANS,Catalog.POSTS,Catalog.UPLOADS,
        Catalog.LATER,Catalog.FOLDERS,Catalog.DYNAMIC,Catalog.HISTORY,Catalog.RECOMMEND};
    private final LoginScreen screen;
    private final BiliBerry app;
    private final Account owner;
    private int cursor=4;
    private Font caption;
    protected void refreshFonts(){caption=Layout.font(Font.PLAIN,17);}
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
        avatar(view,g,user.name,face,x,y);
    }
    static void avatar(BerryField view,Graphics g,String name,Bitmap face,int x,int y){
        if(face!=null){view.image(g,x,y,40,40,face);return;}
        view.fillRound(g,x,y,40,40,40,Pink.FOCUS);
        String s=name;
        if(s.length()==0 || s.charAt(0)>=0xd800 && s.charAt(0)<=0xdfff)s="B";
        s=s.substring(0,1);
        view.text(g,s,x+(40-view.adv(view.key,s))/2,y+6,33,view.key,Pink.WINE);
    }
    boolean press(char k){
        if(k=='r'){load();return true;}
        if(k=='j'||k=='k'){move(k=='j'?1:-1);return true;}
        if(k==10||k==13){choose();return true;}
        int index=KEYS.indexOf(k);
        if(index<0)return false;
        cursor=index;choose();return true;
    }
    private void move(int step){cursor=Math.max(0,Math.min(LABEL.length-1,cursor+step));invalidate();}
    private void choose(){
        if(owner!=app.account){screen.onClose();return;}
        if(cursor==TAB.length)screen.logout();else screen.go(TAB[cursor]);
    }
    protected boolean navigationMovement(int dx,int dy,int st,int time){
        if(dy>0 && cursor<4)move(4+cursor/2-cursor);
        else if(dy<0 && cursor>=4 && cursor<6)move((cursor-4)*2-cursor);
        else if(dy!=0 && cursor>=4 && (dy<0 || cursor<8))move(dy>0?2:-2);
        else if(dx!=0)move(dx>0?1:-1);
        return true;
    }
    protected boolean navigationClick(int st,int time){choose();return true;}
    private boolean tall(){return Layout.tall();}
    private int tileStep(){
        if(!tall())return 64;
        int step=(Layout.dh()-43-14-237)/3;
        return step<64?64:step;
    }
    private int tileH(){return tall()?150:55;}
    private int[] tileRect(int n){
        int idx=n-4;
        return new int[]{20+(idx%2)*305,237+(idx/2)*tileStep(),295,tileH()};
    }
    protected boolean touchEvent(TouchEvent e){
        if(e.getEvent()!=TouchEvent.CLICK)return super.touchEvent(e);
        int x=Layout.ux(e.getX(1)),y=Layout.uy(e.getY(1));
        if(y<65)screen.onClose();
        else if(y>=237){
            for(int n=4;n<LABEL.length;n++){
                int[] r=tileRect(n);
                if(x>=r[0] && x<r[0]+r[2] && y>=r[1] && y<r[1]+r[3]){cursor=n;choose();break;}
            }
        }else if(y>=153 && y<223 && x>=20 && x<620){
            cursor=(x-20)/150;choose();
        }else if(y>=80 && y<153)load();
        return true;
    }
    boolean valid(){return owner==app.account;}
    boolean needsStats(){return data==null && stats==null;}
    protected void paint(Graphics g){
        if(!valid()){head(g,"登录已失效");foot(g,"Back  返回首页");return;}
        int days=(int)Math.max(0L,(owner.created+Account.AGE-System.currentTimeMillis()+86399999L)/86400000L);
        head(g,owner.remembered?"个人主页   ·   剩余 "+days+" 天":"个人主页   ·   仅本次");
        card(g,20,80,600,143,Pink.WHITE,Pink.LINE);
        avatar(this,g,owner,app.avatar,39,98);
        rawText(g,owner.name,94,89,338,med,Pink.INK);
        text(g,"UID "+owner.mid,95,123,316,small,Pink.SECOND);
        right(g,(owner.level.length()==0?"":"LV"+owner.level+"  ")+owner.member,596,93,key,Pink.WINE);
        right(g,owner.coins.length()==0?"":owner.coins+" 硬币",596,124,small,Pink.SECOND);
        rect(g,38,153,560,1,Pink.LINE);
        for(int n=0;n<4;n++){
            int x=20+n*150;
            if(n>0)rect(g,x,165,1,46,Pink.LINE);
            if(cursor==n)card(g,x+4,157,142,62,Pink.FOCUS,Pink.MAIN);
            String label=KEYS.substring(n,n+1).toUpperCase()+"  "+LABEL[n];
            String value=n==3?"视频  ›":data==null?"—":n==0?data.following:n==1?data.followers:data.posts;
            text(g,label,x+(150-adv(caption,label))/2,163,136,caption,Pink.WINE);
            text(g,value,x+Math.max(6,(150-adv(key,value))/2),186,138,key,Pink.INK);
        }
        for(int n=4;n<LABEL.length;n++){
            int[] r=tileRect(n);
            int x=r[0],y=r[1];
            card(g,x,y,r[2],r[3],cursor==n?Pink.FOCUS:Pink.WHITE,cursor==n?Pink.MAIN:Pink.LINE);
            int ty=y+(tall()?(r[3]-28)/2:14);
            text(g,KEYS.substring(n,n+1).toUpperCase(),x+20,ty,37,key,Pink.WINE);
            text(g,LABEL[n],x+66,ty,215,key,n==TAB.length?Pink.WINE:Pink.INK);
        }
        foot(g,(note.length()>0?note+"   ":"")+"J / K 选择   回车 打开   R 刷新   Back 返回");
    }
}
