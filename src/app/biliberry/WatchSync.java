package app.biliberry;

/** A playback owns one of these. Never retain a screen, player, media buffer or a copied credential. */
final class WatchPoint {
    final Account account;
    final String aid,cid;
    int progress=-2,ack=-2;
    private long baseline,previous;
    private boolean played,paused,offered;
    private int second;
    WatchPoint(Account owner,VideoInfo video){
        account=owner!=null && AuthData.id(video.aid) && AuthData.id(video.cid)?owner:null;
        aid=video.aid;cid=video.cid;
    }
    void seek(long ms){baseline=ms;second=(int)(ms/1000L);}
    // The player's media clock must advance beyond the initial resume/seek position.
    int sample(long ms,long now,boolean pause){
        if(account==null || ms<0)return -2;
        if(ms>baseline && ms>=100)played=true;
        baseline=ms;
        second=(int)Math.min(99999999L,ms/1000L);
        boolean stopped=pause && !paused;
        paused=pause;
        if(!played || (!stopped && (pause || (offered?now-previous<30000L:second<5))))return -2;
        offered=true;previous=now;
        return second;
    }
    int last(boolean complete){
        if(account==null)return -2;
        return complete?-1:played?second:-2;
    }
}

/** A single low-priority writer. Keep the newest position per video and at most four in RAM. */
final class WatchSync implements Runnable {
    private final BiliBerry app;
    private final WatchPoint[] queue=new WatchPoint[4];
    private int count;
    private boolean blocked,running,interrupted;
    private WatchPoint current;
    private FeedSocket socket;
    WatchSync(BiliBerry app){this.app=app;}
    private void hold(){
        blocked=true;
        if(socket!=null && !interrupted){interrupted=true;socket.cancel();}
    }
    synchronized void reset(){
        hold();current=null;
        while(count>0)queue[--count]=null;
    }
    synchronized void begin(WatchPoint p){current=p;hold();}
    synchronized void busy(WatchPoint p){if(p==current)hold();}
    private void remove(int at){
        for(int i=at+1;i<count;i++)queue[i-1]=queue[i];
        queue[--count]=null;
    }
    private void offer(WatchPoint p,int second){
        if(second < -1 || p.account==null)return;
        for(int i=0;i<count;i++){
            WatchPoint old=queue[i];
            if(old==p){p.progress=second;return;}
            if(old.account==p.account && old.aid.equals(p.aid) && old.cid.equals(p.cid)){remove(i);break;}
        }
        if(second==p.ack)return;
        if(count==queue.length)remove(0);
        p.progress=second;queue[count++]=p;
    }
    synchronized void tick(WatchPoint p,boolean allow,int second){
        if(p!=current)return;
        if(!allow)hold();else blocked=false;
        offer(p,second);start();
    }
    synchronized void finish(WatchPoint p,boolean complete){
        if(current!=p)return;
        current=null;blocked=false;
        offer(p,p.last(complete));start();
    }
    private void start(){
        if(running || blocked || count==0)return;
        try{
            Thread t=new Thread(this);
            try{t.setPriority(Thread.MIN_PRIORITY);}catch(SecurityException unsupported){}
            running=true;t.start();
        }catch(Throwable unavailable){running=false;LogBook.note("HISTORY worker unavailable");}
    }
    public void run(){
        for(;;){
            WatchPoint p;int second;
            synchronized(this){
                if(blocked || count==0){running=false;return;}
                p=queue[0];second=p.progress;
                interrupted=false;
            }
            String status="OK";
            FeedSocket wire=null;
            try{
                wire=new FeedSocket(ApiTLS.HOST,false);
                synchronized(this){
                    if(blocked || count==0 || queue[0]!=p || p.progress!=second)continue;
                    socket=wire;
                }
                wire.reportHistory(p.account,p.aid,p.cid,second);
            }catch(Throwable error){
                String m=error.getMessage();
                status="API -101".equals(m) || "API -111".equals(m) || "LOGIN token".equals(m)
                    || "API -400".equals(m) || "HTTP 401".equals(m) || "HTTP 412".equals(m)?m:
                    wire!=null && wire.timeout?"timeout":"unavailable";
            }finally{if(wire!=null)wire.cancel();}
            synchronized(this){
                socket=null;
                if(count==0 || queue[0]!=p)continue;
                if(interrupted && !"OK".equals(status))continue;
                if("OK".equals(status))p.ack=second;
                if(p.progress!=second)continue;
                remove(0);
            }
            LogBook.note("HISTORY sync "+status);
            if("OK".equals(status)){
                try{app.historySaved(p,second);}catch(Throwable ignored){}
            }
        }
    }
}
