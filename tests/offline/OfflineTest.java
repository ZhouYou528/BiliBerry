package app.biliberry;
import java.io.*;
import java.util.Arrays;
import java.nio.file.*;
import javax.microedition.io.Connector;
import javax.microedition.rms.RecordStore;
import net.rim.device.api.ui.Graphics;

/** Synthetic network reads, real temporary files and the production queue. */
final class MediaConnection {
    static byte[] bytes=new byte[65432];
    static volatile int start=-1,stop;
    static volatile String tag="\"stable\"";
    static volatile boolean hang;
    boolean cancelled;
    String expected;
    MediaConnection(VideoInfo v,Playback p){if(p!=null || v.localPath!=null)throw new AssertionError();}
    int resolve(){return bytes.length;}
    String validator(){return tag;}
    void expect(String value){expected=value;}
    void cancel(){cancelled=true;}
    void reading(boolean b){}
    void release(){}
    boolean stoppedByUser(){return cancelled;}
    InputStream open(int offset)throws IOException{
        start=offset;
        if(offset>0 && !tag.equals(expected))throw new IOException("MP4 CHANGED");
        return new ByteArrayInputStream(bytes,offset,bytes.length-offset){
            public int read(byte[] b,int at,int n){
                while(hang && !cancelled)try{Thread.sleep(2);}catch(InterruptedException e){throw new AssertionError();}
                if(cancelled || stop>0 && pos>=stop)return -1;
                return super.read(b,at,n);
            }
        };
    }
}

