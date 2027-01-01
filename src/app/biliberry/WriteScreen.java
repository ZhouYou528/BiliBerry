package app.biliberry;

import net.rim.device.api.system.Display;
import net.rim.device.api.ui.*;
import net.rim.device.api.ui.component.*;
import net.rim.device.api.ui.container.*;
import net.rim.device.api.ui.decor.Background;
import net.rim.device.api.ui.decor.BackgroundFactory;

/** One foreground dialog per write. Only an explicit decision can start a request. */
final class WriteScreen extends Screen implements Runnable {
    private static final int[] SHADOW={3,5,7,10,14,18};
    private int left,top;
    private final BiliBerry app;
    private final Change change;
    private final Account account;
    private final NetScreen detail;
    private final ActionCard card;
    private EditField input;
    private VerticalFieldManager editor;
    private final FeedSocket wire=new FeedSocket(ApiTLS.HOST,false);
    private boolean preview,busy,finished,closed;
    private long previewAt;
    WriteScreen(BiliBerry app,Change action){
        super(new VerticalFieldManager(Manager.NO_HORIZONTAL_SCROLL|Manager.NO_VERTICAL_SCROLL),Screen.DEFAULT_CLOSE);
        this.app=app;change=action;account=app.account;
        detail=app.getActiveScreen() instanceof NetScreen?(NetScreen)app.getActiveScreen():null;
        // PopupScreen adds its own heavy frame on OS 7. Keep the original page
        // visible through a transparent Screen and draw just one shared surface.
        setBackground(new Background(){
            public boolean isTransparent(){return true;}
            public void draw(Graphics g,XYRect bounds){drawSurface(g);}
        });
        card=new ActionCard(this,change,account.name);
        if(change.kind==Change.COMMENT){
            editor=new VerticalFieldManager(Manager.VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL){
                protected void sublayout(int w,int h){super.sublayout(w,Math.min(h,Layout.sy(173)));}
            };
            LabelField title=new LabelField(action.name,Field.USE_ALL_WIDTH);
            title.setFont(Layout.font(Font.BOLD,23));
            title.setPadding(Layout.sy(16),Layout.sx(22),Layout.sy(12),Layout.sx(22));
            editor.add(title);
            input=new EditField("","",200,TextField.NO_NEWLINE|TextField.NO_LEARNING){
                protected boolean keyChar(char k,int flags,int time){
                    if(k==10 || k==13){review();return true;}
                    return super.keyChar(k,flags,time);
                }
                protected boolean navigationClick(int status,int time){review();return true;}
            };
            input.setFont(Layout.font(Font.PLAIN,21));
            input.setBackground(BackgroundFactory.createSolidBackground(Pink.BASE));
            input.setPadding(Layout.sy(12),Layout.sx(14),Layout.sy(12),Layout.sx(14));input.setMargin(0,Layout.sx(22),0,Layout.sx(22));
            editor.add(input);add(editor);
        }
        add(card);
    }
    protected void sublayout(int w,int h){
        w=Math.min(w,Display.getWidth());h=Math.min(h,Display.getHeight());
        setPosition(0,0);setExtent(w,h);
        layoutDelegate(Math.max(1,Math.min(Layout.sx(ActionCard.WIDTH),w-Layout.sx(40))),Math.max(1,h-Layout.sy(48)));
        left=(w-getDelegate().getWidth())/2;
        top=(h-getDelegate().getHeight())/2;
        setPositionDelegate(left,top);
    }
    private void drawSurface(Graphics g){
        int w=getDelegate().getWidth(),h=getDelegate().getHeight();
        int alpha=g.getGlobalAlpha(),color=g.getColor();
        try{
            g.setColor(0x211627);
            g.setGlobalAlpha(alpha*94/255);
            g.fillRect(0,0,getWidth(),getHeight());
            // A soft falloff below the sheet without bitmaps or a blur pass.
            g.setColor(0x190D1C);
            for(int i=0;i<SHADOW.length;i++){
                int d=Layout.sx(16-3*i),arc=Layout.sx(36)+d*2;
                g.setGlobalAlpha(alpha*SHADOW[i]/255);
                g.fillRoundRect(left-d,top-d+Layout.sy(4)+d/4,w+d*2,h+d*2,arc,arc);
            }
            g.setGlobalAlpha(alpha);
            g.setColor(Pink.tone(Pink.WHITE));
            int corner=Layout.radius(36);
            g.fillRoundRect(left,top,w,h,corner,corner);
        }finally{g.setGlobalAlpha(alpha);g.setColor(color);}
    }
    public boolean onMenu(int instance){return true;}
    protected boolean keyRepeat(int code,int time){
        return input!=null && !preview && !finished?super.keyRepeat(code,time):true;
    }
    private boolean active(){
        return !closed && !busy && !finished && !app.background && app.getActiveScreen()==this;
    }
    private void review(){
        if(!active() || preview)return;
        if(!change.prepare(input==null?"":input.getText())){card.empty();return;}
        preview=true;
        if(input!=null){previewAt=System.currentTimeMillis();delete(editor);}
        card.review();
        card.setFocus();
    }
    void touchButton(boolean confirm){
        // A double tap on Preview must not also post a comment as the dialog reflows.
        if(confirm && input!=null && preview && System.currentTimeMillis()-previewAt<400)return;
        choose(confirm);
    }
    private void choose(boolean confirm){
        if(closed || busy || app.background || app.getActiveScreen()!=this)return;
        if(finished || !confirm){onClose();return;}
        boolean editing=input!=null && !preview;
        if(!preview)review();
        if(!editing && preview)submit();
    }
    private void submit(){
        if(!preview || !active())return;
        if(account==null || account!=app.account || account.expired()){
            finished=true;card.end(false,"账号已变更，请重新核对",null);return;
        }
        busy=true;card.sending();
        try{new Thread(this).start();}catch(Throwable e){done("启动失败，未提交",false,null);}
    }
    protected boolean keyChar(char c,int flags,int time){
        if(busy || closed)return true;
        if(c==27)return onClose();
        boolean enter=c==10 || c==13;
        if(finished)return enter?onClose():true;
        if(input!=null && !preview){
            if(enter){review();return true;}
            return super.keyChar(c,flags,time);
        }
        char k=Character.toLowerCase(c);
        if(k=='b'||k=='n'){card.chooseSide(k=='n');return true;}
        if(k=='j'||k=='k'||c==' '||k=='p'){card.scroll(k=='j'||c==' '?1:-1);return true;}
        if(enter){activateButton();return true;}
        // An opening Y (coin shortcut) or its repeats must never confirm the dialog.
        if(k=='y' && card.primary())choose(true);
        return true;
    }
    void activateButton(){
        if(finished || card.cancelSelected()){onClose();return;}
        if(!preview && !card.primary())review();
        else choose(true);
    }
    public boolean onClose(){
        if(closed || busy)return true;
        if(!finished && preview && input!=null){
            preview=false;
            card.edit();insert(editor,0);input.setFocus();return true;
        }
        closed=true;app.popScreen(this);return true;
    }
    void background(){
        if(busy)wire.cancel();
        else if(!finished && (preview || input==null)){
            preview=false;finished=true;card.end(false,"已取消确认，未提交",null);
        }
    }
    static String failure(Throwable error,boolean coin){
        String code=error.getMessage();
        if("API -101".equals(code)||"HTTP 401".equals(code))return "登录失效，请重新扫码";
        if("LOGIN token".equals(code)||"API -111".equals(code))return "授权失效，请重新扫码";
        if("LOGIN visitor".equals(code))return "未取得站点凭据，未提交";
        if("API -403 verify".equals(code))return "需额外验证（-403）";
        if("API -403".equals(code))return "操作被拒（-403）";
        if("HTTP 403".equals(code))return "请求被拒 HTTP 403";
        if("API -401 verify".equals(code))return "需额外验证（-401）";
        if("API -401".equals(code))return coin?"投币被拒绝（-401）":"B 站未授权此操作（-401）";
        if("partial".equals(code))return "有操作未完成，请核对状态，勿重复投币";
        if("API -104".equals(code))return "硬币余额不足";
        if("API 34002".equals(code))return "不能给自己的视频投币";
        if("API 34003".equals(code))return "投币数量无效";
        if("API 34004".equals(code))return "投币间隔过短，请稍后再试";
        if("API 34005".equals(code))return "已达投币上限";
        if(error instanceof java.io.IOException && code!=null && code.startsWith("API "))return "操作被拒绝  "+code;
        return "结果未确认，请先核对账号记录，勿重复提交";
    }
    public void run(){
        boolean accepted=false;
        String result="";
        byte[][] qr=null;
        try{
            wire.beginChange(account,change);accepted=true;
        }catch(Throwable e){
            boolean coin=change.spends();
            result=failure(e,coin);
            String code=e.getMessage();
            if(coin && ("API -401".equals(code) || "API -401 verify".equals(code) ||
                "API -403".equals(code) || "API -403 verify".equals(code) || "HTTP 403".equals(code))){
                // The QR only links to a public video. No login, confirmation or resubmission.
                try{qr=LoginCode.encode(change.videoPage());}catch(Throwable unavailable){}
            }
        }finally{wire.cancel();}
        final String message=result;
        final boolean confirmed=accepted;
        final byte[][] pixels=qr;
        app.invokeLater(new Runnable(){public void run(){done(message,confirmed,pixels);}});
    }
    private void done(String message,boolean confirmed,byte[][] pixels){
        if(closed)return;
        busy=false;finished=true;
        if(message.equals("登录失效，请重新扫码") && app.account==account)app.switchAccount(null);
        if((confirmed || change.combined()) && app.account==account){
            if(change.spends())account.coins="";
            app.saved();
        }
        if(detail!=null && app.account==account && (change.kind==Change.LIKE || change.kind==Change.UNLIKE || change.spends()))
            detail.changed(account,change,confirmed);
        card.end(confirmed,message,pixels);
        LogBook.note("ACTION "+change.kind+" "+change.title()+" / "+(confirmed?"已提交":message));
    }
}
