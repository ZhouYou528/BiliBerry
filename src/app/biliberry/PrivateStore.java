package app.biliberry;

import java.io.*;
import javax.microedition.rms.RecordStore;
import javax.microedition.rms.RecordStoreNotFoundException;
import bbl21.bc.engines.AESEngine;
import bbl21.bc.crypto.modes.GCMBlockCipher;
import bbl21.bc.crypto.params.AEADParameters;
import bbl21.bc.crypto.params.KeyParameter;

/** Bounded single records in application-private RMS. No hardware key protection. */
final class PrivateStore {
    static void wipe(byte[] b){
        if(b!=null)for(int i=0;i<b.length;i++)b[i]=0;
    }
    private static void close(RecordStore store){
        if(store!=null)try{store.closeRecordStore();}catch(Exception ignored){}
    }
    static void write(String name,byte[] b)throws Exception{
        RecordStore store=RecordStore.openRecordStore(name,true,RecordStore.AUTHMODE_PRIVATE,false);
        try{
            if(store.getNumRecords()==0)store.addRecord(b,0,b.length);
            else store.setRecord(1,b,0,b.length);
        }finally{close(store);}
    }
    static byte[] read(String name)throws Exception{return read(name,1300);}
    static byte[] read(String name,int limit)throws Exception{
        RecordStore store=RecordStore.openRecordStore(name,false);
        try{
            if(store.getNumRecords()==0)return null;
            if(store.getNumRecords()!=1 || store.getRecordSize(1)>limit)throw new IOException();
            return store.getRecord(1);
        }finally{close(store);}
    }
    static boolean remove(String name){
        try{RecordStore.deleteRecordStore(name);return true;}
        catch(RecordStoreNotFoundException absent){return true;}
        catch(Exception denied){
            try{write(name,new byte[]{0});return true;}catch(Exception failed){return false;}
        }
    }
    static byte[] crypt(boolean seal,byte[] key,byte[] input,byte[] aad)throws Exception{
        byte[] nonce=new byte[12];
        if(seal)FeedSocket.randomBytes(nonce);
        else System.arraycopy(input,0,nonce,0,12);
        GCMBlockCipher cipher=new GCMBlockCipher(new AESEngine());
        cipher.init(seal,new AEADParameters(new KeyParameter(key),128,nonce,aad));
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
}
