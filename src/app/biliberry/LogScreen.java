package app.biliberry;

import java.io.OutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.util.Vector;
import javax.microedition.io.Connector;
import javax.microedition.io.file.FileConnection;
import net.rim.device.api.ui.Graphics;
import net.rim.device.api.ui.Manager;
import net.rim.device.api.ui.container.MainScreen;
import net.rim.device.api.ui.component.Menu;

final class LogScreen extends MainScreen {
    private final BiliBerry app;
    private final LogPanel panel;
    private boolean exporting,closed;
    private long confirmUntil;
    LogScreen(BiliBerry app){
        super(Manager.NO_VERTICAL_SCROLL|Manager.NO_HORIZONTAL_SCROLL);
        this.app=app;panel=new LogPanel();add(panel);
    }
    protected void makeMenu(Menu menu,int instance){super.makeMenu(menu,instance);Pink.menu(menu);}
    protected boolean keyChar(char c,int status,int time){
        if(c=='x'||c=='X'){
            long now=System.currentTimeMillis();
            if(now<confirmUntil && confirmUntil-now<=4000L){
                confirmUntil=0;LogBook.clear();panel.refresh();
                panel.status(LogBook.persistent()?"已清空运行日志，导出文件保留":"已清空内存日志，本机存储不可用");
            }else{
                confirmUntil=now+4000L;
                panel.status("4 秒内再按 X 清空日志，导出文件保留");
            }
            return true;
        }
        confirmUntil=0;
        if(c=='m'||c=='M'){
            Runtime vm=Runtime.getRuntime();
            panel.status("Java 可用 "+(vm.freeMemory()/1024)+" / "+(vm.totalMemory()/1024)+
                " KiB     封面 "+app.covers.count()+"/"+app.covers.capacity()+"     日志 "+LogBook.read().length()+" 字符");
            return true;
        }
        if(c=='e'||c=='E'){exportText();return true;}
        if(c=='r'||c=='R'){panel.refresh();return true;}
        if(c==' '||c=='n'||c=='N'||c=='j'||c=='J'){panel.move(1);return true;}
        if(c=='p'||c=='P'||c=='k'||c=='K'){panel.move(-1);return true;}
        return super.keyChar(c,status,time);
    }
    public boolean onClose(){closed=true;close();return true;}
    protected boolean onSavePrompt(){return true;}
    private void exportText(){
        if(exporting)return;
        exporting=true;
        panel.status("正在导出本机日志…");
        try{new Thread(new Runnable(){
            public void run(){
                String result;
                try{
                    String name="BiliBerry-latest.txt";
                    result=LogExport.save(name,LogBook.read());
                }catch(SecurityException e){
                    LogBook.failure("EXPORT permission",e);
                    result="文件权限被拒绝，可直接拍照反馈";
                }catch(Throwable e){
                    LogBook.failure("EXPORT",e);
                    String type=e.getClass().getName();
                    result="导出失败  "+type.substring(type.lastIndexOf('.')+1)+"  详见下方";
                }
                final String message=result;
                app.invokeLater(new Runnable(){
                    public void run(){
                        exporting=false;
                        if(!closed){panel.refresh();panel.status(message);}
                    }
                });
            }
        }).start();}catch(Throwable e){
            exporting=false;
            LogBook.failure("EXPORT worker",e);
            panel.refresh();panel.status("导出失败，请检查可用内存");
        }
    }
}

