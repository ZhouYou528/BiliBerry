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
        ok(new Catalog(1,"黑莓 &+#",2).path().endsWith("page=2&page_size=10&keyword=%E9%BB%91%E8%8E%93%20%26%2B%23"));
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
    static void bookmarks()throws Exception{
        ByteArrayOutputStream legacy=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(legacy);
        out.writeByte(1);out.writeUTF(VideoInfo.ID);out.writeUTF("旧版");out.writeUTF("UP");out.writeUTF("1:00");
        RecordStore.data=legacy.toByteArray();
        ok(Shelf.index(VideoInfo.ID)==0);
        VideoInfo v=new VideoInfo();v.id=VideoInfo.ID;
        v.picture=Item.picture("https://i0.hdslb.com/bfs/archive/old.jpg");
        Shelf.rememberPicture(v);
        java.lang.reflect.Field loaded=Shelf.class.getDeclaredField("loaded");
        loaded.setAccessible(true);loaded.set(null,false);
        Catalog legacyPage=new Catalog(2,"",1);Shelf.page(legacyPage);
        ok(legacyPage.items[0].picture.equals(v.picture) && legacyPage.items[0].title.equals("旧版"));
        Shelf.toggle(v);ok(Shelf.index(VideoInfo.ID)==-1);
        v.title="中文标题";v.owner="作者";v.seconds="301";
        for(int i=0;i<30;i++){
            v.id="BV1abcde23"+(char)('A'+i/10)+(i%10);
            Shelf.toggle(v);ok(Shelf.index(v.id)==0);
        }
        Catalog page=new Catalog(2,"",2);Shelf.page(page);ok(page.more && page.count==10);
        v.id=VideoInfo.ID;Shelf.toggle(v);ok(Shelf.index(v.id)<0);
        java.lang.reflect.Field flag=Shelf.class.getDeclaredField("loaded");
        flag.setAccessible(true);flag.set(null,false);
        String bv=page.items[1].bv;
        ok(Shelf.index(bv)==11);
        Catalog after=new Catalog(2,"",2);Shelf.page(after);
        ok(after.items[1].picture.equals(v.picture));
        ok(RecordStore.data.length<32768);
        v.id=bv;RecordStore.deny=true;Shelf.toggle(v);ok(Shelf.index(bv)==11);
        RecordStore.deny=false;Shelf.toggle(v);ok(Shelf.index(bv)<0);
    }
    public static void main(String[] args)throws Exception{
        lists();bookmarks();
        byte[] pin=Files.readAllBytes(Paths.get(args[0],"cover-checked.der"));
        ok(ApiTLS.trusted(ApiTLS.IMAGES,pin) && !ApiTLS.trusted(ApiTLS.HOST,pin));
        ok(ApiTLS.trusted(ApiTLS.IMAGE_ALT,pin) && !ApiTLS.trusted("i3.hdslb.com",pin));
        ok(!ApiTLS.trusted(ApiTLS.IMAGES,Files.readAllBytes(Paths.get(args[0],"api-checked.der"))));
        System.out.println("PASS / "+n+" tests for catalog, comments, thumbnails, limits and local favorites");
    }
}
