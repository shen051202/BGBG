package mo.shunlu;

import android.annotation.SuppressLint;
import android.app.job.*;
import android.content.*;
import android.graphics.Color;
import android.os.*;

import android.webkit.*;
import org.json.*;
import java.util.*;
import java.io.*;

public final class CainiaoJob extends JobService {
    private static final int ID=8131;
    private static final long PERIOD=2L*60*60*1000;
    private static int visible;
    private static CainiaoJob running;
    private final Handler main=new Handler(Looper.getMainLooper());
    private WebSync sync;
    private JobParameters task;
    static void visiting(boolean open){
        visible=Math.max(0,visible+(open?1:-1));
        if(open&&running!=null)running.done("");
    }
    static boolean enabled(Context c){
        SharedPreferences p=Book.prefs(c);
        return p.getBoolean("webAuto",false)&&p.getBoolean("webConsent",false)&&p.getLong("webSync",0)>0;
    }
    static void disable(Context c,String note){
        Book.prefs(c).edit().putBoolean("webAuto",false).putString("webNote",note).apply();
        if(running!=null)running.done("");
        c.getSystemService(JobScheduler.class).cancel(ID);
    }
    static boolean enable(Context c){
        if(!Book.prefs(c).getBoolean("webConsent",false)||Book.prefs(c).getLong("webSync",0)==0)return false;
        try{
            JobScheduler scheduler=c.getSystemService(JobScheduler.class);
            JobInfo periodic=new JobInfo.Builder(ID,new ComponentName(c,CainiaoJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(PERIOD,30L*60*1000)
                .setPersisted(true).build();
            if(scheduler.schedule(periodic)==JobScheduler.RESULT_SUCCESS){
                Book.prefs(c).edit().putBoolean("webAuto",true).remove("webNote").apply();return true;
            }
        }catch(RuntimeException ignored){}
        disable(c,"定时任务未开启");return false;
    }
    @SuppressLint("SetJavaScriptEnabled")
    static void configure(WebView v){
        v.setBackgroundColor(Color.WHITE);
        WebSettings s=v.getSettings();
        s.setAllowFileAccess(false);s.setAllowContentAccess(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);
        if(Build.VERSION.SDK_INT>=33)s.setAlgorithmicDarkeningAllowed(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(v,true);
    }
    static String reader(Context c,String filename)throws IOException{
        try(Scanner scanner=new Scanner(c.getAssets().open(filename),"UTF-8")){
            scanner.useDelimiter("\\A");return scanner.next();
        }
    }
    static ArrayList<Shipment> extract(JSONObject json)throws JSONException{
        JSONArray rows=json.getJSONArray("rows");
        LinkedHashMap<String,Shipment> unique=new LinkedHashMap<>();
        for(int i=0;i<Math.min(100,rows.length());i++){
            JSONArray r=rows.getJSONArray(i);
            Shipment item=Cainiao.read(r.getString(0),r.getString(1),r.getString(2),r.getString(3));
            if(item!=null)unique.put(item.waybill,item);
        }
        return new ArrayList<>(unique.values());
    }
    static ArrayList<Shipment> extractReceived(JSONObject json)throws JSONException{
        JSONArray rows=json.getJSONArray("rows");
        LinkedHashMap<String,Shipment> unique=new LinkedHashMap<>();
        long now=System.currentTimeMillis();
        int idx=0;
        for(int i=0;i<Math.min(100,rows.length());i++){
            JSONArray r=rows.getJSONArray(i);
            String signed=r.optString(4,"");
            Shipment item=Cainiao.readReceived(r.getString(0),r.getString(1),r.getString(2),r.getString(3),signed);
            if(item!=null&&!unique.containsKey(item.waybill)){
                if(Cainiao.parseSignedTime(signed)<=0)item.updated=now-(idx++)*1000L;
                unique.put(item.waybill,item);
            }
        }
        return new ArrayList<>(unique.values());
    }
    @Override public boolean onStartJob(JobParameters params){
        if(visible!=0||!enabled(this)||task!=null)return false;
        if(System.currentTimeMillis()-Book.prefs(this).getLong("webSync",0)<30L*60*1000)return false;
        task=params;running=this;
        main.post(this::begin);
        main.postDelayed(()->done("网页超时，保留上次记录"),90000);
        return true;
    }
    private void begin(){
        if(task==null||!enabled(this)||visible!=0){done("");return;}
        sync=new WebSync(this,null,new WebSync.Listener(){
            public void progress(String message){}
            public void complete(String message,boolean login){
                if(login){disable(CainiaoJob.this,"请重新登录菜鸟");return;}
                done(message.startsWith("已核对")||message.startsWith("列表已刷新")||message.startsWith("包裹更新")?"":message);
            }
        });
        sync.list();
    }
    private void release(){
        main.removeCallbacksAndMessages(null);
        task=null;if(running==this)running=null;
        if(sync!=null){sync.cancel();sync=null;}
    }
    private void done(String note){
        JobParameters finishing=task;
        if(finishing==null)return;
        if(!note.isEmpty())Book.prefs(this).edit().putString("webNote",note).apply();
        release();jobFinished(finishing,false);
    }
    @Override public boolean onStopJob(JobParameters params){release();return false;}
    @Override public void onDestroy(){release();super.onDestroy();}
}

