package app.biliberry;

import java.io.IOException;

/** Public comments. A non-video thread carries its explicit API type and ID together. */
final class Discussion {
    private static final int GROUP=51,PINS=52,CONTROL=53,PICTURES=54,PHOTO=55;
    private Item row;
    private int seen,pins;
    private boolean pinned;
    private String total="";
    static boolean supported(String type){
        return "1".equals(type)||"11".equals(type)||"17".equals(type)||"12".equals(type);
    }
    static String path(Catalog page)throws IOException{
        String id=page.query,root="",type="1";
        boolean nested=page.mode==Catalog.THREAD;
        if(nested){
            int slash=id.indexOf('/');
            if(slash<1 || !AuthData.id(root=id.substring(slash+1)))throw new IOException("thread");
            id=id.substring(0,slash);
        }
        int colon=id.indexOf(':');
        if(colon>=0){type=id.substring(0,colon);id=id.substring(colon+1);}
        if(!supported(type) || !AuthData.id(id))throw new IOException("comment target");
        return "/x/v2/reply"+(nested?"/reply":"")+"?type="+type+(nested?"":"&sort=2")+
            "&pn="+page.page+"&ps=10&oid="+id+(nested?"&root="+root:"");
    }
    int child(Catalog page,int level,String key){
        boolean first=page.mode==Catalog.COMMENTS && page.page==1;
        if(level==2){
            if("page".equals(key))return 12;
            if("replies".equals(key))return 10;
            if(first && ("upper".equals(key)||"top".equals(key)))return GROUP;
            if(first && "top_replies".equals(key))return PINS;
        }
        if(level==10 || level==PINS || level==GROUP && ("top".equals(key)||"upper".equals(key)||"admin".equals(key))){
            pinned=level!=10;
            if(pinned?pins>=3:seen>=Catalog.LIMIT)return 0;
            row=new Item();return 11;
        }
        if(level==11){
            if("member".equals(key))return 13;
            if("content".equals(key))return 15;
            if("reply_control".equals(key))return CONTROL;
        }
        if(level==15 && "pictures".equals(key))return PICTURES;
        if(level==PICTURES)return PHOTO;
        return 0;
    }
    boolean wants(int level,String k){
        if(level==12)return k.equals("count") || k.equals("total");
        if(level==11)return k.equals("rpid") || k.equals("rpid_str") || k.equals("like") || k.equals("rcount");
        if(level==13)return k.equals("uname") || k.equals("avatar");
        return level==15 && k.equals("message") || level==CONTROL && k.equals("location") ||
            level==PHOTO && k.equals("img_src");
    }
    void field(Catalog page,int level,String k,String value){
        if(level==12 && wants(level,k) && VideoInfo.digits(value) && value.length()<=9)total=value;
        if(row==null)return;
        if(level==10 || level==PINS || level==GROUP){
            if(!pinned)seen++;
            add(page);row=null;return;
        }
        if(!wants(level,k) || "null".equals(value))return;
        if(level==11){
            if((k.equals("rpid")||k.equals("rpid_str")) && AuthData.id(value))row.rpid=value;
            if(value.length()<=12 && VideoInfo.digits(value)){
                if(k.equals("like"))row.stat=value+" 赞";
                if(k.equals("rcount") && !"0".equals(value))row.time=value+" 回复";
            }
        }else if(level==13){
            if(k.equals("avatar"))row.picture=Item.face(value);
            else row.owner=Item.plain(value);
        }else if(level==15)row.title=Item.plain(value);
        else if(level==CONTROL && value.length()<=40)row.location=Item.plain(value);
        else if(level==PHOTO)row.addPhoto(value);
    }
    private void add(Catalog page){
        if(row.title.length()==0 && row.photos!=null)row.title="[图片]";
        if(row.title.length()==0 || pinned && row.rpid.length()==0)return;
        if(row.rpid.length()>0)for(int i=0;i<page.count;i++){
            if(!row.rpid.equals(page.items[i].rpid))continue;
            Item previous=page.items[i];
            if(previous.location.length()==0)previous.location=row.location;
            if(previous.picture.length()==0)previous.picture=row.picture;
            if(previous.photos==null)previous.photos=row.photos;
            if(!pinned || i<pins)return;
            row=previous;
            System.arraycopy(page.items,i+1,page.items,i,page.count-i-1);
            page.count--;break;
        }
        if(page.count>=page.items.length)return;
        row.pinned=pinned;
        if(pinned){
            System.arraycopy(page.items,pins,page.items,pins+1,page.count-pins);
            page.items[pins++]=row;page.count++;
        }else page.items[page.count++]=row;
    }
    boolean more(int page){return total.length()>0?Integer.parseInt(total)>page*Catalog.LIMIT:seen>=Catalog.LIMIT;}
}