final class OfflineTest {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static void waitFor(java.util.function.BooleanSupplier done)throws Exception{
        for(int i=0;i<1500;i++){if(done.getAsBoolean())return;Thread.sleep(3);}
        throw new AssertionError("worker timeout");
    }
    static void idle(Downloads f)throws Exception{
        waitFor(()-> f.ready && f.current==null && (f.count==0 || !f.items[0].queued));
    }
    static VideoInfo movie(boolean allowed)throws Exception{
        return VideoInfo.parse("{\"code\":0,\"data\":{\"bvid\":\""+VideoInfo.ID+"\",\"title\":\"test\",\"pages\":[{\"cid\":23,\"duration\":100},{\"cid\":24,\"duration\":15}],\"rights\":{\"download\":"+(allowed?1:0)+"}}}",VideoInfo.ID).select(1);
    }
    static void remove(Downloads f)throws Exception{
        ok(f.delete(f.items[0]));idle(f);ok(f.count==0);
    }
    static void device(BiliBerry app,VideoInfo v)throws Exception{
        Connector.noCard=true;MediaConnection.tag="\"device\"";MediaConnection.stop=1;
        app.downloads(v);
        DownloadScreen view=(DownloadScreen)app.getActiveScreen();
        Downloads phone=app.files;idle(phone);
        ok(phone.destination==1 && phone.free==(5L<<30) && phone.total==(8L<<30));
        final StringBuffer captured=new StringBuffer();
        view.list.paint(new Graphics(){
            public void drawText(String s,int x,int y,int flags,int w){captured.append(s).append('|');}
        });
        String header=captured.toString();
        ok(header.contains("机身存储") && header.contains("可用 5.0 GiB") && header.contains("总容量 8.0 GiB"));
        ok(header.contains("下载上限 1 GiB") && !header.contains("SD 卡"));
        view.list.press('\r');idle(phone);
        Download d=phone.items[0];
        ok(d.root==1 && d.bytes==16384 && Files.exists(Connector.phone.resolve(d.name(false))));
        view.onClose();Connector.noCard=false;MediaConnection.stop=0;
        Downloads reloaded=new Downloads(app);reloaded.show(null);idle(reloaded);
        ok(reloaded.destination==0 && reloaded.items[0].root==1);
        d=reloaded.items[0];Connector.left=0;reloaded.toggle(d);idle(reloaded);
        ok(MediaConnection.start==16384 && d.complete && d.video().localPath.startsWith("file:///store/home/user/BiliBerry/"));
        ok(Arrays.equals(Files.readAllBytes(Connector.phone.resolve(d.name(true))),MediaConnection.bytes));
        Path shadow=Connector.dir.resolve(d.name(true));
        Files.write(shadow,new byte[]{5});remove(reloaded);
        ok(Files.exists(shadow) && !Files.exists(Connector.phone.resolve(d.name(true))));
        System.out.println("PASS / no SD, actual device storage vs quota labels, new card after restart, resume and delete only on device");

        Connector.left=2L<<30;reloaded.add(v);idle(reloaded);d=reloaded.items[0];
        ok(d.root==0 && d.complete);
        byte[] old=RecordStore.downloads;
        ok(old[0]==2 && old[1]==1 && old[2]==0);
        byte[] legacy=new byte[old.length-1];legacy[0]=legacy[1]=1;
        System.arraycopy(old,3,legacy,2,old.length-3);RecordStore.downloads=legacy;
        Connector.noCard=true;
        Downloads upgraded=new Downloads(app);upgraded.show(null);idle(upgraded);
        Download card=upgraded.items[0];ok(upgraded.destination==1 && card.root==0 && card.unavailable);
        ok(!upgraded.delete(card) && !card.complete && Files.exists(Connector.dir.resolve(card.name(true))));
        Connector.noCard=false;upgraded.show(null);idle(upgraded);
        ok(!card.unavailable && card.complete && card.video().localPath.startsWith("file:///SDCard/"));
        remove(upgraded);
        System.out.println("PASS / 1.7.0 SD index, absent card is never reassigned, reinsert + refresh");

        Connector.left=-1;Connector.denyPhone=true;upgraded.show(null);idle(upgraded);
        ok(upgraded.destination==2);upgraded.add(v);idle(upgraded);
        ok(upgraded.items[0].complete && Files.exists(Connector.docs.resolve(upgraded.items[0].name(true))));
        remove(upgraded);Connector.blocked=true;upgraded.show(null);
        waitFor(()->Connector.denied==3);ok(!upgraded.ready && upgraded.add(v).indexOf("等待")>=0);
        Connector.blocked=false;Connector.denyPhone=false;upgraded.show(null);idle(upgraded);
        ok(upgraded.destination==1);
        Preferences.change(Preferences.LIMIT,1);Preferences.change(Preferences.LIMIT,1);
        ok(Preferences.quota()==Long.MAX_VALUE && Preferences.save());
        Preferences.load();ok(Preferences.value(Preferences.LIMIT).equals("不限"));
        Connector.internalLeft=8388608L;upgraded.add(v);idle(upgraded);
        ok(upgraded.items[0].error.contains("空间") && upgraded.items[0].bytes==0);
        remove(upgraded);
        System.out.println("PASS / unavailable volume, alternate device folder, permissions retry, no quota still respects free space");
    }
    public static void main(String[] args)throws Exception{
        for(int i=0;i<MediaConnection.bytes.length;i++)MediaConnection.bytes[i]=(byte)(i*27);
        VideoInfo v=movie(true);
        ok(v.downloadable && v.cid.equals("24") && !movie(false).downloadable);
        BiliBerry app=BootTest.boot();
        app.downloads(v);DownloadScreen view=(DownloadScreen)app.getActiveScreen();
        Downloads f=app.files;idle(f);
        ok(!f.add(movie(false)).startsWith("已") && f.count==0);
        MediaConnection.stop=16000;view.list.press('\r');idle(f);
        Download first=f.items[0];ok(first.bytes==16384 && !first.complete && first.owned);
        view.list.paint(new Graphics());view.onClose();
        Downloads restored=new Downloads(app);restored.show(null);idle(restored);
        Download d=restored.items[0];ok(d.bytes==16384 && !d.queued && !d.complete);
        ok(restored.add(v).equals("已在离线列表"));
        MediaConnection.stop=0;restored.toggle(d);idle(restored);
        ok(d.complete && MediaConnection.start==16384 && d.video().localPath.equals(d.path(true)));
        ok(Arrays.equals(Files.readAllBytes(Connector.dir.resolve(d.name(true))),MediaConnection.bytes));
        remove(restored);
        System.out.println("PASS / rights, selected part, interruption, restart without auto-download, Range, identical file, deletion");
        Connector.left=8388608;restored.add(v);idle(restored);
        d=restored.items[0];ok(d.error.indexOf("空间")>=0 && d.bytes==0);
        Connector.left=1L<<30;
        MediaConnection.tag="";MediaConnection.stop=1;
        restored.toggle(d);idle(restored);ok(d.bytes==16384);
        MediaConnection.bytes[0]++;MediaConnection.stop=0;restored.toggle(d);idle(restored);
        ok(!d.complete && d.bytes==16384 && MediaConnection.start==0 && d.error.indexOf("变化")>=0);
        MediaConnection.bytes[0]--;restored.toggle(d);idle(restored);ok(d.complete);
        remove(restored);
        MediaConnection.hang=true;MediaConnection.start=-1;restored.add(v);
        waitFor(()->MediaConnection.start==0);
        restored.priority(true);waitFor(()->restored.current==null);
        d=restored.items[0];ok(d.queued && !d.complete && d.bytes==0);
        MediaConnection.hang=false;restored.priority(false);idle(restored);ok(d.complete);
        remove(restored);
        restored.priority(true);restored.add(v);d=restored.items[0];
        Path other=Connector.dir.resolve(d.name(false));Files.write(other,new byte[]{9});
        restored.priority(false);idle(restored);ok(!d.complete && !d.owned);
        remove(restored);ok(Files.readAllBytes(other)[0]==9);
        System.out.println("PASS / space reserve, prefix change rejection, foreground priority, resume and unrelated file preservation");
        device(BootTest.boot(),v);
    }
}
