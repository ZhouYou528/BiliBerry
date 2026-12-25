package app.biliberry;

import java.io.IOException;

/** Fixed public catalog routes. No path or parameter names are taken from a response. */
final class Discovery {
    static final String[] ZONES={"科技","游戏","美食","知识","音乐","动画","影视","生活","运动","汽车","动物圈","舞蹈"};
    static final String[] IDS={"188","4","211","36","3","1","181","160","234","223","217","129"};
    static final String[] SEARCH={"综合","最多播放","最新发布","最多弹幕","最多收藏"};
    static final String[] UPLOAD={"最新发布","最多播放","最多收藏"};
    private static final String[] VIDEO_ORDER={"","click","pubdate","dm","stow"};
    private static final String[] UP_ORDER={"pubdate","click","stow"};
    static String zone(String rid){
        for(int i=0;i<IDS.length;i++)if(IDS[i].equals(rid))return ZONES[i];
        return "";
    }
    static String uploadOrder(int n)throws IOException{
        if(n<0 || n>=UP_ORDER.length)throw new IOException("order");
        return UP_ORDER[n];
    }
    static String search(Catalog page)throws IOException{
        String term=page.query;
        if(term.trim().length()==0 || term.length()>48 || page.sort<0 || page.sort>=VIDEO_ORDER.length)
            throw new IOException("search");
        boolean users=page.mode==Catalog.USERS;
        return "/x/web-interface/search/type?search_type="+(users?"bili_user":"video")+
            "&page="+page.page+"&page_size=20&keyword="+Catalog.encode(term)+
            (users || page.sort==0?"":"&order="+VIDEO_ORDER[page.sort]);
    }
    static String card(String mid)throws IOException{
        if(!AuthData.id(mid))throw new IOException("mid");
        return "/x/web-interface/card?mid="+mid+"&photo=0";
    }
    static String path(Catalog c)throws IOException{
        String q=c.query;
        int p=c.page;
        switch(c.mode){
        case Catalog.REGION:
            if(zone(q).length()>0)return "/x/web-interface/newlist?rid="+q+"&pn="+p+"&ps=10";
            break;
        case Catalog.RANK:
            if(p==1)return "/x/web-interface/ranking/v2?rid=0&type=all";
            break;
        case Catalog.TRENDS:
            if(p==1)return "/x/web-interface/search/square?limit=10";
            break;
        case Catalog.CARD:
            if(p==1)return card(q);
            break;
        case Catalog.PUBLIC_VIDEOS:
            if(AuthData.id(q))return "/x/space/arc/search?mid="+q+"&order="+uploadOrder(c.sort)+"&pn="+p+"&ps=10";
            break;
        case Catalog.PUBLIC_POSTS:
            if(AuthData.id(c.author) && p<=100 && (p==1?q.length()==0:AuthData.id(q)))
                return "/x/polymer/web-dynamic/v1/feed/space?host_mid="+c.author+"&timezone_offset=-480"+
                    (p==1?"":"&offset="+q);
            break;
        case Catalog.LIBRARY:
            if(AuthData.id(q))return "/x/polymer/web-space/seasons_series_list?mid="+q+"&page_num="+p+"&page_size=10";
            break;
        case Catalog.SEASON:case Catalog.SERIES:
            int at=q.indexOf('/');
            if(at<=0)break;
            String mid=q.substring(0,at),id=q.substring(at+1);
            if(!AuthData.id(mid)||!AuthData.id(id))break;
            if(c.mode==Catalog.SEASON)return "/x/polymer/web-space/seasons_archives_list?mid="+mid+
                "&season_id="+id+"&page_num="+p+"&page_size=10";
            return "/x/series/archives?mid="+mid+"&series_id="+id+"&pn="+p+"&ps=10&sort=asc";
        }
        throw new IOException("discovery route");
    }
}

/** Small profile summary. Unknown account state must never enable a write. */
final class CreatorInfo {
    String mid="",name="",sign="",face="",level="",fans="—",following="—",videos="—",likes="—";
    int relation=-1;
    int child(int level,String key){
        if(level==2 && key.equals("card"))return 41;
        if(level==41 && key.equals("level_info"))return 42;
        return 0;
    }
    boolean wants(int level,String k){
        if(level==2)return k.equals("following")||k.equals("follower")||k.equals("archive_count")||k.equals("like_num");
        if(level==41)return k.equals("mid")||k.equals("name")||k.equals("sign")||k.equals("face")||
            k.equals("attention")||k.equals("fans");
        return level==42 && k.equals("current_level");
    }
    void field(int l,String k,String v){
        if(!wants(l,k) || v.equals("null"))return;
        if(l==41){
            if(k.equals("mid") && AuthData.id(v))mid=v;
            if(k.equals("name"))name=Item.plain(v);
            if(k.equals("sign"))sign=Item.plain(v);
            if(k.equals("face"))face=Item.face(v);
            if(k.equals("attention") && VideoInfo.digits(v))following=v;
            if(k.equals("fans") && VideoInfo.digits(v) && fans.equals("—"))fans=v;
        }else if(l==2 && k.equals("following")){
            if(v.equals("true")||v.equals("1"))relation=1;
            else if(v.equals("false")||v.equals("0"))relation=0;
        }else if(VideoInfo.digits(v) && v.length()<=13){
            if(k.equals("follower"))fans=v;
            if(k.equals("archive_count"))videos=v;
            if(k.equals("like_num"))likes=v;
            if(k.equals("current_level"))level="LV"+v;
        }
    }
}
