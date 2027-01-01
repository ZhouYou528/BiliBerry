package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.container.MainScreen;

final class DownloadScreen extends MainScreen {
    final BiliBerry app;
    final DownloadList list;
    DownloadScreen(BiliBerry a,VideoInfo candidate){
        super(Manager.NO_HORIZONTAL_SCROLL|Manager.NO_VERTICAL_SCROLL);
        app=a;list=new DownloadList(this,candidate);add(list);
    }
    void open(){app.files.show(this);}
    void note(String message){list.update(message);}
    protected boolean keyChar(char c,int flags,int time){
        if(c==27)return onClose();
        return list.press(Character.toLowerCase(c));
    }
    public boolean onClose(){
        if(list.confirm!=null){list.confirm=null;list.update("");return true;}
        app.files.view=null;app.popScreen(this);return true;
    }
    protected boolean onSavePrompt(){return true;}
}

final class DownloadList extends BerryField {
    private final DownloadScreen owner;
    private final Downloads files;
    private VideoInfo add;
    Download confirm;
    private String note="";
    private int row;
    DownloadList(DownloadScreen screen,VideoInfo candidate){
        owner=screen;files=owner.app.files;add=candidate;
    }
    private int offset(){return add==null?0:1;}
    private int pageRows(){
        if(!Layout.tall())return 4;
        int r=(Layout.dh()-43-36-117)/72;
        return r<4?4:r;
    }
    private int overlayDy(){return Layout.tall()?(Layout.dh()-480)/2:0;}
    private int bottomInfoY(){return Layout.dh()-43-31;}
    private int rows(){return files.count+offset();}
    private Download selected(){int i=row-offset();return i>=0 && i<files.count?files.items[i]:null;}
    void update(String message){
        if(files.ready && add!=null){
            int i=files.find(add);if(i>=0){add=null;row=i;}
        }
        row=Math.max(0,Math.min(row,rows()-1));
        if(message.length()>0)note=message;
        invalidate();
    }
    private void move(int delta){
        note="";confirm=null;row+=delta;update("");
    }
    boolean press(char k){
        if(k=='r'){confirm=null;note="";owner.open();invalidate();return true;}
        if(!files.ready)return true;
        if(k=='j' || k=='k' || k==' ' || k=='p'){move(k=='j'?1:k=='k'?-1:k==' '?4:-4);return true;}
        Download d=selected();
        if(d!=null && d.unavailable){note=d.error;confirm=null;invalidate();return true;}
        if(confirm!=null){
            if(k=='y' || k==10 || k==13){
                if(confirm==d && files.delete(d))note="正在删除…";
                else note="请先暂停下载";
                confirm=null;invalidate();
            }else if(k=='n'){confirm=null;invalidate();}
            return true;
        }
        if(k=='x' && d!=null){
            if(files.current!=null)note="请先暂停下载";else confirm=d;
            invalidate();return true;
        }
        if(k!=10 && k!=13)return true;
        note="";
        if(d==null && add!=null)update(files.add(add));
        else if(d!=null && d.complete)owner.app.local(owner,d.video());
        else if(d!=null){files.toggle(d);invalidate();}
        return true;
    }
    protected boolean navigationClick(int s,int t){return press((char)13);}
    protected boolean navigationMovement(int dx,int dy,int s,int t){
        if(confirm==null)move(dy==0?(dx>0?4:-4):dy>0?1:-1);
        return true;
    }
    protected boolean touchEvent(TouchEvent e){
        if(e.getEvent()!=TouchEvent.CLICK)return super.touchEvent(e);
        int x=Layout.ux(e.getX(1)),y=Layout.uy(e.getY(1));
        if(y<66)owner.onClose();
        else if(confirm!=null){
            int dy=overlayDy();
            if(y>=263+dy && y<321+dy && x>82 && x<558)press(x>320?'y':'n');
        }else if(y>=117 && y<117+pageRows()*72){
            int i=row/pageRows()*pageRows()+(y-117)/72;
            if(i<rows()){row=i;press(x>552 && selected()!=null?'x':(char)13);}
        }else if(y>=Layout.dh()-43)press(x<220?'p':x<440?' ':'r');
        return true;
    }
    private String state(Download d){
        if(d.error.length()>0)return d.error;
        if(d.complete)return "播放";
        return d.queued?(d==files.current?"下载中":"排队中"):"继续";
    }
    protected void paint(Graphics g){
        head(g,"离线视频");
        int target=files.destination;
        if(target>=0 && files.ready){
            text(g,target==0?"SD 卡":"机身存储",22,68,210,key,Pink.WINE);
            String size=files.total>0?"     "+UiText.t("总容量")+" "+Download.space(files.total):"";
            right(g,UiText.t("可用")+" "+Download.space(files.free)+size,616,69,small,Pink.INK);
            text(g,UiText.t("离线已用")+" "+Download.space(files.used()),22,92,288,small,Pink.SECOND);
            right(g,UiText.t("下载上限")+" "+UiText.t(Preferences.value(Preferences.LIMIT)),616,92,small,Pink.SECOND);
        }else{
            text(g,note.length()>0?note:"正在检查存储…",24,84,596,key,Pink.WINE);
        }
        if(files.ready && rows()==0)text(g,"在可下载的视频详情按 X 添加",62,217,534,key,Pink.INK);
        if(files.ready)for(int i=row/pageRows()*pageRows();i<Math.min(rows(),row/pageRows()*pageRows()+pageRows());i++){
            int y=117+(i%pageRows())*72;
            boolean on=i==row;
            Download d=i<offset()?null:files.items[i-offset()];
            if(d==null && add==null)continue;
            card(g,16,y,608,67,on?Pink.FOCUS:Pink.WHITE,on?Pink.MAIN:Pink.LINE);
            rawText(g,d==null?add.title:d.title,33,y+6,d==null?506:432,key,Pink.INK);
            if(d!=null)right(g,d.root==0?"SD 卡":"机身",539,y+7,small,Pink.SECOND);
            if(d==null)text(g,"回车下载当前分 P · 仅保存有权下载的内容",33,y+34,568,small,Pink.WINE);
            else{
                String meta=Download.space(d.bytes)+(d.size>0?"  /  "+Download.space(d.size)+"    "+(100L*d.bytes/d.size)+"%":"");
                text(g,meta,33,y+34,272,small,Pink.SECOND);
                text(g,state(d),312,y+33,233,small,Pink.WINE);
                card(g,554,y+10,54,46,Pink.BASE,Pink.LINE);
                text(g,"×",572,y+18,32,med,Pink.WINE);
                if(d.size>0)rect(g,33,y+62,(int)(500L*d.bytes/d.size),3,Pink.MAIN);
            }
        }
        text(g,!files.ready?"R 刷新   Back 返回":note.length()>0?note:"播放时自动暂停下载",22,bottomInfoY(),470,small,Pink.SECOND);
        right(g,(row/pageRows()+1)+" / "+Math.max(1,(rows()+pageRows()-1)/pageRows()),615,bottomInfoY(),small,Pink.SECOND);
        foot(g,"J/K 选择  回车 下载/暂停/播放  X 删除  R 刷新  Back 返回");
        if(confirm!=null){
            int dy=overlayDy();
            int alpha=g.getGlobalAlpha();g.setGlobalAlpha(118);rect(g,0,0,640,Layout.dh(),0x170D1B);g.setGlobalAlpha(alpha);
            card(g,60,151+dy,520,191,Pink.WHITE,Pink.LINE);
            text(g,"删除离线文件？",84,174+dy,470,med,Pink.INK);
            rawText(g,confirm.title,84,216+dy,470,small,Pink.SECOND);
            card(g,82,263+dy,226,58,Pink.FOCUS,Pink.LINE);card(g,332,263+dy,226,58,Pink.MAIN,Pink.MAIN);
            text(g,"N 取消",151,278+dy,130,key,Pink.INK);text(g,"Y 删除",402,278+dy,129,key,0x321829);
        }
    }
}
