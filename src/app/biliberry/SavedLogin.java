package app.biliberry;

import java.io.*;
import javax.microedition.rms.RecordStore;
import javax.microedition.rms.RecordStoreNotFoundException;
import bbl21.bc.crypto.engines.AESEngine;
import bbl21.bc.crypto.modes.GCMBlockCipher;
import bbl21.bc.crypto.params.AEADParameters;
import bbl21.bc.crypto.params.KeyParameter;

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
    private static void wipe(byte[] b){
        if(b!=null)for(int i=0;i<b.length;i++)b[i]=0;
    }
    private static void close(RecordStore store){
        if(store!=null)try{store.closeRecordStore();}catch(Exception ignored){}
    }
    private static void write(String name,byte[] b)throws Exception{
        RecordStore store=RecordStore.openRecordStore(name,true,RecordStore.AUTHMODE_PRIVATE,false);
        try{
            if(store.getNumRecords()==0)store.addRecord(b,0,b.length);
            else store.setRecord(1,b,0,b.length);
        }finally{close(store);}
    }
    private static byte[] read(String name)throws Exception{
        RecordStore store=RecordStore.openRecordStore(name,false);
        try{
            if(store.getNumRecords()==0)return null;
            if(store.getNumRecords()!=1 || store.getRecordSize(1)>1300)throw new IOException();
            return store.getRecord(1);
        }finally{close(store);}
    }
    private static boolean remove(String name){
        try{RecordStore.deleteRecordStore(name);return true;}
        catch(RecordStoreNotFoundException absent){return true;}
        catch(Exception denied){
            try{write(name,new byte[]{0});return true;}catch(Exception failed){return false;}
        }
    }
    static boolean clear(){
        boolean key=remove(KEY),data=remove(DATA);
        return key || data;
    }
    private static byte[] crypt(boolean seal,byte[] key,byte[] input)throws Exception{
        byte[] nonce=new byte[12];
        if(seal)FeedSocket.randomBytes(nonce);
        else System.arraycopy(input,0,nonce,0,12);
        GCMBlockCipher cipher=new GCMBlockCipher(new AESEngine());
        cipher.init(seal,new AEADParameters(new KeyParameter(key),128,nonce));
        int from=seal?0:12,to=seal?12:0;
        byte[] output=new byte[to+cipher.getOutputSize(input.length-from)];
        if(seal)System.arraycopy(nonce,0,output,0,12);
        boolean ok=false;
        try{
            int n=cipher.processBytes(input,from,input.length-from,output,to);
            ok=to+n+cipher.doFinal(output,to+n)==output.length;
            if(!ok)throw new IOException();
            return output;
        }finally{if(!ok)wipe(output);}
    }
    static boolean save(long created,String mid,String session,String csrf){
        byte[] key=new byte[32],plain=null;
        try{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            DataOutputStream out=new DataOutputStream(bytes);
            out.writeByte(1);out.writeLong(created);out.writeUTF(mid);out.writeUTF(session);out.writeUTF(csrf);
            plain=bytes.toByteArray();
            FeedSocket.randomBytes(key);
            byte[] payload=crypt(true,key,plain);
            write(KEY,key);write(DATA,payload);
            return true;
        }catch(Exception unavailable){clear();return false;}
        finally{wipe(key);wipe(plain);}
    }
    static SavedLogin load(){
        byte[] key=null,plain=null;
        try{
            byte[] payload;
            try{
                payload=read(DATA);
                if(payload==null)return null;
                key=read(KEY);
            }catch(RecordStoreNotFoundException absent){return null;}
            catch(javax.microedition.rms.RecordStoreException unavailable){return null;}
            if(key==null || key.length!=32 || payload.length<38)throw new IOException();
            plain=crypt(false,key,payload);
            return new SavedLogin(new DataInputStream(new ByteArrayInputStream(plain)));
        }catch(SecurityException denied){return null;}
        catch(Exception invalid){clear();return null;}
        finally{wipe(key);wipe(plain);}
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
