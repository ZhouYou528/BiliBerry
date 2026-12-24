package app.biliberry;

import java.io.*;
import bbl21.bc.crypto.digests.SHA256Digest;
import bbl21.bc.util.encoders.Hex;

/** The manifest contains only a version and ordered length/digest pairs. No remote paths. */
final class Ota {
    static final String ROOT="/ZhouYou528/BiliBerry-OTA/main/";
    final String version;
    final int[] size;
    private final String[] digest;
    int bytes;
    static int number(String text,int limit)throws IOException{
        if(text.length()>6 || !VideoInfo.digits(text) || (text.length()>1 && text.charAt(0)=='0'))
            throw new IOException("format");
        int n=Integer.parseInt(text);
        if(n>limit)throw new IOException("limit");
        return n;
    }
    static int versionCode(String version)throws IOException{
        int a=version.indexOf('.'),b=version.indexOf('.',a+1);
        if(a<1 || b<=a+1)throw new IOException("version");
        return number(version.substring(0,a),999)*1000000+number(version.substring(a+1,b),999)*1000+
            number(version.substring(b+1),999);
    }
    boolean newer(String current)throws IOException{return versionCode(version)>versionCode(current);}
    Ota(byte[] raw)throws IOException{
        if(raw.length>4096)throw new IOException("manifest");
        String s=new String(raw,"UTF-8");
        if(!s.startsWith("BiliBerry/1\n") || !s.endsWith("\n"))throw new IOException("manifest");
        int from=12,end=s.indexOf('\n',from);
        if(end<0)throw new IOException("manifest");
        version=s.substring(from,end);versionCode(version);
        from=end+1;int count=0;
        for(int i=from;i<s.length();i++)if(s.charAt(i)=='\n')count++;
        if(count<2 || count>17)throw new IOException("modules");
        size=new int[count];digest=new String[count];
        for(int i=0;i<count;i++){
            end=s.indexOf('\n',from);int space=s.indexOf(' ',from);
            if(space<=from || end-space!=65)throw new IOException("manifest");
            size[i]=number(s.substring(from,space),i==count-1?8192:131072);
            if(size[i]==0)throw new IOException("empty");
            bytes+=size[i];
            String hash=s.substring(space+1,end);
            for(int j=0;j<64;j++)if("0123456789abcdef".indexOf(hash.charAt(j))<0)throw new IOException("hash");
            digest[i]=hash;from=end+1;
        }
    }
    String name(int i){
        return i==size.length-1?"BiliBerry.jad":i==0?"BiliBerry.cod":"BiliBerry-"+i+".cod";
    }
    String path(int i){return "v"+version+"/"+name(i);}
    void check(int index,byte[] data)throws IOException{
        if(data.length!=size[index])throw new IOException("length");
        SHA256Digest sha=new SHA256Digest();sha.update(data,0,data.length);
        byte[] sum=new byte[32];sha.doFinal(sum,0);
        if(!digest[index].equals(new String(Hex.encode(sum),"UTF-8")))throw new IOException("digest");
        if(index==size.length-1)checkJad(new String(data,"UTF-8"));
    }
    private void checkJad(String text)throws IOException{
        String jad="\n"+text.replace('\r','\n')+"\n";
        if(jad.indexOf("\nMIDlet-Name: BiliBerry\n")<0 || jad.indexOf("\nMIDlet-Version: "+version+"\n")<0 ||
            jad.indexOf("\nRIM-COD-Module-Name: BiliBerry\n")<0 || jad.indexOf("://")>=0)throw new IOException("JAD");
        int from=0;
        for(int i=0;i<size.length-1;i++){
            String suffix=i==0?"":"-"+i;
            from=jad.indexOf("\nRIM-COD-URL",from);
            if(from<0 || !jad.startsWith("\nRIM-COD-URL"+suffix+": "+name(i)+"\n",from) ||
                jad.indexOf("\nRIM-COD-Size"+suffix+": "+size[i]+"\n")<0)throw new IOException("JAD modules");
            from++;
        }
        if(jad.indexOf("\nRIM-COD-URL",from)>=0)throw new IOException("JAD extra");
    }
}
