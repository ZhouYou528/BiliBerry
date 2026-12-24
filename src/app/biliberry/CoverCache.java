package app.biliberry;

import net.rim.device.api.system.Bitmap;

/** UI-thread only. One pool shared by all lists and the detail view. */
final class CoverCache {
    // One 3x3 screen plus the two adjacent screens. Never store scaled tiles here.
    private final Bitmap[] images=new Bitmap[27];
    private final String[] keys=new String[27];
    private int write,visibleCount=3,limit=3;
    int capacity(){return limit;}
    static boolean room(){return Runtime.getRuntime().freeMemory()>=3L*1024*1024;}
    void around(Catalog page,int top,int size,boolean neighbours){
        visibleCount=size;
        limit=neighbours?size*3:size;
        int first=neighbours?Math.max(0,top-size):top;
        int end=Math.min(page.count,top+(neighbours?size*2:size));
        int kept=0;
        // Compact before shrinking so a layout change cannot discard a visible tile.
        for(int i=0;i<keys.length;i++){
            if(keys[i]==null)continue;
            for(int n=first;n<end;n++){
                if(keys[i].equals(page.items[n].picture)){
                    keys[kept]=keys[i];images[kept++]=images[i];break;
                }
            }
        }
        for(int i=kept;i<keys.length;i++){images[i]=null;keys[i]=null;}
        write=kept%limit;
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