final class LogExport {
    private static final String[] folders={"SDCard/","store/home/user/documents/","store/home/user/"};
    private static final String[] labels={"存储卡根目录","手机文档","手机用户目录"};
    private static final String HEADER="BiliBerry / local log snapshot v1\r\n";
    static synchronized String save(String name,String history)throws IOException{
        for(int i=0;i<folders.length;i++){
            try{
                write(folders[i]+name,history);
                LogBook.note("EXPORT saved "+folders[i]);
                LogBook.save();
                return "已保存到"+labels[i]+"  "+name;
            }catch(IOException e){
                LogBook.failure("EXPORT "+folders[i],e);
            }catch(IllegalArgumentException e){
                // Some JSR-75 implementations reject an unavailable root here.
                LogBook.failure("EXPORT "+folders[i],e);
            }
        }
        return "存储卡和手机内存均未写入，详见下方日志";
    }
    static void write(String path,String history)throws IOException{
        FileConnection file=(FileConnection)Connector.open("file:///"+path,Connector.READ_WRITE);
        try{
            if(file.exists()){
                // Never truncate a pre-existing, unrelated file at this path.
                if(!path.endsWith("-latest.txt"))throw new IOException("Already exists");
                InputStream in=file.openInputStream();
                try{
                    for(int i=0;i<HEADER.length();i++)
                        if(in.read()!=HEADER.charAt(i))throw new IOException("Not a BiliBerry log");
                }finally{in.close();}
                file.truncate(0);
            }else file.create();
            OutputStream out=file.openOutputStream();
            try{
                StringBuffer text=new StringBuffer(HEADER+"BiliBerry "+BiliBerry.VERSION+" / local time\r\n");
                for(int i=0;i<history.length();i++){
                    char c=history.charAt(i);
                    if(c=='\n')text.append('\r');
                    text.append(c);
                }
                out.write(text.toString().getBytes("UTF-8"));out.flush();
            }finally{out.close();}
        }finally{file.close();}
    }
}

final class LogPanel extends BerryField {
    private final Vector lines=new Vector();
    private String message;
    private int page,width,rows=10;
    LogPanel(){refresh();}
    void refresh(){
        message=LogBook.persistent()?"仅保存在本机   /   最新记录在上方":"仅存内存，退出前请导出或拍照";
        page=0;width=0;invalidate();
    }
    void status(String s){message=s;invalidate();}
    int pages(){return Math.max(1,(lines.size()+rows-1)/rows);}
    void move(int delta){page=Math.max(0,Math.min(pages()-1,page+delta));invalidate();}
    protected boolean navigationMovement(int dx,int dy,int status,int time){
        if(dx==0&&dy==0)return false;
        move((dy==0?dx:dy)>0?1:-1);return true;
    }
    private void wrap(int w){
        width=w;lines.removeAllElements();
        String log=LogBook.read();
        for(int end=log.length()-1;end>0;){
            int start=log.lastIndexOf('\n',end-1)+1;
            int cursor=start;
            while(cursor<end){
                String indent=cursor==start?"":"    ";
                int available=w-55-adv(small,indent);
                int lo=cursor+1,hi=Math.min(end,cursor+100);
                while(lo<hi){
                    int mid=(lo+hi+1)/2;
                    if(small.getAdvance(log.substring(cursor,mid))<=Layout.sx(available))lo=mid;
                    else hi=mid-1;
                }
                if(lo<end){
                    int space=log.lastIndexOf(' ',lo);
                    if(space>cursor+(lo-cursor)/2)lo=space;
                }
                lines.addElement(indent+log.substring(cursor,lo));
                cursor=lo;
                while(cursor<end && log.charAt(cursor)==' ')cursor++;
            }
            end=start-1;
        }
        if(lines.isEmpty())lines.addElement("暂无记录。可在高级选项中按 W 测试联网。");
    }
    protected void paint(Graphics g){
        int w=Layout.W;
        rows=Math.max(1,(Layout.dh()-174)/25);
        if(w!=width)wrap(w);
        page=Math.min(page,pages()-1);
        head(g,"运行日志   "+(page+1)+" / "+pages());
        text(g,message,22,81,w-40,small,Pink.WINE);
        card(g,14,116,w-28,Layout.dh()-173,Pink.WHITE,Pink.LINE);
        for(int i=0;i<rows && i+page*rows<lines.size();i++){
            String line=(String)lines.elementAt(i+page*rows);
            text(g,line,26,124+25*i,w-51,small,line.indexOf("ERROR")>=0?Pink.WINE:Pink.INK);
        }
        foot(g,"K 上页   J 下页   R 刷新   M 内存   E 导出   X 清空   Back 返回");
    }
}
