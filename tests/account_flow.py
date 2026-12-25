"""Minimal desktop bindings for the login worker and keyboard navigation. No real accounts."""
import os
from pathlib import Path

def run_flow(folder, home, jar, root, call):
    ui='net.rim.device.api.ui.'
    classes={
        ui+'Graphics':'''public class Graphics {
            public final byte[] pixels=new byte[640*480];
            public int color,homeMarks,pinkMarks,labels,iconRight,stableRows,betaRows;
            public String updateNote;
            public void fillRoundRect(int x,int y,int w,int h,int a,int b){
                if(x==20 && y==19 && w==43 && h==31)iconRight=x+w;
            }
            public void drawRoundRect(int... a){}
            public Graphics(){java.util.Arrays.fill(pixels,(byte)255);}
            public void fillRect(int x,int y,int w,int h){
                if(color==0)for(int j=y;j<y+h;j++)java.util.Arrays.fill(pixels,640*j+x,640*j+x+w,(byte)0);
            }
            public int getGlobalAlpha(){return 255;} public void setGlobalAlpha(int v){}
            public void setColor(int c){color=c;} public void drawLine(int... a){}
            public void setFont(Font f){}
            public void drawText(String s,int x,int y,int flags,int w){
                if("正式版".equals(s))stableRows++;
                if("内测版".equals(s))betaRows++;
                if(s.startsWith("较 "))updateNote=s;
                if("BiliBerry".equals(s) && x-iconRight==15 && y==19 && (color==0xEA4078 || color==0x3F1D30))labels++;
            }
            public void drawBitmap(int x,int y,int w,int h,net.rim.device.api.system.Bitmap b,int p,int q){
                if(x-iconRight==15 && y==19 && w==131 && h==33 && p==0){
                    if(q==0)homeMarks++;
                    if(q==33)pinkMarks++;
                }
            }
        }''',
        ui+'TouchEvent':'public class TouchEvent {public static final int CLICK=1; public int getEvent(){return 1;} private int x,y; public TouchEvent(){} public TouchEvent(int x,int y){this.x=x;this.y=y;} public int getX(int i){return x;} public int getY(int i){return y;}}',
        ui+'Font':'''public class Font {public static final int PLAIN=0,BOLD=1;
            public static Font getDefault(){return new Font();} public Font derive(int a,int b){return this;}
            public int getAdvance(String s){return s.length()*18;}}''',
        'javax.microedition.media.PlayerListener':'public interface PlayerListener {}',
        ui+'DrawStyle':'public interface DrawStyle {int ELLIPSIS=1;}',
        ui+'UiApplication':'''import net.rim.device.api.ui.container.MainScreen;
        public class UiApplication {
            final java.util.Stack<MainScreen> stack=new java.util.Stack<MainScreen>();
            final java.util.concurrent.BlockingQueue<Runnable> queue=new java.util.concurrent.LinkedBlockingQueue<Runnable>();
            public MainScreen getActiveScreen(){return stack.empty()?null:stack.peek();}
            public void pushScreen(MainScreen s){if(!stack.empty())stack.peek().hide();stack.push(s);s.appear();}
            public void popScreen(MainScreen s){
                if(stack.pop()!=s)throw new AssertionError();
                s.hide();if(!stack.empty())stack.peek().appear();
            }
            public void enterEventDispatcher(){} public void activate(){} public void deactivate(){}
            public void invokeLater(Runnable r){queue.add(r);}
            public int invokeLater(Runnable r,long wait,boolean repeat){return 1;}
            public void process()throws Exception{queue.poll(5,java.util.concurrent.TimeUnit.SECONDS).run();}
        }''',
        ui+'Manager':'public class Manager {public static final int NO_VERTICAL_SCROLL=1,NO_HORIZONTAL_SCROLL=2;}',
        ui+'component.Menu':'public class Menu {public void setBackground(Object o){} public void setCaretBackground(Object o){}}',
        ui+'container.MainScreen':'''public class MainScreen {
            public MainScreen(int f){} public Object field;public void add(Object o){field=o;} public void delete(Object o){field=null;} public void close(){}
            public MainScreen getMainManager(){return this;}
            public void setBackground(Object o){} public void setStatus(Object o){}
            public void appear(){onExposed();} public void hide(){onObscured();}
            public boolean onMenu(int instance){return false;}
            protected void onObscured(){} protected void onExposed(){} protected void onUndisplay(){}
            protected void makeMenu(net.rim.device.api.ui.component.Menu menu,int n){}
            protected boolean keyChar(char c,int flags,int time){return false;}
        }''',
    }
    from keyboard_flow import bindings
    bindings(classes,ui)
    files=[]
    for key,body in classes.items():
        path=folder/(key.replace('.','/')+'.java')
        path.parent.mkdir(exist_ok=True,parents=True)
        path.write_text('package '+key.rsplit('.',1)[0]+';\n'+body)
        files.append(path)
    app=root/'src/app/biliberry'
    call(home/'bin/javac','-encoding','UTF-8','-cp',jar,'-d',folder,*files,
         app/'Pink.java',app/'GridView.java',root/'tests/GridTest.java',app/'ProfilePanel.java',app/'WriteScreen.java',app/'NetScreen.java',app/'VideoEntry.java',app/'UpdateScreen.java',root/'tests/KeyboardTest.java',
         app/'Home.java',app/'PlayerMenu.java',app/'FeedPanel.java',app/'LoginScreen.java',root/'tests/AccountTest.java',root/'tests/AccountFlowTest.java')
    call(home/'bin/java','-Djava.awt.headless=true','-Xverify:all','-cp',os.pathsep.join(map(str,[folder,jar])),'app.biliberry.AccountFlowTest')

    call(home/'bin/java','-Djava.awt.headless=true','-Xms24m','-Xmx24m','-XX:+UseSerialGC','-Xverify:all','-cp',os.pathsep.join(map(str,[folder,jar])),'app.biliberry.KeyboardTest')
    if os.environ.get('ZXING_17_JAR'):
        # Only the temporary flow fixture uses a fake matrix. Load the shipped
        # LoginCode with the real ZXing implementation for this second JVM.
        stub=folder/'app/biliberry/LoginCode.class'
        stub.rename(stub.with_suffix('.stub'))
        cp=os.pathsep.join(map(str,[folder,jar,Path(os.environ['ZXING_17_JAR']).resolve()]))
        call(home/'bin/javac','-encoding','UTF-8','-cp',cp,'-d',folder,root/'tests/QRTest.java')
        call(home/'bin/java','-Djava.awt.headless=true','-Xverify:all','-cp',cp,'app.biliberry.QRTest')

    import sys
    if '--beta' in sys.argv:
        from beta_flow import beta_test
        beta_test(folder,home,jar,root,call)
    # Last JVM gets the actual application class instead of AccountFlowTest's stub.
    cp=os.pathsep.join(map(str,[folder,jar]))
    call(home/'bin/javac','-encoding','UTF-8','-cp',cp,'-d',folder,app/'BiliBerry.java',app/'Home.java',app/'PlayerMenu.java',
         app/'FeedPanel.java',app/'VideoEntry.java',app/'LoginScreen.java',root/'tests/BootTest.java')
    call(home/'bin/java','-Djava.awt.headless=true','-Xverify:all','-cp',cp,'app.biliberry.BootTest')
