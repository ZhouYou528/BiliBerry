package app.biliberry;
import java.io.IOException;

/** A QR request is single-use. Cancel interrupts both the poll delay and socket. */
final class LoginWorker implements Runnable {
    private static int running;
    private final LoginScreen screen;
    private volatile boolean stopped;
    private FeedSocket active;
    private String stage="QR";
    private long deadline;
    LoginWorker(LoginScreen screen){this.screen=screen;}
    private static synchronized boolean reserve(){
        if(running>=2)return false;
        running++;return true;
    }
    private static synchronized void release(){running--;}
    synchronized void cancel(){
        stopped=true;notifyAll();
        if(active!=null)active.cancel();
    }
    private void check()throws IOException{
        if(stopped)throw new IOException("cancelled");
    }
    private AuthData request(String host,String path,String session)throws IOException{
        FeedSocket wire=new FeedSocket(host,false);
        synchronized(this){check();active=wire;}
        try{
            wire.start();
            AuthData result=wire.login(path,session);
            check();return result;
        }catch(IOException e){
            if(wire.timeout)throw new IOException("TIMEOUT");
            if(wire.peer!=null && wire.peer.certificateIssue!=null)throw new IOException("CERT");
            throw e;
        }finally{
            wire.cancel();
            synchronized(this){active=null;}
        }
    }
    private boolean pause()throws IOException{
        synchronized(this){
            check();
            try{wait(2800L);}catch(InterruptedException e){return false;}
            check();
        }
        long left=deadline-System.currentTimeMillis();
        return left>0 && left<=180000L;
    }
    private Account verify(AuthData result)throws IOException{
        String session=result.credential(),token=result.token();
        stage="EXCHANGE";
        for(int i=0;i<2 && session.length()==0;i++){
            String host=AuthData.exchangeHost(result.url);
            result=request(host,result.url.substring(host.length()+8),null);
            session=result.credential();
            if(result.token().length()>0)token=result.token();
        }
        if(session.length()==0)throw new IOException("LOGIN cookie");
        stage="NAV";
        AuthData nav=request(ApiTLS.HOST,AuthData.NAV,session);
        return new Account(nav,session,token);
    }
    private void login()throws Exception{
        AuthData data=request(ApiTLS.PASSPORT,AuthData.QR+"generate",null);
        data.checkQR();
        String key=data.key;
        deadline=System.currentTimeMillis()+180000L;
        stage="MATRIX";
        screen.ready(this,LoginCode.encode(data.url));
        stage="POLL";
        boolean scanned=false;
        while(pause()){
            AuthData result=request(ApiTLS.PASSPORT,AuthData.QR+"poll?qrcode_key="+key,null);
            if("86101".equals(result.state))continue;
            if("86090".equals(result.state)){
                if(!scanned)screen.status(this,1,"");
                scanned=true;continue;
            }
            if("86038".equals(result.state))break;
            if(!"0".equals(result.state))throw new IOException("LOGIN state");
            screen.status(this,2,"");
            Account account=verify(result);
            if(stopped)account.clear();
            else screen.signedIn(this,account);
            return;
        }
        if(!stopped)screen.status(this,3,"二维码已过期");
    }
    public void run(){
        if(!reserve()){screen.status(this,3,"连接繁忙，请稍后重试");return;}
        try{login();}
        catch(Throwable error){
            if(!stopped){
                String m=error.getMessage();
                String text=stage.equals("MATRIX")?"系统二维码组件不可用":
                    "CERT".equals(m)?"请检查系统时间与证书":
                    "HTTP 412".equals(m)?"请求被拒绝，请稍后再试":
                    "TIMEOUT".equals(m)?"连接超时":
                    stage.equals("EXCHANGE")||stage.equals("NAV")?"登录验证未完成":"登录暂不可用";
                // The provider can include URLs and cookies in exceptions. Never log the message.
                LogBook.note("LOGIN "+stage+" / "+error.getClass().getName());
                screen.status(this,3,text+"  "+stage);
            }
        }finally{release();}
    }
}

final class LoginCode {
    static byte[][] encode(String value)throws Exception{
        com.google.zxing.qrcode.encoder.QRCode qr=new com.google.zxing.qrcode.encoder.QRCode();
        com.google.zxing.qrcode.encoder.Encoder.encode(value,
            com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.Q,qr);
        int n=qr.getMatrixWidth();
        if(!qr.isValid() || n<21 || n>93)throw new IOException("QR");
        byte[][] pixels=new byte[n][n];
        for(int y=0;y<n;y++)for(int x=0;x<n;x++)pixels[y][x]=(byte)qr.at(x,y);
        return pixels;
    }
}
