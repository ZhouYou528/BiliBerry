package app.biliberry;

import javax.microedition.rms.RecordStore;

/** One display preference for the home video feeds, independent of the account. */
final class FeedLayout {
    static final String[] LABEL={"列表","2 列 × 2 行","3 列 × 2 行","3 列 × 3 行"};
    static final String[] DESCRIPTION={"3 条 · 标题和 UP 主","4 个视频 · 大封面","6 个视频 · 两行标题","9 个视频 · 紧凑"};
    private static final String STORE="BiliBerryView";
    private static final int[] COLUMNS={1,2,3,3},ROWS={3,2,2,3};
    private int last=2;
    private boolean grid;
    FeedLayout(){
        RecordStore store=null;
        try{
            store=RecordStore.openRecordStore(STORE,false);
            if(store.getNumRecords()==0)return;
            byte[] data=store.getRecord(1);
            if(data.length==2 && (data[0]==0 || data[0]==1) && data[1]>0 && data[1]<LABEL.length){
                grid=data[0]==1;last=data[1];
            }
        }catch(Exception unavailable){
            // First launch or storage denied. The list works without RMS access.
        }finally{close(store);}
    }
    private static void close(RecordStore store){
        if(store!=null)try{store.closeRecordStore();}catch(Exception ignored){}
    }
    int style(){return grid?last:0;}
    boolean select(int n){
        if(n<0 || n>=LABEL.length)return false;
        grid=n!=0;
        if(grid)last=n;
        RecordStore store=null;
        try{
            store=RecordStore.openRecordStore(STORE,true);
            byte[] data={(byte)(grid?1:0),(byte)last};
            if(store.getNumRecords()==0)store.addRecord(data,0,2);
            else store.setRecord(1,data,0,2);
            return true;
        }catch(Exception unavailable){return false;}
        finally{close(store);}
    }
    static int columns(int style){return COLUMNS[style];}
    static int top(){return 111;}
    static int bottom(){return Layout.dh()-39;}
    static int avail(){int a=bottom()-top();return a<120?120:a;}
    // Rows per page follow the design height: 3 rows on 640x480, 6 on 480x640 portrait.
    static int rows(int style){
        if(style==0){
            int r=avail()/110;
            return r<1?1:r;
        }
        int base=330/ROWS[style];
        int r=(avail()+base/2)/base;
        return r<ROWS[style]?ROWS[style]:r;
    }
    static int cellHeight(int style){
        int rows=rows(style),h=avail()/rows;
        if(style==0 && h<110)h=110;
        return h<60?60:h;
    }
    static int size(int style){return columns(style)*rows(style);}
    static int start(int style,int selected,int oldTop,int count){
        int page=size(style);
        if(style!=0)return selected/page*page;
        int top=Math.max(0,Math.min(oldTop,count-page));
        return Math.max(0,Math.min(selected,Math.max(top,selected-page+1)));
    }
    static int step(int style,int index,int count,int dx,int dy){
        int cols=columns(style);
        if(dy>0 && (index/cols+1)*cols>=count)return index;
        if(dy<0 && index<cols)return index;
        return Math.max(0,Math.min(count-1,index+(dy==0?(dx>0?1:-1):dy>0?cols:-cols)));
    }
    // Half-open rectangles. Drawing and touch share the same content area (624 x avail).
    static int left(int style,int cell){return 8+cell%columns(style)*(624/columns(style));}
    static int y(int style,int cell){return top()+cell/columns(style)*cellHeight(style);}
    static int inset(int style,int row,int count){
        int cols=columns(style);
        return Math.max(0,cols-Math.max(0,count-row*cols))*(312/cols);
    }
    static int hit(int style,int x,int y){return hit(style,x,y,size(style));}
    static int hit(int style,int x,int y,int count){
        int top=top(),bottom=bottom();
        if(x<8 || x>=632 || y<top || y>=bottom)return -1;
        int w=624/columns(style),h=cellHeight(style);
        x-=inset(style,(y-top)/h,count);
        if(x<8 || (x-8)%w<3 || (x-8)%w>=w-3 || (y-top)%h<2 || (y-top)%h>=h-2)return -1;
        int cell=(y-top)/h*columns(style)+(x-8)/w;
        return cell<count?cell:-1;
    }
}
