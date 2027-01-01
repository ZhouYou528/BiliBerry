package app.biliberry;

import net.rim.device.api.ui.Graphics;

/** Removed before the video surface is attached, never repainted on pause. */
final class LoadingPanel extends BerryField {
    private final String title;
    private String message="正在准备视频";
    private int step,percent=-1;
    void buffering(int filled,int target){
        if(step>2 || target<=0)return;
        percent=Math.min(100,(int)(100L*filled/target));
        update(2,"正在缓冲   "+(filled/1024)+" / "+(target/1024)+" KiB   "+percent+"%");
    }
    private final String[] stages={"播放信息","视频连接","预缓冲","播放器"};
    LoadingPanel(String name){title=name;}
    void update(int next,String text){
        if(next<step)return;
        step=next;message=text;invalidate();
    }
    protected void paint(Graphics g){
        int w=Layout.W;
        head(g,"360p    /    Wi-Fi");
        int dy=Layout.tall()?(Layout.dh()-66-43-330)/2:0;
        text(g,"即将播放",22,94+dy,w-44,key,Pink.WINE);
        text(g,title,22,133+dy,w-44,med,Pink.INK);
        card(g,20,195+dy,w-40,170,Pink.WHITE,Pink.LINE);
        text(g,message,42,219+dy,w-133,step==2?small:med,Pink.INK);
        right(g,(step+1)+" / 4",w-42,221+dy,small,Pink.SECOND);
        int slot=(w-72)/4;
        for(int i=0;i<4;i++){
            int x=42+slot*i;
            boolean filling=i==2 && step==2 && percent>=0;
            rect(g,x,280+dy,slot-12,7,i<=step && !filling?Pink.MAIN:Pink.LINE);
            if(filling && percent>0)rect(g,x,280+dy,(slot-12)*percent/100,7,Pink.MAIN);
            text(g,stages[i],x,302+dy,slot-12,small,i==step?Pink.WINE:Pink.SECOND);
        }
        text(g,"空格 暂停 / 继续     F 全屏     D 弹幕     M 弹幕设置",22,387+dy,w-44,small,Pink.SECOND);
    }
}
