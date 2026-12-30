package app.biliberry;

import java.io.*;
import javax.microedition.io.Connector;
import javax.microedition.io.file.FileConnection;

/** No filesystem scans. Only numeric names allocated in our persistent manifest are managed. */
final class Download {
    // Never read a path from RMS. Index 0 is also the only location used by 1.7.0.
    static final String[] ROOTS={"file:///SDCard/BiliBerry/","file:///store/home/user/BiliBerry/",
        "file:///store/home/user/documents/BiliBerry/"};
    final int root;
    volatile boolean unavailable;
    String id,cid,title,seconds,tag="";
    long stamp;
    volatile int size,bytes;
    volatile boolean complete,queued,owned;
    volatile String error="";
    Download(VideoInfo v,long name,int location){
        root=location;
        id=v.id;cid=v.cid;seconds=v.seconds;stamp=name;
        title=(v.multipart?"P"+(v.index+1)+" · ":"")+(v.multipart?v.partTitle():v.title);
        if(title.length()>80)title=title.substring(0,80);
    }
    Download(DataInputStream in,int version)throws IOException{
        root=version==1?0:in.readUnsignedByte();
        if(root>=ROOTS.length)throw new IOException("index");
        stamp=in.readLong();id=in.readUTF();cid=in.readUTF();seconds=in.readUTF();title=in.readUTF();
        size=in.readInt();tag=in.readUTF();owned=in.readBoolean();
        if(stamp<=0 || !id.equals(VideoInfo.normalize(id)) || !AuthData.id(cid) ||
           !VideoInfo.digits(seconds) || seconds.length()>8 || title.length()>80 || tag.length()>160 ||
           size<0 || size>536870912)throw new IOException("index");
    }
    void write(DataOutputStream out)throws IOException{
        out.writeByte(root);out.writeLong(stamp);out.writeUTF(id);out.writeUTF(cid);out.writeUTF(seconds);out.writeUTF(title);
        out.writeInt(size);out.writeUTF(tag);out.writeBoolean(owned);
    }
    String name(boolean done){return "BB"+stamp+(done?".mp4":".part");}
    String path(boolean done){return ROOTS[root]+name(done);}
    VideoInfo video(){
        VideoInfo v=new VideoInfo();v.id=id;v.cid=cid;v.title=title;v.seconds=seconds;
        if(complete)v.localPath=path(true);
        return v;
    }
    static FileConnection file(String path)throws IOException{
        return (FileConnection)Connector.open(path,Connector.READ_WRITE);
    }
    // Always resume from the original volume's actual file length.
    void inspect()throws IOException{
        complete=false;bytes=0;
        for(int i=0;i<2;i++){
            FileConnection f=file(path(i==0));
            try{
                if(!f.exists())continue;
                long actual=f.fileSize();
                if(!owned || actual<0 || actual>size || i==0 && (actual!=size || size==0))throw new IOException("changed");
                bytes=(int)actual;complete=i==0;return;
            }finally{f.close();}
        }
    }
    void erase()throws IOException{
        if(!owned)return;
        FileConnection f=file(path(complete));
        try{
            if(f.exists() && f.fileSize()==bytes)f.delete();
        }finally{f.close();}
    }
    static String space(long n){
        if(n<0)return "—";
        long unit=n>=1073741824L?1073741824L:1048576L;
        return (n/unit)+"."+(n%unit*10/unit)+(unit==1048576L?" MiB":" GiB");
    }
}

