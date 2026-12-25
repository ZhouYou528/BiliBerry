package app.biliberry;

import net.rim.device.api.system.Bitmap;

/** On-demand first page, text only. No secondary screen or player restart. */
final class PlayerComments implements FeedTarget {
    private final PlayerBar bar;
    private FeedTask job;
    private String[] lines;
    private String status="等待视频缓冲";
    private int index,attempts,part,parts;
    private final int[] breaks=new int[33];
    private String visible;
    private final net.rim.device.api.ui.Font font;
    private boolean pending=true;
    PlayerComments(PlayerBar owner,net.rim.device.api.ui.Font type){bar=owner;font=type;}
    void close(){
        if(job!=null)job.cancel();
        job=null;lines=null;visible=null;pending=false;
    }
    String line(){return visible==null?status:visible;}
    private static String shortText(String text,int limit){
        if(text.length()<=limit)return text;
        int end=limit-1;
        char c=text.charAt(end-1);
        return text.substring(0,c>=0xd800 && c<=0xdbff?end-1:end)+"…";
    }
    private void select(int row,boolean last){
        index=row;parts=0;
        String s=lines[row];
        while(parts<breaks.length-1 && breaks[parts]<s.length()){
            int pos=FeedPanel.fit(font,s,breaks[parts],375);
            breaks[++parts]=pos;
        }
        part=last?parts-1:0;
        update();
    }
    private void update(){
        visible=lines[index].substring(breaks[part],breaks[part+1]);bar.refresh();
    }
    void move(int step){
        if(lines==null)return;
        if(part+step>=0 && part+step<parts){part+=step;update();}
        else select((index+step+lines.length)%lines.length,step<0);
    }
    void tick(BiliBerry app,Playback view,String aid,boolean free){
        if(job!=null && !view.canLoadText(true)){
            job.cancel();job=null;pending=attempts<2;
            status=pending?"等待视频缓冲":"视频优先，按 C 关闭后重试";bar.refresh();
        }
        if(!pending || !free || !view.canLoadText(false))return;
        pending=false;
        if(!CoverCache.room()){status="内存不足，暂不加载评论";bar.refresh();return;}
        Catalog page=new Catalog(Catalog.COMMENTS,aid,1);
        page.duringPlayback=true;
        job=new FeedTask(app,this,page,null);attempts++;status="正在加载热评…";
        try{job.start();}catch(Throwable unavailable){job=null;status="暂时无法加载评论";}
        bar.refresh();
    }
    public void cover(FeedTask task,String path,Bitmap image){}
    public void finish(FeedTask task,Catalog page,boolean cover,String error){
        if(job!=task)return;
        job=null;
        if(error!=null)status="评论加载失败，按 C 关闭后重试";
        else if(page.count==0)status="暂无热评";
        else{
            lines=new String[page.count];
            for(int i=0;i<page.count;i++){
                Item row=page.items[i];
                String name=shortText(row.owner,8);
                String title=shortText(row.title,240);
                lines[i]=(i+1)+"/"+page.count+"  "+(row.pinned?"置顶 · ":"")+name+"  "+title;
            }
            select(0,false);return;
        }
        bar.refresh();
    }
}
