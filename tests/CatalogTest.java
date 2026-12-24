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
    private static void restartHistory()throws Exception{
        for(String field:new String[]{"loaded","count","rows"}){
            java.lang.reflect.Field f=WatchBook.class.getDeclaredField(field);f.setAccessible(true);
            if(field.equals("loaded"))f.setBoolean(null,false);
            else if(field.equals("count"))f.setInt(null,0);
            else java.util.Arrays.fill((Object[])f.get(null),null);
        }
    }
    static void history()throws Exception{
        String id=VideoInfo.ID;
        VideoInfo v=VideoInfo.parse("{\"code\":0,\"data\":{\"bvid\":\""+id+"\",\"title\":\"test\",\"pages\":["+
            "{\"cid\":1,\"duration\":60},{\"cid\":2,\"duration\":200,\"part\":\"第二集\"}]}}",id);
        VideoInfo second=v.select(1);
        WatchBook.record(v,18,false);WatchBook.record(second,100,false);
        restartHistory();
        ok(WatchBook.position(v)==18 && WatchBook.position(second)==100 && WatchBook.latest(id).equals("2"));
        Catalog c=new Catalog(Catalog.HISTORY,"",1);WatchBook.page(c);
        ok(c.count==2 && c.items[0].watchCid.equals("2") && c.items[0].title.contains("第二集"));
        ok(c.items[0].stat.contains("1:40") && c.items[1].stat.contains("0:18"));
        WatchBook.record(v,4,false);ok(WatchBook.position(v)==0);
        WatchBook.record(v,55,false);ok(WatchBook.position(v)==0);
        WatchBook.record(v,5,false);ok(WatchBook.position(v)==5);
        WatchBook.record(v,16,true);ok(WatchBook.position(v)==0 && WatchBook.position(second)==100);
        for(int i=10;i<=40;i++){
            v.id="BV12345678"+i;WatchBook.record(v,10,false);
        }
        restartHistory();
        ok(RecordStore.watchData.length<=32768 && WatchBook.latest(id).equals("") && WatchBook.latest("BV1234567810").equals(""));
        for(int n=1;n<=3;n++){
            c=new Catalog(Catalog.HISTORY,"",n);WatchBook.page(c);
            ok(c.count==10 && c.more==(n<3) && c.items[9].bv.equals("BV12345678"+(41-n*10)));
        }
        RecordStore.deny=true;
        ok(!WatchBook.clear() && WatchBook.position(v)==10);
        RecordStore.deny=false;
        ok(WatchBook.clear());restartHistory();
        c=new Catalog(Catalog.HISTORY,"",1);WatchBook.page(c);
        ok(c.count==0 && !c.more && WatchBook.position(v)==0);
    }
    public static void main(String[] args)throws Exception{
        lists();searches();history();
        byte[] pin=Files.readAllBytes(Paths.get(args[0],"cover-checked.der"));
        ok(ApiTLS.trusted(ApiTLS.IMAGES,pin) && !ApiTLS.trusted(ApiTLS.HOST,pin));
        ok(ApiTLS.trusted(ApiTLS.IMAGE_ALT,pin) && !ApiTLS.trusted("i3.hdslb.com",pin));
        ok(!ApiTLS.trusted(ApiTLS.IMAGES,Files.readAllBytes(Paths.get(args[0],"api-checked.der"))));
        System.out.println("PASS / "+n+" tests for catalog, comments, thumbnails, visitor headers, limits, local search and watch history");
    }
}
