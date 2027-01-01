package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.container.MainScreen;
import net.rim.device.api.ui.component.Menu;

final class LoginScreen extends MainScreen {
    final BiliBerry app;
    private LoginPanel panel;
    private ProfilePanel profile;
    private LoginWorker task;
    private boolean closed;
    boolean keep=true;
    void toggle(){if(panel!=null){keep=!keep;panel.changed();}}
    public LoginScreen(BiliBerry app){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        this.app=app;
        if(app.account==null){panel=new LoginPanel(this);add(panel);}
        else{profile=new ProfilePanel(this,app.account);add(profile);}
    }
    void resumeProfile(){if(!closed && !app.background && profile!=null)profile.load();}
    void go(int mode){
        if(closed || app.account==null)return;
        if(Catalog.profile(mode)){stop();app.browse(mode,"");return;}
        onClose();app.showTab(mode);
    }
    void start(){
        if(profile!=null){resumeProfile();return;}
        if(closed || app.background || app.account!=null)return;
        stop();panel.set(0,"正在获取二维码");
        task=new LoginWorker(this);
        try{new Thread(task).start();}
        catch(Throwable e){stop();panel.set(3,"请稍后重试");}
    }
    private void stop(){
        if(task!=null){task.cancel();task=null;}
        if(profile!=null)profile.stop();else panel.pixels=null;
    }
    void hideCode(){
        stop();
        if(!closed && panel!=null && app.account==null)panel.set(3,"扫码已暂停");
    }
    void ready(final LoginWorker source,final byte[][] pixels){
        app.invokeLater(new Runnable(){
            public void run(){
                if(task!=source || closed || app.background)return;
                panel.pixels=pixels;panel.set(0,"等待扫码");
            }
        });
    }
    void status(final LoginWorker source,final int state,final String message){
        app.invokeLater(new Runnable(){
            public void run(){
                if(task!=source || closed)return;
                if(state==3)stop();
                panel.set(state,state==1?"已扫码，请在手机确认":state==2?"正在验证账号":message);
            }
        });
    }
    void signedIn(final LoginWorker source,final Account verified){
        app.invokeLater(new Runnable(){
            public void run(){
                if(task!=source || closed || app.background || app.getActiveScreen()!=LoginScreen.this){
                    verified.clear();return;
                }
                LogBook.note("LOGIN verified");
                closed=true;stop();
                boolean saved=false;
                try{saved=keep?verified.remember():SavedLogin.clear();}
                catch(Throwable unavailable){LogBook.note("LOGIN save unavailable");}
                app.switchAccount(verified);
                app.popScreen(LoginScreen.this);
                if(!saved)app.loginStorageWarning();
            }
        });
    }
    public boolean onClose(){closed=true;stop();app.popScreen(this);return true;}
    protected void onExposed(){
        super.onExposed();
        if(profile!=null && profile.needsStats())resumeProfile();
    }
    protected void onUndisplay(){stop();super.onUndisplay();}
    protected void makeMenu(Menu m,int n){super.makeMenu(m,n);Pink.menu(m);}
    void logout(){
        if(app.account==null || closed)return;
        closed=true;stop();app.switchAccount(null);app.popScreen(this);
    }
    protected boolean keyChar(char c,int flags,int time){
        if(profile!=null && !profile.valid())return onClose();
        if(app.account!=null && (c=='x'||c=='X')){logout();return true;}
        if(profile!=null && profile.press(Character.toLowerCase(c)))return true;
        if(panel!=null && (c=='k'||c=='K')){toggle();return true;}
        if(app.account==null && (c=='r'||c=='R')){start();return true;}
        return super.keyChar(c,flags,time);
    }
    protected boolean keyRepeat(int key,int time){return true;}
    protected boolean onSavePrompt(){return true;}
}

