package app.biliberry;

import net.rim.device.api.ui.Graphics;

/** Removed before the video surface is attached, never repainted on pause. */
final class LoadingPanel extends BerryField {
    private final String title;
    private String message="正在准备视频";
    private int step;
    private final String[] stages={"播放信息","视频连接","预缓冲","播放器"};
    LoadingPanel(String name){title=name;}
    void update(int next,String text){
        if(next<step)return;
        step=next;message=text;invalidate();
    }
    protected void paint(Graphics g){
        int w=getWidth();
        head(g,"360p    /    Wi-Fi");
        text(g,"即将播放",22,94,w-44,key,Pink.WINE);
        text(g,title,22,133,w-44,med,Pink.INK);
        card(g,20,195,w-40,170,Pink.WHITE,Pink.LINE);
        text(g,message,42,219,w-133,step==2?small:med,Pink.INK);
        right(g,(step+1)+" / 4",w-42,221,small,Pink.SECOND);
        int slot=(w-72)/4;
        for(int i=0;i<4;i++){
            int x=42+slot*i;
            rect(g,x,280,slot-12,7,i<=step?Pink.MAIN:Pink.LINE);
            text(g,stages[i],x,302,slot-12,small,i==step?Pink.WINE:Pink.SECOND);
        }
        text(g,"播放时按空格暂停或继续",22,387,w-44,small,Pink.SECOND);
    }
}
