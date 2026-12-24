package mo.bgbg;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Checks GitHub Releases for newer BGBG versions. */
final class Updater {
    static final long INTERVAL=12L*60*60*1000;
    private static final int MAX_BYTES=256*1024;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());

    static final class Release {
        final String tag,pageUrl,apkUrl,notes;
        Release(String tag,String pageUrl,String apkUrl,String notes){
            this.tag=tag;this.pageUrl=pageUrl;this.apkUrl=apkUrl;this.notes=notes;
        }
    }

    interface Callback {
        void onResult(Release update,String error);
    }

    static String currentVersion(Context c){
        try{
            PackageInfo info=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
            if(info.versionName!=null&&!info.versionName.isEmpty())return info.versionName;
        }catch(PackageManager.NameNotFoundException|RuntimeException ignored){}
        return "0.6.0-beta.4";
    }

    private static void clearPending(SharedPreferences.Editor ed){
        ed.remove("pendingUpdateTag")
          .remove("pendingUpdateUrl")
          .remove("pendingUpdateApk")
          .remove("pendingUpdateNotes");
    }

    static Release cached(Context c){
        SharedPreferences p=Book.prefs(c);
        String tag=p.getString("pendingUpdateTag","");
        if(tag.isEmpty())return null;
        if(!UpdateCheck.isNewer(currentVersion(c),tag)){
            SharedPreferences.Editor ed=p.edit();
            clearPending(ed);
            ed.apply();
            return null;
        }
        if(tag.equals(p.getString("ignoredUpdateTag","")))return null;
        String pageUrl=p.getString("pendingUpdateUrl",UpdateCheck.RELEASES_URL);
        if(!UpdateCheck.trustedUrl(pageUrl))pageUrl=UpdateCheck.RELEASES_URL;
        String apkUrl=p.getString("pendingUpdateApk","");
        if(!apkUrl.isEmpty()&&!UpdateCheck.trustedUrl(apkUrl))apkUrl="";
        String notes=p.getString("pendingUpdateNotes","");
        return new Release(tag,pageUrl,apkUrl,notes);
    }

    static void ignore(Context c,String tag){
        SharedPreferences.Editor ed=Book.prefs(c).edit();
        ed.putString("ignoredUpdateTag",tag);
        clearPending(ed);
        ed.apply();
    }

    static boolean shouldAutoCheck(Context c){
        SharedPreferences p=Book.prefs(c);
        return p.getBoolean("autoUpdate",true)&&
            System.currentTimeMillis()-p.getLong("lastUpdateCheck",0)>=INTERVAL;
    }

    static void check(Context c,boolean manual,Callback cb){
        final Context app=c.getApplicationContext();
        final String current=currentVersion(app);
        new Thread(()->{
            Release found=null;
            String error=null;
            HttpURLConnection conn=null;
            try{
                conn=(HttpURLConnection)new URL(UpdateCheck.API_URL).openConnection();
                conn.setRequestMethod("GET");
                conn.setRequestProperty("Accept","application/vnd.github+json");
                conn.setRequestProperty("User-Agent","BGBG/"+current);
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(8000);
                int code=conn.getResponseCode();
                if(code==404){
                    SharedPreferences.Editor ed=Book.prefs(app).edit();
                    ed.putLong("lastUpdateCheck",System.currentTimeMillis());
                    clearPending(ed);
                    ed.apply();
                }else if(code!=200){
                    error="检查更新失败（HTTP "+code+"）";
                }else{
                    String body=readUtf8(conn.getInputStream());
                    JSONArray list=new JSONArray(body);
                    Release best=null;
                    for(int i=0;i<Math.min(10,list.length());i++){
                        JSONObject item=list.optJSONObject(i);
                        if(item==null||item.optBoolean("draft",false))continue;
                        String rawTag=item.optString("tag_name","");
                        String tag=UpdateCheck.normalizeTag(rawTag);
                        if(!UpdateCheck.isNewer(current,tag))continue;
                        if(best!=null&&UpdateCheck.compareVersion(tag,best.tag)<=0)continue;
                        String pageUrl=item.optString("html_url","");
                        if(!UpdateCheck.trustedUrl(pageUrl))pageUrl=UpdateCheck.RELEASES_URL;
                        String apkUrl=pickApk(item.optJSONArray("assets"));
                        String notes=UpdateCheck.cleanNotes(item.optString("body",""));
                        best=new Release(tag,pageUrl,apkUrl,notes);
                    }
                    SharedPreferences p=Book.prefs(app);
                    SharedPreferences.Editor ed=p.edit();
                    ed.putLong("lastUpdateCheck",System.currentTimeMillis());
                    if(best!=null){
                        ed.putString("pendingUpdateTag",best.tag)
                          .putString("pendingUpdateUrl",best.pageUrl)
                          .putString("pendingUpdateApk",best.apkUrl)
                          .putString("pendingUpdateNotes",best.notes);
                        if(manual&&best.tag.equals(p.getString("ignoredUpdateTag",""))){
                            ed.remove("ignoredUpdateTag");
                        }
                        found=best;
                    }else{
                        clearPending(ed);
                    }
                    ed.apply();
                }
            }catch(IOException|JSONException|RuntimeException e){
                error="无法连接 GitHub，请检查网络后重试";
            }finally{
                if(conn!=null)conn.disconnect();
            }
            final Release result=found;
            final String err=error;
            MAIN.post(()->cb.onResult(result,err));
        },"bgbg-update").start();
    }

    private static String pickApk(JSONArray assets){
        if(assets==null)return "";
        String fallback="";
        for(int i=0;i<assets.length();i++){
            JSONObject a=assets.optJSONObject(i);
            if(a==null)continue;
            String name=a.optString("name","");
            if(!name.toLowerCase(Locale.ROOT).endsWith(".apk"))continue;
            String url=a.optString("browser_download_url","");
            if(!UpdateCheck.trustedUrl(url))continue;
            if(name.toUpperCase(Locale.ROOT).startsWith("BGBG"))return url;
            if(fallback.isEmpty())fallback=url;
        }
        return fallback;
    }

    private static String readUtf8(InputStream in)throws IOException{
        try(InputStream stream=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];
            int n,total=0;
            while((n=stream.read(buf))!=-1){
                total+=n;
                if(total>MAX_BYTES)throw new IOException("response too large");
                out.write(buf,0,n);
            }
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
}
