package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.ui.container.MainScreen;

/** Real player menu, app and detail routing. PlaybackTest separately drives the MMAPI worker. */
final class PlayerFlowTest {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static VideoInfo video(String id)throws Exception{
        String first=VideoInfo.ID;
        return VideoInfo.parse("{\"code\":0,\"data\":{\"bvid\":\""+id+"\",\"title\":\"一天的旅行，从城市到海边\","+
            "\"pages\":[{\"cid\":1,\"part\":\"出发\",\"duration\":20},{\"cid\":2,\"part\":\"抵达\",\"duration\":30}],"+
            "\"ugc_season\":{\"sections\":[{\"episodes\":[{\"bvid\":\""+first+"\",\"title\":\"上集\"},"+
            "{\"bvid\":\"BV1234567890\",\"title\":\"下集\"}]}]}}}",id);
    }
    static void paint(PlayerMenu m,Graphics g)throws Exception{
        java.lang.reflect.Method paint=m.field.getClass().getDeclaredMethod("paint",Graphics.class);
        paint.setAccessible(true);paint.invoke(m.field,g);
    }
    public static void main(String[] args)throws Exception{
        BiliBerry app=BootTest.boot();
        VideoInfo first=video(VideoInfo.ID);
        NetScreen n=new NetScreen(app,first.id,"","");
        app.pushScreen(n);ProgressPanel p=(ProgressPanel)n.field;p.info=first;
        p.touchEvent(new TouchEvent(56,399));ok(p.picking && p.rows()==2);p.paint(new Graphics());
        n.onClose();ok(!p.picking);
        n.play();Playback view=(Playback)app.getActiveScreen();
        app.playerSettings();PlayerMenu m=(PlayerMenu)app.getActiveScreen();
        ok(m.keyDown(4096,0) && m.keyRepeat(4097,0) && view.volumeKeys==2);
        ok(!m.keyDown('j',0) && !m.keyRepeat('l',0));
        PlayerMenu settings=new PlayerMenu(app,new PlayerPrefs());
        ok(!settings.keyDown(4096,0) && !settings.keyRepeat(4097,0));
        paint(m,new Graphics());
        m.keyChar('v',0,0);ok(app.getActiveScreen()==m);
        m.keyChar('k',0,0);m.keyChar('\r',0,0);
        ok((Integer)KeyboardTest.read(m.field,"page")==0);m.onClose();
        m.keyChar('j',0,0);ok((Integer)KeyboardTest.read(m.field,"focus")==0);
        java.lang.reflect.Method touch=m.field.getClass().getDeclaredMethod("touchEvent",TouchEvent.class);
        touch.setAccessible(true);
        for(int x:new int[]{40,320,604}){
            touch.invoke(m.field,new TouchEvent(x,384));
            ok((Integer)KeyboardTest.read(m.field,"page")==0);m.onClose();
        }
        m.keyChar('d',0,0);paint(m,new Graphics());m.onClose();
        m.keyChar('h',0,0);paint(m,new Graphics());m.onClose();
        m.keyChar('e',0,0);paint(m,new Graphics());m.keyChar('j',0,0);m.keyChar('\r',0,0);
        ok(view.requestedPart==1 && app.getActiveScreen()==view);
        app.finished(view,"STOP","");
        view=(Playback)app.getActiveScreen();ok(view.movie().index==1);
        ok(!app.playerPrefs.autoplay());app.playerPrefs.toggleAuto();
        app.finished(view,"END","");
        ok(app.getActiveScreen()==n && Inquiry.last.id.equals("BV1234567890"));
        n.update(Inquiry.last,3,video(Inquiry.last.id),null,0);app.process();
        view=(Playback)app.getActiveScreen();ok(view.movie().index==0 && view.movie().id.equals("BV1234567890"));
        app.finished(view,"END","");
        view=(Playback)app.getActiveScreen();ok(view.movie().index==1);
        app.finished(view,"END","");
        ok(app.getActiveScreen() instanceof Home && FeedTask.last.page.mode==Catalog.RELATED);
        app.popScreen(app.getActiveScreen());
        n.play();view=(Playback)app.getActiveScreen();app.finished(view,"ERR","fixture");
        ok(app.getActiveScreen()==n);
        n.play();view=(Playback)app.getActiveScreen();app.background=true;app.finished(view,"END","");
        ok(app.getActiveScreen()==n);app.background=false;
        n.play();view=(Playback)app.getActiveScreen();view.cancel();app.finished(view,"END","");
        ok(app.getActiveScreen()==n);
        System.out.println("PASS / player actions, P2 selection, next episode, fresh details, next part, end recommendations, no advance on failure/background/Back");
    }
}
final class Playback extends MainScreen {
    void adopt(MediaConnection c,RemoteSource s){throw new AssertionError("unexpected warm stream");}
    int volumeKeys;
    boolean volumeKey(int code){if(code!=4096 && code!=4097)return false;volumeKeys++;return true;}
    int requestedPart=-1,openPage=1;
    String requestedEpisode="";
    boolean stopped;
    final VideoInfo video;
    Playback(BiliBerry app,int mode,boolean nativeWindow,VideoInfo online,int resume){super(0);video=online;}
    void begin(){}void cancel(){stopped=true;}
    void menuVisible(boolean open){}void foreground(){}boolean backgroundAudio(){return false;}
    boolean naturalEnd(){return !stopped;}
    VideoInfo movie(){return video;}
    boolean listening(){return false;}boolean commenting(){return false;}boolean infoVisible(){return false;}
    String subtitleState(){return "关闭";}
    void option(char k){}
    void changeVideo(boolean album,int i){
        if(album)requestedEpisode=video.album.ids[i];else requestedPart=i;
        cancel();
    }
}
final class Inquiry {
    static final int LOCAL_PASS=4;
    String probes="",probeFailure="",links="";
    static Inquiry last;
    final String id;
    Inquiry(NetScreen screen,boolean local,String video,String cid){id=video;}
    void begin(){last=this;}
    void cancel(){}void stopText(){}void prepareText(int pos){}
}
