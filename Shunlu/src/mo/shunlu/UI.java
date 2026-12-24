package mo.shunlu;

import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;

abstract class UI extends Activity {
    boolean night;
    int themeIndex;
    int bg,panel,surfaceAlt,border,ink,sub,muted,accent,wash,reverse,line,red,redWash;
    int accentTop,accentBottom,accentStroke,shadow;
    int deliverInk,deliverWash,waitInk,waitWash;
    LinearLayout content;
    ScrollView screen;
    Dialog sheet;
    Dialog confirmDialog;
    Toast toast;

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        night=(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        themeIndex=Palette.clamp(Book.prefs(this).getInt("theme",0));
        Palette p=Palette.of(themeIndex,night);
        bg=p.bg; panel=p.panel; surfaceAlt=p.surfaceAlt; border=p.border; line=p.line;
        ink=p.ink; sub=p.sub; muted=p.muted;
        accent=p.accent; accentTop=p.accentTop; accentBottom=p.accentBottom;
        accentStroke=p.accentStroke; wash=p.wash; reverse=p.reverse; shadow=p.shadow;
        red=p.red; redWash=p.redWash;
        deliverInk=p.deliverInk; deliverWash=p.deliverWash;
        waitInk=p.waitInk; waitWash=p.waitWash;
        Window w=getWindow();
        applySecureFlag(w);
        w.setBackgroundDrawable(new ColorDrawable(bg));
        w.setStatusBarColor(bg);
        w.setNavigationBarColor(bg);
        screen=new ScrollView(this);
        screen.setBackgroundColor(bg);
        screen.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        screen.setFillViewport(true);
        screen.setClipToPadding(false);
        content=col();
        screen.addView(content,new FrameLayout.LayoutParams(-1,-2));
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            screen.setOnApplyWindowInsetsListener((v,insets)->{
                Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(i.left,i.top,i.right,i.bottom);
                return insets;
            });
        }
        int pad=Math.max(dp(15),(getResources().getDisplayMetrics().widthPixels-dp(540))/2);
        content.setPadding(pad,dp(12),pad,dp(24));
        setContentView(wrapList(screen));
    }
    View wrapList(ScrollView list){return list;}
    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    LinearLayout col(){
        LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;
    }
    LinearLayout row(){
        LinearLayout v=new LinearLayout(this);v.setGravity(Gravity.CENTER_VERTICAL);return v;
    }
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    void fill(LinearLayout parent,View child){parent.addView(child,new LinearLayout.LayoutParams(-1,-2));}
    void flex(LinearLayout parent,View child){parent.addView(child,new LinearLayout.LayoutParams(0,-2,1));}
    void gap(LinearLayout parent,int n){parent.addView(new Space(this),dp(n),dp(n));}
    GradientDrawable shape(int color,int r){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(r));return d;
    }
    GradientDrawable bordered(int fill,int stroke,int r){
        GradientDrawable d=shape(fill,r);d.setStroke(dp(1),stroke);return d;
    }
    GradientDrawable topRounded(int fill,int stroke,int r){
        float rad=dp(r);
        GradientDrawable d=new GradientDrawable();d.setColor(fill);
        d.setCornerRadii(new float[]{rad,rad,rad,rad,0,0,0,0});
        d.setStroke(dp(1),stroke);return d;
    }
    View dot(int color,int sizeDp){
        View v=new View(this);
        GradientDrawable d=new GradientDrawable();d.setShape(GradientDrawable.OVAL);d.setColor(color);
        v.setBackground(d);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp),dp(sizeDp)));
        return v;
    }
    int stageColor(String stage){
        if(stage!=null){
            if(stage.matches(".*(?:派送|配送|派件).*"))return deliverInk;
            if(stage.matches(".*(?:待揽收|等待揽收|尚未揽收|未揽收).*"))return waitInk;
        }
        return accent;
    }
    int stageWash(String stage){
        if(stage!=null){
            if(stage.matches(".*(?:派送|配送|派件).*"))return deliverWash;
            if(stage.matches(".*(?:待揽收|等待揽收|尚未揽收|未揽收).*"))return waitWash;
        }
        return wash;
    }
    LinearLayout stagePill(String stage){
        String label=stage==null||stage.isEmpty()?"运输中":stage;
        int fg=stageColor(label),bgColor=stageWash(label);
        LinearLayout pill=row();pill.setBackground(shape(bgColor,14));pad(pill,9,4);
        pill.addView(dot(fg,6));gap(pill,5);
        pill.addView(single(label,12,fg,true));
        return pill;
    }
    void styleToggle(CompoundButton b){
        ColorStateList states=new ColorStateList(
            new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
            new int[]{accent,muted});
        b.setButtonTintList(states);
        if(b instanceof Switch){
            Switch sw=(Switch)b;
            sw.setThumbTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
                new int[]{accent,night?muted:panel}));
            sw.setTrackTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
                new int[]{(accent&0x00ffffff)|0x66000000,border}));
        }
    }
    void copyText(String value,String toastMsg){
        if(value==null||value.isEmpty())return;
        android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        if(cm!=null){
            cm.setPrimaryClip(ClipData.newPlainText("shunlu",value));
            say(toastMsg);
        }
    }
    GradientDrawable accentPill(int radius){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{accentTop,accentBottom});
        d.setCornerRadius(dp(radius));
        if(accentStroke!=0)d.setStroke(dp(1),accentStroke);
        return d;
    }
    ImageView icon(int resId,int sizeDp,int tint){
        ImageView v=new ImageView(this);
        v.setImageResource(resId);
        v.setImageTintList(ColorStateList.valueOf(tint));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp),dp(sizeDp)));
        return v;
    }
    void tap(View v,int color,int radius,Runnable fn){
        int ripple=(accent&0x00ffffff)|(night?0x26000000:0x1c000000);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple),shape(color,radius),shape(Color.WHITE,radius)));
        v.setOnClickListener(a->fn.run());
        v.setFocusable(true);
    }
    void tapBordered(View v,int fill,int stroke,int radius,Runnable fn){
        int ripple=(accent&0x00ffffff)|(night?0x26000000:0x1c000000);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple),bordered(fill,stroke,radius),shape(Color.WHITE,radius)));
        v.setOnClickListener(a->fn.run());
        v.setFocusable(true);
    }
    TextView text(String value,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(value);v.setTextColor(color);
        v.setTextSize(size);v.setIncludeFontPadding(false);
        if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        v.setLineSpacing(dp(2),1f);
        return v;
    }
    TextView single(String value,int size,int color,boolean bold){
        TextView v=text(value,size,color,bold);
        v.setSingleLine();v.setEllipsize(TextUtils.TruncateAt.END);return v;
    }
    TextView action(String title,int style,Runnable fn){
        TextView b=text(title,14,style==2?reverse:style<0?red:accent,true);
        tap(b,style==2?accent:style==1?wash:0,24,fn);
        b.setGravity(Gravity.CENTER);b.setMinHeight(dp(46));pad(b,14,9);
        b.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName("android.widget.Button");
            }
        });
        return b;
    }
    void rule(LinearLayout holder){
        View v=new View(this);v.setBackgroundColor(line);holder.addView(v,-1,dp(1));
    }
    LinearLayout card(LinearLayout parent) {
        LinearLayout box=col();box.setBackground(bordered(panel,border,20));pad(box,16,11);
        if(!night){
            box.setElevation(dp(2));
            if(Build.VERSION.SDK_INT>=28){
                box.setOutlineAmbientShadowColor((accent&0x00ffffff)|0x14000000);
                box.setOutlineSpotShadowColor((accent&0x00ffffff)|0x1e000000);
            }
        }
        fill(parent,box);gap(parent,12);return box;
    }
    void note(LinearLayout parent,String value){
        TextView n=text(value,13,sub,false);n.setLineSpacing(dp(4),1);pad(n,3,6);fill(parent,n);
    }
    void section(LinearLayout parent,String value){
        TextView title=text(value,16,ink,true);pad(title,3,9);fill(parent,title);
    }
    void applySecureFlag(Window w){
        if(w==null)return;
        if(Book.prefs(this).getBoolean("secureScreen",false))w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else w.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    ImageView cat(int size){
        ImageView v=new ImageView(this);v.setImageResource(R.drawable.parcel_mascot);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));return v;
    }
    void say(String msg){
        if(toast!=null)toast.cancel();toast=Toast.makeText(this,msg,Toast.LENGTH_SHORT);toast.show();
    }
    void close(){
        if(sheet!=null)sheet.dismiss();sheet=null;
    }
    void closeConfirm(){
        if(confirmDialog!=null)confirmDialog.dismiss();confirmDialog=null;
    }
    private static final class MaxHeightScrollView extends ScrollView {
        private final int maxHeight;
        MaxHeightScrollView(Context context,int maxHeight){super(context);this.maxHeight=maxHeight;}
        @Override protected void onMeasure(int widthMeasureSpec,int heightMeasureSpec){
            int mode=MeasureSpec.getMode(heightMeasureSpec);
            int size=MeasureSpec.getSize(heightMeasureSpec);
            if(mode==MeasureSpec.UNSPECIFIED||size>maxHeight){
                heightMeasureSpec=MeasureSpec.makeMeasureSpec(maxHeight,MeasureSpec.AT_MOST);
            }
            super.onMeasure(widthMeasureSpec,heightMeasureSpec);
        }
    }
    LinearLayout sheet(String title) {
        close();
        sheet=new Dialog(this);
        sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root=col();
        root.setBackground(topRounded(panel,border,26));
        View handle=new View(this);
        handle.setBackground(shape(border,2));
        LinearLayout.LayoutParams hlp=new LinearLayout.LayoutParams(dp(36),dp(4));
        hlp.gravity=Gravity.CENTER_HORIZONTAL;
        hlp.topMargin=dp(10);hlp.bottomMargin=dp(6);
        root.addView(handle,hlp);
        LinearLayout header=row();pad(header,20,6);
        flex(header,text(title,20,ink,true));
        TextView dismissBtn=action("关闭",0,this::close);
        dismissBtn.setTextColor(sub);dismissBtn.setTextSize(13);
        dismissBtn.setMinHeight(dp(36));pad(dismissBtn,14,6);
        tap(dismissBtn,surfaceAlt,18,this::close);
        header.addView(dismissBtn);
        fill(root,header);gap(root,4);
        rule(root);
        int maxH=(int)(getResources().getDisplayMetrics().heightPixels*0.80f);
        MaxHeightScrollView sv=new MaxHeightScrollView(this,maxH);
        sv.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        LinearLayout column=col();
        column.setPadding(dp(20),dp(14),dp(20),dp(24));
        sv.addView(column,new FrameLayout.LayoutParams(-1,-2));
        fill(root,sv);
        if(Build.VERSION.SDK_INT>=30){
            root.setOnApplyWindowInsetsListener((v,insets)->{
                Insets i=insets.getInsets(WindowInsets.Type.navigationBars());
                column.setPadding(dp(20),dp(14),dp(20),dp(24)+i.bottom);
                return insets;
            });
        }
        sheet.setContentView(root);
        Window w=sheet.getWindow();
        applySecureFlag(w);
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setDimAmount(night?0.62f:0.36f);
        w.setWindowAnimations(R.style.SheetAnim);
        w.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        sheet.show();
        w.setLayout(Math.min(dp(540),getResources().getDisplayMetrics().widthPixels),-2);
        return column;
    }
    EditText field(LinearLayout holder,String label,String hint,String value,int max){
        if(!label.isEmpty()){gap(holder,8);fill(holder,text(label,13,sub,true));gap(holder,4);}
        EditText e=new EditText(this);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setSingleLine();e.setTextSize(16);e.setTextColor(ink);e.setHintTextColor(muted);
        e.setHint(hint);e.setText(value);e.setContentDescription(label.isEmpty()?hint:label);
        e.setBackground(bordered(surfaceAlt,border,14));pad(e,14,12);fill(holder,e);return e;
    }
    void confirm(String title,String message,String verb,Runnable run){
        closeConfirm();
        Dialog d=new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        confirmDialog=d;
        LinearLayout box=col();
        box.setBackground(bordered(panel,border,24));
        box.setPadding(dp(22),dp(20),dp(22),dp(20));
        fill(box,text(title,18,ink,true));
        gap(box,10);
        TextView msg=text(message,14,sub,false);
        msg.setLineSpacing(dp(4),1f);
        fill(box,msg);
        gap(box,18);
        LinearLayout buttons=row();
        TextView cancel=action("取消",0,()->{if(confirmDialog==d)closeConfirm();else d.dismiss();});
        cancel.setTextColor(sub);cancel.setMinHeight(dp(44));
        tap(cancel,surfaceAlt,22,()->{if(confirmDialog==d)closeConfirm();else d.dismiss();});
        flex(buttons,cancel);
        gap(buttons,10);
        boolean destructive=verb.contains("删除")||verb.contains("清空")||verb.contains("清除");
        TextView ok=action(verb,2,()->{
            if(confirmDialog==d)closeConfirm();else d.dismiss();
            run.run();
        });
        ok.setMinHeight(dp(44));
        if(destructive){
            ok.setTextColor(reverse);
            tap(ok,red,22,()->{
                if(confirmDialog==d)closeConfirm();else d.dismiss();
                run.run();
            });
        }
        flex(buttons,ok);
        fill(box,buttons);
        d.setContentView(box);
        d.setOnDismissListener(x->{if(confirmDialog==d)confirmDialog=null;});
        Window w=d.getWindow();
        applySecureFlag(w);
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setDimAmount(night?0.62f:0.36f);
        d.show();
        w.setLayout(Math.min(dp(400),getResources().getDisplayMetrics().widthPixels-dp(40)),-2);
    }
    @Override public void onDestroy(){closeConfirm();close();super.onDestroy();}
}
