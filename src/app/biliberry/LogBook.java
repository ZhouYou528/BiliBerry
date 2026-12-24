package app.biliberry;

import java.util.Calendar;
import javax.microedition.rms.RecordStore;

/** One bounded private RMS record. Never log request/response data or identifiers. */
final class LogBook {
    private static final int LIMIT=12288;
    private static final String STORE="BiliBerryLog";
    private static String history="";
    private static boolean loaded, dirty;
    private static String storageError;

    private static String pair(int n){return (n<10?"0":"")+n;}
    private static String clock(){
        Calendar c=Calendar.getInstance();
        return c.get(Calendar.YEAR)+"-"+pair(1+c.get(Calendar.MONTH))+"-"+pair(c.get(Calendar.DAY_OF_MONTH))
            +" "+pair(c.get(Calendar.HOUR_OF_DAY))+":"+pair(c.get(Calendar.MINUTE))+":"+pair(c.get(Calendar.SECOND));
    }
    private static String trim(String s){
        if(s.length()<=LIMIT)return s;
        int cut=s.indexOf('\n',s.length()-LIMIT-1);
        return cut<0?"":s.substring(cut+1);
    }
    private static void close(RecordStore db){
        if(db!=null)try{db.closeRecordStore();}catch(Throwable e){storageError=e.getClass().getName();}
    }
    private static void load(){
        if(loaded)return;
        loaded=true;
        RecordStore db=null;
        try{
            db=RecordStore.openRecordStore(STORE,true);
            if(db.getNumRecords()!=0){
                byte[] data=db.getRecord(1);
                if(data!=null)history=trim(new String(data,"UTF-8"));
            }
        }catch(Throwable e){storageError=e.getClass().getName();}
        finally{close(db);}
    }
    private static boolean sensitive(String text){
        String lower=text.toLowerCase();
        return lower.indexOf("://")>=0 || lower.indexOf("cookie")>=0 || lower.indexOf("authorization")>=0
            || lower.indexOf("token")>=0 || lower.indexOf("password")>=0 || lower.indexOf("pin=")>=0
            || lower.indexOf("imei")>=0 || lower.indexOf("account=")>=0 || lower.indexOf("sessdata")>=0
            || lower.indexOf("ssid")>=0 || lower.indexOf("user=")>=0 || lower.indexOf("bili_jct")>=0
            || lower.indexOf("dedeuserid")>=0 || lower.indexOf("qrcode_key")>=0 || lower.indexOf("csrf")>=0;
    }
    static synchronized void note(String line){
        try{
            load();
            if(line.length()>1024)line=line.substring(0,1021)+"...";
            line=line.replace('\r',' ').replace('\n',' ').replace('\t',' ');
            if(sensitive(line))line="(redacted)";
            history=trim(history+clock()+" "+line+"\n");
            dirty=true;
        }catch(Throwable ignored){} // A diagnostic must never replace the original failure.
    }
    static synchronized void save(){
        if(!dirty || storageError!=null)return;
        RecordStore db=null;
        try{
            byte[] data=history.getBytes("UTF-8");
            db=RecordStore.openRecordStore(STORE,true);
            if(db.getNumRecords()==0)db.addRecord(data,0,data.length);
            else db.setRecord(1,data,0,data.length);
            dirty=false;
        }catch(Throwable e){storageError=e.getClass().getName();}
        finally{close(db);}
    }
    static void failure(String where,Throwable e){
        try{
            String type=e.getClass().getName(), message=e.getMessage();
            if(message==null || message.length()==0){
                String s=e.toString();
                message=type.equals(s)?"(no detail)":s;
            }
            if(message.length()>1024)message=message.substring(0,1024);
            if(sensitive(message))message="(redacted)";
            note("ERROR "+where+" "+type+" / "+message);
            save();
        }catch(Throwable ignored){}
    }
    static synchronized void clear(){
        load();history="";dirty=true;save();
    }
    static synchronized String read(){
        load();
        return storageError==null?history:history+"RAM only / RMS "+storageError+"\n";
    }
    static synchronized boolean persistent(){load();return storageError==null;}
}
