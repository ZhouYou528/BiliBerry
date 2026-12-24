package app.biliberry;

import java.io.IOException;

/** A single cancellable check or download. The UI never writes files or opens a socket. */
final class OtaJob implements Runnable {
    private final BiliBerry app;
    private final Ota plan;
    private volatile boolean stopped;
    private volatile FeedSocket wire;
    private String step;
    OtaJob(BiliBerry owner,Ota update){app=owner;plan=update;}
    void cancel(){stopped=true;FeedSocket s=wire;if(s!=null)s.cancel();}
    private void check()throws IOException{if(stopped)throw new IOException("cancelled");}
    private byte[] read(int i)throws IOException{
        check();
        if(wire==null){
            wire=new FeedSocket(ApiTLS.UPDATES,false);
            check();wire.start();
        }
        byte[] bytes=wire.updateFile(plan,i);check();return bytes;
    }
    private void progress(final int index,final int reused){
        app.invokeLater(new Runnable(){
            public void run(){if(!stopped)app.otaProgress(OtaJob.this,index,reused);}
        });
    }
    private OtaFiles download()throws IOException{
        if(!plan.newer(BiliBerry.VERSION))throw new IOException("version");
        step="打开目录";
        OtaFiles dest=new OtaFiles(plan);
        int reused=0;
        for(int i=0;i<plan.size.length;i++){
            check();progress(i,reused);
            step="检查文件 "+(i+1);
            if(dest.exists(i)){progress(i,++reused);continue;}
            step="下载 "+(i+1);
            byte[] bytes=read(i);
            step="校验并保存 "+(i+1);
            check();dest.put(i,bytes);
        }
        return dest;
    }
    public void run(){
        Ota result=null;OtaFiles dest=null;String error=null;
        step="检查版本";
        try{
            if(plan==null)result=new Ota(read(-1));
            else{result=plan;dest=download();}
        }catch(Throwable e){
            String reason=wire!=null && wire.timeout?"超时":e instanceof SecurityException?"请检查权限":
                e instanceof IOException?e.getMessage():e.getClass().getName();
            if(reason==null || reason.length()>45 || reason.indexOf('/')>=0)reason="失败";
            if("conflict".equals(reason) || "digest".equals(reason))reason="文件冲突，请核对安装目录";
            error=step+"  "+reason;
        }finally{if(wire!=null)wire.cancel();}
        if(stopped)return;
        final Ota info=result;final OtaFiles files=dest;final String problem=error;
        LogBook.note("OTA "+(problem!=null?problem:info.version+(files==null?" checked":" verified")));
        app.invokeLater(new Runnable(){
            public void run(){if(!stopped)app.otaDone(OtaJob.this,info,files,problem);}
        });
    }
}
