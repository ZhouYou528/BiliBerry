"""Minimal desktop bindings for the login worker and keyboard navigation. No real accounts."""
import os
from pathlib import Path

def run_flow(folder, home, jar, root, call):
    ui='net.rim.device.api.ui.'
    classes={
        ui+'Graphics':'''public class Graphics {
            public void fillRoundRect(int... a){} public void drawRoundRect(int... a){} public final byte[] pixels=new byte[640*480];
            public Graphics(){java.util.Arrays.fill(pixels,(byte)255);}
            public void fillRect(int x,int y,int w,int h){
                for(int j=y;j<y+h;j++)java.util.Arrays.fill(pixels,640*j+x,640*j+x+w,(byte)0);
            }
            public void setColor(int c){} public void drawLine(int... a){}
            public void drawBitmap(int x,int y,int w,int h,net.rim.device.api.system.Bitmap b,int p,int q){}
        }''',
        ui+'TouchEvent':'public class TouchEvent {public static final int CLICK=1; public int getEvent(){return 1;} private int x,y; public TouchEvent(){} public TouchEvent(int x,int y){this.x=x;this.y=y;} public int getX(int i){return x;} public int getY(int i){return y;}}',
        ui+'Font':'''public class Font {public static final int PLAIN=0,BOLD=1;
            public static Font getDefault(){return new Font();} public Font derive(int a,int b){return this;}
            public int getAdvance(String s){return s.length()*18;}}''',
        ui+'Manager':'public class Manager {public static final int NO_VERTICAL_SCROLL=1,NO_HORIZONTAL_SCROLL=2;}',
        ui+'component.Menu':'public class Menu {}',
        ui+'container.MainScreen':'''public class MainScreen {
            public MainScreen(int f){} public Object field;public void add(Object o){field=o;} public void delete(Object o){field=null;} public void close(){}
            public MainScreen getMainManager(){return this;}
            public void setBackground(Object o){} public void setStatus(Object o){}
            public boolean onMenu(int instance){return false;}
            protected void onObscured(){} protected void onExposed(){} protected void onUndisplay(){}
            protected void makeMenu(net.rim.device.api.ui.component.Menu menu,int n){}
            protected boolean keyChar(char c,int flags,int time){return false;}
        }''',
        'app.biliberry.BerryField':'''import net.rim.device.api.ui.*;
        class Pink {static int BASE,MAIN,INK,WINE,WHITE,FOCUS,LINE,SECOND;static void menu(Object o){}}
        class BerryField extends Field {
            void setExtent(int w,int h){}
            Font big=new Font(),med=big,key=big,small=big;
            int getWidth(){return 640;} int getHeight(){return 480;}void invalidate(){}
            void text(Object... a){} void right(Object... a){} void rect(Object... a){}
            void head(Object... a){} void foot(Object... a){} void card(Object... a){}
            protected boolean touchEvent(TouchEvent e){return false;}
        }'''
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
         app/'GridView.java',root/'tests/GridTest.java',app/'ProfilePanel.java',app/'WriteScreen.java',app/'NetScreen.java',app/'VideoEntry.java',app/'UpdateScreen.java',root/'tests/KeyboardTest.java',
         app/'Home.java',app/'FeedPanel.java',app/'LoginScreen.java',root/'tests/AccountTest.java',root/'tests/AccountFlowTest.java')
    call(home/'bin/java','-Xverify:all','-cp',os.pathsep.join(map(str,[folder,jar])),'app.biliberry.AccountFlowTest')

    call(home/'bin/java','-Xverify:all','-cp',os.pathsep.join(map(str,[folder,jar])),'app.biliberry.KeyboardTest')
    if os.environ.get('ZXING_17_JAR'):
        # Only the temporary flow fixture uses a fake matrix. Load the shipped
        # LoginCode with the real ZXing implementation for this second JVM.
        stub=folder/'app/biliberry/LoginCode.class'
        stub.rename(stub.with_suffix('.stub'))
        cp=os.pathsep.join(map(str,[folder,jar,Path(os.environ['ZXING_17_JAR']).resolve()]))
        call(home/'bin/javac','-encoding','UTF-8','-cp',cp,'-d',folder,root/'tests/QRTest.java')
        call(home/'bin/java','-Xverify:all','-cp',cp,'app.biliberry.QRTest')
