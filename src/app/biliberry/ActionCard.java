package app.biliberry;

import net.rim.device.api.ui.*;

/** Button hit boxes are local to this field, including when it follows a native editor. */
final class ActionCard extends BerryField {
    private static final int EDIT=0,ASK=1,SENDING=2,RESULT=3;
    static final int WIDTH=474;
    private static final int PAD=24,GAP=14,BUTTON=54;
    private static final String[] YES={"点赞","取消点赞","加入收藏","移出收藏","加入稍后再看",
        "移出稍后再看","发布评论","确认投币","关注","取消关注","投币并点赞","确认三连"};
    private static final String[] SENT={"已点赞","已取消点赞","已加入收藏夹","已移出收藏夹","已加入稍后再看",
        "已移出稍后再看","评论已提交","已投 1 枚硬币","已关注","已取消关注","投币点赞已提交","三连已提交"};
    private final WriteScreen screen;
    private final Change action;
    private final String account;
    private Font title,subject,tiny;
    protected void refreshFonts(){
        title=Layout.font(Font.BOLD,25);
        subject=Layout.font(Font.PLAIN,21);
        tiny=Layout.font(Font.PLAIN,16);
    }
    private int phase,choice=-1,first,count,designWidth=WIDTH,designHeight=205;
    private final int[] offsets=new int[25];
    private boolean success;
    private String message="",body="";
    private byte[][] qr;
    ActionCard(WriteScreen owner,Change change,String name){
        screen=owner;action=change;account=name;
        phase=change.kind==Change.COMMENT?EDIT:ASK;
        body=change.name;
    }
    boolean primary(){return choice==1;}
    boolean cancelSelected(){return choice==0;}
    void chooseSide(boolean yes){if(phase==ASK){choice=yes?1:0;invalidate();}}
    void empty(){message="请先输入内容";invalidate();}
    void edit(){phase=EDIT;message="";choice=-1;first=0;resize();}
    void review(){
        phase=ASK;choice=1;first=0;message="";
        if(action.kind==Change.COMMENT)body=action.preview();
        resize();
    }
    void sending(){phase=SENDING;resize();}
    void end(boolean accepted,String reason,byte[][] pixels){
        phase=RESULT;success=accepted;message=reason;qr=pixels;choice=1;resize();
    }
    private void resize(){updateLayout();invalidate();}
    private int visible(){return action.kind==Change.COMMENT?4:2;}
    void scroll(int step){
        if(phase!=ASK)return;
        first=Math.max(0,Math.min(count-visible(),first+step));invalidate();
    }
    protected void layout(int w,int h){
        ensureFonts();
        int width=Math.min(Layout.ux(w),WIDTH),dh=Layout.uy(h),height;
        count=0;
        if(phase==ASK){
            int at=0;
            while(at<body.length() && count<offsets.length-1){
                at=FeedPanel.fit(subject,body,at,width-PAD*2-2);
                offsets[++count]=at;
            }
            first=Math.min(first,Math.max(0,count-visible()));
            height=208+Math.max(1,Math.min(count,visible()))*28+(action.spends()?46:0);
        }else if(phase==EDIT)height=116;
        else if(phase==SENDING)height=134;
        else height=qr==null?205:283;
        designWidth=width;designHeight=Math.min(dh,height);
        setExtent(Layout.sx(width),Layout.sy(designHeight));
    }
    protected boolean navigationMovement(int dx,int dy,int status,int time){
        if(phase==ASK){
            if(dy!=0 && count>visible())scroll(dy>0?1:-1);
            else if(dx!=0 || dy!=0)chooseSide(dx!=0?dx>0:dy>0);
        }
        return true;
    }
    protected boolean navigationClick(int status,int time){
        screen.activateButton();return true;
    }
    private int buttonY(){return designHeight-BUTTON-(phase==ASK?54:22);}
    protected boolean touchEvent(TouchEvent e){
        if(e.getEvent()!=TouchEvent.CLICK)return super.touchEvent(e);
        int x=Layout.ux(e.getX(1)),y=Layout.uy(e.getY(1)),w=designWidth;
        if(phase==SENDING || x<PAD || x>=w-PAD)return true;
        if(y<buttonY() || y>=buttonY()+BUTTON){
            if(phase==ASK && y>=65 && y<buttonY())scroll(y<(65+buttonY())/2?-1:1);
            return true;
        }
        if(phase==RESULT)screen.onClose();
        else if(x<(w-GAP)/2)screen.touchButton(false);
        else if(x>=(w-GAP)/2+GAP)screen.touchButton(true);
        return true;
    }
    private void center(Graphics g,String label,int x,int y,int w,Font f,int color){
        int dx=Math.max(0,(w-adv(f,label))/2);
        text(g,label,x+dx,y,w-dx,f,color);
    }
    private void button(Graphics g,int x,int width,String label,boolean yes,boolean focus){
        int y=buttonY();
        if(focus){
            fillRoundRaw(g,x-4,y-4,width+8,BUTTON+8,34,yes?0xDD4276:0x807989);
            fillRoundRaw(g,x-2,y-2,width+4,BUTTON+4,30,Pink.WHITE);
        }
        fillRound(g,x,y,width,BUTTON,26,yes?Pink.MAIN:0xF2F2F6);
        center(g,label,x,y+13,width,key,yes?0x371023:0x514C59);
    }
    private void buttons(Graphics g){
        int w=designWidth,half=(w-GAP)/2;
        if(phase==RESULT){button(g,PAD,w-2*PAD,"完成",true,false);return;}
        String left=phase==ASK && action.kind==Change.COMMENT?"修改":"取消";
        String right=phase==EDIT?"预览":action.kind==Change.COMMENT && action.root.length()>0?"发布回复":YES[action.kind];
        button(g,PAD,half-PAD,left,false,choice==0);
        button(g,half+GAP,w-half-GAP-PAD,right,true,choice==1);
    }
    private void confirmation(Graphics g){
        int w=designWidth,area=w-2*PAD;
        String heading=action.kind==Change.COMMENT?action.name:action.title();
        String user="账号  "+account;
        int userWidth=Math.min(area*2/5,adv(tiny,user)+2);
        text(g,heading,PAD,20,area-userWidth-12,title,0x2F202B);
        text(g,user,w-PAD-userWidth,27,userWidth,tiny,0x766D77);
        int end=Math.min(count,first+visible());
        for(int i=first;i<end;i++)rawText(g,body.substring(offsets[i],offsets[i+1]),PAD,63+(i-first)*28,area,subject,0x433A45);
        int y=buttonY()-(action.spends()?46:0);
        text(g,(action.follows()?"UID  ":"av")+action.aid,PAD,y-35,area,tiny,0x766D77);
        if(action.spends()){
            card(g,PAD,y-4,area,35,Pink.BASE,Pink.BASE);
            text(g,action.kind==Change.TRIPLE?"点赞、收藏、最多投 2 币，投币不可撤回":"将扣除 1 枚硬币，投币后无法撤回",PAD+11,y+1,area-22,small,Pink.WINE);
        }
        String keys=choice==1?"回车 / Y 确认":choice==0?
            (action.kind==Change.COMMENT?"回车修改":"回车取消"):"回车 + Y 确认";
        String moves=count>visible()?"J/K "+(first+1)+"–"+end+"/"+count:"B/N 选择";
        String hint=moves+"   "+keys+"   Back 返回";
        if(adv(tiny,hint)>area)hint=keys+"   Back 返回";
        center(g,hint,PAD,designHeight-38,area,tiny,0x766D77);
    }
    private void result(Graphics g){
        int w=designWidth,area=w-PAD*2;
        if(qr!=null){
            LoginPanel.matrix(g,qr,PAD+87,104,174);
            int x=PAD+176;
            text(g,action.combined()?"请核对互动状态":"投币未完成",x,29,w-x-PAD,med,Pink.INK);
            text(g,message,x,69,w-x-PAD,small,Pink.WINE);
            text(g,"扫码打开视频，核对后",x,109,w-x-PAD,small,Pink.SECOND);
            text(g,"可在官方 App 中操作",x,137,w-x-PAD,small,Pink.SECOND);
            text(g,"av"+action.aid,x,168,w-x-PAD,tiny,Pink.SECOND);
        }else{
            String heading=success?(action.kind==Change.COMMENT && action.root.length()>0?"回复已提交":SENT[action.kind]):action.title();
            center(g,heading,PAD,27,area,med,success?Pink.WINE:Pink.INK);
            String info=success?(action.combined()?"请核对互动状态，勿重复投币":action.name):message;
            int n=info.length()==0?0:FeedPanel.fit(small,info,0,area-2);
            center(g,info.substring(0,n),PAD,72,area,small,Pink.SECOND);
            if(n<info.length())center(g,info.substring(n),PAD,98,area,small,Pink.SECOND);
        }
    }
    protected void paint(Graphics g){
        int w=designWidth;
        // The screen owns the rounded corners. Clear only the content on focus changes.
        rect(g,10,12,w-20,designHeight-24,Pink.WHITE);
        if(phase==SENDING){
            center(g,"正在提交…",PAD,31,w-2*PAD,med,Pink.WINE);
            center(g,action.title(),PAD,79,w-2*PAD,small,Pink.SECOND);return;
        }
        if(phase==EDIT){
            text(g,message.length()>0?message:"最多 200 字    回车预览    Back 取消",PAD,7,w-2*PAD,small,Pink.SECOND);
        }else if(phase==ASK)confirmation(g);
        else result(g);
        buttons(g);
    }
}