/** A single writer. Queues survive foreground playback interruptions, never restart silently at boot. */
final class Downloads implements Runnable {
    static final String STORE="BiliBerryDownloads";
    private final BiliBerry app;
    final Download[] items=new Download[8];
    volatile int count;
    volatile int destination=-1;
    volatile long free=-1,total=-1;
    volatile boolean ready;
    private volatile boolean priority;
    private boolean loaded,scan,redraw;
    private volatile boolean running;
    private Download remove;
    volatile Download current;
    private volatile MediaConnection pipe;
    volatile DownloadScreen view;
    Downloads(BiliBerry a){app=a;}
    private synchronized void load()throws Exception{
        if(loaded)return;
        byte[] data;
        try{data=PrivateStore.read(STORE,6144);}
        catch(javax.microedition.rms.RecordStoreNotFoundException firstRun){data=null;}
        if(data!=null){
            DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));
            int version=in.read();
            if(version!=1 && version!=2)throw new IOException("index");
            int n=in.read();if(n<0 || n>items.length)throw new IOException("index");
            for(int i=0;i<n;i++){
                items[i]=new Download(in,version);
                for(int j=0;j<i;j++)if(items[j].stamp==items[i].stamp)throw new IOException("index");
            }
            if(in.read()!=-1)throw new IOException("index");
            count=n;
        }
        loaded=true;
    }
    private synchronized void save()throws Exception{
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(buf);
        out.write(2);out.write(count);
        for(int i=0;i<count;i++)items[i].write(out);
        out.flush();PrivateStore.write(STORE,buf.toByteArray());
    }
    synchronized int find(VideoInfo v){
        if(v!=null)for(int i=0;i<count;i++)if(items[i].cid.equals(v.cid) && items[i].id.equals(v.id))return i;
        return -1;
    }
    synchronized String add(VideoInfo v){
        if(!ready || remove!=null || destination<0)return "请等待存储检查";
        if(v==null || !v.downloadable || !v.id.equals(VideoInfo.normalize(v.id)) ||
            !AuthData.id(v.cid) || !VideoInfo.digits(v.seconds) || v.seconds.length()>8)return "当前视频未开放下载";
        if(find(v)>=0)return "已在离线列表";
        if(count==items.length)return "列表已满，请删除旧任务";
        long stamp=Math.max(1L,System.currentTimeMillis());
        for(int i=0;i<count;i++)stamp=Math.max(stamp,items[i].stamp+1);
        Download d=new Download(v,stamp,destination);items[count++]=d;
        try{save();}catch(Exception failure){items[--count]=null;return "无法保存下载记录";}
        d.queued=true;start();return "已加入下载队列";
    }
    synchronized long used(){
        long result=0;
        for(int i=0;i<count;i++)result+=items[i].bytes;
        return result;
    }
    synchronized void show(DownloadScreen screen){
        view=screen;
        if(current==null && remove==null){scan=true;ready=false;}
        start();
    }
    boolean busy(){return running || priority;}
    synchronized void priority(boolean value){
        priority=value;
        if(value){if(pipe!=null)pipe.cancel();}
        else start();
    }
    synchronized void stopAll(){
        for(int i=0;i<count;i++)items[i].queued=false;
        priority(true);
    }
    synchronized void toggle(Download d){
        if(!ready || d.unavailable || d.complete || remove==d)return;
        d.queued=!d.queued;d.error="";
        if(d==current && pipe!=null)pipe.cancel();
        start();
    }
    synchronized boolean delete(Download d){
        if(!ready || remove!=null || current!=null || d==null || d.unavailable)return false;
        d.queued=false;remove=d;ready=false;start();return true;
    }
    private synchronized void start(){
        if(running || priority || !scan && remove==null && next()==null)return;
        running=true;
        try{new Thread(this).start();}catch(Throwable failure){running=false;notifyPage("无法启动下载线程");}
    }
    private Download next(){
        for(int i=0;i<count;i++)if(items[i].queued && !items[i].complete)return items[i];
        return null;
    }
    private synchronized void notifyPage(final String message){
        if(view==null || redraw && message.length()==0)return;
        redraw=true;
        app.invokeLater(new Runnable(){public void run(){
            synchronized(Downloads.this){redraw=false;}
            DownloadScreen page=view;if(page!=null)page.note(message);
        }});
    }
    // Only a new task may select another volume. Resume and delete stay on the saved path.
    private long storage(int root,boolean select)throws IOException{
        FileConnection folder=Download.file(Download.ROOTS[root]);
        try{
            if(!folder.exists() && select)folder.mkdir();
            if(!folder.exists() || !folder.isDirectory() || !folder.canWrite())throw new IOException("folder");
            long left=folder.availableSize();
            if(left<0)throw new IOException("volume");
            if(select || root==destination){
                total=folder.totalSize();free=left;
                if(select)destination=root;
            }
            return left;
        }finally{folder.close();}
    }
    private void inspect()throws Exception{
        destination=-1;free=total=-1;
        load();
        int online=0;
        for(int i=0;i<Download.ROOTS.length;i++){
            boolean select=destination<0;
            if(!select){
                int j=0;while(j<count && items[j].root!=i)j++;
                if(j==count)continue;
            }
            try{storage(i,select);online|=1<<i;}
            catch(Exception e){
                if(i!=0)LogBook.note("OFFLINE folder "+i+" / "+e.getClass().getName());
            }
        }
        if(destination<0)throw new IOException("storage");
        for(int i=0;i<count;i++){
            Download item=items[i];
            item.unavailable=(online & (1<<item.root))==0;
            if(item.unavailable){
                item.complete=false;item.queued=false;item.bytes=0;
                item.error=item.root==0?"请插回 SD 卡":"机身存储不可用";
                continue;
            }
            item.error="";
            try{item.inspect();}
            catch(IOException e){item.error="文件异常，请检查";item.queued=false;}
        }
        ready=true;
    }
    private void erase(Download d)throws Exception{
        storage(d.root,false);d.erase();
        synchronized(this){
            int index=0;while(index<count && items[index]!=d)index++;
            if(index==count)throw new IOException("index");
            System.arraycopy(items,index+1,items,index,count-index-1);items[--count]=null;
            try{save();}catch(Exception e){
                System.arraycopy(items,index,items,index+1,count-index);
                items[index]=d;count++;throw e;
            }
        }
        storage(destination,false);ready=true;
    }
    public void run(){
        for(;;){
            Download d=null,discard=null;
            boolean checking;
            synchronized(this){
                if(priority){running=false;return;}
                checking=scan;scan=false;
                if(!checking && remove!=null)discard=remove;
                else if(!checking)d=next();
                if(!checking && discard==null && d==null){running=false;return;}
                current=d;
            }
            String result="";
            try{
                if(checking)inspect();
                else if(discard!=null){erase(discard);result="已删除";}
                else{notifyPage("");transfer(d);}
            }catch(Throwable e){
                if(d==null){
                    free=total=-1;destination=-1;ready=false;
                    result=!loaded?"离线记录读取失败，请检查权限":discard!=null?"删除失败，按 R 刷新":"存储不可用，请检查文件权限";
                    LogBook.note("OFFLINE "+(!loaded?"index":discard!=null?"delete":"storage")+" / "+e.getClass().getName());
                }
                else synchronized(this){
                    if(!priority && d.queued && (pipe==null || !pipe.stoppedByUser())){
                        d.queued=false;
                        String s=e.getMessage();
                        d.error="volume".equals(s)?"原存储不可用，按 R 刷新":
                            "quota".equals(s)?"已达下载上限":
                            "space".equals(s)?"剩余空间不足":
                            "changed".equals(s) || "MP4 CHANGED".equals(s)?"源文件变化，请删除重下":
                            "API download".equals(s)?"视频已不可下载":"下载中断，按回车继续";
                    }
                }
            }finally{
                MediaConnection active=pipe;if(active!=null){active.cancel();active.release();}
                synchronized(this){
                    if(discard!=null)remove=null;
                    if(d!=null && d.complete)d.queued=false;
                    current=null;pipe=null;
                    notifyPage(result);
                }
            }
        }
    }
    private void transfer(Download d)throws Exception{
        long left;
        try{left=storage(d.root,false);}
        catch(Exception absent){throw new IOException("volume");}
        d.inspect();if(d.complete)return;
        MediaConnection source=new MediaConnection(d.video(),null);
        synchronized(this){if(priority || !d.queued)return;pipe=source;}
        int total=source.resolve();
        if(d.size!=0 && d.bytes>0 && d.size!=total)throw new IOException("changed");
        long missing=total-d.bytes;
        if(used()+missing>Preferences.quota())throw new IOException("quota");
        if(left<missing+8388608L)throw new IOException("space");
        d.size=total;
        // Prefer a strong validator. Otherwise compare the entire saved prefix before appending.
        int offset=d.bytes;
        if(offset>0 && d.tag.length()>0)source.expect(d.tag);
        else offset=0;
        InputStream data=source.open(offset==total?0:offset);
        if(d.bytes==0){
            String tag=source.validator();
            d.tag=tag!=null && tag.startsWith("\"") && tag.endsWith("\"") && tag.length()<=160?tag:"";
        }
        save();
        FileConnection target=Download.file(d.path(false));
        try{
            if(!target.exists()){
                if(d.bytes!=0)throw new IOException("changed");
                target.create();
                d.owned=true;
                try{save();}catch(Exception e){d.owned=false;target.delete();throw e;}
            }else if(!d.owned)throw new IOException("changed");
            if(target.fileSize()!=d.bytes)throw new IOException("changed");
            copy(d,source,data,target,offset==total?0:offset);
            if(target.fileSize()!=total)throw new IOException("changed");
            target.rename(d.name(true));d.complete=true;
        }finally{target.close();}
    }
    void copy(Download d,MediaConnection source,InputStream data,FileConnection target,int offset)throws Exception{
        byte[] buf=new byte[16384];
        if(offset<d.bytes){
            DataInputStream disk=new DataInputStream(target.openInputStream());
            byte[] old=new byte[buf.length];
            try{
                while(offset<d.bytes){
                    int n=read(d,source,data,buf,d.bytes-offset);
                    disk.readFully(old,0,n);
                    for(int i=0;i<n;i++)if(old[i]!=buf[i])throw new IOException("changed");
                    offset+=n;
                }
            }finally{disk.close();}
        }
        if(offset==d.size)return;
        OutputStream out=target.openOutputStream(offset);
        long last=0;
        try{
            while(d.bytes<d.size){
                int n=read(d,source,data,buf,d.size-d.bytes);
                out.write(buf,0,n);d.bytes+=n;if(d.root==destination)free-=n;
                long now=System.currentTimeMillis();
                if(now-last>=600L){notifyPage("");last=now;}
            }
            out.flush();
        }finally{out.close();}
    }
    private int read(Download d,MediaConnection source,InputStream data,byte[] buf,int limit)throws IOException{
        if(!d.queued || priority || source.stoppedByUser())throw new IOException("stopped");
        source.reading(true);
        int n;
        try{n=data.read(buf,0,Math.min(buf.length,limit));}
        finally{source.reading(false);}
        if(n<=0)throw new IOException("short");
        return n;
    }
}
