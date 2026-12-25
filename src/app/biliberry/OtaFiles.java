package app.biliberry;

import java.io.*;
import javax.microedition.io.Connector;
import javax.microedition.io.file.FileConnection;

/** Only create new files. Resume by verifying each existing sibling before accepting it. */
final class OtaFiles {
    private static final String[] ROOTS={"SDCard/","store/home/user/documents/","store/home/user/"};
    private static final String[] LABELS={"存储卡","手机文档","手机用户目录"};
    String base,label;
    private final Ota update;
    private static FileConnection file(String url)throws IOException{
        return (FileConnection)Connector.open(url,Connector.READ_WRITE);
    }
    OtaFiles(Ota info)throws IOException{
        update=info;
        String dir=(info.beta?"BiliBerry-Beta-":"BiliBerry-")+info.version+"/";
        for(int i=0;i<ROOTS.length;i++){
            String path="file:///"+ROOTS[i]+dir;
            try{
                FileConnection folder=file(path);
                try{
                    if(!folder.exists())folder.mkdir();
                    if(!folder.isDirectory() || !folder.canWrite())continue;
                }finally{folder.close();}
                base=path;label=LABELS[i]+" / "+dir;return;
            }catch(IOException e){}catch(IllegalArgumentException e){}
        }
        throw new IOException("folder");
    }
    private void verify(FileConnection f,int i)throws IOException{
        if(f.fileSize()!=update.size[i])throw new IOException("conflict");
        DataInputStream in=new DataInputStream(f.openInputStream());
        byte[] data=new byte[update.size[i]];
        try{in.readFully(data);}finally{in.close();}
        update.check(i,data);
    }
    boolean exists(int i)throws IOException{
        FileConnection f=file(base+update.name(i));
        try{
            if(!f.exists())return false;
            verify(f,i);return true;
        }finally{f.close();}
    }
    String verifiedJad()throws IOException{
        for(int i=0;i<update.size.length;i++)
            if(!exists(i))throw new IOException("missing");
        return base+update.name(update.size.length-1);
    }
    void put(int i,byte[] data)throws IOException{
        update.check(i,data);
        String name=update.name(i);
        FileConnection f=file(base+name+".part");
        boolean created=false,ready=false;
        try{
            if(f.exists())throw new IOException("conflict");
            f.create();created=true;
            OutputStream out=f.openOutputStream();
            try{out.write(data);out.flush();}finally{out.close();}
            verify(f,i);
            f.rename(name);ready=true;
        }finally{
            if(created && !ready)try{f.delete();}catch(IOException ignored){}
            f.close();
        }
    }
}
