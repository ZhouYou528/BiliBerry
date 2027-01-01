package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.component.*;
import net.rim.device.api.ui.container.MainScreen;
import net.rim.device.api.ui.decor.BackgroundFactory;

/** Use the native editor so Shift, Alt, delete and paste follow the handset. */
final class VideoEntry extends MainScreen {
    private final BiliBerry app;
    private final EditField input;
    private final LabelField tip,keys;
    private final boolean search,users;
    private Suggestions suggestions;
    private boolean submitted;
    VideoEntry(BiliBerry application,boolean find,Catalog page){this(application,find,page,false);}
    VideoEntry(BiliBerry application,boolean find,Catalog page,boolean authors){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        app=application;search=find;users=authors;
        getMainManager().setBackground(BackgroundFactory.createSolidBackground(Pink.tone(Pink.BASE)));
        add(label(users?"搜索 UP 主":search?"搜索视频":"输入 BV 号",28,Pink.MAIN));
        if(!search)add(label("请输入完整的 12 位编号，注意英文大小写。",20,Pink.BASE));
        input=new EditField("","",search?48:12,TextField.NO_NEWLINE|TextField.NO_LEARNING|(search?0:TextField.NO_COMPLEX_INPUT)){
            protected boolean keyChar(char c,int flags,int time){
                if(c==10 || c==13)return confirm();
                return super.keyChar(c,flags,time);
            }
            protected boolean navigationClick(int status,int time){return confirm();}
        };
        input.setFont(Layout.font(Font.BOLD,search?22:30));
        input.setBackground(BackgroundFactory.createSolidBackground(Pink.WHITE));
        input.setPadding(Layout.sy(10),Layout.sx(search?26:20),Layout.sy(10),Layout.sx(20));
        input.setMargin(Layout.sy(8),Layout.sx(search?32:22),Layout.sy(8),Layout.sx(22));add(input);
        tip=label(search?"输入关键词或 BV 号":"例如  "+VideoInfo.ID,18,Pink.BASE);
        if(search){
            suggestions=new Suggestions(this,input,page);
            input.setChangeListener(suggestions);
            add(suggestions);
        }else add(tip);
        keys=label(search?EDIT_KEYS:"回车 / 中键 查看详情      Back 返回",18,Pink.FOCUS);
        setStatus(keys);
    }
    private static final String EDIT_KEYS="回车 / 中键 搜索    黑莓键 选建议    Back 返回";
    void focused(boolean list){
        if(keys!=null)keys.setText(list?"J 下  K 上  P / 空格 翻页  回车 / 中键 选择  Back 编辑":EDIT_KEYS);
    }
    public boolean onMenu(int instance){
        if(search && suggestions.rows()>0){
            if(suggestions.isFocus())input.setFocus();else suggestions.setFocus();
            return true;
        }
        return super.onMenu(instance);
    }
    public boolean onClose(){
        if(search && suggestions.isFocus()){input.setFocus();return true;}
        close();return true;
    }
    private LabelField label(String text,int size,int color){
        LabelField l=new LabelField(UiText.t(text),Field.USE_ALL_WIDTH);
        l.setFont(Layout.font(Font.PLAIN,size));
        l.setBackground(BackgroundFactory.createSolidBackground(color));
        l.setPadding(Layout.sy(16),Layout.sx(22),Layout.sy(16),Layout.sx(22));return l;
    }
    protected void makeMenu(Menu m,int instance){super.makeMenu(m,instance);Pink.menu(m);}
    void submit(final String text){
        if(submitted || app.getActiveScreen()!=this)return;
        if(users){
            if(text.trim().length()==0)return;
            submitted=true;SearchBook.remember(text);
            app.popScreen(this);
            app.browse(Catalog.USERS,text);
            return;
        }
        final String id=VideoInfo.normalize(text);
        if(search && id==null){
            if(text.length()==0)return;
            submitted=true;
            SearchBook.remember(text);
            // Stage the query before exposing Home. A stale tab must never win the race.
            app.results(text);
            app.popScreen(this);
            app.resumeResults();
            return;
        }
        if(id==null){tip.setText("编号应为 BV 加 10 位英文字母或数字");return;}
        submitted=true;app.popScreen(this);app.invokeLater(new Runnable(){public void run(){app.network(false,id);}});
    }
    boolean users(){return users;}
    private boolean confirm(){
        if(submitted || app.getActiveScreen()!=this)return true;
        if(search && suggestions.isFocus()){suggestions.choose();return true;}
        String query=input.getText().trim();
        if(search && query.length()==0 && suggestions.rows()>0)suggestions.setFocus();
        else submit(query);
        return true;
    }
    protected boolean navigationClick(int status,int time){return confirm();}
    protected boolean keyChar(char c,int flags,int time){
        if(search && suggestions.isFocus()){
            char k=Character.toLowerCase(c);
            if(k=='j'||k=='k'){suggestions.move(k=='j'?1:-1);return true;}
            if(c==' '||k=='p'){suggestions.move(c==' '?5:-5);return true;}
        }
        if(c==10 || c==13)return confirm();
        return super.keyChar(c,flags,time);
    }
    protected boolean onSavePrompt(){return true;}
}

