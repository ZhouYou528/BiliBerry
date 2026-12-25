package app.biliberry;

import net.rim.device.api.ui.*;

/** An author card is scoped to the viewer that requested its follow state. */
final class SpacePanel extends DiscoveryPanel {
    private static final String KEYS="vctf";
    private final String mid;
    private Account viewer;
    private int revision;
    private boolean refresh;
    SpacePanel(BiliBerry app,DiscoveryScreen screen,String id){
        super(app,screen);mid=id;
    }
    void resume(){
        if(task!=null && viewer==app.account)return;
        if(data!=null && viewer==app.account && revision==app.savedRevision() && !refresh)return;
        load();
    }
    private void load(){
        refresh=false;viewer=app.account;revision=app.savedRevision();
        read(viewer==null?Catalog.CARD:Catalog.MEMBER_CARD,mid);
    }
    private boolean valid(){return viewer==app.account && (viewer==null || !viewer.expired());}
    private String action(){
        if(!valid())return "R   刷新资料";
        if(viewer==null)return "F   登录关注";
        if(viewer.mid.equals(mid))return "我的空间";
        if(data==null || data.creator.relation<0)return "R   刷新状态";
        return data.creator.relation==1?"F   取消关注":"F   关注";
    }
    boolean press(char k){
        if(pressMove(k))return true;
        if(k=='r'){if(task==null)load();return true;}
        int n=KEYS.indexOf(k);
        if(n<0)return false;
        focus=n;choose();return true;
    }
    void move(int dx,int dy){
        if(dy>0 && focus<2)focus+=2;
        else if(dy<0 && focus>=2)focus-=2;
        else if(dx!=0)focus=Math.max(0,Math.min(3,focus+dx));
        invalidate();
    }
    void choose(){
        if(task!=null)return;
        if(!valid() || data==null){load();return;}
        if(focus==0)app.browse(viewer==null?Catalog.PUBLIC_VIDEOS:Catalog.UPLOADS,mid);
        else if(focus==1)app.browse(Catalog.LIBRARY,mid);
        else if(focus==2)app.browse(viewer==null?Catalog.PUBLIC_POSTS:Catalog.POSTS,mid);
        else if(viewer==null)app.login();
        else if(viewer.mid.equals(mid))return;
        else if(data.creator.relation<0)load();
        else{
            // On return, also re-read after a timeout: the POST may have succeeded.
            refresh=true;
            app.write(data.creator.relation==1?Change.UNFOLLOW:Change.FOLLOW,mid,"","",data.creator.name);
        }
    }
    protected boolean touchEvent(TouchEvent e){
        if(e.getEvent()!=TouchEvent.CLICK)return super.touchEvent(e);
        int x=e.getX(1)-20,y=e.getY(1);
        if(y<66)screen.onClose();
        else if(y>=437 || data==null)press('r');
        else if(y>=293 && y<425 && (y-293)%69<60 && x>=0 && x<600 && x%305<295){
            focus=(y-293)/69*2+x/305;choose();
        }
        return true;
    }
    protected void paint(Graphics g){
        head(g,"‹  UP 主空间");
        if(data==null || !valid()){
            text(g,note.length()>0?note:"按 R 刷新资料",25,210,590,key,Pink.SECOND);
            foot(g,"R 刷新    Back 返回");return;
        }
        CreatorInfo u=data.creator;
        card(g,20,80,600,199,Pink.WHITE,Pink.LINE);
        ProfilePanel.avatar(this,g,u.name,avatar,37,101);
        rawText(g,u.name,94,90,408,med,Pink.INK);
        text(g,"UID "+mid,94,123,452,small,Pink.SECOND);
        right(g,u.level,596,99,key,Pink.WINE);
        String sign=u.sign.length()==0?"暂无签名":u.sign;
        int end=FeedPanel.fit(small,sign,0,551);
        text(g,sign.substring(0,end),38,155,562,small,Pink.SECOND);
        if(end<sign.length())text(g,sign.substring(end),38,181,562,small,Pink.SECOND);
        rect(g,38,211,562,1,Pink.LINE);
        stat(g,0,"投稿",u.videos);stat(g,1,"粉丝",u.fans);
        stat(g,2,"关注",u.following);stat(g,3,"获赞",u.likes);
        tile(g,0,"V   视频投稿",20,293,295,60);
        tile(g,1,"C   合集与系列",325,293,295,60);
        tile(g,2,"T   个人动态",20,362,295,60);
        tile(g,3,action(),325,362,295,60);
        foot(g,"B / N 左右   J / K 上下   回车 打开   R 刷新   Back 返回");
    }
    private void stat(Graphics g,int n,String title,String value){
        int x=37+n*145;
        text(g,title,x,215,131,small,Pink.SECOND);
        text(g,value,x,240,133,key,Pink.WINE);
    }
}
