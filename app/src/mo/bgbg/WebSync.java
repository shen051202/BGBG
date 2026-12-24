package mo.bgbg;

import android.content.*;
import android.os.*;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.*;
import org.json.*;
import java.io.*;
import java.util.*;

/** One foreground or scheduled refresh at a time. Each page has a limited lifetime. */
final class WebSync {
    interface Listener {
        void progress(String label);
        void complete(String message,boolean needsLogin);
    }
    private final Context context;
    private final Listener listener;
    private final ViewGroup container;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ArrayDeque<Shipment> queue=new ArrayDeque<>();
    private WebView web;
    private String script;
    private int total,processed,success,changes,sequence;
    private long expires, emptySince;
    private Shipment current;
    private boolean stopped, single;
    private final Runnable poll=this::inspect;
    private final Runnable timeout=()->fail("网页响应超时");
    WebSync(Context context,ViewGroup container,Listener listener){
        this.context=context;this.container=container;this.listener=listener;
    }
    static List<String> history(JSONObject result,String expected)throws JSONException {
        ArrayList<String> events=new ArrayList<>();
        if(!"trace".equals(result.optString("state"))||!expected.equalsIgnoreCase(result.optString("bill")))return events;
        JSONArray rows=result.getJSONArray("rows");
        for(int i=0;i<Math.min(rows.length(),Trace.LIMIT);i++){
            JSONArray row=rows.getJSONArray(i);
            String event=Trace.point(row.getString(0),row.getString(1));if(!event.isEmpty())events.add(event);
        }
        return Trace.normalized(events);
    }
    void list(){
        listener.progress("正在刷新菜鸟列表…");
        open(null);
    }
    void tracks(List<Shipment> batch,boolean single){
        this.single=single;
        List<Shipment> local=Book.load(context);
        Set<String> selected=new HashSet<>();
        for(Shipment incoming:batch)if(incoming.fromWeb)selected.add(incoming.waybill);
        for(Shipment s:local)if((s.status==Shipment.MOVING||single&&s.status!=Shipment.DONE)
                &&s.fromWeb&&selected.contains(s.waybill)&&Parser.validBill(s.waybill))queue.add(s);
        total=queue.size();
        next();
    }
    private void next(){
        if(stopped)return;
        if(queue.isEmpty()){
            if(single)finish(success>0?"已更新物流轨迹":"菜鸟暂未提供新轨迹",false);
            else if(total==0)finish(changes==0?"列表已刷新":"包裹更新 "+changes+" 件",false);
            else if(success==0)finish("列表已刷新，暂未获取到具体轨迹",false);
            else finish("已核对 "+success+" 件轨迹"+(success<total?"，另有 "+(total-success)+" 件暂无结果":""),false);
            return;
        }
        current=queue.removeFirst();
        listener.progress(single?"正在查询物流轨迹…":"正在查轨迹  "+(++processed)+" / "+total);
        open(current);
    }
    private void open(Shipment target){
        if(stopped)return;
        if(!Book.prefs(context).getBoolean("webConsent",false)){finish("请先登录菜鸟",true);return;}
        current=target;emptySince=0;
        int id=++sequence;
        try{
            boolean list=target==null;
            if(web==null){
                web=new WebView(context);
                CainiaoJob.configure(web);
                // Keep the foreground renderer attached behind the opaque list so WebView has a
                // normal viewport, without exposing a second keyboard or accessibility focus.
                if(container!=null){
                    web.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                    web.setFocusableInTouchMode(false);web.setFocusable(false);
                    web.setOnTouchListener((v,e)->true);
                    web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
                    container.addView(web,0,new android.widget.FrameLayout.LayoutParams(-1,-1));
                }
                int w=context.getResources().getDisplayMetrics().widthPixels;
                int h=context.getResources().getDisplayMetrics().heightPixels;
                web.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));web.layout(0,0,w,h);
            }
            String destination=list?Cainiao.URL:Cainiao.detailUrl(target.waybill);
            script=CainiaoJob.reader(context,list?"cainiao.js":"trace.js");
            web.setWebViewClient(new WebViewClient(){
                private boolean same(String url){
                    return list?Cainiao.list(url):Cainiao.detail(url);
                }
                @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){
                    String u=req.getUrl().toString();
                    if(!req.isForMainFrame())return !"https".equalsIgnoreCase(req.getUrl().getScheme())&&!"about:blank".equals(u);
                    if(same(u))return false;
                    if(Cainiao.navigation(u))later(id,()->finish("请在菜鸟同步里重新登录",true));
                    else later(id,()->fail("菜鸟暂未返回物流详情"));
                    return true;
                }
                @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                    if(req.isForMainFrame()&&!same(req.getUrl().toString()))
                        return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
                    return null;
                }
                @Override public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError e){
                    if(req.isForMainFrame())later(id,()->fail("网页加载失败，请检查网络"));
                }
                @Override public void onReceivedHttpError(WebView v,WebResourceRequest req,WebResourceResponse r){
                    if(req.isForMainFrame())later(id,()->fail("网页暂不可用"));
                }
                @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d){
                    later(id,()->finish("网页进程已停止，请重试",false));return true;
                }
            });
            expires=SystemClock.uptimeMillis()+(list?18000:10500);
            handler.postDelayed(timeout,list?19000:11500);
            web.loadUrl(destination);
            handler.postDelayed(poll,850);
        }catch(RuntimeException|IOException e){finish("网页组件暂时不可用",false);}
    }
    private void later(int id,Runnable run){
        handler.post(()->{if(!stopped&&sequence==id)run.run();});
    }
    private void inspect(){
        if(stopped||web==null)return;
        if(SystemClock.uptimeMillis()>expires){fail("等待网页超时");return;}
        String url=web.getUrl();
        if(current==null?!Cainiao.list(url):!Cainiao.detailMatches(url,current.waybill)){
            handler.postDelayed(poll,450);return;
        }
        final int id=sequence;
        web.evaluateJavascript(script,val->later(id,()->receive(val)));
    }
    private void receive(String val){
        try{
            if(val==null||val.length()>150000||"null".equals(val)){handler.postDelayed(poll,650);return;}
            JSONObject data=new JSONObject(val);
            String state=data.optString("state");
            // The page may briefly display an empty list before the request completes.
            if("empty".equals(state)||"mismatch".equals(state)){
                if(emptySince==0)emptySince=SystemClock.uptimeMillis();
                if(SystemClock.uptimeMillis()-emptySince<1800){
                    handler.postDelayed(poll,650);return;
                }
            }else emptySince=0;
            if("login".equals(state)){finish("请在菜鸟同步里重新登录",true);return;}
            if("mismatch".equals(state)){fail("菜鸟未显示对应运单");return;}
            if(current==null&&"list".equals(state)&&Cainiao.list(web.getUrl())){
                ArrayList<Shipment> batch=CainiaoJob.extract(data);
                if(batch.isEmpty()){finish("没有可更新的完整运单，已保留原记录",false);return;}
                SharedPreferences prefs=Book.prefs(context);
                if(!prefs.getBoolean("webTitles",false))for(Shipment s:batch)s.label="";
                changes=Book.ingest(context,batch);
                prefs.edit().putLong("webSync",System.currentTimeMillis()).remove("webNote").apply();
                advance();tracks(batch,false);return;
            }
            if(current!=null&&"trace".equals(state)&&Cainiao.detailMatches(web.getUrl(),current.waybill)){
                List<String> rows=history(data,current.waybill);
                if(!Book.track(context,current.id,current.waybill,rows)){
                    fail("未获取到更新的轨迹，已保留原记录");return;
                }
                success++;
                advance();handler.postDelayed(this::next,260);return;
            }
            if("empty".equals(state)){fail(current==null?"网页未显示待收件，已保留原记录":"暂无物流轨迹");return;}
            handler.postDelayed(poll,650);
        }catch(RuntimeException|JSONException e){fail("暂时无法识别菜鸟网页");}
    }
    private void advance(){
        sequence++;handler.removeCallbacks(timeout);handler.removeCallbacks(poll);
    }
    private void fail(String message){
        if(stopped)return;
        if(current!=null)Book.noteTraceFailure(context,current);
        if(current==null||single){finish(message,false);return;}
        advance();handler.postDelayed(this::next,250);
    }
    private void finish(String message,boolean login){
        if(stopped)return;
        cancel();listener.complete(message,login);
    }
    void cancel(){
        stopped=true;handler.removeCallbacksAndMessages(null);
        if(web!=null){
            if(container!=null)container.removeView(web);
            web.destroy();web=null;
        }
    }
}
