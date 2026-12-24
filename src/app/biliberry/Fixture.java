package app.biliberry;

import java.io.InputStream;
import java.io.IOException;
import java.io.ByteArrayOutputStream;
import javax.microedition.media.Control;
import javax.microedition.media.protocol.ContentDescriptor;
import javax.microedition.media.protocol.DataSource;
import javax.microedition.media.protocol.SourceStream;

/** Only the small test fixture is in memory. No whole-file buffering for network playback. */
final class Fixture {
    static final String MIME = "video/mp4";
    static InputStream open() throws IOException {
        InputStream in = new Fixture().getClass().getResourceAsStream("/probe.mp4");
        if (in == null) throw new IOException("missing probe.mp4");
        return in;
    }
    static byte[] load() throws IOException {
        InputStream in = open();
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream(48000);
            byte[] buf = new byte[2048];
            int n;
            while ((n=in.read(buf,0,buf.length))!=-1) {
                if (n==0 || out.size()+n > 64000) throw new IOException("invalid fixture");
                out.write(buf,0,n);
            }
            if (out.size()<16) throw new IOException("short MP4");
            return out.toByteArray();
        } finally { in.close(); }
    }
}

final class ProbeSource extends DataSource {
    final ProbeStream stream;
    ProbeSource(byte[] bytes) {
        super("memory://biliberry/probe.mp4");
        stream = new ProbeStream(bytes);
    }
    public String getContentType() { return Fixture.MIME; }
    public void connect() { }
    public void disconnect() { }
    public void start() { }
    public void stop() { }
    public SourceStream[] getStreams() { return new SourceStream[] {stream}; }
    public Control[] getControls() { return new Control[0]; }
    public Control getControl(String type) { return null; }
}

final class ProbeStream implements SourceStream {
    private final byte[] data;
    private int position;
    private int reads, seeks, highest;
    private long transferred;
    ProbeStream(byte[] data) { this.data=data; }
    public synchronized int read(byte[] out, int offset, int len) throws IOException {
        if (out == null) throw new NullPointerException();
        if (offset<0 || len<0 || offset>out.length-len) throw new IndexOutOfBoundsException();
        if (len==0) return 0;
        if (position == data.length) return -1;
        int n = Math.min(len,data.length-position);
        System.arraycopy(data,position,out,offset,n);
        position+=n; transferred+=n; reads++;
        return n;
    }
    public synchronized long seek(long where) throws IOException {
        position=(int)Math.max(0L,Math.min(where,(long)data.length));
        seeks++; if (position>highest) highest=position;
        return position;
    }
    public synchronized long tell() { return position; }
    public long getContentLength() { return data.length; }
    public int getSeekType() { return RANDOM_ACCESSIBLE; }
    public int getTransferSize() { return 4096; }
    public ContentDescriptor getContentDescriptor() { return new ContentDescriptor(Fixture.MIME); }
    public Control[] getControls() { return new Control[0]; }
    public Control getControl(String type) { return null; }
    synchronized String summary() { return reads+" reads / "+seeks+" seeks / max "+highest+" / "+transferred+" B"; }
}
