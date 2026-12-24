package app.biliberry;
public final class LiveOtaTest {
    public static void main(String[] args)throws Exception{
        FeedSocket s=new FeedSocket(ApiTLS.UPDATES,false);
        try{
            s.start();
            Ota plan=new Ota(s.updateFile(null,-1));
            if(!plan.version.equals(BiliBerry.VERSION))throw new AssertionError("Unexpected version "+plan.version);
            System.out.println("OTA version "+plan.version+" bytes "+plan.bytes);
            for(int i=0;i<plan.size.length;i++){
                byte[] data=s.updateFile(plan,i);
                plan.check(i,data);
                System.out.println("OTA verified "+plan.name(i)+" "+data.length);
            }
            System.out.println("PASS / OTA all modules verified, connections "+javax.microedition.io.Connector.opens);
        }catch(Exception e){System.out.println(s.peer==null?"connect":s.peer.at()+" "+s.peer.certificateIssue);throw e;}
        finally{s.cancel();}
    }
}
