package app.biliberry;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class MetadataTest {
    static int n;
    static void ok(boolean b){n++;if(!b)throw new AssertionError("test "+n);}
    private static String header="HTTP/1.1 200 OK\r\n";
    private static String sample="{\"code\":0,\"data\":{\"desc\":\"分块😊\",\"other\":[{\"title\":\"ignore\"}],\"bvid\":\""+VideoInfo.ID+"\",\"title\":\"你\\u597d\\\"!\",\"cid\":40226457498,\"owner\":{\"name\":\"甲乙\"},\"duration\":317}}";
    private static byte[] bytes(String s)throws Exception{return s.getBytes("UTF-8");}
    private static VideoInfo run(byte[] reply)throws Exception{
        ByteArrayOutputStream request=new ByteArrayOutputStream();
        VideoInfo v=VideoInfo.request(new ByteArrayInputStream(reply){
            public synchronized int read(byte[] b,int off,int len){
                return super.read(b,off,Math.min(len,7));
            }
        },request,VideoInfo.ID);
        String r=request.toString("UTF-8");
        ok(r.startsWith("GET /x/web-interface/view?bvid="+VideoInfo.ID+" HTTP/1.1\r\n"));
        ok(r.indexOf("Host: api.bilibili.com\r\n")>0 && r.indexOf("Cookie:")==-1);
        ok(r.contains("Connection: keep-alive\r\n"));
        return v;
    }
    static String fixed(String data)throws Exception{return header+"Content-Length: "+bytes(data).length+"\r\n\r\n"+data;}
    static void bad(String input,String expected)throws Exception{
        try {run(bytes(input));throw new AssertionError("Accepted "+expected);}
        catch(IOException e){ok(e.getMessage().startsWith(expected));}
    }
    static void verify(VideoInfo v) throws Exception {
        ok(v.cid.equals("40226457498"));ok(v.duration().equals("5:17"));
        ok(v.title.equals("你好\"!"));ok(v.owner.equals("甲乙"));ok(v.responseBytes==bytes(sample).length);
    }
    public static void main(String[] args)throws Exception{
        VideoInfo detail=run(bytes(fixed(sample)));
        verify(detail);ok(detail.reusable);
        ok(!run(bytes(fixed(sample).replace(header,header+"Connection: close\r\n"))).reusable);
        ok(!run(bytes(fixed(sample).replace("HTTP/1.1","HTTP/1.0"))).reusable);
        ByteArrayOutputStream o=new ByteArrayOutputStream();
        o.write(bytes(header+"Transfer-Encoding: chunked\r\n\r\n"));
        for(byte b:bytes(sample)){
            o.write(bytes("1;ok\r\n"));o.write(b);o.write(bytes("\r\n"));
        }
        o.write(bytes("0\r\nX-Final: ok\r\n\r\n"));verify(run(o.toByteArray()));
        bad("HTTP/1.1 403 Forbidden\r\n\r\n","HTTP 403");
        bad("HTTP/1.1 302 Found\r\nLocation: https://example.net\r\n\r\n","HTTP 302");
        // A real popular video carried over 800 KiB of unrelated episodes.
        // Keep the actual title, owner and pages even when they follow that data.
        StringBuilder list=new StringBuilder("\"ugc_season\":{\"episodes\":[");
        for(int i=0;i<16000;i++)list.append("{\"title\":\"大合集😊\",\"pages\":[{\"cid\":99,\"part\":\"非本视频\"}]},");
        list.append("{}]},\"pages\":[{\"cid\":42,\"part\":\"本集\",\"duration\":317}],");
        String large=sample.replace("\"desc\":",list.toString()+"\"desc\":");
        VideoInfo parsed=run(bytes(fixed(large)));
        ok(parsed.responseBytes>900000 && parsed.reusable && parsed.partCount==1);
        ok(parsed.cid.equals("42") && parsed.partTitle().equals("本集") && parsed.owner.equals("甲乙"));
        ok(parsed.title.equals(detail.title));
        try{new Reply(new ByteArrayInputStream(bytes(header+"Content-Length: 300000\r\n\r\n"))).body();throw new AssertionError();}
        catch(IOException expected){ok(expected.getMessage().startsWith("HTTP size"));}
        bad(header+"Transfer-Encoding: chunked\r\n\r\n1\r\n{\r\n200000\r\n","HTTP size");
        bad(header+"Content-Length: 2097153\r\n\r\n","HTTP size");
        bad(header+"Content-Length: 34\r\n\r\n{}","HTTP short");
        bad(header+"Content-Encoding: gzip\r\n\r\n","HTTP compression");
        bad(header+"Transfer-Encoding: chunked\r\nContent-Length: 6\r\n\r\n","HTTP framing");
        bad(header+"Transfer-Encoding: chunked\r\n\r\nZ\r\n","HTTP length");
        bad("HTTP/1.1 abc bad\r\n\r\n","HTTP status");
        bad(fixed("{\"code\":\"data\"}"),"JSON code");
        bad(fixed("{\"code\":-412,\"message\":\"err\"}"),"API -412");
        bad(fixed("{\"code\":0,\"data\":{}}"),"JSON fields");
        bad(fixed(sample+"!!"),"JSON trailing");
        bad(fixed(sample.replace(VideoInfo.ID,"BVOTHER")),"JSON fields");
        byte[] cert=Files.readAllBytes(Paths.get(args[0]));
        ok(ApiTLS.trusted("api.bilibili.com",cert));
        ok(!ApiTLS.trusted("example.org",cert));
        cert[0]^=1;
        ok(!ApiTLS.trusted("api.bilibili.com",cert));
        System.out.println("PASS / "+n+" API, UTF-8, boundary and certificate checks");
    }
}
