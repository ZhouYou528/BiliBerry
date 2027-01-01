"""Minimum non-device substitutes for exercising the worker. Not shipped inside the COD."""
from pathlib import Path

def compile_test(folder, javac, api, root, call):
    import os
    api=os.pathsep.join(map(str,[root/"build/client.jar",api]))
    classes={
        'net.rim.device.api.ui.decor.BackgroundFactory':'public class BackgroundFactory { public static Object createSolidTransparentBackground(int color,int alpha){return null;} public static Object createSolidBackground(int color){return null;} }',
        'net.rim.device.api.ui.component.Menu':'public class Menu {}',
        'javax.microedition.rms.RecordStore':RMS,
        'app.biliberry.Pink':'final class Pink { static final int FOCUS=0xFFDFE9; static void menu(Object m){} }',
        "javax.microedition.media.MediaException":"public class MediaException extends Exception {}",
        'net.rim.device.api.system.Display':'''public class Display {
            public static int getWidth(){return 640;}
            public static int getHeight(){return 480;}
        }''',
        'net.rim.device.api.ui.Keypad':'public class Keypad { public static final int KEY_SPACE=32,KEY_SEND=17,KEY_END=18,KEY_VOLUME_UP=4096,KEY_VOLUME_DOWN=4097; public static char map(int c){return (char)c;} public static int key(int c){return c;} }',
        'net.rim.device.api.ui.Field':'''public class Field {
            public static final long NON_FOCUSABLE=0;
            private int width,height;
            public int left,top;
            protected void updateLayout(){}
            public Field(){} public Field(long flags){}
            public int redraws,rows;
            protected void invalidate(int x,int y,int w,int h){
                if(y<0 || h<=0 || getHeight()>0 && y+h>getHeight())throw new AssertionError();redraws++;rows=h;
            }
            public void setBackground(Object b){}
            protected void setExtent(int w,int h){width=w;height=h;}
            public int getWidth(){return width;} public int getHeight(){return height;}
            protected void layout(int w,int h){setExtent(w,h);} protected void paint(Graphics g){}
            public void render(Graphics g,int w,int h){layout(w,h);paint(g);}
        }''',
        'net.rim.device.api.ui.Manager':'''public class Manager extends Field {
            public static final long NO_VERTICAL_SCROLL=1,NO_HORIZONTAL_SCROLL=2;
            public java.util.ArrayList<Field> children=new java.util.ArrayList<Field>();
            public void add(Field f,int x,int y){children.add(f);setPosChild(f,x,y);}
            public void setPosChild(Field f,int x,int y){
                if(x<0 || y<0 || !children.contains(f))throw new AssertionError();
                f.left=x;f.top=y;
            }
            protected void sublayout(int w,int h){}
            public void delete(Field f){if(!children.remove(f))throw new AssertionError();}

        }''',
        'net.rim.device.api.ui.container.AbsoluteFieldManager':'public class AbsoluteFieldManager extends net.rim.device.api.ui.Manager {}',
        'net.rim.device.api.ui.container.ComponentCanvas':'''public class ComponentCanvas extends AbsoluteFieldManager {
            public static boolean fail;
            public ComponentCanvas(int w,int h){if(fail)throw new IllegalStateException();setExtent(w,h);}
        }''',
        'net.rim.device.api.system.Bitmap':'public class Bitmap {}',
        'net.rim.device.api.ui.TouchEvent':'''public class TouchEvent {
            public static final int CLICK=1,DOWN=2,MOVE=3,UP=4,CANCEL=5;
            private int type,x,y; public TouchEvent(int x,int y){this(CLICK,x,y);}
            public TouchEvent(int t,int x,int y){type=t;this.x=x;this.y=y;}
            public int getEvent(){return type;} public int getX(int i){return x;} public int getY(int i){return y;}
        }''',
        'net.rim.device.api.ui.Graphics':'''public class Graphics {
            public int alpha=255,draws,x,y,opacity,color,shadow;
            public int labelX,rectX,rectWidth;
            public final java.util.List<String> labels=new java.util.ArrayList<String>();
            public int getGlobalAlpha(){return alpha;} public void setGlobalAlpha(int v){alpha=v;}
            public void setColor(int c){shadow=color;color=c;} public void setFont(Font f){} public void fillRoundRect(int... p){} public void fillRect(int x,int y,int width,int height){}
            public int drawText(String t,int x,int y,int style,int w){
                this.x=x;this.y=y;opacity=alpha;draws++;return 1;
            }
        }''',
        'app.biliberry.BerryField':'''import net.rim.device.api.ui.*;
        class BerryField extends Field {
            BerryField(){ensureFonts();}
            Font key=Font.getDefault();
            void invalidate(){}
            void rawText(Object... a){text(a);}
            void text(Object... a){Graphics g=(Graphics)a[0];g.labels.add((String)a[1]);g.labelX=(Integer)a[2];}
            void right(Object... a){}
            void rect(Object... a){Graphics g=(Graphics)a[0];g.rectX=(Integer)a[1];g.rectWidth=(Integer)a[3];}
            void fillRound(Object... a){}
            void fillRoundRaw(Object... a){}
            void strokeRound(Object... a){}
            void line(Object... a){}
            void image(Object... a){}
            void pxText(Object... a){text(a);}
            void pxRight(Object... a){right(a);}
            int adv(Font f,String s){return s.length()*20;}
            void ensureFonts(){refreshFonts();}
            protected void refreshFonts(){}
            protected boolean touchEvent(TouchEvent e){return false;}
        }''',
        'app.biliberry.FeedTask':'''final class FeedTask {
            static FeedTask last;
            final FeedTarget owner;
            final Catalog page;
            boolean cancelled;
            FeedTask(BiliBerry a,FeedTarget t,Catalog c,String[] paths){owner=t;page=c;}
            void start(){last=this;}void cancel(){cancelled=true;}
            void finish(String value,int second){
                Item item=new Item();item.title=value;item.second=second;
                page.items[0]=item;page.count=1;
                owner.finish(this,page,false,null);
            }
        }''',
        'app.biliberry.LoadingPanel':'''final class LoadingPanel extends net.rim.device.api.ui.Field {
            LoadingPanel(String title){} void update(int step,String message){} void buffering(int filled,int target){}
        }''',
        'net.rim.device.api.ui.Font':'''public class Font {
            public static final int PLAIN=0,BOLD=1;
            public int getAdvance(String s){return s.length()*20;}
            public int getHeight(){return 20;}
            public static Font getDefault(){return new Font();}
            public Font derive(int a,int b){return this;}
        }''',
        'net.rim.device.api.ui.component.LabelField':'''public class LabelField extends net.rim.device.api.ui.Field {
            public LabelField(String text){}
            public void setBackground(Object b){} public void setFont(net.rim.device.api.ui.Font f){} public void setText(String t){}
        }''',
        'net.rim.device.api.ui.container.MainScreen':'''public class MainScreen {
            public int labels,videos;
            public net.rim.device.api.ui.Field bar;
            public boolean onMenu(int instance){return false;}
            public void invalidate(int x,int y,int w,int h){}
            protected void paint(net.rim.device.api.ui.Graphics g){}
            protected boolean touchEvent(net.rim.device.api.ui.TouchEvent e){return false;}
            public MainScreen(long flags){} protected void makeMenu(net.rim.device.api.ui.component.Menu m,int i){}
            public void setStatus(net.rim.device.api.ui.Field f){labels++;bar=f;}
            public void add(net.rim.device.api.ui.Field f){videos++;}
            public void delete(net.rim.device.api.ui.Field f){videos--;}
            protected boolean keyChar(char c,int flags,int time){return false;}
            protected boolean keyDown(int code,int time){return false;}
            protected boolean keyRepeat(int code,int time){return false;}
        }''',
        'javax.microedition.media.protocol.DataSource':'''public abstract class DataSource {
            protected DataSource(String locator){}
        }''',
        'javax.microedition.media.Manager':'''public class Manager {
            public static Player player;
            public static javax.microedition.media.protocol.DataSource last;
            public static int mode;
            public static Player createPlayer(String path){if(!path.startsWith("file:///SDCard/BiliBerry/") && !path.startsWith("file:///store/home/user/BiliBerry/"))throw new AssertionError();mode=3;return player;}
            public static Player createPlayer(java.io.InputStream in,String type){mode=0;return player;}
            public static Player createPlayer(javax.microedition.media.protocol.DataSource s){last=s;mode=1;return player;}
        }''',
        'app.biliberry.FeedSocket':'''final class FeedSocket {
            boolean timeout;
            static volatile boolean hold,fail;
            static volatile int cancelled;
            static final java.util.concurrent.BlockingQueue<String> sent=new java.util.concurrent.LinkedBlockingQueue<String>();
            volatile boolean stopped;
            FeedSocket(String h,boolean image){if(image || !h.equals(ApiTLS.HOST))throw new AssertionError();}
            synchronized void cancel(){stopped=true;notifyAll();}
            synchronized void reportHistory(Account account,String aid,String cid,int second)throws Exception{
                Change.history(account,aid,cid,second);
                sent.add(aid+"/"+cid+"/"+second);
                while(hold && !stopped)wait(500L);
                if(stopped){cancelled++;throw new java.io.IOException("cancelled");}
                if(fail)throw new java.io.IOException("API -111");
            }
        }''',
        'app.biliberry.MediaConnection':'''final class MediaConnection extends MediaPipe {
            long firstTLS;
            static volatile boolean cancelled;
            final byte[] bytes=new byte[900000];
            MediaConnection(VideoInfo v,Playback view){
                cancelled=false;
                bytes[4]='f';bytes[5]='t';bytes[6]='y';bytes[7]='p';bytes[800000]=47;
            }
            int resolve(){return bytes.length;}
            java.io.InputStream open(int off){return new java.io.ByteArrayInputStream(bytes,off,bytes.length-off);}
            boolean ranges(){return true;}
            void cancel(){cancelled=true;}
            void release(){}
        }''',
        'app.biliberry.BiliBerry':'''final class BiliBerry {
            Account account;
            final WatchSync watch=new WatchSync(this);
            final java.util.concurrent.BlockingQueue<Integer> reported=new java.util.concurrent.LinkedBlockingQueue<Integer>();
            void historySaved(WatchPoint p,int position){reported.add(position);}
            Runnable frame;int delay,scheduled;
            int invokeLater(Runnable r,long ms,boolean repeat){
                if(frame!=null || repeat)throw new AssertionError();
                frame=r;delay=(int)ms;return ++scheduled;
            }
            void frame(){Runnable current=frame;frame=null;current.run();}
            final PlayerPrefs playerPrefs=new PlayerPrefs();
            int menus; void playerSettings(){menus++;}
            int uiTasks;
            String result;
            void invokeAndWait(Runnable r){ uiTasks++;r.run(); }
            void invokeLater(Runnable r){ uiTasks++;r.run(); }
            void dismiss(Playback p){}
            void finished(Playback p,String state,String detail){ result=state; }
        }
        final class Codes { static String reason(Throwable e){return e.toString();} }'''
    }
    sources=[]
    for key,body in classes.items():
        path=folder/(key.replace('.','/')+'.java')
        path.parent.mkdir(exist_ok=True,parents=True)
        path.write_text('package '+key.rsplit('.',1)[0]+';\n'+body)
        sources.append(path)
    call(javac,'-encoding','UTF-8','-classpath',api,'-d',folder,*sources,
         root/'src/app/biliberry/LogBook.java',root/'src/app/biliberry/Playback.java',root/'src/app/biliberry/Fixture.java',
         root/'src/app/biliberry/VideoSurface.java',root/'src/app/biliberry/PlayerBar.java',root/'src/app/biliberry/LiveText.java',root/'src/app/biliberry/PlayerPrefs.java',
         root/'src/app/biliberry/WatchSync.java',root/'tests/AccountTest.java',root/'tests/PlaybackTest.java')

