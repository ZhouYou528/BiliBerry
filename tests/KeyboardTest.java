package app.biliberry;

import javax.microedition.content.*;
import net.rim.device.api.ui.component.*;
import java.io.*;

public final class KeyboardTest {
    private static int checks;
    static void ok(boolean value){if(!value)throw new AssertionError("keyboard "+checks);checks++;}
    static Object read(Object owner,String field)throws Exception{
        java.lang.reflect.Field f=owner.getClass().getDeclaredField(field);
        f.setAccessible(true);return f.get(owner);
    }
    static void press(Home h,String text){
        for(char c:text.toCharArray())ok(h.keyChar(c,0,0));
    }
    static void list(BiliBerry app)throws Exception{
        Home h=app.home;h.start();
        StringBuilder data=new StringBuilder("{\"list\":[");
        for(int i=0;i<6;i++){
            if(i!=0)data.append(',');
            data.append('{').append(AccountTest.video.replace(VideoInfo.ID,"BV123456789"+i)).append('}');
        }
        app.job.complete(data+"]}");
        ok(h.catalog().count==6);
        press(h,"jjJjK\r");ok("BV1234567893".equals(app.opened));
        press(h,"KKKk\r");ok("BV1234567890".equals(app.opened));
        press(h,"Q");ok((Boolean)read(h.field,"moreKeys"));
        h.onClose();ok(!(Boolean)read(h.field,"moreKeys"));
        press(h,"MjJJjjK\r");ok(app.update!=null);app.update.onClose();
        press(h,"s");ok("search".equals(app.opened));
        Home comments=new Home(app,"42");comments.start();
        app.job.complete("{\"replies\":[{\"content\":{\"message\":\"Short\"}},{\"content\":{\"message\":\""+
            new String(new char[850]).replace('\0','文')+"\"}}]}");
        press(comments,"j\rJ");ok((Integer)read(comments.field,"lineTop")==1);
        press(comments," k");ok((Integer)read(comments.field,"lineTop")==9);
        comments.onClose();ok(!(Boolean)read(comments.field,"reading"));
    }
    static void entry(BiliBerry app)throws Exception{
        VideoEntry s=new VideoEntry(app,true,null);
        EditField input=(EditField)read(s,"input");
        ok(!s.keyChar('j',0,0) && !s.keyChar('K',0,0));
        input.setText("BlackBerry");s.keyChar('\r',0,0);ok(app.opened.equals("BlackBerry"));
        s=new VideoEntry(app,true,null);input=(EditField)read(s,"input");
        input.setText("Bl");ok(s.onMenu(0));ok(!input.isFocus());
        s.onClose();ok(input.isFocus());
        input.setText("");s.keyChar('\r',0,0);ok(!input.isFocus());
        s.keyChar('J',0,0);ok((Integer)read(s.field,"selected")==1);
        s.keyChar('k',0,0);ok((Integer)read(s.field,"selected")==0);
        s.keyChar('\r',0,0);ok(app.opened.equals("BlackBerry"));
    }
    static void parts(BiliBerry app)throws Exception{
        NetScreen n=new NetScreen(app,VideoInfo.ID,"","");
        ProgressPanel view=(ProgressPanel)n.field;
        StringBuilder pages=new StringBuilder();
        for(int i=0;i<12;i++){
            if(i>0)pages.append(',');
            pages.append("{\"cid\":"+(101+i)+",\"duration\":120}");
        }
        view.info=VideoInfo.parse("{\"code\":0,\"data\":{"+AccountTest.video+",\"aid\":34,\"pages\":["+pages+"]}}",VideoInfo.ID);
        for(char c:"d jJK\r".toCharArray())ok(n.keyChar(c,0,0));
        ok(!view.picking && view.info.index==8);
        n.keyChar('\r',0,0);ok("109".equals(app.opened));
        n.keyChar('C',0,0);ok("34".equals(app.opened));
        n.keyChar('d',0,0);n.keyChar('P',0,0);n.onClose();ok(!view.picking && view.info.index==8);
    }
    static void waitFor(UpdatePanel panel)throws Exception{
        for(int i=0;i<200 && panel.checking;i++)Thread.sleep(10);
        ok(!panel.checking);
    }
    static void ota(BiliBerry app)throws Exception{
        String file="file:///SDCard/BiliBerry-0.6.3/BiliBerry.jad";
        JadInstaller j;
        for(String mode:new String[]{"install","open","suffix","default","none","denied","busy","io"}){
            Registry.mode=mode;Registry.calls=0;
            j=new JadInstaller(app.getClass().getName());
            ok(j.inspect().contains("JAD") && Registry.calls==0);
            try{
                boolean exit=j.launch(file);
                ok(exit==mode.equals("open"));
                ok(Registry.calls==(mode.equals("install")?1:mode.equals("default")?3:2));
            }catch(SecurityException bad){ok(mode.equals("denied") && Registry.calls==1);}
            catch(ContentHandlerException bad){
                ok(mode.equals("none")?bad.getErrorCode()==1 && Registry.calls==2:
                    mode.equals("busy") && bad.getErrorCode()==4 && Registry.calls==1);
            }catch(IOException bad){ok(mode.equals("io") && Registry.calls==1);}
        }
        Registry.mode="open";Registry.calls=0;
        press(app.home,"U");UpdateScreen u=app.update;
        UpdatePanel p=(UpdatePanel)u.field;
        u.keyChar('I',0,0);ok(!p.checking && Registry.calls==0);
        u.keyChar('t',0,0);waitFor(p);ok(p.message.contains("打开") && Registry.calls==0);
        u.show(null,new OtaFiles(),null);p.files.invalid=true;
        u.keyChar('I',0,0);waitFor(p);ok(!p.queued && Registry.calls==0);
        ok(p.files==null);u.show(null,new OtaFiles(),null);
        u.keyChar('I',0,0);u.keyChar('i',0,0);waitFor(p);
        ok(p.exit && p.queued && Registry.calls==2);
        u.keyChar('i',0,0);ok(Registry.calls==2);
        u.keyChar('x',0,0);ok(app.quit);
    }
    public static void main(String[] args)throws Exception{
        BiliBerry app=new BiliBerry();
        list(app);entry(app);parts(app);ota(app);
        System.out.println("PASS / "+checks+" keyboard and JAD handoff checks");
    }
}
final class OtaFiles {
    boolean invalid;
    String label="";
    String verifiedJad()throws IOException{
        if(invalid)throw new IOException();
        return "file:///SDCard/BiliBerry-0.6.3/BiliBerry.jad";
    }
}
