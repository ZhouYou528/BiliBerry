package app.biliberry;

import javax.microedition.rms.RecordStore;

/** Local player preferences. Change in memory while editing and persist once on exit. */
final class PlayerPrefs {
    private static final String STORE="BiliBerryPlayer";
    static final String[] NAMES={"显示","不透明度","占屏比","字号","速度"};
    private static final String[][] VALUES={
        {"关闭","画面滚动","底栏显示"},{"40%","60%","80%","100%"},
        {"顶部 1/4","上半屏","上方 3/4","全屏"},{"小","中","大"},
        {"快 · 6 秒","适中 · 8 秒","舒缓 · 10 秒","慢 · 12 秒"}
    };
    private final byte[] values={0,1,0,1,2};
    private boolean dirty;
    PlayerPrefs(){
        RecordStore store=null;
        try{
            store=RecordStore.openRecordStore(STORE,false);
            if(store.getNumRecords()==0)return;
            byte[] data=store.getRecord(1);
            if(data.length!=values.length)return;
            for(int i=0;i<data.length;i++)if(data[i]<0 || data[i]>=VALUES[i].length)return;
            System.arraycopy(data,0,values,0,data.length);
        }catch(Exception absent){}
        finally{close(store);}
    }
    private static void close(RecordStore store){
        if(store!=null)try{store.closeRecordStore();}catch(Exception ignored){}
    }
    int mode(){return values[0];}
    int alpha(){return 102+51*values[1];}
    int height(){return 90*(values[2]+1);}
    int font(){return 17+4*values[3];}
    int period(){return 6000+2000*values[4];}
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
