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
    static int rows(int style){return ROWS[style];}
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
    // Half-open rectangles. Drawing and touch use the same 624 x 330 content area.
    static int left(int style,int cell){return 8+cell%columns(style)*(624/columns(style));}
    static int y(int style,int cell){return 111+cell/columns(style)*(330/rows(style));}
    static int inset(int style,int row,int count){
        int cols=columns(style);
        return Math.max(0,cols-Math.max(0,count-row*cols))*(312/cols);
    }
    static int hit(int style,int x,int y){return hit(style,x,y,size(style));}
    static int hit(int style,int x,int y,int count){
        if(x<8 || x>=632 || y<111 || y>=441)return -1;
        int w=624/columns(style),h=330/rows(style);
        x-=inset(style,(y-111)/h,count);
        if(x<8 || (x-8)%w<3 || (x-8)%w>=w-3 || (y-111)%h<2 || (y-111)%h>=h-2)return -1;
        int cell=(y-111)/h*columns(style)+(x-8)/w;
        return cell<count?cell:-1;
    }
}
