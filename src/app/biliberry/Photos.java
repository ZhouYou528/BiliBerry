package app.biliberry;

/** Keep paths only. Photos use the pinned image service, never a user supplied origin. */
final class Photos {
    private final String[] paths=new String[9];
    int count;
    static final String SIZE="@544w_344h.jpg";
    static String path(String url){
        int start=url.startsWith("https://")?8:url.startsWith("http://")?7:url.startsWith("//")?2:0;
        int slash=url.indexOf('/',start);
        if(start==0 || slash<0 || url.length()>200)return "";
        String host=url.substring(start,slash);
        if(!host.equals("i0.hdslb.com") && !host.equals("i1.hdslb.com") && !host.equals("i2.hdslb.com"))return "";
        String p=url.substring(slash);
        if(!p.startsWith("/bfs/new_dyn/") && !p.startsWith("/bfs/album/"))return "";
        int name=p.indexOf('/',5)+1;
        if(p.length()<=name || p.indexOf("..")>=0)return "";
        for(int i=name;i<p.length();i++){
            char c=p.charAt(i);
            if(!(c>='0' && c<='9' || c>='A' && c<='Z' || c>='a' && c<='z' || "._-".indexOf(c)>=0))return "";
        }
        return p;
    }
    static boolean valid(String p){
        int end=p.indexOf('@');
        if(end<1)return false;
        String size=p.substring(end);
        return (size.equals(SIZE)||size.equals("@128w_72h_1c.jpg")) &&
            p.substring(0,end).equals(path("https://i0.hdslb.com"+p.substring(0,end)));
    }
    void add(String p){
        if(count==paths.length || p.length()==0)return;
        for(int i=0;i<count;i++)if(paths[i].equals(p))return;
        paths[count++]=p;
    }
    String large(int index){return paths[index]+SIZE;}
    String thumb(){return paths[0]+"@128w_72h_1c.jpg";}
}
