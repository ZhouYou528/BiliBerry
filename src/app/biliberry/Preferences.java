package app.biliberry;

import java.io.*;

/** Tiny local preferences. No credentials, remote filters, titles or URLs in this record. */
final class Preferences {
    static final String STORE="BiliBerryOptions";
    static final String ACTIONS="jlfdpcisabeh";
    static final String LETTERS="abcdefghijklmnopqrstuvwxyz";
    static final String BARS="dpcisfba";
    static final int[] TABS={Catalog.RECOMMEND,Catalog.DYNAMIC,Catalog.HOT,Catalog.FOLDERS,Catalog.LATER,Catalog.HISTORY};
    static final String[] NAMES={"推荐","动态","热门","收藏","稍后","历史"};
    static final String[] LABELS={"后退 10 秒","前进 10 秒","全屏","弹幕","位置","热评","信息","字幕","连播","后台听","分 P","合集"};
    static final int THEME=0,LANG=1,START=2,DENSITY=3,MERGE=4,FIXED=5,GAP=6,YOUTH=7,REST=8,LIMIT=9,LEFT=10,RIGHT=11,TAB=12;
    static final String[][] VALUES={
        {"浅色","深色"},{"简体中文","繁體中文","English"},NAMES,
        {"稀疏","标准","密集"},{"关闭","开启"},{"保留原位","仅滚动","仅固定","全部滚动"},
        {"紧凑","标准","宽松"},{"关闭","开启"},{"关闭","15 min","30 min","45 min","60 min"},
        {"256 MiB","512 MiB","1 GiB","2 GiB","不限"},
        {"弹幕","位置","热评","信息","字幕","全屏","后台听","连播"}
    };
    // Four distinct tab slots. A blank is permitted outside the first slot.
    private static final byte[] DEFAULT={0,0,0,1,0,0,1,0,0,2,0,1,0,1,2,3};
    private static final byte[] values=new byte[DEFAULT.length];
    static String keys=ACTIONS,words="";
    private static volatile String[] local=new String[0],cloud=new String[0];
    static {reset();}
    static void reset(){
        System.arraycopy(DEFAULT,0,values,0,values.length);
        keys=ACTIONS;words="";local=new String[0];clearCloud();
    }
    static void clearCloud(){cloud=new String[0];}
    static void importCloud(String[] list){cloud=list;}
    static int rules(){return cloud.length;}
    static boolean blocked(String text){
        String[] a=local,b=cloud;
        if(a.length+b.length==0)return false;
        String s=text.toLowerCase();
        for(int i=0;i<a.length;i++)if(s.indexOf(a[i])>=0)return true;
        for(int i=0;i<b.length;i++)if(s.indexOf(b[i])>=0)return true;
        return false;
    }
    static boolean setWords(String line){
        if(line.length()>200)return false;
        String[] parts=new String[20];
        int n=0,start=0;
        for(int i=0;i<=line.length();i++)if(i==line.length() || ",，;；\n".indexOf(line.charAt(i))>=0){
            String word=line.substring(start,i).trim().toLowerCase();start=i+1;
            if(word.length()>32 || word.length()>0 && n==20)return false;
            if(word.length()>0)parts[n++]=word;
        }
        String[] list=new String[n];System.arraycopy(parts,0,list,0,n);local=list;words=line;return true;
    }
    static int get(int id){return values[id];}
    static boolean youth(){return get(YOUTH)!=0;}
    static long quota(){return get(LIMIT)==4?Long.MAX_VALUE:268435456L<<get(LIMIT);}
    static int first(){return TABS[get(START)];}
    static int tabIndex(int i){
        for(int j=TAB;j<values.length;j++)if(values[j]!=6 && i--==0)return values[j];
        return -1;
    }
    static int tab(int i){int n=tabIndex(i);return n<0?-1:TABS[n];}
    static char action(char raw){
        char key=Character.toLowerCase(raw);
        int i=keys.indexOf(key);
        return i>=0?ACTIONS.charAt(i):ACTIONS.indexOf(key)>=0?(char)0:key;
    }
    static char key(char action){return Character.toUpperCase(keys.charAt(ACTIONS.indexOf(action)));}
    static char button(int id){return BARS.charAt(get(id));}
    static boolean bind(int id,char k){
        k=Character.toLowerCase(k);
        if(LETTERS.indexOf(k)<0 || "mqw".indexOf(k)>=0 || id<0 || id>=ACTIONS.length())return false;
        char[] next=keys.toCharArray();int old=keys.indexOf(k);
        if(old>=0)next[old]=next[id];
        next[id]=k;keys=new String(next);return true;
    }
    static String value(int id){
        int n=values[id];
        if(id>=TAB)return n==6?"隐藏":NAMES[n];
        return VALUES[Math.min(id,LEFT)][n];
    }
    private static int count(int id){return id>=TAB?(id==TAB?6:7):VALUES[Math.min(id,LEFT)].length;}
    static void change(int id,int step){
        int len=count(id),next=(values[id]+len+step)%len;
        if(id>=TAB && next!=6){
            for(int i=TAB;i<values.length;i++)if(i!=id && values[i]==next){
                if(i==TAB && values[id]==6){change(id,step*2);return;}
                values[i]=values[id];break;
            }
        }else if(id==LEFT || id==RIGHT){
            int other=id==LEFT?RIGHT:LEFT;
            if(values[other]==next)values[other]=values[id];
        }
        values[id]=(byte)next;
    }
    static void load(){
        reset();
        try{
            byte[] data=PrivateStore.read(STORE);
            if(data==null)return;
            DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));
            int version=in.read();
            if(version!=1 && version!=2)return;
            byte[] v=new byte[values.length];in.readFully(v);
            if(v[LEFT]==v[RIGHT])return;
            if(version==1){
                // Old button index 5 was removed. Preserve the other slot, even if customized.
                for(int i=LEFT;i<=RIGHT;i++){
                    int other=i==LEFT?RIGHT:LEFT;
                    if(v[i]==5)v[i]=v[other]==DEFAULT[i]?DEFAULT[other]:DEFAULT[i];
                    else if(v[i]>5)v[i]--;
                }
            }
            for(int i=0;i<v.length;i++){
                if(v[i]<0 || v[i]>=count(i))return;
                if(i>=TAB && v[i]!=6)for(int j=TAB;j<i;j++)if(v[j]==v[i])return;
            }
            String k=in.readUTF(),s=in.readUTF();
            if(k.length()!=ACTIONS.length()+(version==1?1:0))return;
            for(int i=0;i<k.length();i++)if(k.indexOf(k.charAt(i))!=i || LETTERS.indexOf(k.charAt(i))<0 || "mqw".indexOf(k.charAt(i))>=0)return;
            // Remove the binding by its old action index, not by the user's choice of key.
            if(version==1)k=k.substring(0,8)+k.substring(9);
            if(in.read()!=-1 || !setWords(s))return;
            System.arraycopy(v,0,values,0,v.length);keys=k;
        }catch(Exception absent){reset();}
    }
    static boolean save(){
        try{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            DataOutputStream out=new DataOutputStream(bytes);
            out.write(2);out.write(values);out.writeUTF(keys);out.writeUTF(words);out.flush();
            PrivateStore.write(STORE,bytes.toByteArray());return true;
        }catch(Exception denied){return false;}
    }
}

/** Only literal keywords. Never execute a remote expression or persist an account rule. */
final class FilterList {
    private String type="",word="";
    private final String[] entries=new String[64];
    private int count;
    boolean seen;
    void field(int level,String key,String value){
        if(level==61){
            if("type".equals(key))type=value;
            else if("filter".equals(key))word=value.trim().toLowerCase();
        }else if(level==60){
            if("0".equals(type) && word.length()>0 && word.length()<=48 && count<entries.length)
                entries[count++]=word;
            type=word="";
        }
    }
    String[] result(){String[] s=new String[count];System.arraycopy(entries,0,s,0,count);return s;}
}
