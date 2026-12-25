package javax.microedition.io;
import java.io.*;
import java.nio.file.*;
import javax.microedition.io.file.FileConnection;

/** No device access. All operations are rooted in the temporary test directory. */
public final class Connector implements FileConnection {
    public static final int READ_WRITE=3;
    public static volatile long left=2L<<30;
    public static final Path dir=Paths.get(System.getProperty("card")).resolve("BiliBerry");
    public static final Path phone=dir.resolveSibling("device"),docs=dir.resolveSibling("docs");
    public static volatile boolean noCard,blocked,denyPhone;
    public static volatile long internalLeft=5L<<30;
    public static volatile int denied;
    private int root;
    private File file;
    public static Connection open(String url,int mode)throws IOException{
        String[] prefix={"file:///SDCard/BiliBerry/","file:///store/home/user/BiliBerry/","file:///store/home/user/documents/BiliBerry/"};
        for(int i=0;i<prefix.length;i++)if(mode==3 && url.startsWith(prefix[i])){
            String name=url.substring(prefix[i].length());
            if(!name.matches("(BB[0-9]+[.](part|mp4))?"))throw new AssertionError("unsafe target");
            if(blocked){denied++;throw new SecurityException();}
            if(i==0 && noCard)throw new IOException("no SD");
            if(i==1 && denyPhone)throw new IllegalArgumentException();
            Connector c=new Connector();c.root=i;c.file=(i==0?dir:i==1?phone:docs).resolve(name).toFile();
            return c;
        }
        throw new AssertionError("invalid URL");
    }
    public boolean exists(){return file.exists();}
    public void mkdir(){file.mkdir();}
    public boolean canWrite(){return file.canWrite();}
    public boolean isDirectory(){return file.isDirectory();}
    public long availableSize(){return root==0?left:internalLeft;}
    public long totalSize(){return root==0?16L<<30:8L<<30;}
    public void create()throws IOException{if(!file.createNewFile())throw new IOException();}
    public void delete(){if(!file.delete())throw new AssertionError();}
    public void rename(String s)throws IOException{
        if(!s.matches("BB[0-9]+[.]mp4"))throw new IOException();
        file=Files.move(file.toPath(),file.toPath().resolveSibling(s)).toFile();
    }
    public long fileSize(){return file.length();}
    public InputStream openInputStream(){try{return new FileInputStream(file);}catch(Exception e){throw new AssertionError(e);}}
    public OutputStream openOutputStream(long n)throws IOException{if(n!=file.length())throw new IOException();return new FileOutputStream(file,true);}
    public void close(){}
}
