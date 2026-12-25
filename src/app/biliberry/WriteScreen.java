package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.component.*;
import net.rim.device.api.ui.container.MainScreen;
import net.rim.device.api.ui.decor.BackgroundFactory;

/** Editing, preview and submission are distinct. Never resubmit after a transport error. */
final class WriteScreen extends MainScreen implements Runnable {
    private final BiliBerry app;
    private final Change change;
    private final Account account;
    private final NetScreen detail;
    private EditField input;
    private LabelField status,copy;
    private final FeedSocket wire=new FeedSocket(ApiTLS.HOST,false);
    private boolean preview,busy,finished,closed;
    WriteScreen(BiliBerry app,Change action){
        super(Manager.NO_HORIZONTAL_SCROLL);
        this.app=app;change=action;account=app.account;
        detail=app.getActiveScreen() instanceof NetScreen?(NetScreen)app.getActiveScreen():null;
        getMainManager().setBackground(BackgroundFactory.createSolidBackground(Pink.BASE));
        add(label(action.title(),26,Pink.MAIN));
        add(label(account.name+"   ·   av"+action.aid,18,Pink.FOCUS));
        add(label(action.name,21,Pink.BASE));
        if(change.kind==Change.COMMENT){
            input=new EditField("","",200,TextField.NO_NEWLINE|TextField.NO_LEARNING);
            input.setFont(Font.getDefault().derive(Font.PLAIN,21));
            input.setBackground(BackgroundFactory.createSolidBackground(Pink.WHITE));
            input.setPadding(12,22,12,22);add(input);
        }
        if(change.kind==Change.COIN)add(label("将扣除 1 枚硬币，确认后无法撤回。",22,Pink.WHITE));
        status=new LabelField(input==null?"回车  核对操作      Back  取消":"回车  预览    最多 200 字    Back  取消",Field.USE_ALL_WIDTH){
            protected boolean touchEvent(TouchEvent event){
                if(event.getEvent()!=TouchEvent.CLICK)return super.touchEvent(event);
                return tap(event.getX(1));
            }
        };
        status.setFont(Font.getDefault().derive(Font.BOLD,18));
        status.setPadding(14,20,14,20);
        status.setBackground(BackgroundFactory.createSolidBackground(Pink.FOCUS));
        setStatus(status);
    }
    private LabelField label(String text,int size,int color){
        LabelField field=new LabelField(text,Field.USE_ALL_WIDTH);
        field.setFont(Font.getDefault().derive(Font.PLAIN,size));
        field.setPadding(11,20,11,20);
        field.setBackground(BackgroundFactory.createSolidBackground(color));return field;
    }
    // Put review and final confirmation on opposite sides to guard against a double tap.
    boolean tap(int x){
        if(closed || busy)return true;
        if(finished)return onClose();
        if(!preview && x<250)return keyChar((char)13,0,0);
        if(preview && x>=320)return keyChar('y',0,0);
        return true;
    }
    protected void makeMenu(Menu menu,int instance){Pink.menu(menu);}
    protected boolean onSavePrompt(){return true;}
    protected boolean keyChar(char c,int flags,int time){
        if(busy || closed)return true;
        if(c==27)return onClose();
        if(finished)return super.keyChar(c,flags,time);
        if(!preview && (c==10 || c==13)){
            if(!change.prepare(input==null?"":input.getText())){status.setText("请先输入内容");return true;}
            if(input!=null){delete(input);copy=label(change.preview(),20,Pink.WHITE);add(copy);}
            preview=true;
            status.setText("Back  "+(input==null?"取消":"修改")+"          点右侧或按 Y 确认"+change.title());
            return true;
        }
        if(preview){
            if((c=='y'||c=='Y') && !app.background && app.getActiveScreen()==this && account==app.account){
                busy=true;status.setText("提交中，请稍候…");
                try{new Thread(this).start();}catch(Throwable e){done("启动失败",false);}
            }
            return true;
        }
        return super.keyChar(c,flags,time);
    }
    public boolean onClose(){
        if(busy)return true;
        if(!finished && preview && input!=null){
            delete(copy);copy=null;add(input);input.setFocus();
            preview=false;status.setText("回车  预览      Back  取消");return true;
        }
        closed=true;app.popScreen(this);return true;
    }
    void background(){
        if(busy)wire.cancel();
        else if(!finished && preview){preview=false;finished=true;status.setText("已取消确认，按 Back 返回");}
    }
    public void run(){
        String result="已提交，返回列表查看";
        boolean accepted=false;
        try{
            wire.beginChange(account,change);
            accepted=true;
        }catch(Throwable e){
            String code=e.getMessage();
            if("API -101".equals(code) || "HTTP 401".equals(code))result="登录失效，请重新扫码";
            else if("LOGIN token".equals(code)||"API -111".equals(code))result="缺少有效授权，请重新扫码";
            else if("API -104".equals(code))result="硬币余额不足";
            else if("API 34005".equals(code))result="已达投币上限";
            else if(e instanceof java.io.IOException && code!=null && code.startsWith("API "))result="操作被拒绝  "+code;
            else result="结果未确认，请先核对账号记录，勿重复提交";
        }finally{wire.cancel();}
        final String message=result;
        final boolean confirmed=accepted;
        app.invokeLater(new Runnable(){public void run(){done(message,confirmed);}});
    }
    private void done(String message,boolean confirmed){
        if(closed)return;
        busy=false;finished=true;
        if(message.equals("登录失效，请重新扫码") && app.account==account)app.switchAccount(null);
        if(confirmed && app.account==account){
            if(change.kind==Change.COIN)account.coins="";
            app.saved();
        }
        if(detail!=null && app.account==account && (change.kind==Change.LIKE || change.kind==Change.UNLIKE || change.kind==Change.COIN))
            detail.changed(account,change,confirmed);
        status.setText(message+"    Back 返回");
        LogBook.note("ACTION "+change.kind+" / "+message);
    }
}
