package javax.microedition.io.file;
import java.io.*;
public interface FileConnection extends javax.microedition.io.Connection {
    boolean exists();void mkdir();boolean canWrite();boolean isDirectory();long availableSize();long totalSize();
    void create()throws IOException;void delete();void rename(String s)throws IOException;
    long fileSize();InputStream openInputStream();OutputStream openOutputStream(long offset)throws IOException;
}
