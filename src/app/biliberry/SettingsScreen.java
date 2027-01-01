package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.component.*;
import net.rim.device.api.ui.container.MainScreen;
import net.rim.device.api.system.Bitmap;

/** Configure from home so no account traffic competes with an active player. */
final class SettingsScreen extends MainScreen {
    final BiliBerry app;
    final SettingsList list;
    final FeedLayout layout;
    SettingsScreen(BiliBerry a,FeedLayout layout){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        app=a;this.layout=layout;list=new SettingsList(this);add(list);
    }
    protected boolean keyChar(char c,int flags,int time){
        if(c==27)return onClose();
        return list.press(Character.toLowerCase(c)) || super.keyChar(c,flags,time);
    }
    public boolean onClose(){
        if(!list.back())app.popScreen(this);
        return true;
    }
    protected void onObscured(){list.stop();super.onObscured();}
    protected void onUndisplay(){list.stop();super.onUndisplay();}
    protected boolean onSavePrompt(){return true;}
}

final class SettingsList extends BerryField implements FeedTarget {
    private static final int APPEARANCE=1,LAYOUT=2,STYLE=3,FILTERS=4,KEYS=5,BUTTONS=6,BREAKS=7,STORAGE=8;
    private static final String[][] ROWS={
        {"外观与首页","首页布局","弹幕样式","弹幕增强","播放快捷键","控制栏按钮","青少年与休息","缓存与存储"},
        {"主题","界面语言","启动页面","标签一","标签二","标签三","标签四"},
        FeedLayout.LABEL,{},
        {"弹幕密度","合并重复弹幕","弹幕类型","行距","本机屏蔽词","导入账号屏蔽词","清除导入"},
        Preferences.LABELS,{"左侧按钮","右侧按钮"},
        {"青少年模式","休息提醒"},
        {"离线空间上限","清理图片缓存","清空搜索记录","管理离线视频"}
    };
    private static final int[][] OPTIONS={{},{0,1,2,12,13,14,15},{},{},{3,4,5,6},{},{10,11},{7,8},{9}};
    private static final String SHORT="altdhbyc";
    private final SettingsScreen owner;
    private final BiliBerry app;
    private int page,row;
    private boolean capture,confirm;
    private String notice="";
    private FeedTask job;
    private Account source;
    SettingsList(SettingsScreen s){owner=s;app=s.app;}
    void stop(){if(job!=null){job.cancel();job=null;notice="已取消读取";}source=null;capture=confirm=false;}
    boolean back(){
        if(capture || confirm){capture=confirm=false;notice="";invalidate();return true;}
        stop();if(page==0)return false;
        row=page-1;page=0;notice="";invalidate();return true;
    }
    void result(String message){notice=message;invalidate();}
    void save(){result(Preferences.save()?"已保存":"仅本次有效，请检查存储权限");}
    private void move(int n){
        if(capture || job!=null)return;
        int count=ROWS[page].length;
        row=page==LAYOUT?Math.max(0,Math.min(count-1,row+n)):(row+n+count)%count;
        confirm=false;result("");
    }
    private void choose(int direction){
        if(job!=null)return;
        if(page==0){
            if(row+1==STYLE){result("");app.playerSettings();return;}
            page=row+1;row=page==LAYOUT?owner.layout.style():0;result("");return;
        }
        if(page==LAYOUT){
            boolean saved=owner.layout.select(row);
            back();result(saved?"已保存":"仅本次有效，请检查存储权限");return;
        }
        if(page==KEYS){capture=true;result("请按一个字母键，冲突时交换按键");return;}
        if(row<OPTIONS[page].length){
            int id=OPTIONS[page][row];
            Preferences.change(id,direction);
            if(id==Preferences.YOUTH)Breaks.reset();
            save();return;
        }
        if(page==FILTERS){
            if(row==4)app.pushScreen(new WordEditor(app,this));
            else if(row==6){Preferences.clearCloud();result("已清除本次导入");}
            else if(app.account==null || app.account.expired())result("请先登录");
            else{
                source=app.account;job=new FeedTask(app,this,new Catalog(Catalog.FILTERS,"",1),null);
                result("正在读取普通关键词…");
                try{job.start();}catch(Throwable t){stop();result("读取失败");}
            }
        }else if(page==STORAGE){
            if(row==3){app.downloads(null);return;}
            if(!confirm){confirm=true;result("再次确认清理，Back 取消");return;}
            confirm=false;
            if(row==1){app.covers.clear();app.avatar=null;app.avatarRetry=0;result("已清理图片缓存");}
            else result(SearchBook.clear()?"已清空搜索记录":"清理失败");
        }
    }
    public void cover(FeedTask who,String path,Bitmap bitmap){}
    public void finish(FeedTask who,Catalog data,boolean cover,String error){
        if(job!=who)return;
        job=null;
        boolean valid=source!=null && app.account==source && !source.expired() && !app.background;
        source=null;
        if(!valid || error!=null || data.filters==null || !data.filters.seen){result("导入失败，保留原设置");return;}
        Preferences.importCloud(data.filters.result());
        result("已导入普通关键词 · "+Preferences.rules());
    }
    boolean press(char k){
        if(capture){
            if(Preferences.bind(row,k)){capture=false;save();}
            else result("M、Q、W 保留，请换一个字母");
        }else if(k=='j'||k=='k')move(k=='j'?1:-1);
        else if(page==KEYS && (k==' ' || k=='p'))move(k==' '?pageStep():-pageStep());
        else if(page==LAYOUT && k=='l'){row=(row+1)%FeedLayout.LABEL.length;invalidate();}
        else if(k==10 || k==13)choose(1);
        else if(page==0 && SHORT.indexOf(k)>=0){row=SHORT.indexOf(k);choose(1);}
        else if((k=='b'||k=='n') && row<OPTIONS[page].length)choose(k=='b'?-1:1);
        return true;
    }
    protected boolean navigationClick(int s,int t){return press((char)13);}
    protected boolean navigationMovement(int dx,int dy,int s,int t){
        if(dy!=0)move(dy>0?1:-1);
        else if(!capture && dx!=0 && row<OPTIONS[page].length)choose(dx<0?-1:1);
        return true;
    }
    private int pageStep(){return Layout.tall()?Math.min(7,ROWS[KEYS].length):7;}
    private int first(){return page==KEYS?row/pageStep()*pageStep():0;}
    private int spacing(){
        if(!Layout.tall())return page==0?41:46;
        int count=page==0?SHORT.length():Math.min(7,ROWS[page].length);
        int step=(Layout.dh()-43-10-105)/Math.max(1,count);
        return step<46?46:step;
    }
    private int layoutTop(){return 74;}
    private int layoutStep(){
        if(!Layout.tall())return 90;
        int step=(Layout.dh()-43-10-74)/FeedLayout.LABEL.length;
        return step<90?90:step;
    }
    private int layoutCardH(){return Layout.tall()?layoutStep()-10:85;}
    private int end(){return Math.min(first()+(page==0?SHORT.length():pageStep()),ROWS[page].length);}
    protected boolean touchEvent(TouchEvent e){
        if(e.getEvent()!=TouchEvent.CLICK)return super.touchEvent(e);
        int x=Layout.ux(e.getX(1)),y=Layout.uy(e.getY(1));
        if(y<66){owner.onClose();return true;}
        if(capture || job!=null)return true;
        if(y>=Layout.dh()-43){if(page==KEYS)move(x<320?-pageStep():pageStep());else owner.onClose();return true;}
        if(page==LAYOUT){
            int step=layoutStep();
            if(y>=layoutTop() && y<layoutTop()+step*FeedLayout.LABEL.length){row=(y-layoutTop())/step;choose(1);}
            return true;
        }
        int i=first()+(y-105)/spacing();
        if(y>=105 && i<end()){
            if(i!=row)confirm=false;
            row=i;choose(x<420 && x>=300?-1:1);
        }
        return true;
    }
    private String value(int i){
        if(page==0)return SHORT.substring(i,i+1).toUpperCase()+"    ›";
        if(page==KEYS)return capture && i==row?"…":Preferences.keys.substring(i,i+1).toUpperCase();
        if(i<OPTIONS[page].length)return "‹    "+UiText.t(Preferences.value(OPTIONS[page][i]))+"    ›";
        if(page==FILTERS && i==4)return Preferences.words.length()==0?"编辑  ›":Preferences.words;
        if(page==FILTERS && i==5)return String.valueOf(Preferences.rules())+"    ›";
        return confirm && i==row?"确认清理":"›";
    }
    private String hint(){
        if(notice.length()!=0)return notice;
        switch(page){
            case APPEARANCE:return "登录后使用自定义标签与启动页";
            case FILTERS:return "仅导入普通关键词，退出账号即清除";
            case KEYS:return "回车后按新键，M / Q / W 保留";
            case BUTTONS:return "暂停、菜单和返回始终保留";
            case BREAKS:return "开启后限制互动，每 20 分钟休息 5 分钟";
            case STORAGE:return "清理图片不影响离线视频和账号";
        }
        return "BiliBerry   /   v"+BiliBerry.VERSION+"   ·   "+BiliBerry.FLAVOR;
    }
    private void paintLayout(Graphics g){
        int step=layoutStep(),ch=layoutCardH();
        for(int i=0;i<FeedLayout.LABEL.length;i++){
            int y=layoutTop()+i*step;
            boolean on=i==row;
            card(g,16,y,608,ch,on?Pink.FOCUS:Pink.WHITE,on?Pink.MAIN:Pink.LINE);
            boolean tall=Layout.tall();
            int dy=tall?(ch-42)/2:23;
            int ty=tall?y+(ch-70)/2:y+12;
            GridView.diagram(g,i,36,y+dy,on?Pink.WINE:Pink.SECOND);
            text(g,FeedLayout.LABEL[i],112,ty,365,key,on?Pink.WINE:Pink.INK);
            text(g,FeedLayout.DESCRIPTION[i],112,ty+33,365,small,Pink.SECOND);
            if(i==owner.layout.style())right(g,"当前",602,tall?y+(ch-24)/2:y+29,small,Pink.WINE);
        }
        foot(g,"J 下   K 上   回车 应用   Back 取消");
    }
    protected void paint(Graphics g){
        head(g,page==0?"设置":ROWS[0][page-1]);
        if(page==LAYOUT){paintLayout(g);return;}
        text(g,hint(),23,74,523,small,Pink.SECOND);
        right(g,(row+1)+" / "+ROWS[page].length,616,75,small,Pink.WINE);
        int step=spacing();
        for(int i=first();i<end();i++){
            int y=105+(i-first())*step;
            boolean on=i==row;
            card(g,16,y,608,step-3,on?Pink.FOCUS:Pink.WHITE,on?Pink.MAIN:Pink.LINE);
            text(g,ROWS[page][i],34,y+(step-28)/2,315,key,on?Pink.WINE:Pink.INK);
            String v=page==FILTERS && i==4 && Preferences.words.length()>0?Preferences.words:UiText.t(value(i));
            rawText(g,v,Math.max(354,601-adv(small,v)),y+(step-26)/2,249,small,Pink.WINE);
        }
        foot(g,page==0?"J/K 选择   回车 打开   Back 返回":page==KEYS?"J/K 选择   P/空格 翻页   回车 改键   Back 返回":"J/K 选择   B/N 调节   回车 打开   Back 返回");
    }
}

