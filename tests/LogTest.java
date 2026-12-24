package app.biliberry;

import java.io.*;
import javax.microedition.rms.RecordStore;
import javax.microedition.io.*;
import javax.microedition.io.file.FileConnection;

/** Inject a linkage error at the first TLS read, not a model of a 9900 VM. */
public class LogTest implements FileConnection,StreamConnection {
    private static int count;
    private boolean created,closed;
    private ByteArrayOutputStream bytes=new ByteArrayOutputStream();
    public void close(){closed=true;}
    public boolean exists(){return created;}
    public void create(){created=true;}
    public void truncate(long n){if(n!=0)throw new AssertionError();bytes.reset();}
    public OutputStream openOutputStream(){return bytes;}
    public InputStream openInputStream(){
        if(created)return new ByteArrayInputStream(bytes.toByteArray());
        return new InputStream(){
            public int read(){throw new NoClassDefFoundError();}
        };
    }
    static void check(boolean pass){
        if(!pass)throw new AssertionError("log test "+(count+1)+" / "+LogBook.read());
        count++;
    }
    static void reset(String name,Object value)throws Exception{
        java.lang.reflect.Field field=LogBook.class.getDeclaredField(name);
        field.setAccessible(true);field.set(null,value);
    }
    public static void main(String[] args)throws Exception{
        NetScreen view=new NetScreen();
        Inquiry local=new Inquiry(view,true);
        local.run();
        check(Connector.path==null && Connector.calls==0);
        check(local.probes.indexOf('?')<0);
        check(LogBook.read().contains("LOCAL REPORT "));
        if(args.length==2){
            check(local.probes.equals(args[0]));
            check(local.links.equals(args[1]));
            check(LogBook.read().contains("LOCAL STEP S5"));
            System.out.println("PASS / isolated stages "+local.probes+" links "+local.links);
            return;
        }
        if(args.length!=0){
            check(view.reason!=null && view.reason.indexOf(args[2])>=0);
            if("D11".equals(args[2])){
                check(view.reason.startsWith("D11 D12  [D11 Protocol "+args[0]+" /"));
                check(LogBook.read().contains("D01+ D02+ D03+ D04+ D05+ D06+ D07+ D08+ D09+ D10+ D11- D12-"));
                String broken=args[1].endsWith("/AbsentBase")?"BBClient":args[1].substring(args[1].lastIndexOf('/')+1);
                check(LogBook.read().contains("LOCAL LINK "+broken+" /"));
                check(view.reason.contains("\n复查异常"));
                if(args.length==5){
                    check(LogBook.read().contains("LOCAL LINK checked 60 / failed 2"));
                    check("L+++L+++++".equals(local.probes));
                    check(LogBook.read().contains("LOCAL LINK BBServerHello /"));
                    check(!view.reason.contains("+1"));
                    String type=args[1].endsWith("/AbsentBase")?"NoClassDefFoundError":"ClassNotFoundException";
                    check(LogBook.read().contains("LOCAL LINK BBClient / java.lang."+type));
                    check(LogBook.read().contains("LOCAL LINK BBServerHello / java.lang."+type));
                }else if(args[1].endsWith("/BBClient"))check(view.reason.contains("BBClient  /  未找到"));
            }
            check(LogBook.read().contains("ERROR LOCAL "+args[2]));
            check(LogBook.read().contains("D12") && LogBook.read().contains("D10+"));
            if(args.length>3){
                for(int i=3;i<args.length;i++)check(view.reason.indexOf(args[i])>=0);
            }
        }else{
            check(view.stage==Inquiry.LOCAL_PASS && view.reason==null);
            check(LogBook.read().contains("LOCAL PASS 12/12"));
            check(LogBook.read().contains("D11+ D12+"));
            check("++++++++++".equals(local.probes));
            check("60/60".equals(local.links));
            ApiTLS longTrace=new ApiTLS();
            for(int i=0;i<300;i++)longTrace.mark("repeated greeting");
            longTrace.mark("last checkpoint");
            check(longTrace.trace().length()<=940 && longTrace.trace().endsWith("last checkpoint"));
            check(LogBook.read().contains("LOCAL LINK checked 60 / failed 0"));
            check(LogBook.read().contains("S1 header > S2 choice > S3 extensions > S4 session > S5 settings > S4 finish"));
            System.out.println("PASS / D01-D12, C0-C3, S0-S5, 60 links, offline, zero connections");
            check("类名复查通过".equals(new ProtocolAudit().inspect()));
            check(!LocalChecks.hello(new byte[18],18));
            check(!LocalChecks.hello(new byte[48],48));
        }
        new Inquiry(view,false).run();
        check(view.stage==1 && view.reason.startsWith("PERMISSION"));
        check(LogBook.read().contains("Wi-Fi socket") && LogBook.read().contains("SecurityException"));
        LogTest test=new LogTest();
        Connector.test=test;
        new Inquiry(view,false).run();
        if(args.length!=0){
            check(view.stage==2 && view.reason.startsWith("NoClassDefFoundError"));
            check(test.closed);
            String log=new String(RecordStore.data,"UTF-8");
            check(log.contains("ERROR TLS "+args[0]) && log.contains("java.lang.NoClassDefFoundError"));
            check(log.contains(args[1]));
            System.out.println("PASS / "+args[1]+" captured at "+args[0]+" with JVM message");
            return;
        }
        check(view.stage==2 && view.reason.startsWith("NoClassDefFoundError") && view.reason.contains("T13"));
        check(test.closed);
        String text=LogBook.read();
        check(text.contains("ERROR TLS T13 wait") && text.contains("java.lang.NoClassDefFoundError / (no detail)"));
        String provider=LogTest.class.getResource("/bbl21/bc/math/ec/custom/sec/SecP256R1Curve.class")==null
            ?"SEC generic":"SEC named";
        check(text.contains("E07 decodePoint > E08 domain > E09 TLS lookup > "+provider+" > P256 OK"));
        check(text.contains("P256 OK > T08.0 base > T08.v version > T08.s session > T08.o offers > T08.x extension > T08.1 client > T08.2 new > T08.3 ctor > T08a queues"));
        check(text.contains("T08a queues > T08b record > T08c buffer > T08d hash output > T08e compression > T08f flow > T08g server > T09 connect"));
        check(text.contains("T06 PublicKeyFactory") && text.contains("T12 SNI"));
        check(text.equals(new String(RecordStore.data,"UTF-8")));
        reset("loaded",false);reset("history","");
        check(text.equals(LogBook.read()));
        LogBook.failure("TEST",new NoClassDefFoundError("example.Missing\n第二行"));
        check(LogBook.read().contains("example.Missing 第二行"));
        LogBook.failure("TEST",new IOException("https://example.net/?token=hidden"));
        check(!LogBook.read().contains("hidden"));
        for(String key:new String[]{"bili_jct","DedeUserID","qrcode_key","csrf","SESSDATA","Cookie","Authorization"}){
            LogBook.failure("TEST",new IOException(key+"=hidden"));
            LogBook.note("TEST "+key+"=hidden");
        }
        LogBook.save();
        check(!LogBook.read().contains("hidden") && !new String(RecordStore.data,"UTF-8").contains("hidden"));
        check(LogBook.read().contains("ERROR TEST java.io.IOException / (redacted)"));
        LogTest file=new LogTest();
        Connector.test=file;
        check(LogExport.save("BiliBerry-1.txt",LogBook.read()).contains("存储卡根目录"));
        check(file.created && file.closed && Connector.path.equals("file:///SDCard/BiliBerry-1.txt"));
        check(file.bytes.toString("UTF-8").contains("example.Missing 第二行\r\n"));
        check(!file.bytes.toString("UTF-8").contains("hidden"));
        try{LogExport.write("SDCard/BiliBerry-1.txt","different");throw new AssertionError();}
        catch(IOException expected){check(!file.bytes.toString("UTF-8").contains("different"));}
        String latest="BiliBerry-latest.txt";
        Connector.test=file=new LogTest();
        for(int i=0;i<100;i++)check(LogExport.save(latest,"first-long-content-"+i).contains("存储卡根目录"));
        check(LogExport.save(latest,"end").contains("存储卡根目录"));
        check(file.bytes.toString("UTF-8").endsWith("end") && file.bytes.size()<130);
        file.bytes.reset();file.bytes.write("private text".getBytes("UTF-8"));
        try{LogExport.write("SDCard/"+latest,"secret");throw new AssertionError();}
        catch(IOException e){check(file.bytes.toString("UTF-8").equals("private text"));}
        Connector.unavailable=1;Connector.test=file=new LogTest();
        check(LogExport.save("x.txt","测试").contains("手机文档"));
        check(file.closed && file.bytes.toString("UTF-8").contains("测试"));
        check(Connector.path.equals("file:///store/home/user/documents/x.txt"));
        check(LogBook.read().contains("ERROR EXPORT SDCard/ java.io.IOException"));
        Connector.unavailable=2;Connector.test=file=new LogTest();
        check(LogExport.save("x.txt","测试").contains("手机用户目录"));
        check(file.closed && Connector.path.equals("file:///store/home/user/x.txt"));
        Connector.unavailable=3;
        check(LogExport.save("x.txt","测试").contains("均未写入"));
        check(LogBook.read().contains("ERROR EXPORT store/home/user/ java.io.IOException"));
        Connector.test=null;
        int before=Connector.calls;
        try{LogExport.save("x.txt","测试");throw new AssertionError();}
        catch(SecurityException expected){check(Connector.calls==before+1);}
        for(int i=0;i<900;i++)LogBook.note("EVENT "+i);
        LogBook.save();
        check(LogBook.read().length()<=12288 && LogBook.read().endsWith("EVENT 899\n"));
        check(!LogBook.read().contains("EVENT 0\n"));
        LogBook.clear();
        check(LogBook.read().length()==0 && RecordStore.data.length==0);
        RecordStore.deny=true;
        LogBook.failure("TEST",new IOException("newest"));
        check(!LogBook.persistent() && LogBook.read().contains("newest") && LogBook.read().contains("RAM only"));
        System.out.println("PASS / "+count+" log, RMS, TLS failure and file export checks");
    }
}
