package app.biliberry;

import java.io.*;
import javax.microedition.rms.RecordStoreNotFoundException;

/** One private record per store. Both are local to the device, not a hardware vault. */
final class SavedLogin {
    private static final String KEY="BiliBerryLoginKey",DATA="BiliBerryLogin";
    private final String mid,session,csrf;
    private final long created;
    private SavedLogin(DataInputStream in)throws IOException{
        if(in.readUnsignedByte()!=1)throw new IOException();
        created=in.readLong();mid=in.readUTF();session=in.readUTF();csrf=in.readUTF();
        if(in.read()!=-1 || !Account.valid(created,System.currentTimeMillis()) || !AuthData.id(mid) ||
            !AuthData.cookie(session) || csrf.length()!=0 && !AuthData.validToken(csrf))throw new IOException();
    }
    static boolean clear(){
        boolean key=PrivateStore.remove(KEY),data=PrivateStore.remove(DATA);
        return key || data;
    }
    static boolean save(long created,String mid,String session,String csrf){
        byte[] key=new byte[32],plain=null;
        try{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            DataOutputStream out=new DataOutputStream(bytes);
            out.writeByte(1);out.writeLong(created);out.writeUTF(mid);out.writeUTF(session);out.writeUTF(csrf);
            plain=bytes.toByteArray();
            FeedSocket.randomBytes(key);
            byte[] payload=PrivateStore.crypt(true,key,plain,null);
            PrivateStore.write(KEY,key);PrivateStore.write(DATA,payload);
            return true;
        }catch(Exception unavailable){clear();return false;}
        finally{PrivateStore.wipe(key);PrivateStore.wipe(plain);}
    }
    static SavedLogin load(){
        byte[] key=null,plain=null;
        try{
            byte[] payload;
            try{
                payload=PrivateStore.read(DATA);
                if(payload==null)return null;
                key=PrivateStore.read(KEY);
            }catch(RecordStoreNotFoundException absent){return null;}
            catch(javax.microedition.rms.RecordStoreException unavailable){return null;}
            if(key==null || key.length!=32 || payload.length<38)throw new IOException();
            plain=PrivateStore.crypt(false,key,payload,null);
            return new SavedLogin(new DataInputStream(new ByteArrayInputStream(plain)));
        }catch(SecurityException denied){return null;}
        catch(Exception invalid){clear();return null;}
        finally{PrivateStore.wipe(key);PrivateStore.wipe(plain);}
    }
    Account verify(FeedSocket wire)throws IOException{
        if(!Account.valid(created,System.currentTimeMillis()))throw new IOException("API -101");
        AuthData nav=wire.login(AuthData.NAV,session);
        if(nav.redirect)throw new IOException("LOGIN redirect");
        if(!nav.logged || !mid.equals(nav.mid))throw new IOException("API -101");
        return new Account(nav,session,csrf,created);
    }
}

/** No background task may write or erase a session. Only its owner on the UI thread can. */
final class RestoreLogin implements Runnable {
    private final BiliBerry app;
    private final SavedLogin saved;
    private final FeedSocket wire=new FeedSocket(ApiTLS.HOST,false);
    RestoreLogin(BiliBerry app,SavedLogin saved){this.app=app;this.saved=saved;}
    void cancel(){wire.cancel();}
    public void run(){
        Account result=null;
        boolean rejected=false;
        try{
            wire.start();result=saved.verify(wire);
        }catch(Throwable e){
            rejected="API -101".equals(e.getMessage()) || "HTTP 401".equals(e.getMessage());
        }finally{wire.cancel();}
        final Account verified=result;
        final boolean invalid=rejected;
        app.invokeLater(new Runnable(){
            public void run(){app.restored(RestoreLogin.this,verified,invalid);}
        });
    }
}
