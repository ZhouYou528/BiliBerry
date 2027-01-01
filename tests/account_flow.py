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
            public void drawRoundRect(int x,int y,int w,int h,int a,int b){}
            public Graphics(){java.util.Arrays.fill(pixels,(byte)255);}
            public void fillRect(int x,int y,int w,int h){
                if(color==0)for(int j=y;j<y+h;j++)java.util.Arrays.fill(pixels,640*j+x,640*j+x+w,(byte)0);
            }
            private int alpha=255;
            public int getGlobalAlpha(){return alpha;} public void setGlobalAlpha(int v){alpha=v;}
            public int getColor(){return color;}
            public void setColor(int c){color=c;} public void drawLine(int x1,int y1,int x2,int y2){}
            public void setFont(Font f){}
            public void drawText(String s,int x,int y,int flags,int w){
                if("正式版".equals(s))stableRows++;
                if("内测版".equals(s))betaRows++;
                if(s.startsWith("较 "))updateNote=s;
                if("BiliBerry".equals(s) && x-iconRight==15 && y==19 && (color==0xEA4078 || color==0x3F1D30 || color==0xFB7299))labels++;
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
            public int getAdvance(String s){return s.length()*18;} public int getHeight(){return 18;}}''',
        'javax.microedition.media.PlayerListener':'public interface PlayerListener {}',
        ui+'DrawStyle':'public interface DrawStyle {int ELLIPSIS=1;}',
        ui+'UiApplication':'''
        public class UiApplication {
            final java.util.Stack<Screen> stack=new java.util.Stack<Screen>();
            final java.util.concurrent.BlockingQueue<Runnable> queue=new java.util.concurrent.LinkedBlockingQueue<Runnable>();
            public Screen getActiveScreen(){return stack.empty()?null:stack.peek();}
            public void pushScreen(Screen s){if(!stack.empty())stack.peek().hide();stack.push(s);s.appear();}
            public void popScreen(Screen s){
                if(stack.pop()!=s)throw new AssertionError();
                s.hide();if(!stack.empty())stack.peek().appear();
            }
            public void enterEventDispatcher(){} public void activate(){} public void deactivate(){}
            public void invokeLater(Runnable r){queue.add(r);}
            public int invokeLater(Runnable r,long wait,boolean repeat){return 1;}
            public void process()throws Exception{queue.poll(5,java.util.concurrent.TimeUnit.SECONDS).run();}
        }''',
        ui+'Manager':'''public class Manager extends Field {
            public static final int NO_VERTICAL_SCROLL=1,NO_HORIZONTAL_SCROLL=2,VERTICAL_SCROLL=4;
            final java.util.List<Field> children=new java.util.ArrayList<Field>();
            public void add(Field child){children.add(child);}
            protected void layout(int w,int h){sublayout(w,h);}
            protected void sublayout(int w,int h){
                int used=0,width=0;
                for(Field f:children){
                    f.layout(w,h-used);width=Math.max(width,f.getWidth());used+=f.getHeight();
                }
                setExtent(width,used);
            }
        }''',
        ui+'container.VerticalFieldManager':'''public class VerticalFieldManager extends net.rim.device.api.ui.Manager {
            public VerticalFieldManager(int flags){}
        }''',
        ui+'XYRect':'''public class XYRect { }''',
        ui+'decor.Background':'''import net.rim.device.api.ui.*;
        public abstract class Background {
            public abstract boolean isTransparent();
            public abstract void draw(Graphics g,XYRect bounds);
        }''',
        ui+'component.Menu':'public class Menu {public void setBackground(Object o){} public void setCaretBackground(Object o){}}',
        ui+'container.MainScreen':'''public class MainScreen extends net.rim.device.api.ui.Screen {
            public MainScreen(int f){super(null,0);}
            public MainScreen(long f){super(null,0);}
            public MainScreen getMainManager(){return this;}
            public void setStatus(Object o){}
        }''',
        ui+'Screen':'''public class Screen extends Manager {
            public static final long DEFAULT_CLOSE=1;
            private final Manager delegate;
            public int panelX,panelY;
            public Object field;
            public net.rim.device.api.ui.decor.Background surface;
            public Screen(Manager m,long flags){delegate=m;}
            public Manager getDelegate(){return delegate;}
            public void add(Field f){field=f;if(delegate!=null)delegate.add(f);}
            public void delete(Field f){field=null;if(delegate!=null)delegate.children.remove(f);}
            public void insert(Field f,int i){delegate.children.add(i,f);}
            public void close(){}
            public void setBackground(net.rim.device.api.ui.decor.Background b){surface=b;}
            protected void setPosition(int x,int y){}
            protected void layoutDelegate(int w,int h){delegate.layout(w,h);}
            protected void setPositionDelegate(int x,int y){panelX=x;panelY=y;}
            protected boolean keyDown(int key,int time){return false;}
            protected boolean keyRepeat(int key,int time){return false;}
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
         app/'Pink.java',app/'SettingsScreen.java',app/'GridView.java',root/'tests/GridTest.java',app/'ProfilePanel.java',app/'ActionCard.java',app/'WriteScreen.java',app/'NetScreen.java',app/'VideoEntry.java',app/'UpdateScreen.java',root/'tests/KeyboardTest.java',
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
    # Last JVM uses the real application and, when available, the same QR encoder as QRTest.
    cp=os.pathsep.join(map(str,[folder,jar]))
    if os.environ.get('ZXING_17_JAR'):
        cp+=os.pathsep+str(Path(os.environ['ZXING_17_JAR']).resolve())
    call(home/'bin/javac','-encoding','UTF-8','-cp',cp,'-d',folder,app/'BiliBerry.java',app/'SettingsScreen.java',app/'DownloadScreen.java',app/'Home.java',app/'PhotoScreen.java',app/'PlayerMenu.java',
         app/'FeedPanel.java',app/'VideoEntry.java',app/'LoginScreen.java',app/'ActionCard.java',app/'WriteScreen.java',app/'NetScreen.java',app/'DiscoveryScreen.java',app/'SpacePanel.java',
         root/'tests/FeaturesTest.java',root/'tests/DiscoveryFlowTest.java',root/'tests/PlayerFlowTest.java',root/'tests/BootTest.java')
    call(home/'bin/java','-Djava.awt.headless=true','-Xverify:all','-cp',cp,'app.biliberry.BootTest')
    call(home/'bin/java','-Xmx24m','-Djava.awt.headless=true','-Xverify:all','-cp',cp,'app.biliberry.DiscoveryFlowTest')
    call(home/'bin/java','-Xmx24m','-Djava.awt.headless=true','-Xverify:all','-cp',cp,'app.biliberry.PlayerFlowTest')
    call(home/'bin/java','-Xmx24m','-Djava.awt.headless=true','-Xverify:all','-cp',cp,'app.biliberry.FeaturesTest')
    # Use a separate class path for the temporary card and the synthetic media connection.
    offline=folder/'offline';offline.mkdir()
    from desktop import RMS
    # Real RMS throws if openRecordStore(name, false) is called before the first save.
    rms=offline/'RecordStore.java'
    rms.write_text('package javax.microedition.rms;\n'+RMS.replace(
        'boolean create) {','boolean create) throws RecordStoreNotFoundException {'
        'if(!create && "BiliBerryDownloads".equals(id) && downloads==null)throw new RecordStoreNotFoundException();'
    ).replace('boolean writable){','boolean writable) throws RecordStoreNotFoundException {'))
    call(home/'bin/javac','-encoding','UTF-8','-cp',cp,'-d',offline,rms,app/'Downloads.java',
         *sorted((root/'tests'/'offline').glob('*.java')))
    call(home/'bin/java','-Xmx24m','-Djava.awt.headless=true','-Dcard='+str(offline),'-Xverify:all','-cp',
         str(offline)+os.pathsep+cp,'app.biliberry.OfflineTest')
