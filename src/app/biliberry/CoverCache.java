package app.biliberry;

import net.rim.device.api.system.Bitmap;

/** UI-thread only. One pool shared by all lists and the detail view. */
final class CoverCache {
    private final Bitmap[] images=new Bitmap[6];
    private final String[] keys=new String[6];
    private int write;
    Bitmap get(String path){
        for(int i=0;i<keys.length;i++)if(path.equals(keys[i]))return images[i];
        return null;
    }
    void put(String path,Bitmap image,Catalog visible,int top){
        if(get(path)!=null)return;
        for(int n=0;n<keys.length;n++){
            int slot=write;write=(slot+1)%keys.length;
            boolean onScreen=false;
            if(visible!=null)for(int i=top;i<Math.min(top+3,visible.count);i++)
                if(visible.items[i].picture.equals(keys[slot]))onScreen=true;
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
