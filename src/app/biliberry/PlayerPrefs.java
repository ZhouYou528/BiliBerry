package app.biliberry;

import javax.microedition.rms.RecordStore;

/** Local player preferences. Change in memory while editing and persist once on exit. */
final class PlayerPrefs {
    private static final String STORE="BiliBerryPlayer";
    static final String[] NAMES={"弹幕","显示位置","不透明度","画面占比","字号","滚动速度","弹幕颜色"};
    private static final String[][] VALUES={
        {"关闭","开启"},{"底栏","画面滚动"},{"40%","60%","80%","100%"},
        {"顶部 1/4","上半屏","上方 3/4","全屏"},{"小","中","大"},
        {"快 · 6 秒","适中 · 8 秒","舒缓 · 10 秒","慢 · 12 秒"},
        {"原色","纯白","樱花粉","天空蓝","薄荷绿","暖黄"}
    };
    private static final int[] COLORS={0,0xFFFFFF,0xFF91B5,0x80D9FF,0x85F4C7,0xFFE680};
    private final byte[] values={0,0,1,0,1,2,0,0};
    private boolean dirty;
    PlayerPrefs(){
        RecordStore store=null;
        try{
            store=RecordStore.openRecordStore(STORE,false);
            if(store.getNumRecords()==0)return;
            byte[] data=store.getRecord(1);
            // 0.9.4 used a single three-way switch. Keep its selection and all four style values.
            if(data.length==5){
                if(data[0]<0 || data[0]>2)return;
                byte[] next=new byte[6];
                next[0]=(byte)(data[0]==0?0:1);
                next[1]=(byte)(data[0]==1?1:0);
                System.arraycopy(data,1,next,2,4);data=next;
            }
            if(data.length!=6 && data.length!=7 && data.length!=values.length)return;
            for(int i=0;i<data.length;i++)if(data[i]<0 || data[i]>=(i==7?2:VALUES[i].length))return;
            System.arraycopy(data,0,values,0,data.length);
        }catch(Exception absent){}
        finally{close(store);}
    }
    private static void close(RecordStore store){
        if(store!=null)try{store.closeRecordStore();}catch(Exception ignored){}
    }
    boolean autoplay(){return values[7]!=0;}
    boolean toggleAuto(){
        values[7]=(byte)(autoplay()?0:1);dirty=true;
        return save();
    }
    boolean enabled(){return values[0]!=0;}
    boolean onVideo(){return values[1]==1;}
    int mode(){return enabled()?(onVideo()?1:2):0;}
    int alpha(){return 102+51*values[2];}
    int height(){return 90*(values[3]+1);}
    int font(){return 17+4*values[4];}
    int period(){return 6000+2000*values[5];}
    int color(int original){return values[6]==0?original:COLORS[values[6]];}
    static boolean dark(int rgb){
        return (rgb>>16)*3+((rgb>>8)&255)*6+(rgb&255)<890;
    }
    String label(int index){return VALUES[index][values[index]];}
    void change(int index,int step){
        int n=VALUES[index].length;
        values[index]=(byte)((values[index]+n+step)%n);
        dirty=true;
    }
    boolean save(){
        if(!dirty)return true;
        RecordStore store=null;
        try{
            store=RecordStore.openRecordStore(STORE,true);
            if(store.getNumRecords()==0)store.addRecord(values,0,values.length);
            else store.setRecord(1,values,0,values.length);
            dirty=false;return true;
        }catch(Exception denied){return false;}
        finally{close(store);}
    }
}
