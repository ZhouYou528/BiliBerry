package app.biliberry;

import java.io.IOException;
import java.io.InputStream;

/** Offline check after all execution probes. Four classes per hex digit,
 * first name in the high bit. One photograph can identify every failure.
 * Names come exclusively from the build-time inventory packaged in the COD.
 * A failed lookup can be a consequence of another class failing to link. */
final class ProtocolAudit {
    String stats="类复查未完成";
    String inspect()throws IOException{
        InputStream in=getClass().getResourceAsStream("/protocol.txt");
        if(in==null)throw new IOException("protocol inventory");
        int total=0,errors=0,bits=0;
        StringBuffer mask=new StringBuffer();
        String first="",second="",reason="";
        StringBuffer name=new StringBuffer();
        try{
            for(int c;(c=in.read())!=-1;){
                if(c!='\n'){
                    if(name.length()>120)throw new IOException("class name");
                    name.append((char)c);
                    continue;
                }
                String full=name.toString();
                name.setLength(0);
                if(!full.startsWith("bbl21."))throw new IOException("class namespace");
                total++;
                bits=bits<<1;
                try{Class.forName(full);}
                catch(OutOfMemoryError e){throw e;}
                catch(Throwable e){
                    bits|=1;
                    String simple=full.substring(full.lastIndexOf('.')+1);
                    String type=e.getClass().getName();
                    if(errors++==0){
                        first=simple;
                        if(type.endsWith("ClassNotFoundException"))reason="未找到";
                        else if(type.endsWith("NoClassDefFoundError"))reason="加载失败";
                        else if(type.endsWith("VerifyError"))reason="校验失败";
                        else reason="详见日志";
                    }else if(errors==2)second=simple;
                    LogBook.note("LOCAL LINK "+simple+" / "+type);
                    if(e.getMessage()!=null)LogBook.failure("LINK "+simple,e);
                }
                if(total%4==0){
                    mask.append("0123456789ABCDEF".charAt(bits));
                    bits=0;
                }
            }
        }finally{in.close();}
        if(total==0 || name.length()!=0)throw new IOException("incomplete inventory");
        if(total%4!=0)mask.append("0123456789ABCDEF".charAt(bits<<(4-total%4)));
        stats=(total-errors)+"/"+total+(errors==0?"":"   "+mask.toString());
        LogBook.note("LOCAL LINK checked "+total+" / failed "+errors+" / "+mask.toString());
        if(errors==0)return "类名复查通过";
        if(errors==1)return "复查异常  "+first+"  /  "+reason;
        return "复查异常  "+first+"、"+second+(errors>2?" 等"+errors+"项":"");
    }
}