final class WordEditor extends MainScreen {
    private final BiliBerry app;
    private final SettingsList list;
    private final EditField edit;
    private final LabelField hint;
    WordEditor(BiliBerry a,SettingsList parent){
        super(Manager.NO_HORIZONTAL_SCROLL);
        app=a;list=parent;
        add(new LabelField(UiText.t("本机屏蔽词"),Field.USE_ALL_WIDTH));
        edit=new EditField("",Preferences.words,200,TextField.NO_NEWLINE|TextField.NO_LEARNING){
            protected boolean keyChar(char c,int flags,int time){
                if(c==10 || c==13)return commit();return super.keyChar(c,flags,time);
            }
            protected boolean navigationClick(int status,int time){return commit();}
        };
        edit.setText(Preferences.words);edit.setPadding(Layout.sy(14),Layout.sx(18),Layout.sy(14),Layout.sx(18));
        edit.setBackground(net.rim.device.api.ui.decor.BackgroundFactory.createSolidBackground(Pink.FOCUS));
        add(edit);hint=new LabelField(UiText.t("逗号分隔，最多 20 个词。回车保存，Back 取消"),Field.USE_ALL_WIDTH);add(hint);
    }
    private boolean commit(){
        if(!Preferences.setWords(edit.getText())){hint.setText(UiText.t("最多 20 个词，每词不超过 32 字"));return true;}
        list.save();return onClose();
    }
    protected boolean keyChar(char c,int flags,int time){return c==10 || c==13?commit():super.keyChar(c,flags,time);}
    public boolean onClose(){app.popScreen(this);return true;}
    protected boolean onSavePrompt(){return true;}
}
