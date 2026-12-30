package app.biliberry;
import java.io.*;
import java.nio.file.*;
import javax.microedition.rms.RecordStore;

public final class CatalogTest {
    private static int n;
    private static void ok(boolean b){n++;if(!b)throw new AssertionError("catalog "+n);}
    static Catalog parse(int type,String data)throws Exception{
        Catalog c=new Catalog(type,"test",1);
        c.parse("{\"code\":0,\"data\":"+data+"}");return c;
    }
    static void invalid(Catalog c)throws Exception{
        try{c.path();throw new AssertionError();}catch(IOException expected){n++;}
    }
    static void lists()throws Exception{
        String id=VideoInfo.ID;
        String hot="{\"title\":\"Test &amp; Hot\",\"bvid\":\""+id+"\",\"duration\":317,\"owner\":{\"name\":\"甲\"},\"stat\":{\"view\":12345},\"pic\":\"http://i0.hdslb.com/bfs/archive/f.jpg\"}";
        Catalog c=parse(0,"{\"list\":["+hot+","+hot+",{\"title\":\"ignored\"}],\"no_more\":false}");
        ok(c.more && c.count==1 && c.items[0].bv.equals(id));
        Item item=c.items[0];
        ok(item.title.equals("Test & Hot") && item.owner.equals("甲") && item.time.equals("5:17"));
        ok(item.stat.startsWith("1.2") && item.picture.equals("/bfs/archive/f.jpg@128w_72h_1c.jpg"));
        ok(parse(0,"{\"list\":[],\"no_more\":false}").count==0);
        String row="{\"title\":\"<em class=\\\"keyword\\\">黑莓</em> &lt;9900&gt;\",\"bvid\":\""+id+"\",\"duration\":\"2:1\",\"author\":\"UP主\",\"play\":800}";
        c=parse(1,"{\"result\":["+row+"],\"numPages\":2}");
        ok(c.more && c.count==1 && c.items[0].title.equals("黑莓 <9900>"));
        ok(c.items[0].time.equals("2:01") && c.items[0].owner.equals("UP主"));
        ok(new Catalog(1,"黑莓 &+#",2).path().endsWith("page=2&page_size=20&keyword=%E9%BB%91%E8%8E%93%20%26%2B%23"));
        invalid(new Catalog(1,"  ",1));invalid(new Catalog(0,"",1000));invalid(new Catalog(3,"1&b=2",2));
        String comment="{\"member\":{\"uname\":\"甲\"},\"content\":{\"message\":\"ok\\nnow\"},\"like\":30,\"rcount\":2,\"replies\":[{\"member\":{\"uname\":\"bad\"},\"content\":{\"message\":\"bad\"}}]}";
        c=parse(3,"{\"page\":{\"count\":200},\"replies\":["+comment+"]}");
        ok(c.count==1 && c.more && c.items[0].title.equals("ok now") && c.items[0].owner.equals("甲"));
        ok(c.items[0].stat.equals("30 赞") && c.items[0].time.equals("2 回复"));
        ok(!parse(3,"{\"replies\":null,\"page\":{\"count\":0}}").more);
        String list=comment;for(int i=0;i<15;i++)list+=","+comment;
        ok(parse(3,"{\"replies\":["+list+"]}").count==10);
        try{c.parse("{\"code\":-352,\"data\":null}");throw new AssertionError();}catch(IOException e){ok(e.getMessage().equals("API -352"));}
        String[] urls={"https://i0.hdslb.com.example.com/bfs/archive/a.jpg","//i2.hdslb.com/bfs/archive/../a.jpg",
            "http://i2.hdslb.com/bfs/archive/a.jpg\r\nCookie:x","//i2.hdslb.com/other/a.jpg"};
        for(String url:urls)ok(Item.picture(url).equals(""));
        String json="{\"code\":0,\"data\":{\"bvid\":\""+id+"\",\"cid\":1,\"duration\":8,\"title\":\"x\",\"pic\":\"//i0.hdslb.com/bfs/archive/a.jpg\"}}";
        String path=VideoInfo.parse(json,id).picture;
        ok(Item.validPicture(path) && path.endsWith("@128w_72h_1c.jpg"));
        ok(!Item.validPicture(path+"?x") && !Item.validPicture(""));
        ok(VideoInfo.parse(json.replace("i0.hdslb.com","bad.example"),id).picture.equals(""));
        byte[] jpeg={(byte)255,(byte)216,(byte)255,(byte)192,0,8,8,0,72,0,(byte)128,1};
        ok(FeedWire.thumbnail(jpeg));jpeg[9]=2;ok(!FeedWire.thumbnail(jpeg));
        try{new Reply(new ByteArrayInputStream("HTTP/1.1 200 OK\r\nContent-Length: 32769\r\n\r\n".getBytes("UTF-8")),32768).body();throw new AssertionError();}
        catch(IOException e){ok(e.getMessage().equals("HTTP size limit"));}
    }
    static void searchCovers()throws Exception{
        String pic="\"pic\":\"//i0.hdslb.com/bfs/archive/video.jpg\"";
        String cover="\"cover\":\"https://i2.hdslb.com/bfs/archive/fallback.jpg\"";
        String empty="\"cover\":\"\"";
        String bad="\"pic\":\"//bad.example/bfs/archive/bad.jpg\"";
        String video="/bfs/archive/video.jpg@128w_72h_1c.jpg";
        String fallback="/bfs/archive/fallback.jpg@128w_72h_1c.jpg";
        String[][] cases={
            {pic+","+empty,video},{empty+","+pic,video},
            {pic+","+cover,video},{cover+","+pic,video},
            {cover+","+bad,fallback},{bad+","+cover,fallback},
            {cover,fallback},{pic+",\"cover\":null",video},{bad+","+empty,""}
        };
        for(String[] pair:cases){
            String row="{\"bvid\":\""+VideoInfo.ID+"\",\"title\":\"黑莓\","+pair[0]+"}";
            Catalog c=parse(Catalog.SEARCH,"{\"result\":["+row+"]}");
            ok(c.count==1 && pair[1].equals(c.items[0].picture));
        }
    }
    static void searches()throws Exception{
        String[] hints=new String[10];
        SearchBook.clear();
        for(int i=0;i<15;i++)SearchBook.remember("Test"+i);
        SearchBook.remember("  test10  ");SearchBook.remember(VideoInfo.ID);
        ok(SearchBook.count()==10 && RecordStore.data.length<1600);
        ok(SearchBook.suggest("TEST1",null,hints)==5 && hints[0].equals("test10"));
        SearchBook.remember("黑莓");
        java.lang.reflect.Field loaded=SearchBook.class.getDeclaredField("loaded");
        java.lang.reflect.Field size=SearchBook.class.getDeclaredField("size");
        loaded.setAccessible(true);size.setAccessible(true);size.setInt(null,0);loaded.set(null,false);
        ok(SearchBook.suggest("",null,hints)==10 && hints[0].equals("黑莓"));
        ok(SearchBook.clear() && SearchBook.count()==0 && RecordStore.data.length==1);
        Catalog hot=new Catalog(0,"",1);Item row=new Item();row.title="手机摄影";row.owner="摄影师";
        hot.items[hot.count++]=row;
        ok(SearchBook.suggest("摄影",hot,hints)>=2 && hints[0].equals(row.owner));
        String prefix="HTTP/1.1 302 Found\r\nSet-Cookie: unrelated=ignored\r\nSet-Cookie: buvid3=";
        String good="abc-123; Domain=.bilibili.com; Path=/";
        ok(new Reply(new ByteArrayInputStream((prefix+good+"\r\n\r\n").getBytes("UTF-8"))).visitor().equals("abc-123"));
        for(String bad:new String[]{"a; domain=.bilibili.com","bad value; domain=.bilibili.com",
                "abc; Domain=.bilibili.com.fake","abc; Domain=.bilibili.com; Max-Age=0","abc; domain=.bilibili.com; path=/else"}){
            try{new Reply(new ByteArrayInputStream((prefix+bad+"\r\n\r\n").getBytes("UTF-8"))).visitor();throw new AssertionError();}
            catch(IOException expected){n++;}
        }
        String page="";
        for(int k=0;k<21;k++)page+=(k==0?"":",")+"{\"title\":\"ok\",\"bvid\":\"BV12345678"+(k+10)+"\"}";
        ok(parse(1,"{\"result\":["+page+"],\"numPages\":3}").count==20);
        byte[] jpeg={(byte)255,(byte)216,(byte)255,(byte)192,0,8,8,0,(byte)162,1,32,1};
        ok(FeedWire.validJpeg(jpeg,true) && !FeedWire.thumbnail(jpeg));
    }
    static void history()throws Exception{
        RecordStore.data=new byte[]{9};
        RecordStore.watchData=new byte[]{1,2};
        RecordStore.deny=true;ok(!CloudHistory.removeLegacy() && RecordStore.watchData!=null);
        RecordStore.deny=false;
        ok(CloudHistory.removeLegacy() && RecordStore.watchData==null);
        ok(CloudHistory.removeLegacy() && RecordStore.data[0]==9);
        VideoInfo v=new VideoInfo();v.cid="99";v.seconds="100";
        ok(CloudHistory.resume("99",25,v)==25 && CloudHistory.resume("98",25,v)==0);
        ok(CloudHistory.resume("99",4,v)==0 && CloudHistory.resume("99",95,v)==0);
    }
    public static void main(String[] args)throws Exception{
        lists();searchCovers();searches();history();
        byte[] pin=Files.readAllBytes(Paths.get(args[0],"cover-checked.der"));
        ok(ApiTLS.trusted(ApiTLS.IMAGES,pin) && !ApiTLS.trusted(ApiTLS.HOST,pin));
        ok(ApiTLS.trusted(ApiTLS.IMAGE_ALT,pin) && !ApiTLS.trusted("i3.hdslb.com",pin));
        ok(!ApiTLS.trusted(ApiTLS.IMAGES,Files.readAllBytes(Paths.get(args[0],"api-checked.der"))));
        System.out.println("PASS / "+n+" tests for catalog, comments, thumbnails, visitor headers, limits, local search, legacy cleanup and account resume");
    }
}
