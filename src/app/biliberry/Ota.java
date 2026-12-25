package app.biliberry;

import java.io.*;
import java.util.Hashtable;
import bbl21.bc.crypto.digests.SHA256Digest;
import bbl21.bc.util.encoders.Hex;

/** The manifest contains only a version and ordered length/digest pairs. No remote paths. */
final class Ota {
    static final String ROOT="/ZhouYou528/BiliBerry/ota/";
    final String version;
    String notes;
    final boolean beta;
    static String route(Ota plan,int index,boolean test){
        if(plan==null)return test?"beta.bin":"latest.txt";
        return test?"beta/"+plan.path(index)+".enc":plan.path(index);
    }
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
    // Public notes are optional. Existing clients still read the exact same latest.txt.
    String notePath(){return "v"+version+"/changes.txt";}
    void attachNotes(byte[] raw)throws IOException{
        if(beta || raw.length>192)throw new IOException("notes");
        String text=new String(raw,"UTF-8");
        String prefix=version+"\n较 ";
        if(!text.startsWith(prefix) || !text.endsWith("\n"))throw new IOException("notes");
        int end=text.indexOf(' ',prefix.length());
        if(end<0 || !newer(text.substring(prefix.length(),end)))throw new IOException("base");
        String line=text.substring(version.length()+1,text.length()-1);
        if(line.length()>48 || text.substring(end+1).trim().length()==0)throw new IOException("notes");
        for(int i=0;i<line.length();i++){
            char c=line.charAt(i);
            if(c<32 || c==127 || c==0xfffd || c==0x2028 || c==0x2029)throw new IOException("notes");
        }
        notes=line;
    }
    Ota(byte[] raw)throws IOException{this(raw,false);}
    Ota(byte[] raw,boolean test)throws IOException{
        if(raw.length>4096)throw new IOException("manifest");
        beta=test;
        String s=new String(raw,"UTF-8");
        if(beta){
            int cut=s.indexOf('\n');
            if(cut<1 || cut>48)throw new IOException("notes");
            for(int i=0;i<cut;i++)if(s.charAt(i)<32 || s.charAt(i)==127)throw new IOException("notes");
            notes=s.substring(0,cut);
            s=s.substring(cut+1);
        }else notes="";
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
    // The installer and our validator must see the same field values.
    private static Hashtable attributes(String text)throws IOException{
        if(text.indexOf("://")>=0 || text.indexOf('\0')>=0)throw new IOException("JAD");
        Hashtable fields=new Hashtable();
        String jad=text.replace('\r','\n')+"\n";
        int from=0,urls=0,lengths=0;
        while(from<jad.length()){
            int end=jad.indexOf('\n',from);
            String line=jad.substring(from,end);
            from=end+1;
            if(line.length()==0)continue;
            int split=line.indexOf(':');
            if(split<=0 || split+1>=line.length() || line.charAt(split+1)!=' ')throw new IOException("JAD");
            String key=line.substring(0,split).toLowerCase();
            if(!key.equals(key.trim()) || fields.put(key,line.substring(split+2))!=null)throw new IOException("JAD fields");
            if(key.startsWith("rim-cod-url"))ordered(key,"rim-cod-url",urls++);
            if(key.startsWith("rim-cod-size"))ordered(key,"rim-cod-size",lengths++);
        }
        if(urls!=lengths)throw new IOException("JAD sizes");
        return fields;
    }
    private static String suffix(int i){return i==0?"":"-"+i;}
    private static void ordered(String key,String prefix,int index)throws IOException{
        if(!key.equals(prefix+suffix(index)))throw new IOException("JAD order");
    }
    private void checkJad(String text)throws IOException{
        Hashtable fields=attributes(text);
        if(!"BiliBerry".equals(fields.get("midlet-name")) || !version.equals(fields.get("midlet-version")) ||
            !"BiliBerry Lab".equals(fields.get("midlet-vendor")) || !"BiliBerry.jar".equals(fields.get("midlet-jar-url")) ||
            !"BiliBerry".equals(fields.get("rim-cod-module-name")))throw new IOException("JAD identity");
        for(int i=0;i<size.length-1;i++){
            String tail=suffix(i);
            if(!name(i).equals(fields.get("rim-cod-url"+tail)) ||
                !String.valueOf(size[i]).equals(fields.get("rim-cod-size"+tail)))throw new IOException("JAD modules");
        }
        if(fields.containsKey("rim-cod-url"+suffix(size.length-1)))throw new IOException("JAD extra");
    }
}
