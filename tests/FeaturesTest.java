package app.biliberry;
import java.io.*;
import javax.microedition.rms.RecordStore;
import net.rim.device.api.ui.Graphics;
import net.rim.device.api.ui.TouchEvent;

final class FeaturesTest {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static void dm(ByteArrayOutputStream b,int sec,int mode,char c){
        b.write(10);b.write(8);b.write(16);b.write(128+sec*1000%128);b.write(sec*1000/128);
        b.write(24);b.write(mode);b.write(58);b.write(1);b.write(c);
    }
    static Catalog sample()throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        dm(b,2,4,'a');dm(b,5,5,'b');dm(b,7,1,'b');dm(b,10,1,'c');dm(b,13,1,'d');
        Catalog c=Danmaku.playerPage(PlayerFlowTest.video(VideoInfo.ID),1);
        Danmaku.read(new ByteArrayInputStream(b.toByteArray()),c);
        return c;
    }
    static void oldSettings()throws Exception{
        String buttons="dpcisvfba";
        for(int left=0;left<buttons.length();left++)for(int right=0;right<buttons.length();right++){
            if(left==right)continue;
            ByteArrayOutputStream b=new ByteArrayOutputStream();
            DataOutputStream out=new DataOutputStream(b);
            out.write(1);
            out.write(new byte[]{1,2,0,1,0,0,1,0,0,3,(byte)left,(byte)right,2,1,0,3});
            out.writeUTF("jlfdpcisavbeh");out.writeUTF("测试");out.flush();
            RecordStore.options=b.toByteArray();Preferences.load();
            ok(Preferences.get(Preferences.THEME)==1 && Preferences.blocked("测试"));
            ok(Preferences.first()==Catalog.RECOMMEND && Preferences.tab(0)==Catalog.HOT);
            ok(Preferences.key('a')=='V' && Preferences.action('a')==0 && Preferences.key('h')=='H');
            char l=Preferences.button(Preferences.LEFT),r=Preferences.button(Preferences.RIGHT);
            ok(l!=r && l!='v' && r!='v');
            ok(l==(left==5?(right==0?'p':'d'):buttons.charAt(left)));
            ok(r==(right==5?(left==1?'d':'p'):buttons.charAt(right)));
            ok(Preferences.save());Preferences.load();
            ok(Preferences.key('a')=='V' && Preferences.button(Preferences.LEFT)==l && Preferences.button(Preferences.RIGHT)==r);
        }
        System.out.println("PASS / 72 legacy button pairs, custom keys and settings round trip");
    }
    public static void main(String[] a)throws Exception{
        BiliBerry app=BootTest.boot();Home h=(Home)app.getActiveScreen();
        ok(h.keyChar('Z',0,0));
        SettingsScreen s=(SettingsScreen)app.getActiveScreen();
        ok(s.keyChar('L',0,0));s.list.navigationMovement(0,1,0,0);s.list.navigationClick(0,0);
        ok(h.layout().style()==1 && new FeedLayout().style()==1);
        s.keyChar('L',0,0);s.keyChar('j',0,0);s.onClose();
        ok(h.layout().style()==1 && app.getActiveScreen()==s);
        s.keyChar('T',0,0);PlayerMenu style=(PlayerMenu)app.getActiveScreen();
        style.keyChar('N',0,0);style.onClose();
        ok(app.getActiveScreen()==s && new PlayerPrefs().alpha()==204);
        ok(s.list.touchEvent(new TouchEvent(54,204)) && app.getActiveScreen() instanceof PlayerMenu);
        ((PlayerMenu)app.getActiveScreen()).onClose();
        ok(s.list.touchEvent(new TouchEvent(54,414)) && (Integer)KeyboardTest.read(s.list,"page")==8);
        s.onClose();s.keyChar('D',0,0);
        ok((Integer)KeyboardTest.read(s.list,"page")==4);
        s.onClose();s.onClose();
        ok(app.getActiveScreen()==h);
        KeyboardTest.press(h,"MZ");
        s=(SettingsScreen)app.getActiveScreen();
        ok(s.list.touchEvent(new TouchEvent(54,161)));
        ok(s.list.touchEvent(new TouchEvent(120,100)) && h.layout().style()==0);
        System.out.println("PASS / settings shortcuts, touch, trackpad, layout apply and cancel, style return and last row");
        s.keyChar('A',0,0);s.keyChar('n',0,0);s.keyChar('j',0,0);s.keyChar('n',0,0);
        ok(Pink.tone(Pink.BASE)!=Pink.BASE && !UiText.t("设置").equals("设置"));
        ok(UiText.t("音量 70%").equals("音量 70%") && UiText.t("播放器不支持音量调节").equals("播放器不支援音量調節"));
        s.keyChar('n',0,0);ok(UiText.t("设置").equals("Settings"));
        ok(UiText.t("音量 70%").equals("Volume 70%") && UiText.t("播放器不支持音量调节").equals("Volume unavailable"));
        s.list.paint(new Graphics());s.onClose();s.keyChar('h',0,0);s.keyChar('\r',0,0);
        s.keyChar('m',0,0);ok(Preferences.key('j')=='J');
        s.keyChar('L',0,0);ok(Preferences.action('l')=='j' && Preferences.action('j')=='l');
        s.onClose();s.keyChar('B',0,0);s.keyChar('\r',0,0);
        ok(Preferences.button(10)=='p' && Preferences.button(11)=='d');
        s.onClose();s.onClose();ok(app.getActiveScreen()==h);
        Preferences.change(Preferences.TAB+1,-1);
        ok(Preferences.tab(0)==Catalog.DYNAMIC && Preferences.tab(1)==Catalog.RECOMMEND);
        Preferences.change(Preferences.TAB+1,-1);
        ok(Preferences.tab(1)==Catalog.HOT && Preferences.tab(2)==Catalog.FOLDERS && Preferences.tab(3)==-1);
        Preferences.change(Preferences.START,1);ok(Preferences.first()==Catalog.DYNAMIC);
        ok(Preferences.setWords("C；测试，Test") && !Preferences.setWords(new String(new char[201])));
        ok(Preferences.save());Preferences.reset();Preferences.load();
        ok(Preferences.blocked("test") && Preferences.blocked("测试") && Preferences.key('l')=='J');
        ok(Preferences.get(Preferences.LANG)==2 && Preferences.tab(1)==Catalog.HOT);
        oldSettings();
        RecordStore.options[0]=9;Preferences.load();ok(Preferences.get(Preferences.LANG)==0 && Preferences.words.length()==0);
        System.out.println("PASS / settings UI, language, theme, home tabs, hidden slots, key swaps, independent buttons and RMS fallback");
        Catalog f=new Catalog(Catalog.FILTERS,"",1);
        f.parse("{\"code\":0,\"data\":{\"rule\":[{\"type\":1,\"filter\":\"a\"},{\"filter\":\"D\",\"type\":0},{\"type\":2,\"filter\":\"b\"}]}}");
        ok(f.filters.seen && f.filters.result().length==1);
        try{new Catalog(Catalog.FILTERS,"",1).parse("{\"code\":0,\"data\":{\"rule\":null}}");throw new AssertionError();}catch(IOException wanted){}
        Preferences.change(Preferences.DENSITY,1);
        ok(sample().items.length==180 && sample().count==5);
        Preferences.importCloud(f.filters.result());Preferences.setWords("C");
        Preferences.change(Preferences.MERGE,1);
        Catalog c=sample();ok(c.count==2 && c.items[0].dmMode==4 && c.items[1].dmMode==5);
        Preferences.change(Preferences.FIXED,1);ok(sample().count==1 && sample().items[0].dmMode==1);
        Preferences.change(Preferences.FIXED,1);ok(sample().count==2);
        Preferences.change(Preferences.FIXED,1);ok(sample().count==2 && sample().items[0].dmMode==1);
        Preferences.load();ok(Preferences.rules()==0);Preferences.change(Preferences.DENSITY,-1);
        ok(sample().items.length==60);
        System.out.println("PASS / density, fixed and scrolling messages, duplicate suppression, literal filters, malformed rules and no persisted cloud data");
        long now=System.currentTimeMillis();Breaks.reset();
        Preferences.change(Preferences.REST,1);ok(Breaks.advance(899999,now)==0 && Breaks.advance(1,now)==1);
        Preferences.change(Preferences.REST,-1);Preferences.change(Preferences.YOUTH,1);
        ok(Breaks.advance(1150000,now)==0);Breaks.load();ok(Breaks.advance(50000,now)==2);
        ok(Breaks.blockedAt(now+299999) && !Breaks.blockedAt(now+300000));
        Breaks.reset();ok(!Breaks.blocked());
        System.out.println("PASS / optional pause, youth break, persisted viewing time, recovery");
    }
}
