package app.biliberry;

import java.io.IOException;
import javax.microedition.content.ContentHandler;
import javax.microedition.content.ContentHandlerException;
import javax.microedition.content.Invocation;
import javax.microedition.content.Registry;

/** Hand a verified local JAD to CHAPI. Never use an action as a handler ID. */
final class JadInstaller {
    private static final String TYPE="text/vnd.sun.j2me.app-descriptor";
    private static final String INSTALL=ContentHandler.ACTION_INSTALL,OPEN=ContentHandler.ACTION_OPEN;
    private String stage="registry";
    private final Registry registry;
    private final ContentHandler[] typed,suffix;
    private final String counts;

    JadInstaller(String application){
        registry=Registry.getRegistry(application);
        typed=registry.forType(TYPE);
        ContentHandler[] bySuffix;
        try{bySuffix=registry.forSuffix(".jad");}
        catch(IllegalArgumentException unsupported){bySuffix=new ContentHandler[0];}
        suffix=bySuffix;
        counts="M"+typed.length+" S"+suffix.length;
        LogBook.note("OTA JAD "+counts);
    }

    /** Only report handlers for the JAD type or extension, not a generic share target. */
    private ContentHandler match(ContentHandler[] list,String action){
        for(int i=0;i<list.length;i++){
            ContentHandler h=list[i];
            if(!h.hasType(TYPE) && !h.hasSuffix(".jad"))continue;
            if(action==null ? h.getActionCount()==0 : h.hasAction(action))return h;
        }
        return null;
    }
    String inspect(){
        String label="未找到安装入口";
        if(match(typed,INSTALL)!=null || match(suffix,INSTALL)!=null)label="支持安装请求";
        else if(match(typed,OPEN)!=null || match(suffix,OPEN)!=null)label="支持打开请求";
        else if(match(typed,null)!=null || match(suffix,null)!=null)label="有默认处理程序";
        String result="JAD  "+label+"   "+counts;
        LogBook.note("OTA probe "+result);
        return result;
    }
    String stage(){return stage;}
    boolean launch(String url)throws IOException{
        if(!url.startsWith("file:///") || !url.endsWith("/BiliBerry.jad"))throw new IOException("JAD");
        String[] actions={INSTALL,OPEN,null};
        for(int i=0;i<actions.length;i++){
            String action=actions[i];
            for(int route=0;route<2;route++){
                boolean byType=route==0;
                // A default action is safe only on a handler explicitly registered
                // for JAD that does not advertise any actions.
                ContentHandler specific=null;
                if(!byType || action==null){
                    specific=match(byType?typed:suffix,action);
                    if(specific==null)continue;
                }
                stage=(byType?"type/":"suffix/")+(action==null?"default":action);
                Invocation req=new Invocation(url,byType?TYPE:null);
                req.setResponseRequired(false);
                if(action!=null)req.setAction(action);
                if(specific!=null){
                    String id=specific.getID();
                    if(id==null || id.length()==0)continue;
                    req.setID(id);
                }
                try{
                    boolean exit=registry.invoke(req);
                    LogBook.note("OTA "+stage+" queued exit="+exit);
                    return exit;
                }catch(ContentHandlerException e){
                    int reason=e.getErrorCode();
                    LogBook.note("OTA "+stage+" CHAPI "+reason);
                    // Never queue a second request after acceptance, denial or a busy handler.
                    if(reason!=ContentHandlerException.NO_REGISTERED_HANDLER &&
                        reason!=ContentHandlerException.TYPE_UNKNOWN)throw e;
                }
            }
        }
        throw new ContentHandlerException("JAD",ContentHandlerException.NO_REGISTERED_HANDLER);
    }
    static String failure(Throwable error,String stage){
        String name=error.getClass().getName();
        name=name.substring(name.lastIndexOf('.')+1);
        if(error instanceof ContentHandlerException){
            int code=((ContentHandlerException)error).getErrorCode();
            LogBook.note("OTA "+stage+" CHAPI "+code);
            if(code==ContentHandlerException.NO_REGISTERED_HANDLER)return "没有 JAD 安装入口，按下方路径手动打开";
            if(code==ContentHandlerException.CAPACITY_EXCEEDED)return "安装程序繁忙，请稍后重试";
            if(code==ContentHandlerException.AMBIGUOUS)return "有多个处理程序，请手动打开下方 JAD";
            return "未识别安装文件  CHAPI "+code;
        }
        LogBook.note("OTA "+stage+" "+name);
        if(error instanceof SecurityException)return "系统拒绝访问，请检查应用权限";
        if("files".equals(stage))return "安装文件缺失或变化，请重新检查更新";
        if(error instanceof IllegalArgumentException)return "系统不接受安装参数  "+stage;
        return "安装调用失败  "+stage+"  "+name;
    }
}
