package app.biliberry;

import net.rim.device.api.ui.*;
import net.rim.device.api.system.Bitmap;

/** Share the 128x72 list JPEGs. Only the large layouts need temporary display copies. */
final class GridView {
    private static final int INK=0x24232B,ROSE=0xB82B5D;
    private final BerryField view;
    private Font caption,stamp;
    private int fontRevision=-1;
    private void fonts(){
        int r=Layout.revision();
        if(r==fontRevision)return;
        fontRevision=r;
        caption=Layout.font(Font.PLAIN,17);
        stamp=Layout.font(Font.BOLD,14);
    }
    private Bitmap[] tiles;
    private boolean low;
    GridView(BerryField owner){view=owner;fonts();}
    void clear(){tiles=null;low=false;}
    private static int width(int style){return style==1?224:style==2?192:128;}
    void prepare(int style,int cell,Bitmap small){
        int w=width(style);
        if(small==null || w==128 || low || cell<0 || cell>=FeedLayout.size(style))return;
        try{
            if(tiles==null)tiles=new Bitmap[FeedLayout.size(style)];
            if(tiles[cell]!=null)return;
            Bitmap result=new Bitmap(w,w*9/16);
            small.scaleInto(result,Bitmap.FILTER_BILINEAR);
            tiles[cell]=result;
        }catch(OutOfMemoryError e){tiles=null;low=true;}
        catch(RuntimeException e){tiles=null;low=true;}
    }
    void draw(Graphics g,int style,int cell,Item item,Bitmap small,boolean chosen,int number,int count){
        fonts();
        int x=FeedLayout.left(style,cell)+3+FeedLayout.inset(style,cell/FeedLayout.columns(style),count),y=FeedLayout.y(style,cell)+2;
        int w=624/FeedLayout.columns(style)-6,h=FeedLayout.cellHeight(style)-4;
        if(chosen){
            view.card(g,x,y,w,h,Pink.FOCUS,Pink.MAIN);
            view.strokeRound(g,x+1,y+1,w-3,h-3,17,Pink.MAIN);
        }else view.card(g,x,y,w,h,Pink.WHITE,0xEEEAF0);
        Bitmap image=tiles==null?null:tiles[cell];
        int iw=image==null && small!=null?128:width(style),ih=iw*9/16;
        if(image==null)image=small;
        int left=x+(w-iw)/2,top=y+5+(width(style)*9/16-ih)/2;
        if(image==null){
            view.fillRound(g,left,top,iw,ih,10,0xF7EDF2);
            view.text(g,""+number,left+11,top+7,iw-22,view.key,0xBE8FA1);
        }else view.image(g,left,top,iw,ih,image);
        if(item.time.length()>0){
            int badge=Math.min(iw-6,view.adv(stamp,item.time)+10);
            int bx=left+iw-badge-3,by=top+ih-22;
            view.fillRound(g,bx,by,badge,19,7,0x342930);
            view.text(g,item.time,bx+5,by+1,badge-8,stamp,Pink.WHITE);
        }
        int color=chosen?ROSE:INK,ty=y+width(style)*9/16+8;
        String title=item.title;
        if(style==2){
            if(item.gridBreak==0)item.gridBreak=FeedPanel.fit(caption,title,0,w-16);
            int end=item.gridBreak;
            view.rawText(g,title.substring(0,end),x+8,ty,w-16,caption,color);
            if(end<title.length())view.rawText(g,title.substring(end,Math.min(end+48,title.length())),x+8,ty+20,w-16,caption,color);
            else view.rawText(g,item.owner,x+8,ty+20,w-16,stamp,Pink.SECOND);
        }else view.rawText(g,title,x+9,ty,w-18,style==1?view.small:caption,color);
    }
    static void diagram(Graphics g,int style,int x,int y,int color){
        int cols=FeedLayout.columns(style),rows=FeedLayout.rows(style);
        int w=54/cols,h=42/rows,rgb=Pink.tone(color),rad=Layout.radius(5);
        for(int n=0;n<cols*rows;n++){
            g.setColor(rgb);
            g.fillRoundRect(Layout.sx(x+n%cols*w),Layout.sy(y+n/cols*h),Math.max(1,Layout.sx(w-4)),Math.max(1,Layout.sy(h-4)),rad,rad);
        }
    }
}
