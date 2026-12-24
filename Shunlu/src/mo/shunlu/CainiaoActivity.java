package mo.shunlu;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.util.*;

/** Visible, user-initiated sync. The site handles its own login in WebView. */
public final class CainiaoActivity extends UI {
    private WebView web;
    private LinearLayout frame;
    private TextView host, status, preview, moreBtn;
    private Space moreGap;
    private String script,traceScript,receivedScript,scrollScript,moreScript;
    private String destination=Cainiao.URL;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable inspect=()->read(false);
    private final Runnable clearMore=()->{loadingMore=false;updateMoreBtn();};
    private int navigation;
    private boolean active,clearing,error;
    private boolean sawLogin,hasMore,loadingMore,identityMode;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        identityMode="identity".equals(getIntent().getStringExtra("mode"));
        if(identityMode){
            destination=Cainiao.IDENTITY;
            WindowManager.LayoutParams lp=getWindow().getAttributes();
            lp.screenBrightness=0.92f;
            getWindow().setAttributes(lp);
        }else{
            String requestedId=getIntent().getStringExtra("trackId");
            if(requestedId!=null){
                Shipment target=Book.byId(this,requestedId);
                if(target!=null&&target.fromWeb&&Parser.validBill(target.waybill))destination=Cainiao.detailUrl(target.waybill);
            }
        }
        frame=col();frame.setBackgroundColor(bg);
        if(Build.VERSION.SDK_INT>=30){
            frame.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|
                    WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(i.left,i.top,i.right,i.bottom);return insets;
            });
        }
        LinearLayout top=row();pad(top,3,4);
        top.addView(action("返回",0,()->{
            if(identityMode){
                if(web!=null&&web.canGoBack()&&!Cainiao.identity(web.getUrl()))web.goBack();
                else finish();
            }else if(web!=null&&Cainiao.detail(web.getUrl())&&Cainiao.list(destination)){
                if(web.canGoBack())web.goBack();else web.loadUrl(Cainiao.URL);
            }else finish();
        }));
        LinearLayout middle=col();
        TextView title=text(identityMode?"菜鸟 · 身份码":"菜鸟 · 我的快递",16,ink,true);title.setGravity(Gravity.CENTER);fill(middle,title);
        host=single("page.cainiao.com",12,sub,false);host.setGravity(Gravity.CENTER);fill(middle,host);
        flex(top,middle);top.addView(action("刷新",0,this::reload));fill(frame,top);
        rule(frame);
        setContentView(frame);
        try{
            if(!identityMode){
                script=CainiaoJob.reader(this,"cainiao.js");
                traceScript=CainiaoJob.reader(this,"trace.js");
                receivedScript=CainiaoJob.reader(this,"received.js");
                scrollScript=CainiaoJob.reader(this,"cainiao_scroll.js");
                moreScript=CainiaoJob.reader(this,"cainiao_more.js");
            }
            web=new WebView(this);
        }catch(IOException|RuntimeException e){
            note(frame,"网页组件暂不可用。请检查 Android System WebView 后重试。");return;
        }
        frame.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        rule(frame);
        LinearLayout footer=col();pad(footer,14,9);
        status=text(identityMode?"正在打开菜鸟身份码…":"正在打开菜鸟官网…",13,sub,false);status.setGravity(Gravity.CENTER_HORIZONTAL);
        status.setLineSpacing(dp(2),1);fill(footer,status);gap(footer,7);
        LinearLayout actions=row();
        if(identityMode){
            flex(actions,action("刷新条码",1,this::reload));
            gap(actions,8);
            flex(actions,action("打开菜鸟/淘宝",1,this::openExternalIdentity));
        }else{
            actions.addView(action("清除登录",0,()->confirm("清除网页登录",
                "将清除包裹包裹内的网页登录数据。不会清除已导入的包裹，也不会退出手机里的淘宝或菜鸟。","清除",this::forget)));
            gap(actions,6);
            moreBtn=action("加载更多",1,this::loadMore);
            moreBtn.setVisibility(View.GONE);
            actions.addView(moreBtn);
            moreGap=new Space(this);
            moreGap.setVisibility(View.GONE);
            actions.addView(moreGap,dp(6),dp(6));
            preview=action("检查包裹",2,()->read(true));flex(actions,preview);
        }
        fill(footer,actions);
        fill(frame,footer);
        configure();reload();
    }
    private void configure(){
        CainiaoJob.configure(web);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest request){
                String url=request.getUrl().toString();
                if(!request.isForMainFrame())return !"https".equalsIgnoreCase(request.getUrl().getScheme())&&!"about:blank".equals(url);
                if(Cainiao.navigation(url))return false;
                if(request.hasGesture())say("此处只打开菜鸟列表、物流详情和淘宝登录页面");
                return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest request) {
                if(request.isForMainFrame()&&!Cainiao.navigation(request.getUrl().toString()))
                    return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
                return null;
            }
            @Override public void onPageStarted(WebView v,String url,Bitmap icon){
                navigation++;handler.removeCallbacks(inspect);handler.removeCallbacks(clearMore);
                error=false;hasMore=false;loadingMore=false;updateMoreBtn();
                if(!Cainiao.navigation(url)){v.stopLoading();problem("页面已离开菜鸟，请刷新。");return;}
                host.setText(Cainiao.https(url).getHost());
                if(identityMode){
                    status.setText("正在加载身份码…");
                }else{
                    status.setText("等待网页加载…");if(preview!=null)preview.setText("检查包裹");
                }
            }
            @Override public void onPageFinished(WebView v,String url){
                if(error||clearing||v!=web)return;
                if(identityMode){
                    if(Cainiao.identity(v.getUrl()))status.setText("点击条码可放大，屏幕已自动调亮。");
                    else status.setText("请在官方页面完成登录，完成后会自动返回身份码。");
                    return;
                }
                if(Cainiao.detail(v.getUrl())){
                    status.setText("正在读取物流详情…");if(preview!=null)preview.setText("检查轨迹");
                    schedule(900);return;
                }
                if(!Cainiao.list(v.getUrl())){status.setText("请在官方页面完成登录，随后刷新。");return;}
                status.setText("请在网页中登录。上滑页面可加载更多已收包裹。");
                schedule(1000);
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError e) {
                if(req.isForMainFrame())problem("网页加载失败，请检查网络后刷新。");
            }
            @Override public void onReceivedHttpError(WebView v,WebResourceRequest req,WebResourceResponse r) {
                if(req.isForMainFrame())problem("菜鸟网页暂不可用，请稍后刷新。");
            }
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d){
                if(web==v)dispose();
                say("网页进程已结束，请重新打开菜鸟同步");finish();return true;
            }
        });
    }
    private void problem(String message){
        error=true;handler.removeCallbacks(inspect);status.setText(message);if(preview!=null)preview.setText("重新打开");
    }
    private void openExternalIdentity(){
        Intent[] tries=new Intent[]{
            new Intent(Intent.ACTION_VIEW,Uri.parse("guoguo://go/station_code?entrance=h5_identity")).setPackage("com.cainiao.wireless"),
            new Intent(Intent.ACTION_VIEW,Uri.parse("cainiao://router/station_code")).setPackage("com.cainiao.wireless"),
            getPackageManager().getLaunchIntentForPackage("com.cainiao.wireless"),
            new Intent(Intent.ACTION_VIEW,Uri.parse("tbopen://m.taobao.com/tbopen/index.html?h5Url=https%3A%2F%2Fmarket.m.taobao.com%2Fapp%2Fcn-yz%2Fmulti-activity%2FauthCode.html")).setPackage("com.taobao.taobao")
        };
        for(Intent it:tries){
            if(it==null)continue;
            try{startActivity(it);return;}
            catch(ActivityNotFoundException|SecurityException ignored){}
        }
        say("未检测到菜鸟或淘宝 App，可直接使用上方网页身份码");
    }
    private void reload(){
        if(clearing||web==null)return;
        handler.removeCallbacks(inspect);handler.removeCallbacks(clearMore);
        navigation++;error=false;sawLogin=false;hasMore=false;loadingMore=false;updateMoreBtn();
        if(!identityMode&&Cainiao.detail(web.getUrl()))web.reload();else web.loadUrl(destination);
    }
    private void updateMoreBtn(){
        if(moreBtn==null||moreGap==null)return;
        int vis=(hasMore||loadingMore)?View.VISIBLE:View.GONE;
        moreBtn.setVisibility(vis);
        moreGap.setVisibility(vis);
        moreBtn.setText(loadingMore?"加载中…":"加载更多");
        moreBtn.setEnabled(!loadingMore);
        moreBtn.setAlpha(loadingMore?0.6f:1f);
    }
    private void loadMore(){
        if(!active||web==null||clearing||error||sheet!=null||loadingMore||!Cainiao.list(web.getUrl()))return;
        loadingMore=true;updateMoreBtn();
        status.setText("正在加载更多菜鸟包裹…");
        handler.removeCallbacks(clearMore);handler.postDelayed(clearMore,6000);
        int start=navigation;
        String url=web.getUrl();
        web.evaluateJavascript(moreScript,result->{
            if(web==null||!active||clearing||error||navigation!=start||!url.equals(web.getUrl())||sheet!=null)return;
            try{
                String state=new JSONObject(result).optString("state");
                if("loading".equals(state)||"busy".equals(state)){
                    schedule(1000);
                }else if("done".equals(state)){
                    loadingMore=false;hasMore=false;handler.removeCallbacks(clearMore);updateMoreBtn();
                    say("已经加载完所有包裹");schedule(400);
                }else if("login".equals(state)){
                    loadingMore=false;hasMore=false;handler.removeCallbacks(clearMore);updateMoreBtn();
                    say("请先完成网页登录");
                }else{
                    loadingMore=false;handler.removeCallbacks(clearMore);updateMoreBtn();
                    say("当前页暂无法继续加载，请试着上滑网页");
                }
            }catch(JSONException|RuntimeException e){
                loadingMore=false;handler.removeCallbacks(clearMore);updateMoreBtn();
                say("当前页暂无法继续加载，请试着上滑网页");
            }
        });
    }
    private void schedule(int delay){
        handler.removeCallbacks(inspect);
        if(identityMode)return;
        if(active&&!error&&!clearing&&web!=null&&sheet==null)handler.postDelayed(inspect,delay);
    }
    private void read(boolean requested){
        handler.removeCallbacks(inspect);
        if(identityMode)return;
        if(!active||web==null||clearing||sheet!=null)return;
        if(error){if(requested)reload();return;}
        boolean detail=Cainiao.detail(web.getUrl());
        if(!detail&&!Cainiao.list(web.getUrl())){
            if(requested)say("请先在网页中完成登录，再刷新菜鸟列表");
            return;
        }
        int start=navigation;
        String url=web.getUrl();
        web.evaluateJavascript(detail?traceScript:script,result->{
            if(web==null||!active||clearing||error||navigation!=start||!url.equals(web.getUrl())||sheet!=null)return;
            try{
                if(result==null||result.length()>150000)throw new JSONException("size");
                JSONObject json=new JSONObject(result);
                String state=json.getString("state");
                if("login".equals(state)){
                    hasMore=false;loadingMore=false;handler.removeCallbacks(clearMore);updateMoreBtn();
                    sawLogin=true;status.setText("请在上方的淘宝网页登录。包裹包裹不会读取登录表单。");
                    preview.setText("登录后检查");
                    if(requested)say("尚未看到待收包裹，请先完成网页登录");
                }else if(detail){
                    hasMore=false;loadingMore=false;handler.removeCallbacks(clearMore);updateMoreBtn();
                    String bill=Cainiao.detailBill(url);
                    List<String> history=WebSync.history(json,bill);
                    if(!history.isEmpty()){
                        status.setText("已读取 "+history.size()+" 条物流动态");preview.setText("保存轨迹");
                        if(requested){
                            for(Shipment s:Book.load(this)){
                                if(s.waybill.equals(bill)&&s.fromWeb&&Book.track(this,s.id,bill,history)){
                                    Shipment live=Book.byId(this,s.id);
                                    setResult(RESULT_OK,new Intent().putExtra("changed",1).putExtra("detail",true)
                                        .putExtra("ready",live!=null&&live.status==Shipment.READY));finish();return;
                                }
                            }
                            say("请先从菜鸟同步此件，或检查是否已经取件");
                        }
                    }else{
                        status.setText("页面暂未显示可匹配的轨迹，旧记录已保留。");preview.setText("重新检查");
                        if(requested)say("暂无可保存的物流节点");
                    }
                }else if("list".equals(state)||"empty".equals(state)){
                    web.evaluateJavascript(scrollScript,null);
                    ArrayList<Shipment> pending="list".equals(state)?CainiaoJob.extract(json):new ArrayList<>();
                    int skippedPending="list".equals(state)?Math.max(0,json.optInt("skipped"))+json.getJSONArray("rows").length()-pending.size():0;
                    web.evaluateJavascript(receivedScript,recResult->{
                        if(web==null||!active||clearing||error||navigation!=start||!url.equals(web.getUrl())||sheet!=null)return;
                        try{
                            ArrayList<Shipment> received=new ArrayList<>();
                            int skippedReceived=0;
                            boolean recMore=false,recLoading=false;
                            if(recResult!=null&&recResult.length()<=150000){
                                JSONObject recJson=new JSONObject(recResult);
                                recMore=recJson.optBoolean("more",false);
                                recLoading=recJson.optBoolean("loading",false);
                                if("list".equals(recJson.optString("state"))){
                                    received=CainiaoJob.extractReceived(recJson);
                                    skippedReceived=Math.max(0,recJson.optInt("skipped"))+recJson.getJSONArray("rows").length()-received.size();
                                }
                            }
                            hasMore=recMore;
                            if(!recLoading&&loadingMore){
                                loadingMore=false;handler.removeCallbacks(clearMore);
                            }
                            updateMoreBtn();
                            if(pending.isEmpty()&&received.isEmpty()){
                                status.setText(sawLogin?"未检测到包裹。如关闭了登录框，请刷新重试。":"当前未显示待收或已收件，无法确认登录状态。已有记录会保留。");
                                preview.setText("重新检查");
                                if(requested)say("没有可导入的包裹。请确认网页登录状态。");
                            }else{
                                showCount(pending,received,skippedPending+skippedReceived,requested);
                            }
                        }catch(JSONException|RuntimeException e){
                            if(!pending.isEmpty())showCount(pending,new ArrayList<>(),skippedPending,requested);
                            else{
                                status.setText("暂时无法识别此页面，未更改本地记录。");
                                preview.setText("重新检查");
                            }
                        }
                        schedule(3000);
                    });
                    return;
                }else{
                    hasMore=false;loadingMore=false;handler.removeCallbacks(clearMore);updateMoreBtn();
                    status.setText("还没有读到包裹列表。请等待加载，或点右上角刷新。");
                    preview.setText("检查包裹");
                    if(requested)say("请确认页面已显示包裹列表和完整运单号");
                }
            }catch(JSONException|RuntimeException e){
                status.setText("暂时无法识别此页面，未更改本地记录。");
                preview.setText("重新检查");
            }
            schedule(3000);
        });
    }
    private void showCount(ArrayList<Shipment> pending,ArrayList<Shipment> received,int skippedPending,boolean requested){
        if(pending.isEmpty()&&received.isEmpty()){
            status.setText("没有可导入的完整运单。已跳过隐藏单号。");
            preview.setText("重新检查");return;
        }
        String skip=skippedPending==0?"":"，跳过 "+skippedPending+" 条";
        if(!pending.isEmpty()&&!received.isEmpty()){
            status.setText("已识别 "+pending.size()+" 件待收、"+received.size()+" 件已收"+skip+(hasMore?"。点「加载更多」可继续翻页。":"，已全部加载。"));
            preview.setText("预览 "+(pending.size()+received.size())+" 件");
        }else if(!pending.isEmpty()){
            status.setText("已识别 "+pending.size()+" 件待收"+skip+(hasMore?"。点「加载更多」查看已收包裹。":"。"));
            preview.setText("预览 "+pending.size()+" 件");
        }else{
            status.setText("已识别 "+received.size()+" 件已收包裹"+skip+(hasMore?"。点「加载更多」可继续翻页。":"，已全部加载。"));
            preview.setText("预览 "+received.size()+" 件已收");
        }
        if(!requested)return;
        LinearLayout holder=sheet(pending.isEmpty()?"导入已收包裹":"核对菜鸟包裹");
        sheet.setOnDismissListener(d->{sheet=null;schedule(1000);});
        if(!pending.isEmpty())note(holder,"待收件导入后会查询对应物流详情，保留已有备注和已取状态。");
        else note(holder,"已收包裹将归入「已取」，不会覆盖本地仍在待取或运输中的包裹。");
        CheckBox titles=new CheckBox(this);titles.setText("同时保存商品名称");titles.setTextColor(ink);
        styleToggle(titles);
        titles.setChecked(Book.prefs(this).getBoolean("webTitles",false));titles.setMinHeight(dp(46));fill(holder,titles);
        CheckBox includeReceived=null;
        if(!received.isEmpty()){
            includeReceived=new CheckBox(this);
            includeReceived.setText("同时导入已收包裹（"+received.size()+" 件，归入「已取」）");
            includeReceived.setTextColor(ink);
            styleToggle(includeReceived);
            includeReceived.setChecked(pending.isEmpty()||Book.prefs(this).getBoolean("webReceived",true));
            includeReceived.setMinHeight(dp(46));fill(holder,includeReceived);
        }
        final CheckBox recBox=includeReceived;
        CheckBox auto=null;
        if(!pending.isEmpty()||CainiaoJob.enabled(this)){
            auto=new CheckBox(this);auto.setText("约每 2 小时自动同步");auto.setTextColor(ink);
            styleToggle(auto);
            auto.setChecked(CainiaoJob.enabled(this));auto.setMinHeight(dp(46));fill(holder,auto);
            note(holder,"开启后，系统会安排后台联网，用本机网页登录状态更新首屏列表和在途轨迹。可随时在设置中关闭。");
        }
        final CheckBox autoBox=auto;
        for(Shipment item:pending){
            rule(holder);gap(holder,9);
            fill(holder,single(item.title(),15,ink,true));
            note(holder,(item.carrier.isEmpty()?"":item.carrier+"  ·  ")+item.tail()+"  ·  "+item.stage);
        }
        if(!received.isEmpty()){
            int shown=Math.min(received.size(),15);
            for(int i=0;i<shown;i++){
                Shipment item=received.get(i);
                rule(holder);gap(holder,9);
                fill(holder,single(item.title(),15,sub,true));
                note(holder,(item.carrier.isEmpty()?"":item.carrier+"  ·  ")+item.tail()+"  ·  已收");
            }
            if(received.size()>shown)note(holder,"等共 "+received.size()+" 件已收包裹。");
        }
        gap(holder,9);
        int initCount=pending.size()+(recBox!=null&&recBox.isChecked()?received.size():0);
        TextView confirmBtn=action("同步 "+initCount+" 件到包裹包裹",2,()->{
            boolean wantRec=recBox!=null&&recBox.isChecked();
            ArrayList<Shipment> chosen=new ArrayList<>(pending);
            if(wantRec)chosen.addAll(received);
            if(chosen.isEmpty()){say("请先勾选要导入的包裹");return;}
            boolean ready=false;
            for(Shipment item:chosen){
                if(!titles.isChecked())item.label="";
                ready|=item.status==Shipment.READY;
            }
            int changed=Book.ingest(this,chosen);
            SharedPreferences.Editor ed=Book.prefs(this).edit().putLong("webSync",System.currentTimeMillis())
                .putBoolean("webTitles",titles.isChecked()).remove("webNote");
            if(recBox!=null&&!pending.isEmpty())ed.putBoolean("webReceived",recBox.isChecked());
            ed.apply();
            if(autoBox!=null){
                if(autoBox.isChecked())CainiaoJob.enable(this);else CainiaoJob.disable(this,"");
            }
            boolean doneOnly=pending.isEmpty()&&!chosen.isEmpty();
            setResult(RESULT_OK,new Intent().putExtra("ready",ready).putExtra("doneOnly",doneOnly).putExtra("changed",changed));
            finish();
        });
        if(recBox!=null){
            recBox.setOnCheckedChangeListener((b,v)->{
                int total=pending.size()+(v?received.size():0);
                confirmBtn.setText("同步 "+total+" 件到包裹包裹");
            });
        }
        fill(holder,confirmBtn);
    }
    private void forget(){
        if(clearing)return;
        clearing=true;
        CainiaoJob.disable(this,"");
        if(web!=null){web.stopLoading();web.clearHistory();web.clearCache(true);web.clearFormData();}
        dispose();
        Book.prefs(this).edit().remove("webConsent").remove("webSync").remove("webTitles").apply();
        WebStorage.getInstance().deleteAllData();
        CookieManager cm=CookieManager.getInstance();
        cm.removeAllCookies(ignored->{
            cm.flush();if(!isDestroyed()){say("已清除包裹包裹内的网页登录");finish();}
        });
    }
    @Override public void onResume(){super.onResume();applySecureFlag(getWindow());active=true;if(web!=null)web.onResume();schedule(1100);}
    @Override public void onPause(){active=false;handler.removeCallbacks(inspect);handler.removeCallbacks(clearMore);if(web!=null)web.onPause();super.onPause();}
    @Override public void onStart(){super.onStart();CainiaoJob.visiting(true);}
    @Override public void onStop(){if(web!=null)CookieManager.getInstance().flush();CainiaoJob.visiting(false);super.onStop();}
    private void dispose(){
        handler.removeCallbacks(inspect);handler.removeCallbacks(clearMore);navigation++;
        WebView v=web;web=null;
        if(v!=null){if(frame!=null)frame.removeView(v);v.destroy();}
    }
    @Override public void onDestroy(){active=false;dispose();super.onDestroy();}
}
