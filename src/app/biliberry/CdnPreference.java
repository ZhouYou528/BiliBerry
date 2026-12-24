package app.biliberry;

/** Small in-session history of time to validated media response. No URLs or speculative connections. */
final class CdnPreference {
    private final String[] hosts=new String[6];
    private final long[] observed=new long[6];
    private final int[] cost=new int[6];
    private int cursor;
    private int index(String host){
        for(int i=0;i<hosts.length;i++)if(host.equals(hosts[i]))return i;
        return -1;
    }
    private int score(String host,long now){
        int slot=index(host);
        if(slot<0)return 0;
        long age=now-observed[slot];
        if(age<0 || age>=(cost[slot]<0?120000:900000))return 0;
        return cost[slot];
    }
    synchronized void record(String host,long elapsed,long now){
        if(!MediaUrl.allowed(host))return;
        int old=score(host,now),slot=index(host);
        if(slot<0){slot=cursor;cursor=(cursor+1)%hosts.length;}
        int ms=elapsed<0?-1:(int)Math.max(1L,Math.min(elapsed,60000L));
        cost[slot]=old>0 && ms>0?(old*2+ms)/3:ms;
        // Avoid retaining the backing string of a signed URL on CLDC VMs.
        hosts[slot]=new String(host.toCharArray());observed[slot]=now;
    }
    synchronized boolean preferBackup(String primary,String backup,long now){
        if(primary.equals(backup) || !MediaUrl.allowed(backup))return false;
        int a=score(primary,now),b=score(backup,now);
        if(b<0 || a==0)return false;
        if(a<0)return true;
        if(b==0)return a>=3000;
        return b+Math.max(200,a/6)<a;
    }
}
