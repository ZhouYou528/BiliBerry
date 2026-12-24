package app.biliberry;

/** A bounded window of metadata. API page and cursor belong to the newest
 * response. Screen offsets are absolute, independent of API batch sizes. */
final class FeedPages {
    // Evict a multiple of all four screen sizes, keeping page boundaries stable.
    private static final int LIMIT=80,STRIDE=36;
    static int start(int index,int size){return index/size*size;}
    static int top(Catalog c,int start,int size){
        return Math.max(0,Math.min(start-c.base,c.count-size));
    }
    static boolean more(Catalog c,int start,int size){
        return start+size<c.base+c.count || c.more;
    }
    static Catalog join(Catalog old,Catalog batch){
        int first=old.count+batch.count>LIMIT?STRIDE:0;
        Catalog c=new Catalog(batch.mode,batch.query,batch.page,old.count-first+batch.count);
        c.base=old.base+first;
        c.more=batch.more;c.offset=batch.offset;
        c.count=old.count-first;
        System.arraycopy(old.items,first,c.items,0,c.count);
        for(int i=0;i<batch.count;i++){
            Item row=batch.items[i];
            boolean duplicate=false;
            for(int j=0;j<old.count;j++){
                Item other=old.items[j];
                if(row.bv.equals(other.bv) && (batch.mode!=Catalog.HISTORY || row.watchCid.equals(other.watchCid))){
                    duplicate=true;break;
                }
            }
            if(!duplicate)c.items[c.count++]=row;
        }
        return c;
    }
}
