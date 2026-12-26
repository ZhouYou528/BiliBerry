package app.biliberry;

import java.io.IOException;
import java.nio.file.*;
import javax.microedition.rms.RecordStore;

public final class BetaTest {
    static void ok(boolean pass){if(!pass)throw new AssertionError();}
    static void type(UpdateScreen page,String keys){
        for(char c:keys.toCharArray())ok(page.keyChar(c,0,0));
    }
    static void reject(String path,byte[] bytes){
        try{BetaAccess.open(path,bytes);throw new AssertionError();}
        catch(IOException expected){}
    }
    // Measure the colors handed to the renderer, after theme mapping.
    static final class CardColors extends net.rim.device.api.ui.Graphics {
        int bottom,top,fill,cards,labelsChecked;
        int[] fills=new int[3];
        static double linear(int c){
            double v=(c&255)/255.0;
            return v<=0.04045?v/12.92:Math.pow((v+0.055)/1.055,2.4);
        }
        static double light(int rgb){
            return 0.2126*linear(rgb>>16)+0.7152*linear(rgb>>8)+0.0722*linear(rgb);
        }
        public void fillRoundRect(int x,int y,int w,int h,int a,int b){
            super.fillRoundRect(x,y,w,h,a,b);
            if(x==20 && w==600){
                fills[cards++]=fill=color;top=y;bottom=y+h;
            }
        }
        public void drawText(String s,int x,int y,int style,int w){
            super.drawText(s,x,y,style,w);
            if(y<top || y>=bottom || s.length()==0)return;
            double fg=light(color),bg=light(fill);
            double ratio=(Math.max(fg,bg)+0.05)/(Math.min(fg,bg)+0.05);
            if(ratio<4.5)throw new AssertionError(s+" contrast "+ratio+" on #"+Integer.toHexString(fill));
            labelsChecked++;
        }
    }
    static void rows(UpdatePanel panel,int beta){
        for(int i=0;i<2;i++){
            CardColors g=new CardColors();
            panel.paint(g);ok(g.stableRows==1 && g.betaRows==beta);
            ok(g.cards==2+beta && g.labelsChecked>=3+beta*2);
            if(beta==1){
                int selected=panel.selected()==panel.beta?1:0;
                ok(g.fills[selected]!=g.fills[1-selected]);
                if(Pink.dark())ok(g.fills[selected]==Pink.tone(Pink.FOCUS));
            }
            Preferences.change(Preferences.THEME,1);
        }
    }
    static void cards(BiliBerry app,Ota stable,Ota test)throws Exception{
        UpdateScreen page=app.update=new UpdateScreen(app);
        UpdatePanel p=(UpdatePanel)page.field;
        int before=app.updateCalls;
        page.begin(null,null);rows(p,1);
        ok(p.loading==p.beta && app.requestedBeta && app.updateCalls==before+1);
        type(page,"S");
        ok(p.selected()==p.stable && BetaAccess.state()==BetaAccess.STABLE);
        page.show(test,null,null);
        ok(p.beta.info==test && p.loading==p.stable && !app.requestedBeta && app.updateCalls==before+2);
        page.show(stable,null,null);
        rows(p,1);ok(p.stable.info==stable && p.beta.info==test && p.loading==null);
        ok(p.touchEvent(new net.rim.device.api.ui.TouchEvent(90,265)) && p.selected()==p.beta);
        rows(p,1);
        ok(p.navigationMovement(0,-1,0,0) && p.selected()==p.stable);
        ok(!p.touchEvent(new net.rim.device.api.ui.TouchEvent(99,220)));
        type(page,"JK");ok(p.selected()==p.stable);
        type(page,"D");ok(app.requestedDownload==stable && !app.requestedBeta);
        rows(p,1);
        type(page,"B");ok(p.selected()==p.stable && p.loading==p.stable);
        page.show(stable,new OtaFiles(stable),null);
        type(page,"B");ok(p.selected()==p.beta && p.selected().files==null);
        p.navigationClick(0,0);ok(app.requestedDownload==test && app.requestedBeta);
        page.show(test,new OtaFiles(test),null);type(page,"S");
        ok(p.selected().files.plan==stable);
        type(page,"B");ok(p.selected().files.plan==test);
        rows(p,1);
        type(page,"R");page.show(null,null,"暂无内测包");page.show(stable,null,null);
        ok(p.beta.info==null && p.beta.error.equals("暂无内测包") && p.stable.info==stable);
        rows(p,1);
        type(page,"R");before=app.updateCalls;page.paused();
        ok(p.waiting==null && p.loading==null && before==app.updateCalls);
        app.currentOffer=test;
        page=app.update=new UpdateScreen(app);p=(UpdatePanel)page.field;
        page.begin(test,null);
        ok(p.beta.info==test && p.loading==p.stable && !app.requestedBeta);
        page.show(stable,null,null);ok(app.currentOffer==test);
        System.out.println("PASS / dual update cards, separate offers, focus during refresh, input, failed manifest, cancellation, download lock");
        System.out.println("PASS / light and dark OTA card text and action contrast, both channels and guest");
    }
    public static void main(String[] args)throws Exception{
        Path root=Paths.get(args[0]);
        FeedSocket.stableRoot=root.resolve("ota");
        FeedSocket.betaRoot=root.resolve("beta-ota").resolve(args[1]);
        String token=Files.readAllLines(Paths.get(args[2])).get(0);
        byte[] pointer=Files.readAllBytes(FeedSocket.betaRoot.resolve("beta.bin"));
        BiliBerry app=new BiliBerry();
        ok(BetaAccess.state()==0);
        new OtaJob(app,null,BetaAccess.state()==BetaAccess.BETA).run();
        ok(!app.otaInfo.beta && app.failure==null && app.otaInfo.notes.length()==0);
        Path note=FeedSocket.stableRoot.resolve(app.otaInfo.notePath());
        Files.write(note,("0.1.0\n较 0.0.9 过期内容\n").getBytes("UTF-8"));
        new OtaJob(app,null,false).run();
        ok(app.failure==null && app.otaInfo.notes.length()==0);
        String summary="较 1.0.0 新增全屏播放";
        Files.write(note,(args[1]+"\n"+summary+"\n").getBytes("UTF-8"));
        new OtaJob(app,null,false).run();
        ok(app.failure==null && summary.equals(app.otaInfo.notes));
        Ota stable=app.otaInfo;
        reject("beta.bin",pointer);
        try{BetaAccess.preview(pointer);throw new AssertionError();}catch(IOException expected){}
        new OtaJob(app,null,true).run();ok(app.failure!=null && app.otaInfo==null);
        UpdateScreen page=app.update=new UpdateScreen(app);
        page.show(stable,null,null);
        UpdatePanel guest=(UpdatePanel)page.field;rows(guest,0);
        net.rim.device.api.ui.Graphics g=new net.rim.device.api.ui.Graphics();
        guest.paint(g);ok(summary.equals(g.updateNote));
        System.out.println("PASS / public update notes, missing file, stale version, guest card");
        ok(guest.beta==null && !page.keyChar('B',0,0));
        String pin=Files.readAllLines(Paths.get(args[2]).resolveSibling("BiliBerry-PIN.txt")).get(0);
        ok(pin.matches("[A-Z]{8}"));
        javax.microedition.io.Connector.card=Files.readAllBytes(Paths.get(args[2]).resolveSibling("BiliBerry.pair"));
        type(page,"ADMIN"+(pin.startsWith("A")?"B":"A")+pin.substring(1)+"\r");
        long timeout=System.currentTimeMillis()+30000L;
        while(KeyboardTest.read(page,"pairing")!=null && System.currentTimeMillis()<timeout)Thread.sleep(10);
        ok(BetaAccess.state()==0 && app.updateCalls==0 && ((UpdatePanel)page.field).admin);
        type(page,pin.toLowerCase(java.util.Locale.ROOT)+"\r");
        while(app.updateCalls==0 && System.currentTimeMillis()<timeout)Thread.sleep(10);
        ok(!LogBook.text.contains(pin));
        ok(app.updateCalls==1 && BetaAccess.state()==2 && ((UpdatePanel)page.field).selected().info==null);
        ok(RecordStore.betaData.length==17 && RecordStore.loginKey==null);
        reject("latest.txt",pointer);
        reject("beta.bin",new byte[28]);
        pointer[22]^=1;reject("beta.bin",pointer);pointer[22]^=1;
        new OtaJob(app,stable,false).run();ok(app.failure!=null);
        FeedSocket.noBeta=true;new OtaJob(app,null,BetaAccess.state()==BetaAccess.BETA).run();
        ok(app.failure.contains("暂无内测包"));FeedSocket.noBeta=false;
        new OtaJob(app,null,BetaAccess.state()==BetaAccess.BETA).run();
        Ota test=app.otaInfo;
        ok(app.failure==null && test.beta && test.notes.equals("全屏播放测试") && test.version.equals(args[1]));
        ok(test.newer("0.9.9") && !test.newer(args[1]));
        FeedSocket.damage=true;new OtaJob(app,test,true).run();
        ok(app.failure!=null && app.downloaded==null && OtaFiles.accepted==0);
        FeedSocket.damage=false;new OtaJob(app,test,true).run();
        ok(app.failure==null && app.downloaded!=null && OtaFiles.accepted==test.size.length);
        cards(app,stable,test);
        page=app.update=new UpdateScreen(app);
        ok(((UpdatePanel)page.field).channel==BetaAccess.BETA);
        page.show(test,app.downloaded,null);
        type(page,"admins");ok(BetaAccess.state()==BetaAccess.STABLE && ((UpdatePanel)page.field).selected().files==null);
        reject("beta.bin",pointer);
        new OtaJob(app,test,true).run();ok(app.failure!=null);
        new OtaJob(app,null,BetaAccess.state()==BetaAccess.BETA).run();ok(!app.otaInfo.beta && app.failure==null);
        new OtaJob(app,null,true).run();
        ok(app.otaInfo.beta && app.failure==null && BetaAccess.state()==BetaAccess.STABLE);
        rows((UpdatePanel)page.field,1);
        type(page,"adminb");ok(BetaAccess.state()==2);
        type(page,"adminx");ok(BetaAccess.state()==0 && RecordStore.betaData==null);
        rows((UpdatePanel)page.field,0);ok(!app.requestedBeta && ((UpdatePanel)page.field).beta==null);
        ok(!LogBook.text.contains(token) && !LogBook.text.contains(token.replace("-","")));
        System.out.println("PASS / activation, persistent channels, stale offer, absent beta, damaged ciphertext, path binding, all "+test.size.length+" original files, logout");
    }
}
