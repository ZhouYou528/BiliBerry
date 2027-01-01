package app.biliberry;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
public final class OtaTest {
    static int checks;
    static void ok(boolean b){if(!b)throw new AssertionError();checks++;}
    static void reject(String m)throws Exception{
        try{new Ota(m.getBytes("UTF-8"));throw new AssertionError(m);}
        catch(IOException expected){checks++;}
    }
    static String line(byte[] b)throws Exception{
        StringBuilder s=new StringBuilder();
        for(byte n:MessageDigest.getInstance("SHA-256").digest(b))s.append(String.format("%02x",n&255));
        return b.length+" "+s+"\n";
    }
    static void rejectJad(String prefix,int count,String text)throws Exception{
        byte[] bad=text.getBytes("UTF-8");
        Ota invalid=new Ota((prefix+line(bad)).getBytes("UTF-8"));
        try{invalid.check(count,bad);throw new AssertionError("invalid JAD accepted");}
        catch(IOException expected){checks++;}
    }
    public static void main(String[] args)throws Exception{
        ok(Ota.ROOT.equals("/ota-disabled/") && !"raw.githubusercontent.com".equals(ApiTLS.UPDATES) && !BiliBerry.UPSTREAM_OTA);
        Path p=Paths.get(args[0]);
        byte[] jad=Files.readAllBytes(p.resolve("BiliBerry.jad"));
        String ver=Files.readAllLines(p.resolve("BiliBerry.jad")).get(1).split(": ")[1];
        String manifest="BiliBerry/1\n"+ver+"\n";
        int count=0;
        for(String f:Files.readAllLines(p.resolve("modules.txt")))count++;
        for(int i=0;i<count;i++)manifest+=line(Files.readAllBytes(p.resolve("BiliBerry"+(i==0?"":"-"+i)+".cod")));
        String prefix=manifest;
        manifest+=line(jad);
        Ota info=new Ota(manifest.getBytes("UTF-8"));
        ok(info.notePath().equals("v"+ver+"/changes.txt"));
        for(String note:new String[]{"","较 1.0.0 ","较 "+ver+" 自己","较 999.999.999 未来版本","较 1.0.0 多\n行",
                "较 1.0.0 "+new String(new char[49]).replace('\0','A')}){
            try{info.attachNotes((ver+"\n"+note+"\n").getBytes("UTF-8"));throw new AssertionError();}
            catch(IOException expected){ok(info.notes.length()==0);}
        }
        ok(info.version.equals(ver) && !info.newer(ver) && info.newer("0.9.9") && !info.newer("999.999.999"));
        ok(Ota.versionCode("1.0.0")>Ota.versionCode("0.99.999"));
        ok(Ota.versionCode("0.10.0")>Ota.versionCode("0.9.99"));
        for(String v:new String[]{"1","0.0","-1.0.0","1000.1.1","1.02.3","../1.2.3","1.0.0/","1.0.0\r","1..0"})
            reject(manifest.replace(ver+"\n",v+"\n"));
        reject(manifest.substring(0,manifest.length()-1));
        reject(manifest.replaceFirst("\\n[0-9]+ ","\n131073 "));
        reject(manifest.replaceFirst(" [0-9a-f]"," Z"));
        reject("BiliBerry/1\n"+ver+"\n"+line(jad));
        for(int i=0;i<info.size.length;i++){
            ok(info.path(i).equals("v"+ver+"/"+info.name(i)));
            byte[] data=Files.readAllBytes(p.resolve(info.name(i)));
            info.check(i,data);checks++;
            data[data.length/2]^=1;
            try{info.check(i,data);throw new AssertionError();}catch(IOException expected){checks++;}
        }
        String descriptor=new String(jad,"UTF-8").replace("\r\n","\n");
        byte[] crlf=descriptor.replace("\n","\r\n").getBytes("UTF-8");
        new Ota((prefix+line(crlf)).getBytes("UTF-8")).check(count,crlf);checks++;
        for(String wrong:new String[]{"Other.cod","../BiliBerry.cod","https://test.invalid/BiliBerry.cod"})
            rejectJad(prefix,count,descriptor.replace("BiliBerry.cod",wrong));
        rejectJad(prefix,count,descriptor.replace("BiliBerry.jar","../Other.jar"));
        rejectJad(prefix,count,descriptor.replace("BiliBerry Lab","Other"));
        if(count>1){
            String first="RIM-COD-URL: BiliBerry.cod",next="RIM-COD-URL-1: BiliBerry-1.cod";
            rejectJad(prefix,count,descriptor.replace(first,"@first").replace(next,first).replace("@first",next));
        }
        rejectJad(prefix,count,descriptor.replaceFirst("RIM-COD-Size: [0-9]+","RIM-COD-Size: 1"));
        rejectJad(prefix,count,descriptor.replace("MIDlet-Version: "+ver,"MIDlet-Version: 0.9.9"));
        for(String extra:new String[]{"MIDlet-Version: 0.1.0","midlet-name: Other","MIDlet-Jar-URL: Other.jar",
                "RIM-COD-URL: BiliBerry.cod","rim-cod-url-99: Other.cod","RIM-COD-Size: 1"," RIM-COD-URL: Other.cod"})
            rejectJad(prefix,count,descriptor+"\n"+extra+"\n");
        System.out.println("PASS / "+checks+" OTA version, path, digest and JAD checks");
    }
}