RMS='''public class RecordStore {
    public static boolean deny;
    public static final int AUTHMODE_PRIVATE=0;
    public static byte[] data,watchData,viewData,loginData,loginKey,playerData,betaData,options,downloads,breaks;
    public static String[] listRecordStores(){
        if(deny)throw new SecurityException();
        return watchData==null?new String[]{"other"}:new String[]{"other","BiliBerryWatch"};
    }
    public static void deleteRecordStore(String id){
        if(deny)throw new SecurityException();
        if("BiliBerryBeta".equals(id)){betaData=null;return;}
        if("BiliBerryLogin".equals(id)){loginData=null;return;}
        if("BiliBerryLoginKey".equals(id)){loginKey=null;return;}
        if(!"BiliBerryWatch".equals(id))throw new AssertionError();
        watchData=null;
    }
    private boolean opts,files,rest,watch,layout,login,key,player,beta;
    private byte[] current(){return opts?options:files?downloads:rest?breaks:beta?betaData:player?playerData:login?loginData:key?loginKey:layout?viewData:watch?watchData:data;}
    public static RecordStore openRecordStore(String id,boolean create) {
        if(deny)throw new SecurityException("blocked");
        RecordStore s=new RecordStore();s.watch="BiliBerryWatch".equals(id);s.layout="BiliBerryView".equals(id);
        s.login="BiliBerryLogin".equals(id);s.key="BiliBerryLoginKey".equals(id);s.player="BiliBerryPlayer".equals(id);s.beta="BiliBerryBeta".equals(id);s.opts="BiliBerryOptions".equals(id);s.files="BiliBerryDownloads".equals(id);s.rest="BiliBerryBreak".equals(id);return s;
    }
    public int getRecordSize(int id){return current().length;}
    public static RecordStore openRecordStore(String id,boolean create,int auth,boolean writable){
        if(auth!=AUTHMODE_PRIVATE || writable)throw new AssertionError();
        return openRecordStore(id,create);
    }
    public int getNumRecords(){return current()==null?0:1;}
    public byte[] getRecord(int id){if(id!=1)throw new AssertionError();return current().clone();}
    public int addRecord(byte[] b,int start,int n){if(current()!=null)throw new AssertionError();setRecord(1,b,start,n);return 1;}
    public void setRecord(int id,byte[] b,int start,int n){if(id!=1)throw new AssertionError();byte[] copy=java.util.Arrays.copyOfRange(b,start,start+n);if(opts)options=copy;else if(files)downloads=copy;else if(rest)breaks=copy;else if(beta)betaData=copy;else if(player)playerData=copy;else if(login)loginData=copy;else if(key)loginKey=copy;else if(layout)viewData=copy;else if(watch)watchData=copy;else data=copy;}
    public void closeRecordStore(){}
}'''

