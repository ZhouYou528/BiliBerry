"""Temporary desktop bindings for the 9900 keyboard and CHAPI. Never included in the COD."""
def bindings(classes,ui):
    from desktop import RMS
    classes['javax.microedition.media.protocol.DataSource']='public abstract class DataSource {protected DataSource(String locator){}}'
    classes['javax.microedition.rms.RecordStore']=RMS
    classes['javax.microedition.rms.RecordStoreException']='public class RecordStoreException extends Exception {}'
    classes['javax.microedition.rms.RecordStoreNotFoundException']='public class RecordStoreNotFoundException extends RecordStoreException {}'
    classes['javax.microedition.io.Connection']='public interface Connection {void close();}'
    classes['javax.microedition.io.file.FileConnection']='''public interface FileConnection extends javax.microedition.io.Connection {
        boolean exists();long fileSize();java.io.InputStream openInputStream();
    }'''
    classes['javax.microedition.io.Connector']='''public class Connector {
        public static final int READ=1;
        public static byte[] card;
        public static Connection open(String url,int mode){
            if(mode!=READ || !url.endsWith("/BiliBerry.pair"))throw new AssertionError();
            return new javax.microedition.io.file.FileConnection(){
                public boolean exists(){return card!=null;}
                public long fileSize(){return card.length;}
                public java.io.InputStream openInputStream(){return new java.io.ByteArrayInputStream(card);}
                public void close(){}
            };
        }
    }'''
    classes[ui+'Field']='''public class Field {
        public static final int USE_ALL_WIDTH=1,FOCUSABLE=2;
        public Field(){} public Field(int flags){}
        private int width=640,height=480;
        protected void layout(int w,int h){setExtent(w,Math.min(50,h));}
        public int getWidth(){return width;} public int getHeight(){return height;}
        protected void setExtent(int w,int h){width=w;height=h;} protected void invalidate(){}
        protected void updateLayout(){}
        private static Field focus;
        public void setFocus(){
            if(focus!=null)focus.onUnfocus();
            focus=this;onFocus(0);
        }
        public boolean isFocus(){return this==focus;}
        protected void onFocus(int direction){} protected void onUnfocus(){}
        protected boolean keyChar(char c,int flags,int time){return false;}
        protected boolean touchEvent(TouchEvent e){return false;}
        public void setFont(Font font){} public void setBackground(Object o){}
        public void setPadding(int... n){} public void setMargin(int... n){}
    }'''
    classes[ui+'FieldChangeListener']='public interface FieldChangeListener {void fieldChanged(Field f,int c);}'
    classes[ui+'component.LabelField']='''public class LabelField extends net.rim.device.api.ui.Field {
        public String text;
        public LabelField(Object value){text=String.valueOf(value);}
        public LabelField(Object value,int flags){text=String.valueOf(value);}
        public LabelField(String value,int flags){text=value;} public void setText(String v){text=v;}
    }'''
    classes[ui+'component.TextField']='''public class TextField extends net.rim.device.api.ui.Field {
        public static final int NO_LEARNING=1,NO_COMPLEX_INPUT=2,NO_NEWLINE=4;
    }'''
    classes[ui+'component.EditField']='''public class EditField extends TextField {
        public String value="";
        net.rim.device.api.ui.FieldChangeListener listener;
        public EditField(String label,String text,int limit,int flags){setFocus();}
        public void setChangeListener(net.rim.device.api.ui.FieldChangeListener l){listener=l;}
        public void setText(String s){value=s;if(listener!=null)listener.fieldChanged(this,0);}
        public String getText(){return value;}
    }'''
    classes[ui+'decor.BackgroundFactory']='public class BackgroundFactory {public static Object createSolidBackground(int color){return null;}}'
    classes['net.rim.device.api.system.Display']='public class Display { public static int getWidth(){return 640;} public static int getHeight(){return 480;}}'
    classes['net.rim.device.api.system.Bitmap']='''public class Bitmap {
        public static final int FILTER_BILINEAR=1;
        private final int[] pixels;
        private final int width,height;
        public static int loads;
        public static boolean missing;
        public static Bitmap getBitmapResource(String name){
            loads++;
            if(missing)return null;
            try(java.io.InputStream in=Bitmap.class.getResourceAsStream("/"+name)){
                java.awt.image.BufferedImage img=javax.imageio.ImageIO.read(in);
                Bitmap b=new Bitmap(img.getWidth(),img.getHeight());
                img.getRGB(0,0,b.width,b.height,b.pixels,0,b.width);
                return b;
            }catch(java.io.IOException e){throw new AssertionError(e);}
        }
        public int getWidth(){return width;} public int getHeight(){return height;}
        public int pixel(int x,int y){return pixels[y*width+x]&0xFFFFFF;}
        public Bitmap(int w,int h){width=w;height=h;pixels=new int[w*h];} public void scaleInto(Bitmap b,int f){}
    }'''
    content='javax.microedition.content.'
    classes[content+'ContentHandler']='''public interface ContentHandler {
        String ACTION_INSTALL="install",ACTION_OPEN="open";
        boolean hasAction(String s);boolean hasSuffix(String s);boolean hasType(String s);
        int getActionCount();String getID();
    }'''
    classes[content+'ContentHandlerException']='''public class ContentHandlerException extends java.io.IOException {
        public static final int NO_REGISTERED_HANDLER=1,TYPE_UNKNOWN=2,AMBIGUOUS=3,CAPACITY_EXCEEDED=4;
        private int code;
        public ContentHandlerException(String s,int c){super(s);code=c;}
        public int getErrorCode(){return code;}
    }'''
    classes[content+'Invocation']='''public class Invocation {
        String url,type,id,action;boolean response=true;
        public Invocation(String url,String type){this.url=url;this.type=type;}
        public Invocation(String url,String type,String id){this(url,type);this.id=id;}
        public void setAction(String action){this.action=action;}
        public void setID(String id){this.id=id;}
        public void setResponseRequired(boolean response){this.response=response;}
    }'''
    classes[content+'Registry']='''public class Registry implements ContentHandler {
        public static int calls;public static String mode="install";
        public static Registry getRegistry(String application){
            if(!"app.biliberry.BiliBerry".equals(application))throw new IllegalArgumentException();
            return new Registry();
        }
        public ContentHandler[] forType(String type){return hasType(type)?new ContentHandler[]{this}:new ContentHandler[0];}
        public ContentHandler[] forSuffix(String suffix){return hasSuffix(suffix)?new ContentHandler[]{this}:new ContentHandler[0];}
        public boolean hasType(String s){return !mode.equals("none") && !mode.equals("suffix") && "text/vnd.sun.j2me.app-descriptor".equals(s);}
        public boolean hasSuffix(String s){return mode.equals("suffix") && ".jad".equals(s);}
        public String getID(){return "test.jad.handler";}
        public boolean hasAction(String s){return s.equals(mode.equals("suffix")?"install":mode);}
        public int getActionCount(){return mode.equals("default")?0:1;}
        public boolean invoke(Invocation req)throws java.io.IOException{
            calls++;
            if(req.response || !req.url.equals("file:///SDCard/BiliBerry-0.6.3/BiliBerry.jad"))throw new AssertionError();
            if(req.id!=null && !getID().equals(req.id))throw new AssertionError("action used as ID");
            if(mode.equals("denied"))throw new SecurityException();
            if(mode.equals("busy"))throw new ContentHandlerException("busy",4);
            if(mode.equals("io"))throw new java.io.IOException();
            if((req.id==null && !hasType(req.type)) || (req.action!=null && !hasAction(req.action)))
                throw new ContentHandlerException("missing",1);
            if(mode.equals("suffix") && !getID().equals(req.id))throw new AssertionError();
            return mode.equals("open");
        }
    }'''
