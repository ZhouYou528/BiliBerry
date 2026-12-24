package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.component.*;
import net.rim.device.api.ui.container.MainScreen;
import net.rim.device.api.ui.decor.BackgroundFactory;

/** Use the native editor so Shift, Alt, delete and paste follow the handset. */
final class VideoEntry extends MainScreen {
    private final BiliBerry app;
    private final EditField input;
    private final LabelField tip;
    private final boolean search;
    VideoEntry(BiliBerry application,boolean find){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        app=application;search=find;
        getMainManager().setBackground(BackgroundFactory.createSolidBackground(Pink.BASE));
        add(label(search?"搜索视频":"输入 BV 号",28,Pink.MAIN));
        add(label(search?"输入关键词或完整的 BV 号":"请输入完整的 12 位编号，注意英文大小写。",20,Pink.BASE));
        input=new EditField("","",search?48:12,TextField.NO_NEWLINE|TextField.NO_LEARNING|(search?0:TextField.NO_COMPLEX_INPUT));
        input.setFont(Font.getDefault().derive(Font.BOLD,30));
        input.setBackground(BackgroundFactory.createSolidBackground(Pink.WHITE));
        input.setPadding(16,20,16,20);input.setMargin(8,22,8,22);add(input);
        tip=label(search?"支持中文和英文，不保留搜索记录":"例如  "+VideoInfo.ID,20,Pink.BASE);add(tip);
        setStatus(label(search?"回车  搜索      Back  返回":"回车  查看详情      Back  返回",19,Pink.FOCUS));
    }
    private LabelField label(String text,int size,int color){
        LabelField l=new LabelField(text,Field.USE_ALL_WIDTH);
        l.setFont(Font.getDefault().derive(Font.PLAIN,size));
        l.setBackground(BackgroundFactory.createSolidBackground(color));
        l.setPadding(16,22,16,22);return l;
    }
    protected void makeMenu(Menu m,int instance){super.makeMenu(m,instance);Pink.menu(m);}
    private void submit(){
        final String text=input.getText().trim();
        final String id=VideoInfo.normalize(text);
        if(search && id==null){
            if(text.length()==0){tip.setText("请输入搜索词");return;}
            close();app.invokeLater(new Runnable(){public void run(){app.results(text);}});return;
        }
        if(id==null){tip.setText("编号应为 BV 加 10 位英文字母或数字");return;}
        close();app.invokeLater(new Runnable(){public void run(){app.network(false,id);}});
    }
    protected boolean keyChar(char c,int flags,int time){
        if(c==10||c==13){submit();return true;}
        return super.keyChar(c,flags,time);
    }
    protected boolean onSavePrompt(){return true;}
}
