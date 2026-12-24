package app.biliberry;

import java.io.IOException;
import javax.microedition.rms.RecordStore;

/** Read-only account history. A cursor is a validated tuple, never a server-provided URL. */
final class CloudHistory {
    private static final String LEGACY="BiliBerryWatch";
    static boolean removeLegacy(){
        try{
            String[] names=RecordStore.listRecordStores();
            if(names!=null)for(int i=0;i<names.length;i++)if(LEGACY.equals(names[i])){
                RecordStore.deleteRecordStore(LEGACY);break;
            }
            return true;
        }catch(Exception unavailable){return false;}
    }
    private String max="",time="",business="";
    private String kind="",part="",page="";
    private int length,second;
    static boolean valid(String cursor){
        int p=cursor.indexOf('/'),q=cursor.lastIndexOf('/');
        if(p<=0 || q<=p || !AuthData.id(cursor.substring(0,p)) || !AuthData.id(cursor.substring(p+1,q)))return false;
        String type=cursor.substring(q+1);
        return type.equals("archive") || type.equals("pgc");
    }
    static String path(Catalog c)throws IOException{
        String url="/x/web-interface/history/cursor?type=archive&ps=10";
        String key=c.query;
        if(c.page==1 && key.length()==0)return url;
        if(c.page<2 || c.page>100 || !valid(key))throw new IOException("history cursor");
        int p=key.indexOf('/'),q=key.lastIndexOf('/');
        return url+"&max="+key.substring(0,p)+"&view_at="+key.substring(p+1,q)+"&business="+key.substring(q+1);
    }
    String cursor(){return max+"/"+time+"/"+business;}
    void start(){kind=part=page="";length=second=0;}
    boolean wants(int level,String key){
        if(level==22)return key.equals("max") || key.equals("view_at") || key.equals("business");
        if(level==23)return key.equals("bvid") || key.equals("cid") || key.equals("page") ||
            key.equals("part") || key.equals("business");
        return level==11 && (key.equals("title") || key.equals("author_name") || key.equals("cover") ||
            key.equals("pic") || key.equals("duration") || key.equals("progress"));
    }
    void field(int level,String key,String value,Item row){
        if(level==22){
            if(key.equals("max"))max=value;
            if(key.equals("view_at"))time=value;
            if(key.equals("business"))business=value;
            return;
        }
        if(row==null)return;
        if(level==11){
            if(key.equals("title"))row.title=Item.title(value);
            if(key.equals("author_name"))row.owner=Item.plain(value);
            if(key.equals("cover") || (key.equals("pic") && row.picture.length()==0)){
                String path=Item.picture(value);
                if(path.length()>0)row.picture=path;
            }
            if(key.equals("duration") && VideoInfo.digits(value) && value.length()<=8)length=Integer.parseInt(value);
            if(key.equals("progress")){
                if("-1".equals(value))second=-1;
                else if(VideoInfo.digits(value) && value.length()<=8)second=Integer.parseInt(value);
            }
        }
        if(level==23){
            if(key.equals("business"))kind=value;
            if(key.equals("bvid") && value.equals(VideoInfo.normalize(value)))row.bv=value;
            if(key.equals("cid") && AuthData.id(value))row.watchCid=value;
            if(key.equals("page") && AuthData.id(value) && value.length()<=5)page=value;
            if(key.equals("part") && !"null".equals(value))part=Item.plain(value);
        }
    }
    boolean accept(Item row){
        if(!"archive".equals(kind) || row.bv.length()==0 || row.title.length()==0 || "已失效视频".equals(row.title))return false;
        if(page.length()>0 && (!page.equals("1") || part.length()>0 && !row.title.equals(part)))
            row.title="P"+page+"  "+(part.length()>0 && !row.title.equals(part)?part+" · ":"")+row.title;
        row.time=length==0?"":VideoInfo.clock(length);
        if(row.watchCid.length()>0 && second>=5 && (length==0 || second<length-5))row.second=second;
        row.stat=second<0?"已看完":row.second>0?"续播 "+VideoInfo.clock(row.second):"从头播放";
        return true;
    }
    static int resume(String cid,int position,VideoInfo video){
        if(video==null || !video.cid.equals(cid) || position<5)return 0;
        return position<Integer.parseInt(video.seconds)-5?position:0;
    }
}
