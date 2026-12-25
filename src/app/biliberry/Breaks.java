package app.biliberry;

/** Counts time playing, not media position or time spent reading a menu.
 * The reminder is optional. Youth mode also enforces a local viewing break. */
final class Breaks {
    private static final String STORE="BiliBerryBreak";
    private static long watched,reminder,until;
    static synchronized void reset(){watched=reminder=until=0;persist();}
    static synchronized void load(){
        if(!Preferences.youth())return;
        try{
            byte[] raw=PrivateStore.read(STORE);
            if(raw==null || raw.length!=16)return;
            java.io.DataInputStream in=new java.io.DataInputStream(new java.io.ByteArrayInputStream(raw));
            watched=Math.max(0L,Math.min(1200000L,in.readLong()));
            until=Math.min(System.currentTimeMillis()+300000L,in.readLong());
        }catch(Exception ignored){}
    }
    static synchronized void persist(){
        try{
            java.io.ByteArrayOutputStream raw=new java.io.ByteArrayOutputStream();
            java.io.DataOutputStream out=new java.io.DataOutputStream(raw);
            out.writeLong(watched);out.writeLong(until);out.flush();
            PrivateStore.write(STORE,raw.toByteArray());
        }catch(Exception ignored){}
    }
    static boolean blocked(){return blockedAt(System.currentTimeMillis());}
    static synchronized boolean blockedAt(long now){return Preferences.youth() && now<until;}
    static String pauseText(){return "青少年模式 · 请休息 "+Math.max(1L,(until-System.currentTimeMillis()+59999L)/60000L)+" 分钟";}
    static synchronized int advance(long delta,long now){
        if(delta<=0)return 0;
        if(Preferences.youth()){
            if(blockedAt(now))return 2;
            long before=watched;watched+=delta;
            if(watched>=1200000L){
                watched=reminder=0;until=now+300000L;persist();return 2;
            }
            if(before/60000L!=watched/60000L)persist();
        }
        int period=Preferences.get(Preferences.REST)*900000;
        if(period>0 && (reminder+=delta)>=period){reminder=0;return 1;}
        return 0;
    }
}
