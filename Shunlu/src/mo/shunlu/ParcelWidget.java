package mo.shunlu;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.*;
import android.text.*;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.widget.RemoteViews;
import java.util.*;

public final class ParcelWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c,AppWidgetManager manager,int[] ids){update(c);}
    static void update(Context c) {
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        if(manager==null)return;
        ComponentName component=new ComponentName(c,ParcelWidget.class);
        if(manager.getAppWidgetIds(component).length==0)return;
        SharedPreferences p=Book.prefs(c);
        RemoteViews views=new RemoteViews(c.getPackageName(),R.layout.widget);
        int ready=0,moving=0;
        LinkedHashSet<String> stops=new LinkedHashSet<>();
        ArrayList<String> codes=new ArrayList<>();
        for(Shipment s:Book.load(c)){
            if(s.status==Shipment.MOVING)moving++;
            if(s.status==Shipment.READY){
                ready++;stops.add(s.stop());
                if(!s.code.isEmpty())codes.add(s.code);
            }
        }
        String sub=ready==0?(moving==0?"今天不用取件":"点开查看包裹"):String.join(" · ",stops);
        if(p.getBoolean("reveal",false)&&!codes.isEmpty())sub=String.join("  ",codes);
        boolean white=p.getBoolean("white",false);
        Palette pal=Palette.of(Palette.clamp(p.getInt("theme",0)),white);
        String head="待取 "+ready;
        String tail="  ·  在途 "+moving;
        SpannableString label=new SpannableString(head+tail);
        label.setSpan(new ForegroundColorSpan(pal.accent),0,head.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        label.setSpan(new ForegroundColorSpan(pal.ink),head.length(),label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        views.setTextViewText(R.id.counts,label);
        views.setTextViewText(R.id.hint,sub);
        views.setTextColor(R.id.hint,pal.sub);
        int size=p.getInt("font",15);
        views.setTextViewTextSize(R.id.counts,TypedValue.COMPLEX_UNIT_SP,size);
        views.setTextViewTextSize(R.id.hint,TypedValue.COMPLEX_UNIT_SP,Math.max(10,size-2));
        int opacity=p.getInt("opacity",85);
        float density=c.getResources().getDisplayMetrics().density;
        int w=(int)(240*density),h=(int)(76*density);
        Bitmap bg=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bg);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        float strokeW=density;
        float half=strokeW/2f;
        float radius=22f*density;
        int alpha=opacity*255/100;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(pal.panel);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(half,half,w-half,h-half,radius,radius,paint);
        if(alpha>0){
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(strokeW);
            paint.setColor(pal.border);
            paint.setAlpha(alpha);
            canvas.drawRoundRect(half,half,w-half,h-half,radius,radius,paint);
        }
        views.setImageViewBitmap(R.id.backdrop,bg);
        Intent i=new Intent(c,MainActivity.class).setAction("mo.shunlu.OPEN").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        views.setOnClickPendingIntent(R.id.surface,PendingIntent.getActivity(c,4,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
        manager.updateAppWidget(component,views);
    }
}