final class LoginPanel extends BerryField {
    private final LoginScreen screen;
    byte[][] pixels;
    private int state;
    private String message="";
    private Font cSmall,cMed,cTiny,cFoot;
    LoginPanel(LoginScreen view){screen=view;}
    void changed(){invalidate();}
    void set(int n,String value){state=n;message=value;if(n!=0)pixels=null;invalidate();}
    protected void refreshFonts(){
        if(Layout.portrait()){
            if(Layout.sh()>=560){
                cSmall=Font.getDefault().derive(Font.PLAIN,14);
                cMed=Font.getDefault().derive(Font.BOLD,18);
                cTiny=Font.getDefault().derive(Font.PLAIN,12);
                cFoot=Font.getDefault().derive(Font.PLAIN,13);
            }else{
                cSmall=Font.getDefault().derive(Font.PLAIN,12);
                cMed=Font.getDefault().derive(Font.BOLD,15);
                cTiny=Font.getDefault().derive(Font.PLAIN,11);
                cFoot=Font.getDefault().derive(Font.PLAIN,11);
            }
        }else{
            cSmall=Font.getDefault().derive(Font.PLAIN,11);
            cMed=Font.getDefault().derive(Font.BOLD,14);
            cTiny=Font.getDefault().derive(Font.PLAIN,10);
            cFoot=Font.getDefault().derive(Font.PLAIN,11);
        }
    }
    private boolean focus(){return Layout.compact();}
    private boolean portrait(){return Layout.portrait();}
    private boolean largePortrait(){return Layout.sh()>=560;}
    // Portrait geometry (actual pixels) tuned for 480x640 and 360x480.
    private static final int P_PAD=4;
    private int pHead(){return largePortrait()?40:34;}
    private int pFoot(){return largePortrait()?24:18;}
    private int pTopGap(){return largePortrait()?4:2;}
    private int pStatusH(){return largePortrait()?40:22;}
    private int pGap(){return largePortrait()?4:3;}
    private int pBoxH(){return largePortrait()?76:58;}
    private int pSide(){return largePortrait()?12:8;}
    private int pBoxGap(){return largePortrait()?8:6;}
    private int pQr(){
        int sw=Layout.sw(),sh=Layout.sh();
        int maxW=sw-2*pSide()-2*P_PAD;
        int maxH=sh-(pHead()+pTopGap()+2*P_PAD+pGap()+pStatusH()+pGap()+pBoxH()+pFoot());
        int qr=maxW<maxH?maxW:maxH;
        return qr<120?120:qr;
    }
    private int[] pCardRect(){
        int qr=pQr(),card=qr+2*P_PAD;
        return new int[]{(Layout.sw()-card)/2,pHead()+pTopGap(),card,card};
    }
    private int[] pQrRect(){
        int[] c=pCardRect();
        return new int[]{c[0]+P_PAD,c[1]+P_PAD,pQr(),pQr()};
    }
    private int pStatusY(){int[] c=pCardRect();return c[1]+c[3]+pGap();}
    private int pBoxY(){return pStatusY()+pStatusH()+pGap();}
    private int pBoxW(){return (Layout.sw()-2*pSide()-pBoxGap())/2;}
    private int[] pKeepRect(){return new int[]{pSide(),pBoxY(),pBoxW(),pBoxH()};}
    private int[] pRefreshRect(){return new int[]{pSide()+pBoxW()+pBoxGap(),pBoxY(),pBoxW(),pBoxH()};}
    private int[] pFootRect(){return new int[]{0,Layout.sh()-pFoot(),Layout.sw(),pFoot()};}
    // Focus geometry for 480x360 landscape: QR fills almost the full height.
    private static final int F_PAD=2;
    private int fCardSide(){
        int sw=Layout.sw(),sh=Layout.sh();
        int s=sh-24,side=sw-s;
        if(side<144){s=sw-144;}
        return s<180?180:s;
    }
    private int[] fCardRect(){int s=fCardSide();return new int[]{(Layout.sw()-s)/2,(Layout.sh()-s)/2,s,s};}
    private int[] fQrRect(){
        int[] c=fCardRect();
        return new int[]{c[0]+F_PAD,c[1]+F_PAD,c[2]-2*F_PAD,c[3]-2*F_PAD};
    }
    private int fBoxY(){return Layout.sh()-96;}
    private int[] fKeepRect(){return new int[]{2,fBoxY(),68,58};}
    private int[] fRefreshRect(){return new int[]{Layout.sw()-70,fBoxY(),68,58};}
    private int[] fBackRect(){return new int[]{Layout.sw()-70,Layout.sh()-34,68,26};}
    // Geometry shared with touch handling and desktop tests (actual pixels).
    int[] qrRect(){
        if(portrait())return pQrRect();
        if(focus())return fQrRect();
        return new int[]{Layout.sx(25),Layout.sy(93),Layout.sx(312),Layout.sy(312)};
    }
    int[] keepRect(){
        if(portrait())return pKeepRect();
        if(focus())return fKeepRect();
        return new int[]{Layout.sx(359),Layout.sy(283),Layout.sx(258),Layout.sy(48)};
    }
    int[] refreshRect(){
        if(portrait())return pRefreshRect();
        if(focus())return fRefreshRect();
        return null;
    }
    int[] backRect(){
        if(portrait())return pFootRect();
        if(focus())return fBackRect();
        return new int[]{0,Layout.sy(435),Layout.sw(),Layout.sh()-Layout.sy(435)};
    }
    private static boolean inside(int x,int y,int[] r){
        return r!=null && x>=r[0] && y>=r[1] && x<r[0]+r[2] && y<r[1]+r[3];
    }
    protected boolean touchEvent(TouchEvent e){
        if(e.getEvent()==TouchEvent.CLICK){
            int x=e.getX(1),y=e.getY(1);
            if(focus() || portrait()){
                if(inside(x,y,keepRect())){if(screen.app.account==null)screen.toggle();return true;}
                if(inside(x,y,refreshRect())){if(screen.app.account==null)screen.start();return true;}
                int[] back=backRect();
                if(back!=null && inside(x,y,back) && x>=0 && y>=0 && x<Layout.sw() && y<Layout.sh()){screen.onClose();return true;}
                if(inside(x,y,qrRect())){
                    if(screen.app.account==null && state==3){screen.start();return true;}
                    return true;
                }
                if(screen.app.account==null && state==3){screen.start();return true;}
                return true;
            }
            int dx=Layout.ux(x),dy=Layout.uy(y);
            if(dx>350 && dy>=275 && dy<362){screen.toggle();return true;}
            if(dy>=435){screen.onClose();return true;}
            if(screen.app.account==null && state==3){screen.start();return true;}
        }
        return super.touchEvent(e);
    }
    static void matrixPx(Graphics g,byte[][] pixels,int cx,int cy,int size){
        int n=pixels.length,scale=size/(n+8);
        if(scale<1)scale=1;
        int left=cx-n*scale/2,top=cy-n*scale/2;
        g.setColor(0xFFFFFF);g.fillRect(cx-size/2,cy-size/2,size,size);
        g.setColor(0);
        for(int y=0;y<n;y++){
            int x=0;
            while(x<n){
                if(pixels[y][x]==0){x++;continue;}
                int a=x++;
                while(x<n && pixels[y][x]!=0)x++;
                g.fillRect(left+a*scale,top+y*scale,(x-a)*scale,scale);
            }
        }
    }
    static void matrix(Graphics g,byte[][] pixels,int cx,int cy,int size){
        matrixPx(g,pixels,Layout.sx(cx),Layout.sy(cy),Layout.sx(size));
    }
    protected void paint(Graphics g){
        ensureFonts();
        if(portrait()){portraitPaint(g);return;}
        if(focus()){focusPaint(g);return;}
        head(g,"扫码登录");
        card(g,20,87,322,324,Pink.WHITE,Pink.LINE);
        if(pixels!=null)matrix(g,pixels,181,249,312);
        else text(g,state==1?"请在手机确认":state==2?"验证中…":state==3?"按 R 刷新":"加载中…",91,230,243,med,Pink.WINE);
        text(g,"打开哔哩哔哩",365,118,252,med,Pink.INK);
        text(g,"用手机上的「扫一扫」",365,173,254,small,Pink.SECOND);
        text(g,"扫描左侧二维码并确认",365,209,254,small,Pink.SECOND);
        text(g,"请勿分享此二维码",365,245,254,small,Pink.WINE);
        card(g,359,283,258,48,screen.keep?Pink.FOCUS:Pink.WHITE,Pink.LINE);
        text(g,screen.keep?"K   保持登录 30 天   ✓":"K   仅本次登录",371,294,244,small,Pink.WINE);
        text(g,screen.keep?"仅在私人设备上开启":"关闭后清除登录状态",365,335,252,small,Pink.SECOND);
        text(g,message,365,367,258,small,Pink.WINE);
        foot(g,"K  切换保存方式     R  刷新二维码     Back  返回");
    }
    private String heading(){
        if(pixels!=null)return "等待扫码";
        if(state==3)return "扫码已暂停";
        if(state==1)return "已扫码";
        if(state==2)return "验证中…";
        return "加载中…";
    }
    private String body(){
        if(pixels!=null)return "用手机扫一扫并确认";
        if(state==3)return message.length()>0?message:"按 R 刷新二维码";
        if(state==1)return "请在手机上确认";
        if(state==2)return "正在验证账号";
        return message.length()>0?message:"正在获取二维码";
    }
    private static String[] wrap(Font f,String s,int maxWidth,int maxLines){
        if(s.length()==0)return new String[0];
        String[] out=new String[maxLines];
        int count=0,start=0;
        while(start<s.length() && count<maxLines){
            int end=start+1;
            while(end<s.length() && f.getAdvance(s.substring(start,end+1))<=maxWidth)end++;
            if(end<s.length() && s.charAt(end-1)>=0xd800 && s.charAt(end-1)<=0xdbff && end-1>start)end--;
            if(end<=start)end=start+1;
            out[count++]=s.substring(start,end);
            start=end;
        }
        if(count==maxLines && start<s.length()){
            String last=out[count-1];
            while(last.length()>1 && f.getAdvance(last+"…")>maxWidth)last=last.substring(0,last.length()-1);
            out[count-1]=last+"…";
        }
        String[] lines=new String[count];
        System.arraycopy(out,0,lines,0,count);
        return lines;
    }
    private int block(Graphics g,String[] lines,int x,int y,int width,Font f,int color,int limit){
        int step=f.getHeight()+2;
        for(int i=0;i<lines.length && y+step<=limit;i++){
            pxText(g,lines[i],x,y,width,f,color);
            y+=step;
        }
        return y;
    }
    private void pcard(Graphics g,int x,int y,int w,int h,int fill,int border){
        int r=Math.min(14,Math.min(w,h)/4);
        g.setColor(Pink.tone(fill));g.fillRoundRect(x,y,w,h,r,r);
        g.setColor(Pink.tone(border));g.drawRoundRect(x,y,w-1,h-1,r,r);
    }
    private void paintKeep(Graphics g,int[] r){
        pcard(g,r[0],r[1],r[2],r[3],screen.keep?Pink.FOCUS:Pink.WHITE,Pink.LINE);
        boolean wide=r[2]>=120;
        int padX=wide?7:4,padY=wide?6:4;
        int x=r[0]+padX,y=r[1]+padY,w=r[2]-2*padX;
        int titleStep=cSmall.getHeight()+1;
        pxText(g,UiText.t(screen.keep?"✓ 保持登录":"仅本次登录"),x,y,w,cSmall,Pink.WINE);
        int bottom=r[1]+r[3]-padY,ty=y+titleStep;
        int tstep=cTiny.getHeight()+1;
        int room=(bottom-ty)/tstep;
        String[] lines=screen.keep?new String[]{"30 天内有效","仅限私人设备","点此切换"}:
            new String[]{"关闭后清除","登录状态","点此切换"};
        for(int i=0;i<lines.length && i<room;i++){
            pxText(g,UiText.t(lines[i]),x,ty,w,cTiny,Pink.SECOND);
            ty+=tstep;
        }
    }
    private void paintRefresh(Graphics g,int[] r){
        pcard(g,r[0],r[1],r[2],r[3],Pink.WHITE,Pink.LINE);
        boolean wide=r[2]>=120;
        int padX=wide?7:4,padY=wide?6:4;
        int x=r[0]+padX,y=r[1]+padY,w=r[2]-2*padX;
        int titleStep=cSmall.getHeight()+2;
        pxText(g,UiText.t("R  刷新"),x,y,w,cSmall,Pink.WINE);
        int bottom=r[1]+r[3]-padY,ty=y+titleStep;
        int tstep=cTiny.getHeight()+1;
        int room=(bottom-ty)/tstep;
        String[] lines=wide?new String[]{"重新获取二维码","点此刷新"}:
            new String[]{"点此刷新","二维码"};
        for(int i=0;i<lines.length && i<room;i++){
            pxText(g,UiText.t(lines[i]),x,ty,w,cTiny,Pink.SECOND);
            ty+=tstep;
        }
    }
    private void portraitHeader(Graphics g,int headH){
        boolean onPink=!Pink.dark();
        int sw=Layout.sw(),sh=Layout.sh();
        g.setColor(Pink.tone(Pink.BASE));g.fillRect(0,0,sw,sh);
        g.setColor(Pink.tone(onPink?Pink.MAIN:Pink.WHITE));g.fillRect(0,0,sw,headH);
        int x=Layout.sx(20);
        pxText(g,UiText.t("扫码登录"),x,(headH-key.getHeight())/2,sw-2*x,key,onPink?Pink.ON_PINK:Pink.SECOND);
    }
    private void portraitPaint(Graphics g){
        int sw=Layout.sw(),sh=Layout.sh();
        int headH=pHead(),footH=pFoot();
        portraitHeader(g,headH);
        int[] card=pCardRect(),qr=pQrRect();
        int cardX=card[0],cardY=card[1],cardS=card[2];
        pcard(g,cardX,cardY,cardS,cardS,Pink.WHITE,Pink.LINE);
        int cx=cardX+cardS/2,cy=cardY+cardS/2;
        if(pixels!=null)matrixPx(g,pixels,cx,cy,qr[2]);
        else{
            String placeholder=state==3?"按 R 刷新":"加载中…";
            String[] lines=wrap(cMed,UiText.t(placeholder),cardS-40,2);
            int y=cy-lines.length*(cMed.getHeight()+2)/2;
            block(g,lines,cardX+20,y,cardS-40,cMed,Pink.WINE,cardY+cardS-10);
        }
        int statusY=pStatusY(),statusH=pStatusH(),textX=cardX,maxW=sw-2*textX;
        String heading=UiText.t(heading()),body=UiText.t(body());
        if(largePortrait()){
            pxText(g,heading,textX,statusY,maxW,cMed,Pink.WINE);
            int by=statusY+cMed.getHeight()+2;
            int bstep=cSmall.getHeight()+2;
            if(by+bstep<=statusY+statusH+4)pxText(g,body,textX,by,maxW,cSmall,Pink.SECOND);
        }else{
            pxText(g,heading,textX,statusY,maxW,cMed,Pink.WINE);
            int hw=cMed.getAdvance(heading),bx=textX+hw+8;
            if(bx<sw-16)pxText(g,body,bx,statusY+(cMed.getHeight()-cSmall.getHeight())/2,sw-bx-6,cSmall,Pink.SECOND);
        }
        paintKeep(g,pKeepRect());
        paintRefresh(g,pRefreshRect());
        int fy=sh-footH;
        g.setColor(Pink.tone(Pink.FOCUS));g.fillRect(0,fy,sw,footH);
        pxText(g,UiText.t("K 切换保存   R 刷新二维码   Back 返回"),12,fy+(footH-cFoot.getHeight())/2,sw-24,cFoot,Pink.WINE);
    }
    private void paintBack(Graphics g,int[] r){
        pcard(g,r[0],r[1],r[2],r[3],Pink.FOCUS,Pink.LINE);
        String label=UiText.t("Back 返回");
        int w=cTiny.getAdvance(label);
        pxText(g,label,r[0]+(r[2]-w)/2,r[1]+(r[3]-cTiny.getHeight())/2-1,r[2],cTiny,Pink.WINE);
    }
    private void focusPaint(Graphics g){
        int sw=Layout.sw(),sh=Layout.sh();
        g.setColor(Pink.tone(Pink.BASE));g.fillRect(0,0,sw,sh);
        int[] card=fCardRect(),qr=fQrRect();
        pcard(g,card[0],card[1],card[2],card[3],Pink.WHITE,Pink.LINE);
        int cx=qr[0]+qr[2]/2,cy=qr[1]+qr[3]/2;
        if(pixels!=null)matrixPx(g,pixels,cx,cy,qr[2]);
        else{
            String placeholder=state==3?"按 R 刷新":"加载中…";
            String[] lines=wrap(cMed,UiText.t(placeholder),qr[2]-20,2);
            int y=cy-lines.length*(cMed.getHeight()+2)/2;
            block(g,lines,qr[0]+10,y,qr[2]-20,cMed,Pink.WINE,qr[1]+qr[3]-8);
        }
        // left column: instructions, warning and key hints
        int lx=3,lw=66;
        int y=10,step=cSmall.getHeight()+2;
        String[] intro={"打开哔哩哔哩","用手机","「扫一扫」","扫描右侧","二维码并确认"};
        for(int i=0;i<intro.length;i++){
            if(y+step>fBoxY()-50)break;
            pxText(g,UiText.t(intro[i]),lx,y,lw,cSmall,Pink.SECOND);y+=step;
        }
        y+=4;
        String[] warn={"请勿分享","此二维码"};
        for(int i=0;i<warn.length;i++){
            if(y+step>fBoxY()-46)break;
            pxText(g,UiText.t(warn[i]),lx,y,lw,cSmall,Pink.WINE);y+=step;
        }
        int hy=fBoxY()-44,hstep=cTiny.getHeight()+1;
        String[] hints={"K 切换","R 刷新","Back 返回"};
        for(int i=0;i<hints.length;i++){
            if(hy+i*hstep+cTiny.getHeight()>fBoxY()-2)break;
            pxText(g,UiText.t(hints[i]),lx,hy+i*hstep,lw,cTiny,Pink.SECOND);
        }
        // right column: live status
        int rx=sw-70,rw=66,ry=14;
        String[] headLines=wrap(cMed,UiText.t(heading()),rw,3);
        int headStep=cMed.getHeight()+2;
        for(int i=0;i<headLines.length && ry+headStep<=fBoxY()-2;i++){
            pxText(g,headLines[i],rx+2,ry,rw,cMed,Pink.WINE);ry+=headStep;
        }
        int bodyStep=cSmall.getHeight()+2;
        ry+=2;
        if(ry+bodyStep<=fBoxY()-2){
            String[] bodyWrap=wrap(cSmall,UiText.t(body()),rw,6);
            for(int i=0;i<bodyWrap.length && ry+bodyStep<=fBoxY()-2;i++){
                pxText(g,bodyWrap[i],rx+2,ry,rw,cSmall,Pink.SECOND);ry+=bodyStep;
            }
        }
        paintKeep(g,fKeepRect());
        paintRefresh(g,fRefreshRect());
        paintBack(g,fBackRect());
    }
}
