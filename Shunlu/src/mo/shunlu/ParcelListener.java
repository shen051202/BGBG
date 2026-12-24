package mo.shunlu;

import android.app.*;
import android.content.*;
import android.os.*;
import android.service.notification.*;
import java.util.*;

public final class ParcelListener extends NotificationListenerService {
    static final String[] NAMES={"菜鸟","淘宝","京东","拼多多","短信"};
    static final String[] PACKAGES={"com.cainiao.wireless","com.taobao.taobao","com.jingdong.app.mall","com.xunmeng.pinduoduo",
        "com.samsung.android.messaging","com.google.android.apps.messaging","com.android.mms","com.android.messaging"};
    private static ParcelListener active;
    static boolean allowed(Context c){
        return c.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(new ComponentName(c,ParcelListener.class));
    }
    static boolean listening(){return active!=null;}
    @Override public void onListenerConnected(){
        active=this;
        Book.prefs(this).edit().putLong("connected",System.currentTimeMillis()).apply();
        scan();
    }
    @Override public void onListenerDisconnected(){
        if(active==this)active=null;
        Book.prefs(this).edit().remove("connected").apply();
    }
    @Override public void onDestroy(){if(active==this)active=null;super.onDestroy();}
    static int scan(){
        if(active==null)return -1;
        try{
            StatusBarNotification[] current=active.getActiveNotifications();
            if(current==null)return 0;
            Arrays.sort(current,Comparator.comparingLong(StatusBarNotification::getPostTime));
            List<Shipment> parsed=new ArrayList<>();
            for(StatusBarNotification n:current)parsed.addAll(active.handle(n));
            return parsed.isEmpty()?0:Book.ingest(active,parsed);
        }catch(SecurityException|IllegalStateException ex){return -1;}
    }
    @Override public void onNotificationPosted(StatusBarNotification n){
        if(active!=this)return;
        List<Shipment> parsed=handle(n);
        if(!parsed.isEmpty())Book.ingest(this,parsed);
    }
    private static String text(Bundle extras,String key) {
        CharSequence value=extras.getCharSequence(key);
        return value==null?"":value.subSequence(0,Math.min(value.length(),1600)).toString();
    }
    private List<Shipment> handle(StatusBarNotification n){
        List<Shipment> empty=Collections.emptyList();
        if(n==null)return empty;
        int index=Arrays.asList(PACKAGES).indexOf(n.getPackageName());
        if(index<0)return empty;
        index=Math.min(index,4);
        SharedPreferences pref=Book.prefs(this);
        if(!pref.getBoolean("source"+index,index<4)||n.getPostTime()<=pref.getLong("ignoreBefore",0)
            ||System.currentTimeMillis()-n.getPostTime()>3*Shipment.DAY)return empty;
        Notification note=n.getNotification();
        if(note==null||note.extras==null||(note.flags&Notification.FLAG_GROUP_SUMMARY)!=0)return empty;
        try{
            String title=index==4?"":text(note.extras,Notification.EXTRA_TITLE);
            String content=text(note.extras,Notification.EXTRA_BIG_TEXT);
            if(content.isEmpty())content=text(note.extras,Notification.EXTRA_TEXT);
            List<Shipment> found=Parser.parse(title+" "+content,NAMES[index],true);
            for(Shipment s:found)s.updated=n.getPostTime();
            return found;
        }catch(RuntimeException badExtras){return empty;}
    }
}