def log_test(folder, home, jar, root, call):
    import os
    classes={
        'javax.microedition.rms.RecordStore':RMS,
        'javax.microedition.io.Connection':'public interface Connection {void close();}',
        'javax.microedition.io.StreamConnection':'''public interface StreamConnection extends Connection {
            java.io.InputStream openInputStream();
            java.io.OutputStream openOutputStream();
        }''',
        'javax.microedition.io.file.FileConnection':'''public interface FileConnection extends javax.microedition.io.Connection {
            boolean exists();void create();void truncate(long n);java.io.InputStream openInputStream();java.io.OutputStream openOutputStream();
        }''',
        'javax.microedition.io.Connector':'''public class Connector {
            public static Connection test;
            public static String path;public static int calls, unavailable;
            public static Connection open(String name,int mode,boolean timeouts){
                calls++;if(test==null)throw new SecurityException();
                path=name;return test;
            }
            public static Connection open(String name,int mode)throws java.io.IOException {
                Connection result=open(name,mode,false);
                if(unavailable>=1 && name.startsWith("file:///SDCard/"))throw new java.io.IOException("no SD");
                if(unavailable>=2 && name.contains("/documents/"))throw new IllegalArgumentException("no folder");
                if(unavailable>=3)throw new java.io.IOException("read only");
                return result;
            }
        }''',
        'app.biliberry.NetScreen':'''final class NetScreen {
            int stage;String reason;
            void update(Inquiry sender,int n,VideoInfo v,String s,long elapsed){stage=n;reason=s;}
        }'''
    }
    files=[]
    for key,body in classes.items():
        path=folder/(key.replace('.','/')+'.java')
        path.parent.mkdir(exist_ok=True,parents=True)
        path.write_text('package '+key.rsplit('.',1)[0]+';\n'+body)
        files.append(path)
    call(home/'bin/javac','-encoding','UTF-8','-classpath',jar,'-d',folder,*files,root/'tests/LogTest.java')
    call(home/'bin/java','-cp',os.pathsep.join(map(str,[folder,jar])),'app.biliberry.LogTest')
    # Omit a dependency from a throwaway copy only. The release JAR stays untouched.
    import zipfile
    tls='bbl21/bc/crypto/tls/'
    # Fail several actual steps at once. A missing stage and a failed
    # invocation must remain distinguishable, and the bitmap must be lossless.
    for case,omitted,status in [
        ('leaves',['BBGreeting','BBHeader','BBSettings'],'E+L+EL+++L'),
        ('drivers',['BBClient','BBServerHello'],'L+++L+++++'),
        ('options',['BBOptions','BBExtensions'],'E++LE++L++')]:
        control=folder/('omit-'+case+'.jar')
        with zipfile.ZipFile(jar) as source, zipfile.ZipFile(control,'w') as dest:
            inventory=source.read('protocol.txt').decode().splitlines()
            mask=''.join('1' if n.split('.')[-1] in omitted else '0' for n in inventory)
            assert len(mask)==60 and mask.count('1')==len(omitted)
            stats=str(60-len(omitted))+'/60   '+format(int(mask,2),'015X')
            for entry in source.namelist():
                if entry not in {tls+n+'.class' for n in omitted}:
                    dest.writestr(entry,source.read(entry))
        call(home/'bin/java','-cp',os.pathsep.join(map(str,[folder,control])),'app.biliberry.LogTest',status,stats)
    for name,stage,drop,ids in [
            ('key','T06 PublicKeyFactory','bbl21/bc/crypto/util/PublicKeyFactory',['D01']),
            ('profiles','E01 provider','bbl21/bc/asn1/sec/BiliTlsCurves',['D02','D03']),
            ('field','E04 field','bbl21/bc/math/field/FiniteFields',['D02','D03']),
            ('queue','T08a queues',tls+'ByteQueue',['D04','D11','D12']),
            ('sink','T08b record',tls+'BBHashOutput',['D06','D07','D11','D12']),
            ('defhash','T09c record init',tls+'DeferredHash',['D08','D12']),
            ('message','T08.0 base',tls+'BBHandshakeMessage',['D09','D11','D12']),
            ('base','T08.0 base',tls+'BBBase',['D11','D12']),
            ('versions','T08.v version',tls+'BBVersions',['D11','D12']),
            ('resume','T08.s session',tls+'BBResume',['D11','D12']),
            ('offers','T08.o offers',tls+'BBOffers',['D11','D12']),
            ('ext','T08.x extension',tls+'BBExtKey',['D11','D12']),
            ('flow','T08f flow',tls+'BBClientFlow',['D11','D12']),
            ('hello','T08g server',tls+'BBServerHello',['D11','D12']),
            ('pair','T08.1 client',tls+'BBClient',['D11','D12','BBClient、BBServerHello']),
            ('client','T08.1 client',tls+'BBClient',['D11','D12'])]:
        missing=folder/('test-missing-'+name+'.jar')
        omitted={drop+'.class'}
        if name=='pair':omitted.add(tls+'BBServerHello.class')
        with zipfile.ZipFile(jar) as source, zipfile.ZipFile(missing,'w') as dest:
            assert omitted.issubset(source.namelist())
            for entry in source.namelist():
                if entry not in omitted:
                    dest.writestr(entry,source.read(entry))
        call(home/'bin/java','-cp',os.pathsep.join(map(str,[folder,missing])),'app.biliberry.LogTest',stage,drop,*ids)
    # In this copy both target class files exist, but their test-only common
    # superclass is absent. Exercise a linkage error, not a missing JAR entry.
    broken=folder/'broken'
    broken.mkdir()
    src=broken/'Broken.java'
    src.write_text('''package bbl21.bc.crypto.tls;
        class AbsentBase {}
        class BBClient extends AbsentBase {}
        class BBServerHello extends AbsentBase {}
    ''')
    call(home/'bin/javac','-d',broken,src)
    fixture=folder/'test-broken-link.jar'
    pair={tls+'BBClient.class',tls+'BBServerHello.class'}
    with zipfile.ZipFile(jar) as source,zipfile.ZipFile(fixture,'w') as dest:
        for n in source.namelist():
            dest.writestr(n,(broken/n).read_bytes() if n in pair else source.read(n))
        assert pair.issubset(dest.namelist()) and tls+'AbsentBase.class' not in dest.namelist()
    call(home/'bin/java','-cp',os.pathsep.join(map(str,[folder,fixture])),'app.biliberry.LogTest',
         'T08.1 client',tls+'AbsentBase','D11','D12','BBClient、BBServerHello')
    # Reproduce the original failing lookup without making the old wrappers available.
    stripped=folder/'test-no-x9.jar'
    with zipfile.ZipFile(jar) as source, zipfile.ZipFile(stripped,'w') as dest:
        for entry in source.namelist():
            if entry.startswith('bbl21/bc/asn1/x9/'):continue
            dest.writestr(entry,source.read(entry))
    call(home/'bin/java','-cp',os.pathsep.join(map(str,[folder,stripped])),'app.biliberry.LogTest')
    print('PASS / offline and client hello checks also passed with X9 wrappers removed from test copy')
    legacy=folder/'test-generic.jar'
    with zipfile.ZipFile(jar) as source, zipfile.ZipFile(legacy,'w') as dest:
        for entry in source.namelist():
            if '/math/ec/custom/' not in entry:
                dest.writestr(entry,source.read(entry))
    call(home/'bin/java','-cp',os.pathsep.join(map(str,[folder,legacy])),'app.biliberry.LogTest')
    print('PASS / generic provider fallback if specialized classes are unavailable')

