package app.biliberry;

/** Read one space timeline entry and at most one quoted entry, without a JSON tree. */
final class SpacePost {
    private static final int ROOT=11,MODULES=25,AUTHOR=26,BODY=27,DESC=28,MAJOR=29,
        ARCHIVE=30,ARTICLE=31,QUOTE=32,QUOTE_MODULES=33,QUOTE_BODY=34,QUOTE_DESC=35,
        QUOTE_MAJOR=36,QUOTE_TITLE=37,QUOTE_ARCHIVE=38,BASIC=60,DRAW=61,IMAGES=62,IMAGE=63,
        QUOTE_DRAW=64,QUOTE_IMAGES=65,QUOTE_IMAGE=66,STATS=67;
    private String author,object,category,resource,major;
    private Photos quotedPhotos;
    private String type,body,title,quoted,quotedTitle,quotedBv,quotedPicture;
    private boolean hidden,quoteHidden;
    void start(){
        type=body=title=quoted=quotedTitle=quotedBv=quotedPicture="";
        hidden=quoteHidden=false;
        author=object=category=resource=major="";
        quotedPhotos=null;
    }
    int child(int level,String k){
        if(level==ROOT){
            if(k.equals("modules"))return MODULES;
            if(k.equals("orig"))return QUOTE;
            if(k.equals("basic"))return BASIC;
        }
        if((level==MAJOR || level==QUOTE_MAJOR) && k.equals("draw"))return level==MAJOR?DRAW:QUOTE_DRAW;
        if((level==DRAW || level==QUOTE_DRAW) && k.equals("items"))return level==DRAW?IMAGES:QUOTE_IMAGES;
        if(level==IMAGES || level==QUOTE_IMAGES)return level==IMAGES?IMAGE:QUOTE_IMAGE;
        if(level==ARCHIVE && k.equals("stat"))return STATS;
        if(level==QUOTE && k.equals("modules"))return QUOTE_MODULES;
        if(level==MODULES && k.equals("module_author"))return AUTHOR;
        if((level==MODULES || level==QUOTE_MODULES) && k.equals("module_dynamic"))
            return level==MODULES?BODY:QUOTE_BODY;
        if(level==BODY || level==QUOTE_BODY){
            if(k.equals("desc"))return level==BODY?DESC:QUOTE_DESC;
            if(k.equals("major"))return level==BODY?MAJOR:QUOTE_MAJOR;
        }
        if((level==MAJOR || level==QUOTE_MAJOR) && k.equals("archive"))
            return level==MAJOR?ARCHIVE:QUOTE_ARCHIVE;
        if((level==MAJOR || level==QUOTE_MAJOR) && (k.equals("article") || k.equals("common")))
            return level==MAJOR?ARTICLE:QUOTE_TITLE;
        return 0;
    }
    boolean wants(int level,String k){
        if(level==ROOT)return k.equals("type") || k.equals("visible") || k.equals("id_str");
        if(level==QUOTE)return k.equals("visible");
        if(level==BASIC)return k.equals("comment_type") || k.equals("comment_id_str") || k.equals("rid_str");
        if(level==MAJOR)return k.equals("type");
        if(level==IMAGE || level==QUOTE_IMAGE)return k.equals("src");
        if(level==AUTHOR)return k.equals("name") || k.equals("pub_time");
        if(level==STATS)return k.equals("play");
        if(level==ARCHIVE && k.equals("duration_text"))return true;
        if(level==DESC || level==QUOTE_DESC)return k.equals("text");
        if(level==ARTICLE || level==QUOTE_TITLE)return k.equals("title");
        return (level==ARCHIVE || level==QUOTE_ARCHIVE) && (k.equals("title") || k.equals("bvid") || k.equals("cover"));
    }
    void field(int level,String k,String value,Item row){
        if(!wants(level,k) || "null".equals(value))return;
        if(level==ROOT){
            if(k.equals("id_str") && AuthData.id(value))row.entryId=value;
            if(k.equals("visible"))hidden=!value.equals("true");
            if(k.equals("type"))type=value;
        }else if(level==QUOTE)quoteHidden=!value.equals("true");
        else if(level==AUTHOR){
            if(k.equals("name"))author=Item.plain(value);
            else row.stat=Item.plain(value);
        }else if(level==BASIC){
            if(k.equals("comment_type"))category=value;
            else if(k.equals("comment_id_str"))object=value;
            else resource=value;
        }else if(level==MAJOR)major=value;
        else if(level==IMAGE)row.addPhoto(value);
        else if(level==QUOTE_IMAGE){
            if(quotedPhotos==null)quotedPhotos=new Photos();
            quotedPhotos.add(Photos.path(value));
        }else if(level==ARCHIVE && k.equals("duration_text"))row.time=Item.time(value);
        else if(level==STATS && row.stat.length()==0)row.stat=Catalog.views(value);
        else if(level==DESC)body=Item.plain(value);
        else if(level==QUOTE_DESC)quoted=Item.plain(value);
        else if(level==QUOTE_TITLE || level==QUOTE_ARCHIVE){
            if(k.equals("title"))quotedTitle=Item.title(value);
            else if(k.equals("bvid") && value.equals(VideoInfo.normalize(value)))quotedBv=value;
            else if(k.equals("cover"))quotedPicture=Item.picture(value);
        }else if(k.equals("title"))title=Item.title(value);
        else if(k.equals("bvid") && value.equals(VideoInfo.normalize(value)))row.bv=value;
        else if(k.equals("cover"))row.picture=Item.picture(value);
    }
    private static String combine(String a,String b){
        if(a.length()==0)return b;
        return b.length()==0 || a.equals(b)?a:a+" · "+b;
    }
    boolean accept(Item row,boolean feed){
        if(hidden)return false;
        if(feed && row.entryId.length()==0 && major.equals("MAJOR_TYPE_ARCHIVE"))row.entryId=row.bv;
        if(row.entryId.length()==0)return false;
        if(!AuthData.id(object))object=resource;
        if(Discussion.supported(category) && AuthData.id(object))row.discussion=category+":"+object;
        row.owner=row.bv.length()>0?"视频":type.equals("DYNAMIC_TYPE_DRAW")?"图文":
            type.equals("DYNAMIC_TYPE_FORWARD")?"转发":type.equals("DYNAMIC_TYPE_ARTICLE")?"专栏":"动态";
        row.title=combine(body,title);
        if(type.equals("DYNAMIC_TYPE_FORWARD") && !quoteHidden){
            // Visibility may follow the archive in the response.
            if(row.bv.length()==0 && quotedBv.length()>0){
                row.bv=quotedBv;row.picture=quotedPicture;row.owner="转发视频";
            }
            if(row.photos==null && quotedPhotos!=null && quotedPhotos.count>0)row.photos=quotedPhotos;
            String excerpt=combine(quoted,quotedTitle);
            if(excerpt.length()>0)row.title=combine(row.title,"原动态  "+excerpt);
        }
        if(row.title.length()==0){
            if(type.equals("DYNAMIC_TYPE_DRAW"))row.title="图片动态";
            else if(type.equals("DYNAMIC_TYPE_FORWARD"))row.title="转发动态";
            else return false;
        }
        if(row.photos!=null && row.picture.length()==0)row.picture=row.photos.thumb();
        if(feed && author.length()>0)row.owner=author+(row.owner.equals("视频")?"":" · "+row.owner);
        return true;
    }
}
