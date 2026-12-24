package app.biliberry;

import net.rim.device.api.system.Bitmap;

/** UI-thread only. One pool shared by all lists and the detail view. */
final class CoverCache {
    private final Bitmap[] images=new Bitmap[9];
    private final String[] keys=new String[9];
    private int write,visibleCount=3;
    int capacity(){return Math.max(6,visibleCount);}
    void window(int size){
        visibleCount=Math.min(keys.length,Math.max(1,size));
        int limit=capacity();
        if(write>=limit)write=0;
        for(int i=limit;i<keys.length;i++){images[i]=null;keys[i]=null;}
    }
    Bitmap get(String path){
        for(int i=0;i<keys.length;i++)if(path.equals(keys[i]))return images[i];
        return null;
    }
    void put(String path,Bitmap image,Catalog visible,int top){
        if(get(path)!=null)return;
        for(int n=0;n<capacity();n++){
            int slot=write;write=(slot+1)%capacity();
            boolean onScreen=false;
            if(keys[slot]!=null && visible!=null){
                int end=Math.min(top+visibleCount,visible.count);
                for(int i=top;i<end;i++){
                    Item item=visible.items[i];
                    if(item!=null && keys[slot].equals(item.picture)){onScreen=true;break;}
                }
            }
            if(!onScreen){keys[slot]=path;images[slot]=image;return;}
        }
    }
    void keep(String path){
        for(int i=0;i<keys.length;i++)
            if(!path.equals(keys[i])){images[i]=null;keys[i]=null;}
    }
    int count(){
        int n=0;
        for(int i=0;i<images.length;i++)if(images[i]!=null)n++;
        return n;
    }
    void clear(){
        for(int i=0;i<keys.length;i++){images[i]=null;keys[i]=null;}
        write=0;
    }
}