/** One focusable list for touch, trackpad and physical keyboard. */
final class Suggestions extends BerryField implements FieldChangeListener {
    private final VideoEntry screen;
    private final EditField input;
    private final Catalog page;
    private final String[] values=new String[10];
    private int count,selected,top;
    private boolean history;
    private String title;
    Suggestions(VideoEntry screen,EditField input,Catalog page){
        this.screen=screen;this.input=input;this.page=page;
        refresh();
    }
    private void refresh(){
        String q=input.getText().trim();
        history=q.length()==0 && SearchBook.count()>0;
        count=SearchBook.suggest(q,page,values);
        selected=top=0;
        title=history?"最近搜索   ·   仅在本机保存":q.length()==0?(screen.users()?"输入 UP 主昵称":"试试这些关键词或 BV 号"):
            count>0?"搜索建议":"按回车或中键搜索";
        invalidate();
    }
    public void fieldChanged(Field f,int context){refresh();}
    protected void layout(int w,int h){ensureFonts();setExtent(Math.min(Layout.sx(640),w),Math.min(Layout.sy(236),h));}
    protected void onFocus(int direction){
        super.onFocus(direction);screen.focused(true);invalidate();
    }
    protected void onUnfocus(){
        super.onUnfocus();screen.focused(false);invalidate();
    }
    int rows(){return count+(history?1:0);}
    void choose(){
        if(selected<count)screen.submit(values[selected]);
        else if(history){
            boolean saved=SearchBook.clear();
            refresh();if(!saved)title="本机记录清空失败";
            input.setFocus();
        }
    }
    protected boolean navigationClick(int status,int time){choose();return true;}
    protected boolean navigationMovement(int dx,int dy,int status,int time){
        if(dy==0)return false;
        move(dy>0?1:-1);return true;
    }
    void move(int delta){
        if(delta<0 && selected==0){input.setFocus();return;}
        selected=Math.max(0,Math.min(rows()-1,selected+delta));
        top=Math.max(0,Math.min(selected,Math.max(top,selected-4)));
        invalidate();
    }
    protected boolean touchEvent(TouchEvent e){
        if(e.getEvent()!=TouchEvent.CLICK)return super.touchEvent(e);
        int y=Layout.uy(e.getY(1)),row=(y-36)/40+top;
        if(y>=36 && row<rows()){selected=row;choose();}
        return true;
    }
    protected void paint(Graphics g){
        int w=Layout.W;
        text(g,title,24,4,w-160,small,Pink.SECOND);
        if(rows()>5)right(g,(selected+1)+" / "+rows(),w-28,4,small,Pink.SECOND);
        for(int i=0;i<5 && top+i<rows();i++){
            int n=top+i,y=36+i*40;
            boolean chosen=isFocus() && selected==n;
            if(chosen){fillRound(g,17,y,w-34,39,13,Pink.FOCUS);}
            text(g,n==count?"清空搜索记录":values[n],32,y+7,w-68,key,n==count||chosen?Pink.WINE:Pink.INK);
        }
    }
}