def startup_test(folder, home, jar, root, call, name='LiveStartupTest'):
    """Exercise Inquiry + MediaConnection with real TLS, faking only the device bindings."""
    import os
    classes={
        'javax.microedition.rms.RecordStore':RMS,
        'app.biliberry.Playback':'final class Playback { void loading(int step,String text){} void buffering(int n,int target){} }',
        'app.biliberry.NetScreen':'''final class NetScreen {
            final java.util.concurrent.CountDownLatch ready=new java.util.concurrent.CountDownLatch(1);
            VideoInfo info;
            void update(Inquiry sender,int n,VideoInfo v,String s,long elapsed){
                if(v!=null || s!=null){info=v;ready.countDown();}
            }
        }''',
        'javax.microedition.io.Connection':'public interface Connection { void close()throws java.io.IOException; }',
        'javax.microedition.io.StreamConnection':'''public interface StreamConnection extends Connection {
            java.io.InputStream openInputStream()throws java.io.IOException;
            java.io.OutputStream openOutputStream()throws java.io.IOException;
        }''',
        'javax.microedition.io.Connector':'''public final class Connector {
            public static int opens;
            public static Connection open(String name,int mode,boolean timeout)throws java.io.IOException{
                String suffix=":443;deviceside=true;interface=wifi";
                if(!name.startsWith("socket://") || !name.endsWith(suffix))throw new AssertionError();
                String host=name.substring(9,name.length()-suffix.length());
                final java.net.Socket socket=new java.net.Socket();
                socket.connect(new java.net.InetSocketAddress(host,443),12000);
                opens++;socket.setSoTimeout(15000);
                return new StreamConnection(){
                    public void close()throws java.io.IOException{socket.close();}
                    public java.io.InputStream openInputStream()throws java.io.IOException{return socket.getInputStream();}
                    public java.io.OutputStream openOutputStream()throws java.io.IOException{return socket.getOutputStream();}
                };
            }
        }'''
    }
    if name=='MediaStartTest':
        # Offline protocol fixture only. No external connections or real user data.
        classes['javax.microedition.media.protocol.DataSource']='public abstract class DataSource { protected DataSource(String locator){} }'
        classes['javax.microedition.media.protocol.SourceStream']='public interface SourceStream {}'
        classes['javax.microedition.media.protocol.ContentDescriptor']='public class ContentDescriptor {public ContentDescriptor(String s){}}'
        classes['javax.microedition.media.Control']='public interface Control {}'
        classes['javax.microedition.io.Connector']='''public final class Connector {
            public static Connection open(String name,int mode,boolean timeout)throws java.io.IOException{
                return app.biliberry.MediaStartTest.dial(name);
            }
        }'''
        classes['bbl21.bc.crypto.tls.BBClient']='''public class BBClient {
            private final java.io.InputStream in; private final java.io.OutputStream out;
            public BBClient(java.io.InputStream i,java.io.OutputStream o){in=i;out=o;}
            public java.io.InputStream getInputStream(){return in;}
            public java.io.OutputStream getOutputStream(){return out;}
        }'''
    if name in ('CoverTest','LiveCoverTest'):
        classes['net.rim.device.api.system.Bitmap']='''public class Bitmap {
            public static Bitmap createBitmapFromBytes(byte[] b,int offset,int count,int scale){
                try{
                    java.awt.image.BufferedImage image=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(b,offset,count));
                    boolean detail=image.getWidth()==288 && image.getHeight()==162;
                    boolean tile=image.getWidth()==128 && image.getHeight()==72;
                    if((!detail && !tile) || scale!=1)throw new AssertionError();
                    Bitmap result=new Bitmap();result.w=image.getWidth();result.h=image.getHeight();return result;
                }catch(java.io.IOException e){throw new IllegalArgumentException();}
            }
            private int w=128,h=72;
            public int getWidth(){return w;}
            public int getHeight(){return h;}
        }'''
        classes['app.biliberry.BiliBerry']='''final class BiliBerry {
            Account account;
            void invokeAndWait(Runnable r){r.run();}
            void invokeLater(Runnable r){r.run();}
        }'''
    if name=='CoverTest':
        classes['javax.microedition.io.Connector']='''public class Connector {
            public static int opens;
            public static final java.util.concurrent.CountDownLatch entered=new java.util.concurrent.CountDownLatch(1),
                resume=new java.util.concurrent.CountDownLatch(1), closed=new java.util.concurrent.CountDownLatch(1);
            public static Connection open(String name,int mode,boolean timeout)throws java.io.IOException{
                opens++;
                if(name.startsWith("socket://i2.hdslb.com:"))throw new java.io.IOException("backup fixture");
                if(!name.startsWith("socket://i1.hdslb.com:"))throw new AssertionError();
                entered.countDown();
                try{resume.await();}catch(InterruptedException e){throw new java.io.IOException("interrupted");}
                return new StreamConnection(){
                    public void close(){closed.countDown();}
                    public java.io.InputStream openInputStream(){throw new AssertionError();}
                    public java.io.OutputStream openOutputStream(){throw new AssertionError();}
                };
            }
        }'''
    files=[]
    for key,body in classes.items():
        path=folder/(key.replace('.','/')+'.java')
        path.parent.mkdir(exist_ok=True,parents=True)
        path.write_text('package '+key.rsplit('.',1)[0]+';\n'+body)
        files.append(path)
    call(home/'bin/javac','-encoding','UTF-8','-classpath',jar,'-d',folder,*files,root/'tests'/(name+'.java'))
    call(home/'bin/java','-Xverify:all','-cp',os.pathsep.join(map(str,[folder,jar])),'app.biliberry.'+name)
