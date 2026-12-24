package mo.bgbg;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

public final class MainActivity extends UI implements SharedPreferences.OnSharedPreferenceChangeListener {
    private static final int SYNC_REQUEST=31;
    private static final int SMS_REQUEST=32;
    private int pendingSmsDays=90;
    private int tab;
    private List<Shipment> demo;
    private SharedPreferences prefs;
    private int[] counts;
    private final Runnable redraw=()->render(false);
    private PullFrame pull;
    private WebSync sync;
    private Shipment focus;
    private LinearLayout timeline;
    private TextView report;
    private ProgressBar detailSpinner;
    private TextView detailCancel;
    private boolean refreshAfterImport;
    private int renderedTab=-1;
    private MainRoot rootView;
    private TabPager pager;
    private final ScrollView[] pageScrolls=new ScrollView[3];
    private final LinearLayout[] pageBodies=new LinearLayout[3];
    private TextView summaryView;
    private LinearLayout syncBtn,identityFab;
    private LinearLayout doneSearchRow,doneContent;
    private View doneSearchGap;
    private EditText doneSearch;
    private TextView doneClearBtn;
    private String doneQuery="";
    private List<Shipment> latestDone=new ArrayList<>();
    private boolean latestNoData;
    private ImageView syncIcon;
    private LinearLayout demoBanner,updateBanner;
    private TextView updateBannerText;
    private View demoGap,updateGap;
    private boolean checkingUpdate;
    private SegmentedTabs tabBar;

    private static final class MainRoot extends LinearLayout {
        TabPager pager;
        MainRoot(Context ctx){super(ctx);}
        @Override public boolean canScrollVertically(int direction){
            return pager!=null&&pager.canScrollVertically(direction);
        }
    }
    private static final class TabPager extends ViewGroup {
        interface OnOffset { void update(float pos); }
        interface OnPage { void select(int index); }
        private final ScrollView[] pages;
        private final OnOffset onOffset;
        private final OnPage onPage;
        private final PathInterpolator ease=new PathInterpolator(0.22f,1f,0.36f,1f);
        private final int slop,flingThreshold;
        private float pos=0f;
        private int current=0;
        private ValueAnimator anim;
        private VelocityTracker tracker;
        private float downX,downY,dragStartPos;
        private boolean dragging;

        TabPager(Context ctx,ScrollView[] pages,OnOffset onOffset,OnPage onPage){
            super(ctx);
            this.pages=pages;this.onOffset=onOffset;this.onPage=onPage;
            ViewConfiguration vc=ViewConfiguration.get(ctx);
            this.slop=vc.getScaledTouchSlop();
            this.flingThreshold=Math.max(vc.getScaledMinimumFlingVelocity()*3,
                Math.round(360f*ctx.getResources().getDisplayMetrics().density));
            for(ScrollView page:pages)addView(page);
        }
        @Override public boolean canScrollVertically(int direction){
            return pages[current].canScrollVertically(direction);
        }
        @Override protected void onMeasure(int wSpec,int hSpec){
            super.onMeasure(wSpec,hSpec);
            int w=getMeasuredWidth(),h=getMeasuredHeight();
            int cw=MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY);
            int ch=MeasureSpec.makeMeasureSpec(h,MeasureSpec.EXACTLY);
            for(ScrollView page:pages)page.measure(cw,ch);
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
            int w=r-l,h=b-t;
            for(int i=0;i<pages.length;i++)pages[i].layout(i*w,0,(i+1)*w,h);
            applyOffset(pos,false);
        }
        private void applyOffset(float p,boolean notify){
            pos=p;
            int w=getWidth();
            if(w>0)scrollTo(Math.round(pos*w),0);
            if(notify&&onOffset!=null)onOffset.update(Math.max(0f,Math.min(2f,pos)));
        }
        void jumpTo(int target){
            if(anim!=null){anim.cancel();anim=null;}
            dragging=false;
            current=Math.max(0,Math.min(2,target));
            applyOffset(current,true);
        }
        void setLivePos(float p){
            if(anim!=null){anim.cancel();anim=null;}
            dragging=false;
            applyOffset(Math.max(0f,Math.min(2f,p)),false);
        }
        void animateTo(int target){
            target=Math.max(0,Math.min(2,target));
            boolean changed=current!=target;
            current=target;
            if(changed&&onPage!=null)onPage.select(target);
            if(anim!=null){anim.cancel();anim=null;}
            if(Math.abs(pos-target)<0.001f){applyOffset(target,true);return;}
            int dur=Math.max(150,Math.min(280,Math.round(140f+130f*Math.abs(target-pos))));
            anim=ValueAnimator.ofFloat(pos,target);
            anim.setDuration(dur);
            anim.setInterpolator(ease);
            anim.addUpdateListener(a->applyOffset((Float)a.getAnimatedValue(),true));
            anim.start();
        }
        private void resetTracker(){
            if(tracker!=null){tracker.recycle();tracker=null;}
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent e){
            int a=e.getActionMasked();
            if(a==MotionEvent.ACTION_DOWN){
                downX=e.getX();downY=e.getY();dragStartPos=pos;dragging=false;
                resetTracker();tracker=VelocityTracker.obtain();tracker.addMovement(e);
                return false;
            }
            if(a==MotionEvent.ACTION_MOVE){
                if(tracker!=null)tracker.addMovement(e);
                float dx=e.getX()-downX,dy=e.getY()-downY;
                if(Math.abs(dx)>slop&&Math.abs(dx)>Math.abs(dy)*1.15f){
                    dragging=true;
                    if(anim!=null){anim.cancel();anim=null;}
                    dragStartPos=pos;downX=e.getX();
                    if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }
            }
            if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){
                resetTracker();dragging=false;
            }
            return false;
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(tracker==null)tracker=VelocityTracker.obtain();
            tracker.addMovement(e);
            int a=e.getActionMasked();
            int w=getWidth();
            if(a==MotionEvent.ACTION_DOWN){
                downX=e.getX();downY=e.getY();dragStartPos=pos;return true;
            }
            if(a==MotionEvent.ACTION_MOVE&&w>0){
                float dx=e.getX()-downX;
                if(!dragging&&Math.abs(dx)>slop){
                    dragging=true;
                    if(anim!=null){anim.cancel();anim=null;}
                    dragStartPos=pos;downX=e.getX();dx=0f;
                    if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
                }
                if(dragging){
                    float raw=dragStartPos-dx/(float)w;
                    if(raw<0f)raw=raw*0.22f;
                    else if(raw>2f)raw=2f+(raw-2f)*0.22f;
                    applyOffset(raw,true);
                }
                return true;
            }
            if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){
                if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);
                float vx=0f;
                if(tracker!=null){
                    tracker.computeCurrentVelocity(1000);
                    vx=tracker.getXVelocity();
                    resetTracker();
                }
                if(dragging){
                    dragging=false;
                    int base=Math.max(0,Math.min(2,Math.round(dragStartPos)));
                    int target;
                    if(Math.abs(pos-base)>=1f)target=Math.max(0,Math.min(2,Math.round(pos)));
                    else if(vx<-flingThreshold&&pos>base)target=Math.min(2,base+1);
                    else if(vx>flingThreshold&&pos<base)target=Math.max(0,base-1);
                    else if(pos>base+0.28f)target=Math.min(2,base+1);
                    else if(pos<base-0.28f)target=Math.max(0,base-1);
                    else target=base;
                    animateTo(target);
                }
                return true;
            }
            return super.onTouchEvent(e);
        }
        @Override protected void onDetachedFromWindow(){
            if(anim!=null){anim.cancel();anim=null;}
            resetTracker();
            super.onDetachedFromWindow();
        }
    }

    @Override View wrapList(ScrollView list){
        rootView=new MainRoot(this);
        rootView.setOrientation(LinearLayout.VERTICAL);
        rootView.setBackgroundColor(bg);
        int hPad=Math.max(dp(15),(getResources().getDisplayMetrics().widthPixels-dp(540))/2);
        LinearLayout topChrome=col();
        topChrome.setPadding(hPad,dp(10),hPad,dp(4));
        LinearLayout header=row();pad(header,4,2);
        LinearLayout heading=col();flex(header,heading);
        fill(heading,text("包裹包裹",28,ink,true));gap(heading,4);
        summaryView=single("",12,muted,false);
        summaryView.setFontFeatureSettings("tnum");
        summaryView.setOnClickListener(v->{if(demo==null)openCainiao();});
        fill(heading,summaryView);
        header.addView(cat(60));
        gap(header,6);
        syncBtn=row();syncBtn.setGravity(Gravity.CENTER);
        syncBtn.setContentDescription("菜鸟同步");
        tapBordered(syncBtn,panel,border,19,this::openCainiao);
        if(!night)syncBtn.setElevation(dp(1));
        syncIcon=icon(R.drawable.ic_sync,18,sub);
        syncBtn.addView(syncIcon);
        header.addView(syncBtn,new LinearLayout.LayoutParams(dp(38),dp(38)));
        gap(header,8);
        LinearLayout gear=row();gear.setGravity(Gravity.CENTER);
        gear.setContentDescription("设置");
        tapBordered(gear,panel,border,19,this::settings);
        if(!night)gear.setElevation(dp(1));
        gear.addView(icon(R.drawable.ic_settings,19,sub));
        header.addView(gear,new LinearLayout.LayoutParams(dp(38),dp(38)));
        fill(topChrome,header);gap(topChrome,8);
        demoBanner=row();demoBanner.setBackground(shape(wash,16));pad(demoBanner,12,0);
        flex(demoBanner,text("示例模式 · 不保存",13,accent,true));
        demoBanner.addView(action("退出示例",0,this::changeDemo));
        fill(topChrome,demoBanner);
        demoGap=new Space(this);
        topChrome.addView(demoGap,dp(8),dp(8));
        updateBanner=row();updateBanner.setBackground(bordered(wash,border,16));pad(updateBanner,12,0);
        updateBanner.setVisibility(View.GONE);
        updateBannerText=single("",13,accent,true);
        flex(updateBanner,updateBannerText);
        updateBanner.addView(action("查看",0,()->{
            Updater.Release r=Updater.cached(this);
            if(r!=null)showUpdateSheet(r);else updateUpdateBanner();
        }));
        fill(topChrome,updateBanner);
        updateGap=new Space(this);updateGap.setVisibility(View.GONE);
        topChrome.addView(updateGap,dp(8),dp(8));
        tabBar=new SegmentedTabs(this,new String[]{"待取","在途","已取"},k->{
            tab=k;renderedTab=k;tabBar.setSelectedState(k);pager.animateTo(k);
        },p->pager.setLivePos(p));
        fill(topChrome,tabBar);gap(topChrome,4);
        fill(rootView,topChrome);
        for(int i=0;i<3;i++){
            ScrollView sv=new ScrollView(this);
            sv.setFillViewport(true);
            sv.setClipChildren(false);
            sv.setClipToPadding(false);
            sv.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
            LinearLayout pageBody=col();
            pageBody.setClipChildren(false);
            pageBody.setClipToPadding(false);
            pageBody.setPadding(hPad,dp(6),hPad,dp(86));
            sv.addView(pageBody,new FrameLayout.LayoutParams(-1,-2));
            pageScrolls[i]=sv;pageBodies[i]=pageBody;
        }
        doneSearchRow=row();
        doneSearchRow.setBackground(bordered(panel,border,16));
        pad(doneSearchRow,12,2);
        doneSearchRow.setVisibility(View.GONE);
        doneSearch=new EditText(this);
        doneSearch.setBackground(null);
        doneSearch.setSingleLine();
        doneSearch.setMinHeight(dp(42));
        doneSearch.setTextSize(14);
        doneSearch.setTextColor(ink);
        doneSearch.setHintTextColor(muted);
        doneSearch.setHint("搜索已取（商品名、取件点、单号）");
        doneSearch.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        doneSearch.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        doneClearBtn=text("清除",12,sub,true);
        pad(doneClearBtn,8,6);
        tap(doneClearBtn,surfaceAlt,12,()->doneSearch.setText(""));
        doneClearBtn.setVisibility(View.GONE);
        doneSearch.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int b,int c){}
            public void afterTextChanged(Editable s){
                doneQuery=s.toString().trim();
                doneClearBtn.setVisibility(doneQuery.isEmpty()?View.GONE:View.VISIBLE);
                renderDoneList();
            }
        });
        flex(doneSearchRow,doneSearch);
        doneSearchRow.addView(doneClearBtn);
        fill(pageBodies[2],doneSearchRow);
        doneSearchGap=new Space(this);
        doneSearchGap.setVisibility(View.GONE);
        pageBodies[2].addView(doneSearchGap,dp(10),dp(10));
        doneContent=col();
        doneContent.setClipChildren(false);
        doneContent.setClipToPadding(false);
        fill(pageBodies[2],doneContent);
        pager=new TabPager(this,pageScrolls,p->tabBar.setLivePos(p),idx->{
            tab=idx;renderedTab=idx;tabBar.setSelectedState(idx);
        });
        rootView.pager=pager;
        rootView.addView(pager,new LinearLayout.LayoutParams(-1,0,1f));
        pull=new PullFrame(this,rootView,this::refresh,()->{stopSync();say("已取消刷新");});
        FrameLayout shell=new FrameLayout(this);
        shell.addView(pull,new FrameLayout.LayoutParams(-1,-1));
        int fabRight=Math.max(dp(18),hPad);
        identityFab=row();identityFab.setGravity(Gravity.CENTER);
        identityFab.setMinimumHeight(dp(48));
        pad(identityFab,15,12);
        tapBordered(identityFab,panel,border,24,this::openIdentity);
        identityFab.setElevation(night?dp(2):dp(4));
        if(!night&&Build.VERSION.SDK_INT>=28){
            identityFab.setOutlineAmbientShadowColor((accent&0x00ffffff)|0x14000000);
            identityFab.setOutlineSpotShadowColor((accent&0x00ffffff)|0x1e000000);
        }
        identityFab.setContentDescription("菜鸟身份码");
        identityFab.addView(icon(R.drawable.ic_identity,17,accent));
        gap(identityFab,7);
        identityFab.addView(text("身份码",14,ink,true));
        FrameLayout.LayoutParams flp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);
        flp.setMargins(0,0,fabRight,dp(18));
        shell.addView(identityFab,flp);
        if(Build.VERSION.SDK_INT>=30){
            shell.setOnApplyWindowInsetsListener((v,insets)->{
                Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                rootView.setPadding(i.left,i.top,i.right,0);
                for(ScrollView sv:pageScrolls)sv.setPadding(0,0,0,i.bottom);
                FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)identityFab.getLayoutParams();
                lp.setMargins(0,0,fabRight+i.right,dp(18)+i.bottom);
                identityFab.setLayoutParams(lp);
                return insets;
            });
        }
        return shell;
    }
    private void refresh(){
        if(demo!=null){say("示例包裹不联网");return;}
        if(sync!=null){say("正在刷新，请稍候");return;}
        if(!prefs.getBoolean("webConsent",false)||prefs.getLong("webSync",0)==0){
            openCainiao();return;
        }
        beginSync(null,false);
    }
    private void stopSync(){
        if(sync!=null){
            sync.cancel();sync=null;CainiaoJob.visiting(false);
        }
        if(pull!=null)pull.stop();
    }
    private void beginSync(Shipment one,boolean afterImport){
        stopSync();
        CainiaoJob.visiting(true);
        sync=new WebSync(this,pull,new WebSync.Listener(){
            @Override public void progress(String label){
                if(one!=null&&report!=null){
                    report.setText(label);
                    if(detailSpinner!=null)detailSpinner.setVisibility(View.VISIBLE);
                    if(detailCancel!=null)detailCancel.setVisibility(View.VISIBLE);
                }else pull.loading(label);
            }
            @Override public void complete(String message,boolean login){
                stopSync();
                if(login)CainiaoJob.disable(MainActivity.this,"请重新登录菜鸟");
                if(focus!=null&&timeline!=null&&demo==null){
                    Shipment live=Book.byId(MainActivity.this,focus.id);
                    if(live!=null&&live.waybill.equals(focus.waybill))drawHistory(live,message);
                }else{
                    render(false);say(message);
                }
            }
        });
        if(one!=null){
            if(detailSpinner!=null)detailSpinner.setVisibility(View.VISIBLE);
            if(detailCancel!=null)detailCancel.setVisibility(View.VISIBLE);
            sync.tracks(Collections.singletonList(one),true);
        }
        else if(afterImport)sync.tracks(Book.load(this),false);
        else sync.list();
    }

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=Book.prefs(this);
        tab=state==null?0:state.getInt("tab",0);
        if(state==null){
            for(Shipment item:Book.load(this)){
                if(item.status==Shipment.READY){tab=0;break;}
                if(item.status==Shipment.MOVING)tab=1;
            }
        }
        if(state!=null&&state.getBoolean("demo"))demo=Shipment.examples();
        accept(getIntent());
    }
    @Override public void onNewIntent(Intent i){super.onNewIntent(i);accept(i);}
    private void openIdentity(){
        stopSync();close();
        Runnable open=()->startActivity(new Intent(this,CainiaoActivity.class).putExtra("mode","identity"));
        if(prefs.getBoolean("webConsent",false)){open.run();return;}
        confirm("打开菜鸟身份码","将在包裹包裹内联网打开 page.cainiao.com 的菜鸟官方身份码页面，使用你的淘宝网页登录状态显示动态条码，包裹包裹不读取账号密码。","打开身份码",()->{
            prefs.edit().putBoolean("webConsent",true).apply();open.run();
        });
    }
    private void openCainiao(){
        stopSync();close();
        Runnable open=()->startActivityForResult(new Intent(this,CainiaoActivity.class),SYNC_REQUEST);
        if(prefs.getBoolean("webConsent",false)){open.run();return;}
        confirm("连接菜鸟网页版","将在包裹包裹内联网打开 page.cainiao.com 的「我的快递」，由淘宝网页提供登录。仅使用已有账号。网页可在本机保持登录，包裹包裹不读取登录表单。\n\n预览后可导入待收包裹的商品名、快递公司、单号和物流状态。这个入口可能只显示淘宝件。","打开官网",()->{
            prefs.edit().putBoolean("webConsent",true).apply();open.run();
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==SYNC_REQUEST&&result==RESULT_OK&&data!=null){
            demo=null;
            boolean doneOnly=data.getBooleanExtra("doneOnly",false);
            tab=doneOnly?Shipment.DONE:(data.getBooleanExtra("ready",false)?0:1);
            render(true);
            refreshAfterImport=!doneOnly&&counts[1]>0&&!data.getBooleanExtra("detail",false);
            int changed=data.getIntExtra("changed",0);
            say(changed>0?"菜鸟已新增或更新 "+changed+" 件":"已核对，包裹没有变化");
        }
    }
    @Override public void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);state.putInt("tab",tab);state.putBoolean("demo",demo!=null);
    }
    @Override public void onResume(){
        super.onResume();applySecureFlag(getWindow());prefs.registerOnSharedPreferenceChangeListener(this);render(false);
        if(refreshAfterImport){
            refreshAfterImport=false;beginSync(null,true);
        }
        if(demo==null&&!checkingUpdate&&Updater.shouldAutoCheck(this)){
            checkingUpdate=true;
            Updater.check(this,false,(rel,err)->{
                checkingUpdate=false;
                if(!isDestroyed())updateUpdateBanner();
            });
        }
    }
    @Override public void onStop(){stopSync();super.onStop();}
    @Override public void onPause(){
        prefs.unregisterOnSharedPreferenceChangeListener(this);super.onPause();
    }
    @Override public void onSharedPreferenceChanged(SharedPreferences p,String k){
        if(Book.KEY.equals(k)||"connected".equals(k)||"webSync".equals(k)||"webNote".equals(k)){
            rootView.removeCallbacks(redraw);rootView.post(redraw);
        }
    }
    private void accept(Intent i) {
        String a=i.getAction();
        if(Intent.ACTION_SEND.equals(a)||Intent.ACTION_PROCESS_TEXT.equals(a)){
            try {
                CharSequence t=i.getCharSequenceExtra(Intent.ACTION_SEND.equals(a)?Intent.EXTRA_TEXT:Intent.EXTRA_PROCESS_TEXT);
                if(t!=null&&t.length()>0&&t.length()<=12000){
                    demo=null;render(true);paste(t.toString());
                }else say("请分享不超过 12000 字的快递消息");
            }catch(RuntimeException ex){say("未读取到分享的文字");}
            setIntent(new Intent(this,MainActivity.class));
        }else if("mo.bgbg.OPEN".equals(a)){close();demo=null;tab=0;render(true);}
    }
    private List<Shipment> rows(){return demo==null?Book.load(this):demo;}
    private void save(List<Shipment> all){
        if(demo==null)Book.write(this,all);else demo=all;
        render(false);
    }
    private void changeDemo(){
        stopSync();close();doneQuery="";if(doneSearch!=null)doneSearch.setText("");
        demo=demo==null?Shipment.examples():null;tab=0;render(true);
    }
    private static final class SegmentedTabs extends FrameLayout {
        interface OnTab { void select(int index); }
        interface OnDrag { void drag(float pos); }
        private final View thumb;
        private final TextView[] labels=new TextView[3];
        private final String[] baseTitles;
        private final OnTab onSelect;
        private final OnDrag onDrag;
        private final ArgbEvaluator eval=new ArgbEvaluator();
        private final PathInterpolator ease=new PathInterpolator(0.22f,1f,0.36f,1f);
        private final int activeColor,inactiveColor,slop;
        private float pos=0f;
        private int selected=0;
        private ValueAnimator anim;
        private float downX,downY,dragStartPos;
        private boolean dragging;

        SegmentedTabs(UI ui,String[] titles,OnTab onSelect,OnDrag onDrag){
            super(ui);
            this.baseTitles=titles;
            this.onSelect=onSelect;
            this.onDrag=onDrag;
            this.activeColor=ui.night?0xfff7f4ff:0xffffffff;
            this.inactiveColor=ui.sub;
            this.slop=ViewConfiguration.get(ui).getScaledTouchSlop();
            setBackground(ui.bordered(ui.panel,ui.border,26));
            ui.pad(this,5,5);
            thumb=new View(ui);
            thumb.setBackground(ui.accentPill(21));
            if(ui.night){
                thumb.setElevation(0f);
            }else{
                thumb.setElevation(ui.dp(2));
                if(Build.VERSION.SDK_INT>=28){
                    thumb.setOutlineAmbientShadowColor((ui.accent&0x00ffffff)|0x24000000);
                    thumb.setOutlineSpotShadowColor(ui.shadow);
                }
            }
            addView(thumb,new LayoutParams(0,0));
            LinearLayout row=ui.row();
            Typeface medium=Typeface.create("sans-serif-medium",Typeface.NORMAL);
            for(int i=0;i<3;i++){
                final int index=i;
                TextView t=ui.text(titles[i]+" 0",14,inactiveColor,false);
                t.setTypeface(medium);
                t.setFontFeatureSettings("tnum");
                t.setGravity(Gravity.CENTER);
                t.setMinHeight(ui.dp(40));
                ui.pad(t,2,6);
                t.setFocusable(true);
                t.setOnClickListener(v->pick(index));
                t.setAccessibilityDelegate(new View.AccessibilityDelegate(){
                    @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                        super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName("android.widget.Button");
                    }
                });
                labels[i]=t;
                row.addView(t,new LinearLayout.LayoutParams(0,-2,1f));
            }
            row.setOutlineProvider(null);
            row.setTranslationZ(ui.dp(4));
            addView(row,new LayoutParams(-1,-2));
        }
        @Override protected void onMeasure(int wSpec,int hSpec){
            super.onMeasure(wSpec,hSpec);
            int innerW=Math.max(0,getMeasuredWidth()-getPaddingLeft()-getPaddingRight());
            int innerH=Math.max(0,getMeasuredHeight()-getPaddingTop()-getPaddingBottom());
            thumb.measure(MeasureSpec.makeMeasureSpec(Math.round(innerW/3f),MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(innerH,MeasureSpec.EXACTLY));
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
            super.onLayout(changed,l,t,r,b);
            int pl=getPaddingLeft(),pt=getPaddingTop();
            thumb.layout(pl,pt,pl+thumb.getMeasuredWidth(),pt+thumb.getMeasuredHeight());
            applyPos(pos);
        }
        private void applyPos(float p){
            pos=Math.max(0f,Math.min(2f,p));
            float slot=(getWidth()-getPaddingLeft()-getPaddingRight())/3f;
            if(slot>0f)thumb.setTranslationX(pos*slot);
            for(int i=0;i<3;i++){
                float weight=Math.max(0f,1f-Math.abs(pos-i));
                labels[i].setTextColor((Integer)eval.evaluate(weight,inactiveColor,activeColor));
            }
        }
        void setCounts(int[] counts){
            for(int i=0;i<3;i++){
                String title=baseTitles[i];
                SpannableString sp=new SpannableString(title+" "+counts[i]);
                sp.setSpan(new StyleSpan(Typeface.BOLD),0,title.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sp.setSpan(new RelativeSizeSpan(0.85f),title.length()+1,sp.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                labels[i].setText(sp);
            }
        }
        void jumpTo(int target){
            if(anim!=null){anim.cancel();anim=null;}
            thumb.animate().cancel();
            thumb.setScaleX(1f);thumb.setScaleY(1f);
            dragging=false;
            selected=target;
            for(int i=0;i<3;i++)labels[i].setSelected(i==target);
            applyPos(target);
        }
        void moveTo(int target){
            if(selected==target&&anim!=null&&anim.isRunning())return;
            selected=target;
            for(int i=0;i<3;i++)labels[i].setSelected(i==target);
            if(anim!=null){anim.cancel();anim=null;}
            float start=pos;
            if(Math.abs(start-target)<0.001f){applyPos(target);return;}
            anim=ValueAnimator.ofFloat(start,target);
            anim.setDuration(240);
            anim.setInterpolator(ease);
            anim.addUpdateListener(a->applyPos((Float)a.getAnimatedValue()));
            anim.start();
        }
        void setSelectedState(int target){
            selected=target;
            for(int i=0;i<3;i++)labels[i].setSelected(i==target);
        }
        void setLivePos(float p){
            if(anim!=null){anim.cancel();anim=null;}
            applyPos(p);
        }
        private void pick(int index){
            onSelect.select(index);
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent e){
            int a=e.getActionMasked();
            if(a==MotionEvent.ACTION_DOWN){
                downX=e.getX();downY=e.getY();dragStartPos=pos;dragging=false;return false;
            }
            if(a==MotionEvent.ACTION_MOVE){
                float dx=e.getX()-downX,dy=e.getY()-downY;
                if(Math.abs(dx)>slop&&Math.abs(dx)>Math.abs(dy)){
                    dragging=true;
                    if(anim!=null){anim.cancel();anim=null;}
                    thumb.animate().scaleX(0.96f).scaleY(0.94f).setDuration(120).start();
                    if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }
            }
            return false;
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            int a=e.getActionMasked();
            float slot=(getWidth()-getPaddingLeft()-getPaddingRight())/3f;
            if(a==MotionEvent.ACTION_DOWN){
                downX=e.getX();downY=e.getY();dragStartPos=pos;dragging=false;return true;
            }
            if(a==MotionEvent.ACTION_MOVE&&slot>0f){
                float dx=e.getX()-downX;
                if(!dragging&&Math.abs(dx)>slop){
                    dragging=true;
                    if(anim!=null){anim.cancel();anim=null;}
                    thumb.animate().scaleX(0.96f).scaleY(0.94f).setDuration(120).start();
                    if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
                }
                if(dragging){
                    applyPos(dragStartPos+dx/slot);
                    if(onDrag!=null)onDrag.drag(pos);
                }
                return true;
            }
            if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){
                if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);
                if(dragging){
                    int target=Math.max(0,Math.min(2,Math.round(pos)));
                    dragging=false;
                    thumb.animate().scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(ease).start();
                    pick(target);
                }else if(a==MotionEvent.ACTION_UP&&slot>0f){
                    int tapped=Math.max(0,Math.min(2,(int)((e.getX()-getPaddingLeft())/slot)));
                    pick(tapped);
                }
                return true;
            }
            return super.onTouchEvent(e);
        }
        @Override protected void onDetachedFromWindow(){
            if(anim!=null){anim.cancel();anim=null;}
            super.onDetachedFromWindow();
        }
    }
    private void updateHeaderStatus(){
        if(summaryView==null)return;
        if(demo!=null){
            summaryView.setText("示例模式");
            summaryView.setTextColor(accent);
            if(syncBtn!=null)syncBtn.setVisibility(View.GONE);
            return;
        }
        if(syncBtn!=null)syncBtn.setVisibility(View.VISIBLE);
        long last=prefs.getLong("webSync",0);
        String note=prefs.getString("webNote","");
        if(!note.isEmpty()){
            summaryView.setText(note);
            summaryView.setTextColor(waitInk);
            if(syncIcon!=null)syncIcon.setImageTintList(ColorStateList.valueOf(waitInk));
        }else if(last>0){
            summaryView.setText("列表已同步 "+time(last));
            summaryView.setTextColor(muted);
            if(syncIcon!=null)syncIcon.setImageTintList(ColorStateList.valueOf(accent));
        }else{
            summaryView.setText("下拉刷新或点右上同步");
            summaryView.setTextColor(muted);
            if(syncIcon!=null)syncIcon.setImageTintList(ColorStateList.valueOf(sub));
        }
    }
    private void render(boolean top){
        int[] savedY=new int[3];
        for(int i=0;i<3;i++)savedY[i]=pageScrolls[i].getScrollY();
        List<Shipment> all=rows();
        counts=new int[3];
        ArrayList<Shipment> readyList=new ArrayList<>();
        ArrayList<Shipment> movingList=new ArrayList<>();
        ArrayList<Shipment> doneList=new ArrayList<>();
        all.sort((a,b)->Long.compare(b.updated,a.updated));
        for(Shipment s:all){
            counts[s.status]++;
            if(s.status==Shipment.READY)readyList.add(s);
            else if(s.status==Shipment.MOVING)movingList.add(s);
            else doneList.add(s);
        }
        LinkedHashMap<String,List<Shipment>> groups=Shipment.groupReady(readyList);
        updateHeaderStatus();
        int demoVis=demo!=null?View.VISIBLE:View.GONE;
        demoBanner.setVisibility(demoVis);
        demoGap.setVisibility(demoVis);
        updateUpdateBanner();
        if(identityFab!=null)identityFab.setVisibility(demo==null?View.VISIBLE:View.GONE);
        tabBar.setCounts(counts);
        boolean noData=all.isEmpty();
        pageBodies[0].removeAllViews();
        if(groups.isEmpty())empty(pageBodies[0],0,noData);
        else{
            Shipment codeless=null;
            for(Shipment s:readyList){
                if(s.waybill.isEmpty()||!s.code.isEmpty())continue;
                for(Shipment x:readyList)if(Shipment.isComplementary(s,x)){codeless=s;break;}
                if(codeless!=null)break;
            }
            if(codeless!=null){
                Shipment anchor=codeless;
                LinearLayout hint=row();
                hint.setBackground(bordered(wash,border,18));
                pad(hint,13,10);
                hint.addView(dot(accent,7));gap(hint,8);
                flex(hint,text("有包裹待补码，可与无单号取件码合并",13,ink,false));
                gap(hint,8);
                TextView mergeBtn=text("合并",13,reverse,true);
                mergeBtn.setGravity(Gravity.CENTER);mergeBtn.setMinHeight(dp(34));pad(mergeBtn,13,6);
                tap(mergeBtn,accent,17,()->openMergeSheet(anchor));
                hint.addView(mergeBtn);
                fill(pageBodies[0],hint);gap(pageBodies[0],12);
            }
            for(Map.Entry<String,List<Shipment>> e:groups.entrySet()){
                List<Shipment> group=e.getValue();
                LinearLayout box=card(pageBodies[0]);
                LinearLayout h=row();
                h.addView(dot(accent,6));gap(h,8);
                TextView placeTitle=text(e.getKey(),15,ink,true);
                placeTitle.setMaxLines(2);placeTitle.setEllipsize(TextUtils.TruncateAt.END);
                placeTitle.setLineSpacing(dp(2),1f);
                flex(h,placeTitle);
                if(group.size()>1){
                    gap(h,8);
                    TextView countTag=single(group.size()+" 件",12,muted,false);
                    countTag.setFontFeatureSettings("tnum");
                    h.addView(countTag);
                }
                if(demo==null&&(e.getKey().contains("菜鸟")||e.getKey().contains("驿站"))){
                    gap(h,8);
                    TextView idPill=text("身份码",12,accent,true);
                    pad(idPill,10,4);
                    tap(idPill,wash,12,this::openIdentity);
                    h.addView(idPill);
                }
                pad(h,0,4);
                fill(box,h);gap(box,6);
                for(Shipment s:group){rule(box);entry(box,s);}
            }
        }
        pageBodies[1].removeAllViews();
        if(movingList.isEmpty())empty(pageBodies[1],1,noData);
        else{
            Shipment.sortMoving(movingList);
            for(Shipment s:movingList)moving(pageBodies[1],s);
        }
        latestDone=doneList;
        latestNoData=noData;
        renderDoneList();
        if(renderedTab<0){
            pager.jumpTo(tab);tabBar.jumpTo(tab);
        }else if(renderedTab!=tab){
            tabBar.setSelectedState(tab);pager.animateTo(tab);
        }
        renderedTab=tab;
        rootView.post(()->{
            for(int i=0;i<3;i++)pageScrolls[i].scrollTo(0,top&&i==tab?0:savedY[i]);
        });
    }
    private void renderDoneList(){
        if(doneContent==null)return;
        boolean showSearch=latestDone.size()>=8||!doneQuery.isEmpty();
        if(doneSearchRow!=null)doneSearchRow.setVisibility(showSearch?View.VISIBLE:View.GONE);
        if(doneSearchGap!=null)doneSearchGap.setVisibility(showSearch?View.VISIBLE:View.GONE);
        doneContent.removeAllViews();
        if(latestDone.isEmpty()){empty(doneContent,2,latestNoData);return;}
        List<Shipment> filtered=new ArrayList<>();
        for(Shipment s:latestDone)if(s.matchesQuery(doneQuery))filtered.add(s);
        if(filtered.isEmpty()){
            TextView none=text("没有匹配的已取记录",13,muted,false);
            none.setGravity(Gravity.CENTER);
            pad(none,16,36);
            fill(doneContent,none);
            return;
        }
        long now=System.currentTimeMillis();
        LinkedHashMap<String,List<Shipment>> buckets=new LinkedHashMap<>();
        for(Shipment s:filtered){
            String key=Shipment.doneBucket(s.updated,now);
            buckets.computeIfAbsent(key,k->new ArrayList<>()).add(s);
        }
        for(Map.Entry<String,List<Shipment>> e:buckets.entrySet()){
            LinearLayout bh=row();pad(bh,6,4);
            flex(bh,single(e.getKey(),13,sub,true));
            TextView count=single(e.getValue().size()+" 件",12,muted,false);
            count.setFontFeatureSettings("tnum");
            bh.addView(count);
            fill(doneContent,bh);gap(doneContent,4);
            LinearLayout box=card(doneContent);
            boolean first=true;
            for(Shipment s:e.getValue()){if(!first)rule(box);first=false;entry(box,s);}
        }
    }
    private void moving(LinearLayout parent,Shipment s){
        LinearLayout box=card(parent);
        LinearLayout hit=col();tap(hit,0,14,()->showDetail(s));
        pad(hit,1,6);
        String stageText=s.stage.isEmpty()?"运输中":s.stage;
        LinearLayout top=row();flex(top,single(s.title(),16,ink,true));gap(top,8);
        top.addView(stagePill(stageText));fill(hit,top);
        String title=s.title();
        List<String> meta=new ArrayList<>();
        if(!s.carrier.isEmpty()&&!title.equals(s.carrier))meta.add(s.carrier);
        if(!s.waybill.isEmpty())meta.add(s.tail());
        if(meta.isEmpty())meta.add(s.source);
        gap(hit,4);
        TextView metaText=single(String.join("  ·  ",meta),12,sub,false);
        metaText.setFontFeatureSettings("tnum");
        fill(hit,metaText);
        gap(hit,10);
        String event=s.events.isEmpty()?"":s.events.get(0);
        String desc=event.isEmpty()?s.description:Trace.description(event);
        boolean hasStation=!desc.isEmpty();
        if(!hasStation)desc=s.fromWeb&&prefs.getBoolean("webConsent",false)?"点开查询最新一站":
            prefs.getLong("webSync",0)>0?"下拉刷新，匹配菜鸟物流":"暂无详细轨迹";
        LinearLayout strip=row();
        strip.setBackground(shape(surfaceAlt,14));
        pad(strip,12,10);
        View accentBar=new View(this);
        accentBar.setBackground(shape(stageColor(stageText),2));
        strip.addView(accentBar,new LinearLayout.LayoutParams(dp(3),-1));
        gap(strip,10);
        LinearLayout stationCol=col();
        TextView lineText=text(desc,hasStation?14:13,hasStation?ink:sub,false);
        lineText.setLineSpacing(dp(3),1);lineText.setMaxLines(3);
        lineText.setEllipsize(TextUtils.TruncateAt.END);fill(stationCol,lineText);
        String when=Trace.when(event);
        String stamp=!when.isEmpty()?when:(s.checked>0?"上次查询 "+time(s.checked):"");
        if(!stamp.isEmpty()){
            gap(stationCol,4);
            TextView whenView=single(stamp,12,muted,false);
            whenView.setFontFeatureSettings("tnum");
            fill(stationCol,whenView);
        }
        flex(strip,stationCol);
        fill(hit,strip);
        if(s.traceFailed&&s.fromWeb&&demo==null&&prefs.getBoolean("webConsent",false)){
            gap(hit,5);
            LinearLayout retryRow=row();
            String hint=s.checked>0?"轨迹未更新，上次查到 "+time(s.checked):"还没查到物流轨迹";
            flex(retryRow,text(hint,12,waitInk,false));
            retryRow.addView(action("重试",1,()->{
                if(sync!=null){say("正在刷新，请稍候");return;}
                beginSync(s,false);
            }));
            fill(hit,retryRow);
        }
        fill(box,hit);
    }
    private void showDetail(Shipment s){
        LinearLayout holder=sheet("包裹详情");
        Dialog dialog=sheet;
        focus=s;
        dialog.setOnDismissListener(d->{
            if(focus==s){focus=null;timeline=null;report=null;detailSpinner=null;detailCancel=null;}
        });
        LinearLayout summaryCard=col();
        summaryCard.setBackground(shape(surfaceAlt,16));
        pad(summaryCard,14,13);
        LinearLayout sTop=row();
        flex(sTop,text(s.title(),17,ink,true));gap(sTop,8);
        if(s.status==Shipment.DONE){
            LinearLayout donePill=row();
            donePill.setBackground(bordered(panel,border,14));
            pad(donePill,9,4);
            donePill.addView(single("已取件",12,sub,true));
            sTop.addView(donePill);
        }else if(s.status==Shipment.READY){
            sTop.addView(stagePill("待取件"));
        }else{
            sTop.addView(stagePill(s.stage.isEmpty()?"运输中":s.stage));
        }
        fill(summaryCard,sTop);
        if(s.status==Shipment.READY&&!s.code.isEmpty()){
            gap(summaryCard,10);
            LinearLayout codeBox=row();
            pad(codeBox,14,11);
            TextView codeCopy=text("复制",12,accent,true);
            codeCopy.setGravity(Gravity.CENTER);codeCopy.setBackground(shape(wash,12));
            pad(codeCopy,10,4);
            tapBordered(codeBox,panel,border,14,()->{
                copyText(s.code,"已复制取件码");
                codeCopy.setText("已复制");
                codeCopy.postDelayed(()->{if(codeCopy.isAttachedToWindow())codeCopy.setText("复制");},1400);
            });
            TextView codeVal=single(s.code,26,ink,true);
            codeVal.setFontFeatureSettings("tnum");
            flex(codeBox,codeVal);
            gap(codeBox,8);
            codeBox.addView(codeCopy);
            fill(summaryCard,codeBox);
        }
        if(!s.place.isEmpty()){
            gap(summaryCard,8);
            LinearLayout placeRow=row();
            placeRow.addView(dot(accent,6));gap(placeRow,7);
            TextView placeVal=text(s.place,13,ink,false);
            placeVal.setLineSpacing(dp(2),1f);
            flex(placeRow,placeVal);
            fill(summaryCard,placeRow);
        }
        if(!s.carrier.isEmpty()||!s.waybill.isEmpty()||!s.waybillTail.isEmpty()){
            gap(summaryCard,8);
            LinearLayout sMeta=row();
            String idText=!s.waybill.isEmpty()?s.waybill:s.tail();
            String meta=(s.carrier.isEmpty()?"":s.carrier+(idText.isEmpty()?"":"  ·  "))+idText;
            TextView metaView=single(meta,13,sub,false);
            metaView.setFontFeatureSettings("tnum");
            flex(sMeta,metaView);
            if(!s.waybill.isEmpty()){
                gap(sMeta,8);
                TextView copy=text("复制",12,accent,true);
                copy.setGravity(Gravity.CENTER);copy.setMinHeight(dp(28));pad(copy,10,4);
                tap(copy,wash,14,()->{
                    copyText(s.waybill,"已复制运单号");
                    copy.setText("已复制");
                    copy.postDelayed(()->{if(copy.isAttachedToWindow())copy.setText("复制");},1400);
                });
                sMeta.addView(copy);
            }
            fill(summaryCard,sMeta);
        }
        gap(summaryCard,6);
        TextView sourceMeta=single((s.source.isEmpty()?"本地记录":s.source)+"  ·  "+time(s.updated),12,muted,false);
        sourceMeta.setFontFeatureSettings("tnum");
        fill(summaryCard,sourceMeta);
        fill(holder,summaryCard);gap(holder,12);
        boolean canTrack=s.fromWeb&&prefs.getBoolean("webConsent",false);
        boolean hasMerge=false;
        if(s.status!=Shipment.DONE){
            for(Shipment x:rows())if(Shipment.canCombine(s,x)){hasMerge=true;break;}
        }
        LinearLayout actions=row();
        if(s.status==Shipment.DONE){
            TextView restoreBtn=action("恢复为未取",1,()->{
                List<Shipment> all=rows();
                for(Shipment x:all)if(x.id.equals(s.id)){x.restore();tab=x.status;}
                close();save(all);say("已恢复");
            });
            restoreBtn.setMinHeight(dp(42));
            flex(actions,restoreBtn);
        }else if(s.status==Shipment.READY){
            TextView takeBtn=action("取了",2,()->mark(Collections.singletonList(s)));
            takeBtn.setMinHeight(dp(42));
            flex(actions,takeBtn);
            if(demo==null&&canTrack){
                gap(actions,8);
                TextView query=action("查最新",1,()->beginSync(s,false));
                query.setMinHeight(dp(42));flex(actions,query);
            }
            if(hasMerge){
                gap(actions,8);
                TextView mergeBtn=action("合并",1,()->openMergeSheet(s));
                mergeBtn.setMinHeight(dp(42));flex(actions,mergeBtn);
            }
        }else{
            if(demo==null&&canTrack){
                TextView query=action("查最新",1,()->beginSync(s,false));
                query.setMinHeight(dp(42));flex(actions,query);gap(actions,8);
            }
            TextView takeBtn=action("取了",0,()->mark(Collections.singletonList(s)));
            takeBtn.setTextColor(ink);takeBtn.setMinHeight(dp(42));
            tap(takeBtn,surfaceAlt,21,()->mark(Collections.singletonList(s)));
            flex(actions,takeBtn);
            if(hasMerge){
                gap(actions,8);
                TextView mergeBtn=action("合并",1,()->openMergeSheet(s));
                mergeBtn.setMinHeight(dp(42));flex(actions,mergeBtn);
            }
        }
        fill(holder,actions);
        boolean showTrackSection=s.status==Shipment.MOVING||!s.events.isEmpty()||(demo==null&&canTrack&&s.status==Shipment.READY);
        if(showTrackSection){
            gap(holder,6);
            LinearLayout statusRow=row();pad(statusRow,2,6);
            detailSpinner=new ProgressBar(this,null,android.R.attr.progressBarStyleSmall);
            detailSpinner.setIndeterminateTintList(ColorStateList.valueOf(accent));
            detailSpinner.setVisibility(View.GONE);
            LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(dp(16),dp(16));
            slp.rightMargin=dp(8);
            statusRow.addView(detailSpinner,slp);
            report=text("",12,sub,false);
            report.setLineSpacing(dp(3),1f);
            flex(statusRow,report);
            detailCancel=text("取消",12,sub,true);
            detailCancel.setGravity(Gravity.CENTER);pad(detailCancel,10,4);
            tap(detailCancel,surfaceAlt,14,()->{
                stopSync();
                Shipment live=Book.byId(MainActivity.this,s.id);
                drawHistory(live!=null?live:s,"已取消查询");
            });
            detailCancel.setVisibility(View.GONE);
            statusRow.addView(detailCancel);
            fill(holder,statusRow);
            gap(holder,4);
            timeline=col();fill(holder,timeline);
            drawHistory(s,demo==null?"":"示例轨迹");
            if(s.status==Shipment.MOVING&&demo==null&&canTrack&&sync==null&&System.currentTimeMillis()-s.checked>60000)beginSync(s,false);
            else if(s.status==Shipment.MOVING&&demo==null&&canTrack&&sync!=null){
                report.setText("正在刷新列表…");
                detailSpinner.setVisibility(View.VISIBLE);
                detailCancel.setVisibility(View.VISIBLE);
            }
        }
        gap(holder,12);rule(holder);gap(holder,4);
        LinearLayout footer=row();
        TextView editLink=action("修改",0,()->edit(s));
        editLink.setTextSize(13);editLink.setTextColor(sub);editLink.setMinHeight(dp(38));
        flex(footer,editLink);
        if(demo==null&&canTrack){
            TextView origLink=action("菜鸟原页",0,()->openOriginal(s));
            origLink.setTextSize(13);origLink.setTextColor(sub);origLink.setMinHeight(dp(38));
            flex(footer,origLink);
        }else if(demo==null&&s.status==Shipment.MOVING&&!s.fromWeb&&prefs.getLong("webSync",0)>0){
            TextView matchLink=action("匹配菜鸟",0,()->{close();refresh();});
            matchLink.setTextSize(13);matchLink.setTextColor(sub);matchLink.setMinHeight(dp(38));
            flex(footer,matchLink);
        }
        TextView delLink=action("删除", -1, ()->confirm("删除包裹","删除后无法撤销。","删除",()->{
            List<Shipment> current=rows();current.removeIf(x->x.id.equals(s.id));close();save(current);
        }));
        delLink.setTextSize(13);delLink.setMinHeight(dp(38));
        flex(footer,delLink);
        fill(holder,footer);
    }
    private static final class TimelineAxisView extends View {
        private final boolean first,last;
        private final int nodeColor,lineColor,bgColor,mutedColor;
        private final float dp;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        TimelineAxisView(Context ctx,boolean first,boolean last,int nodeColor,int lineColor,int bgColor,int mutedColor){
            super(ctx);this.first=first;this.last=last;
            this.nodeColor=nodeColor;this.lineColor=lineColor;
            this.bgColor=bgColor;this.mutedColor=mutedColor;
            this.dp=ctx.getResources().getDisplayMetrics().density;
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            float cx=getWidth()/2f;
            float cy=9f*dp;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f*dp);
            paint.setColor(lineColor);
            if(!first)c.drawLine(cx,0f,cx,cy,paint);
            if(!last)c.drawLine(cx,cy,cx,getHeight(),paint);
            if(first){
                paint.setStyle(Paint.Style.FILL);
                paint.setColor((nodeColor&0x00ffffff)|0x38000000);
                c.drawCircle(cx,cy,7f*dp,paint);
                paint.setColor(nodeColor);
                c.drawCircle(cx,cy,4f*dp,paint);
            }else{
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(bgColor);
                c.drawCircle(cx,cy,3.5f*dp,paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.5f*dp);
                paint.setColor(mutedColor);
                c.drawCircle(cx,cy,3.5f*dp,paint);
            }
        }
    }
    private void drawHistory(Shipment s,String message){
        if(timeline==null||report==null)return;
        timeline.removeAllViews();
        if(sync==null){
            if(detailSpinner!=null)detailSpinner.setVisibility(View.GONE);
            if(detailCancel!=null)detailCancel.setVisibility(View.GONE);
        }
        String stamp=s.checked==0?"":"上次获取 "+time(s.checked);
        if(message.isEmpty()&&s.traceFailed)message="上次查询未能更新轨迹";
        report.setText(message.isEmpty()?stamp:message+(stamp.isEmpty()?"":"\n"+stamp));
        if(s.events.isEmpty()){
            if(!s.description.isEmpty())note(timeline,s.description);
            note(timeline,s.fromWeb&&prefs.getBoolean("webConsent",false)?"暂未查到站点。也可以去「菜鸟同步」点开这件包裹，有轨迹时点「保存轨迹」。":"下拉刷新可匹配来自菜鸟的包裹，其他来源的单号不会自动上传。");
            return;
        }
        int nodeColor=stageColor(s.stage);
        int nodeWash=stageWash(s.stage);
        int count=s.events.size();
        for(int i=0;i<count;i++){
            String event=s.events.get(i);
            boolean first=i==0,last=i==count-1;
            String stampText=Trace.when(event);
            String desc=Trace.description(event);
            LinearLayout itemRow=new LinearLayout(this);
            itemRow.setOrientation(LinearLayout.HORIZONTAL);
            TimelineAxisView axis=new TimelineAxisView(this,first,last,nodeColor,border,panel,muted);
            itemRow.addView(axis,new LinearLayout.LayoutParams(dp(22),-1));
            gap(itemRow,8);
            LinearLayout body=col();
            body.setPadding(0,0,0,last?dp(6):dp(18));
            if(first||!stampText.isEmpty()){
                LinearLayout timeRow=row();
                if(first){
                    TextView latestTag=text("最新",11,nodeColor,true);
                    latestTag.setBackground(shape(nodeWash,8));
                    pad(latestTag,7,2);
                    timeRow.addView(latestTag);
                    if(!stampText.isEmpty())gap(timeRow,6);
                }
                if(!stampText.isEmpty()){
                    TextView timeView=text(stampText,first?13:12,first?nodeColor:muted,first);
                    timeView.setFontFeatureSettings("tnum");
                    timeRow.addView(timeView);
                }
                fill(body,timeRow);gap(body,5);
            }
            TextView value=text(desc,first?15:14,first?ink:sub,first);
            value.setLineSpacing(dp(4),1);fill(body,value);
            flex(itemRow,body);
            itemRow.setOnLongClickListener(v->{
                copyText(desc,"已复制该条物流");return true;
            });
            fill(timeline,itemRow);
        }
    }
    private void openOriginal(Shipment s){
        stopSync();close();
        if(!prefs.getBoolean("webConsent",false)){openCainiao();return;}
        startActivityForResult(new Intent(this,CainiaoActivity.class).putExtra("trackId",s.id),SYNC_REQUEST);
    }
    private void empty(LinearLayout parent,int forTab,boolean noData){
        LinearLayout box=card(parent);box.setGravity(Gravity.CENTER);pad(box,24,30);
        if(noData&&forTab==0){
            box.addView(cat(92));
        }else{
            LinearLayout badge=row();badge.setGravity(Gravity.CENTER);
            badge.setBackground(bordered(wash,border,26));
            int res=forTab==0?R.drawable.ic_empty_ready:forTab==1?R.drawable.ic_empty_transit:R.drawable.ic_empty_done;
            badge.addView(icon(res,24,accent));
            box.addView(badge,new LinearLayout.LayoutParams(dp(52),dp(52)));
        }
        gap(box,14);
        String title=forTab==2?"还没有取过的包裹":forTab==1?"没有在途的快递":noData?"还没有包裹":"没有待取的快递";
        box.addView(text(title,17,ink,true));gap(box,7);
        String body=forTab==2?"误点了「取了」可以在这里撤销。":forTab==1?"有新物流消息时，再来这里看看。":noData?"粘贴取件消息，或开启通知自动导入。":counts[1]>0?"还有 "+counts[1]+" 件在路上。":"今天都拿齐了。";
        TextView t=text(body,13,sub,false);t.setGravity(Gravity.CENTER);t.setLineSpacing(dp(4),1);box.addView(t);
        if(noData&&forTab==0&&demo==null){
            gap(box,14);
            TextView tryDemo=action("用示例试一试",0,this::changeDemo);
            tryDemo.setTextSize(13);tryDemo.setTextColor(sub);
            tryDemo.setMinHeight(dp(38));pad(tryDemo,14,6);
            box.addView(tryDemo);
        }
    }
    private void entry(LinearLayout box,Shipment s){
        LinearLayout r=row();pad(r,0,6);
        LinearLayout detail=row();
        tap(detail,0,12,()->showDetail(s));
        detail.setMinimumHeight(dp(58));
        if(s.status==Shipment.READY){
            if(s.code.isEmpty()){
                LinearLayout holder=row();
                TextView pending=text("待补码",12,accent,true);
                pending.setGravity(Gravity.CENTER);
                pending.setBackground(bordered(surfaceAlt,border,10));
                pad(pending,10,5);
                holder.addView(pending);
                detail.addView(holder,new LinearLayout.LayoutParams(0,-2,1.05f));gap(detail,6);
            }else{
                TextView code=single(s.code,23,ink,true);
                code.setFontFeatureSettings("tnum");
                code.setAutoSizeTextTypeUniformWithConfiguration(12,23,1,TypedValue.COMPLEX_UNIT_SP);
                code.setGravity(Gravity.CENTER_VERTICAL);
                detail.addView(code,new LinearLayout.LayoutParams(0,dp(50),1.12f));gap(detail,6);
            }
        }
        LinearLayout info=col();
        fill(info,single(s.title(),15,ink,true));gap(info,4);
        String label;
        if(s.status==Shipment.MOVING){
            label=s.stage+" · "+s.hint();
        }else if(s.status==Shipment.DONE){
            String base=!s.place.isEmpty()?s.place:(!s.carrier.isEmpty()&&!s.carrier.equals(s.title())?s.carrier:s.hint());
            if(!s.code.isEmpty()&&!base.equals(s.code))label=base+" · "+s.code;
            else if(!s.waybill.isEmpty()&&!s.tail().isEmpty()&&!base.contains(s.tail()))label=base+" · "+s.tail();
            else label=base;
        }else{
            label=s.hint();
        }
        fill(info,single(label,12,sub,false));flex(detail,info);
        flex(r,detail);gap(r,8);
        if(s.status!=Shipment.DONE){
            TextView take=text("取了",13,accent,true);
            take.setGravity(Gravity.CENTER);
            take.setContentDescription(s.title()+"，标记已取");
            take.setMinHeight(dp(38));pad(take,14,7);
            tap(take,wash,19,()->mark(Collections.singletonList(s)));
            r.addView(take);
        }else{
            TextView dateView=single(shortDate(s.updated,System.currentTimeMillis()),12,muted,false);
            dateView.setFontFeatureSettings("tnum");
            pad(dateView,4,2);
            r.addView(dateView);
        }
        fill(box,r);
    }
    private String shortDate(long t,long now){
        Calendar c=Calendar.getInstance();c.setTimeInMillis(t);
        Calendar n=Calendar.getInstance();n.setTimeInMillis(now);
        if(c.get(Calendar.YEAR)==n.get(Calendar.YEAR)&&c.get(Calendar.DAY_OF_YEAR)==n.get(Calendar.DAY_OF_YEAR)){
            return new SimpleDateFormat("HH:mm",Locale.CHINA).format(new Date(t));
        }
        Calendar y=(Calendar)n.clone();y.add(Calendar.DAY_OF_YEAR,-1);
        if(c.get(Calendar.YEAR)==y.get(Calendar.YEAR)&&c.get(Calendar.DAY_OF_YEAR)==y.get(Calendar.DAY_OF_YEAR)){
            return "昨天";
        }
        if(c.get(Calendar.YEAR)==n.get(Calendar.YEAR)){
            return (c.get(Calendar.MONTH)+1)+"月"+c.get(Calendar.DAY_OF_MONTH)+"日";
        }
        return c.get(Calendar.YEAR)+"/"+(c.get(Calendar.MONTH)+1)+"/"+c.get(Calendar.DAY_OF_MONTH);
    }
    private String time(long t){return new SimpleDateFormat("M月d日 HH:mm",Locale.CHINA).format(new Date(t));}
    private void mark(List<Shipment> group){
        List<Shipment> all=rows();Set<String> ids=new HashSet<>();for(Shipment s:group)ids.add(s.id);
        for(Shipment s:all)if(ids.contains(s.id))s.finish();
        close();save(all);say("已取件，可在「已取」里撤销");
    }
    private void addDialog(){
        LinearLayout holder=sheet("添加包裹");
        fill(holder,action("粘贴快递消息",2,()->paste("")));gap(holder,10);
        fill(holder,action("手动填取件码或单号",1,()->edit(null)));
        gap(holder,10);note(holder,"在其他应用选中快递文字，点「分享」发给包裹包裹，也能导入。运单号只作记录和匹配，不能联网查件。");
    }
    private void paste(String initial){
        LinearLayout holder=sheet("导入快递消息");
        EditText input=field(holder,"","贴入取件短信、通知或运单号",initial,12000);
        input.setSingleLine(false);input.setMaxLines(6);input.setMinLines(4);
        input.setGravity(Gravity.START|Gravity.TOP);
        note(holder,"多条消息请分行粘贴。只保存识别出的包裹信息。");
        TextView review=text("",14,sub,false);pad(review,4,9);fill(holder,review);
        TextView go=action("识别并预览",2,()->{});fill(holder,go);
        Runnable analyze=()->{
            List<Shipment> result=Parser.parse(input.getText().toString(),"文字导入",false);
            if(result.isEmpty()){
                review.setText("没找到取件码或完整运单号。可补上「取件码」三个字，或改用手动填写。");return;
            }
            StringBuilder label=new StringBuilder();
            for(Shipment s:result){
                label.append(s.status==0?s.stop():"在途").append("   ").append(s.code.isEmpty()?s.waybill:s.code).append("\n");
            }
            review.setText(label.toString().trim());
            go.setText("确认导入 "+result.size()+" 件");
            go.setOnClickListener(v->{
                close();tab=result.get(0).status;int n=Book.ingest(this,result);render(true);
                say(n>0?"新增或更新了 "+n+" 件":"没有新增记录，已跳过重复包裹");
            });
        };
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence c,int a,int b,int d){}
            public void onTextChanged(CharSequence c,int a,int b,int d){}
            public void afterTextChanged(Editable e){
                review.setText("");go.setText("识别并预览");go.setOnClickListener(v->analyze.run());
            }
        });
        go.setOnClickListener(v->analyze.run());
        fill(holder,action("手动填写",0,()->edit(null)));
        if(!initial.isEmpty())analyze.run();
    }

    private void edit(Shipment old){
        boolean create=old==null;
        Shipment s=create?new Shipment():old;
        LinearLayout holder=sheet(create?"手动添加":"修改包裹");
        if(!create)note(holder,s.source+"  ·  "+(s.status==2?"已取":s.stage)+"  ·  "+time(s.updated));
        EditText code=field(holder,"取件码","如 3-2-08",s.code,30);
        EditText place=field(holder,"取件点","如 南门菜鸟驿站",s.place,40);
        EditText name=field(holder,"备注","给快递起个短名字",s.label,40);
        EditText bill=field(holder,"运单号","用于合并同一件快递",s.waybill,40);
        EditText carrier=field(holder,"快递公司","选填",s.carrier,24);
        CheckBox ready=new CheckBox(this);ready.setText("已经到站，等待取件");ready.setTextColor(ink);ready.setMinHeight(dp(48));
        styleToggle(ready);
        ready.setChecked(s.status==0||s.status==2&&s.previous==0);
        if(s.status!=2)fill(holder,ready);else gap(holder,14);
        fill(holder,action("保存",2,()->{
            String c=Parser.clean(code.getText().toString()).replace(" ","");
            String b=Parser.clean(bill.getText().toString()).replace(" ","").toUpperCase(Locale.ROOT);
            String nameValue=name.getText().toString().trim();
            if(!c.isEmpty()&&!Parser.validCode(c)){code.setError("请确认取件码，保留字母、数字和短横线");return;}
            if(!b.isEmpty()&&!Parser.validBill(b)){bill.setError("请填写完整运单号，不能是手机号");return;}
            if(c.isEmpty()&&b.isEmpty()&&nameValue.isEmpty()){name.setError("请至少填一项取件码、单号或备注");return;}
            List<Shipment> all=rows();
            Shipment target=create?new Shipment():null;
            for(Shipment x:all){
                if(!create&&s.id.equals(x.id))target=x;
                else if(!b.isEmpty()&&b.equals(x.waybill)){bill.setError("列表中已有该运单号，请编辑原包裹");return;}
            }
            if(target==null){say("记录已变化，请重新打开");return;}
            boolean changedBill=!target.waybill.equals(b);
            if(changedBill)target.resetTracking();
            target.label=nameValue;target.code=c;target.waybill=b;
            target.place=place.getText().toString().trim();target.carrier=carrier.getText().toString().trim();
            if(target.carrier.isEmpty())target.carrier=Parser.carrier("",b);
            if(create)target.source="手动添加";
            if(target.status!=Shipment.DONE){
                target.status=ready.isChecked()||!c.isEmpty()?Shipment.READY:Shipment.MOVING;
                target.stage=target.status==0?"待取件":!changedBill&&s.status==Shipment.MOVING&&!s.stage.isEmpty()?s.stage:b.isEmpty()?"在途":"已录入单号";
            }
            target.custom=true;target.updated=System.currentTimeMillis();
            if(create){
                if(Shipment.match(all,target)!=null){code.setError("取件码已存在，可填写不同的取件点或运单号");return;}
                all.add(0,target);
            }
            tab=target.status;close();save(all);pageScrolls[tab].scrollTo(0,0);say("已保存");
        }));
    }
    private String mergeSummary(Shipment s){
        List<String> parts=new ArrayList<>();
        parts.add(s.code.isEmpty()?"待补码":"取件码 "+s.code);
        if(!s.place.isEmpty())parts.add(s.place);
        if(!s.carrier.isEmpty())parts.add(s.carrier);
        String t=s.tail();
        if(!t.isEmpty())parts.add(t);
        if(!s.source.isEmpty())parts.add(s.source);
        return String.join("  ·  ",parts);
    }
    private void combineShipments(String keepId,String dropId){
        if(demo==null){
            if(!Book.combine(this,keepId,dropId)){say("无法合并这两条记录");return;}
            Shipment merged=Book.byId(this,keepId);
            if(merged!=null&&merged.status==Shipment.READY)tab=Shipment.READY;
        }else{
            Shipment keep=null,drop=null;
            for(Shipment x:demo){
                if(x.id.equals(keepId))keep=x;
                else if(x.id.equals(dropId))drop=x;
            }
            if(keep==null||drop==null||!Shipment.combine(keep,drop)){say("无法合并这两条记录");return;}
            demo.remove(drop);
            if(keep.status==Shipment.READY)tab=Shipment.READY;
        }
        close();render(false);say("已合并为同一件快递");
    }
    private void openMergeSheet(Shipment anchor){
        List<Shipment> candidates=new ArrayList<>();
        for(Shipment x:rows())if(Shipment.canCombine(anchor,x))candidates.add(x);
        if(candidates.isEmpty()){say("没有可合并的包裹");return;}
        candidates.sort((a,b)->{
            boolean ca=Shipment.isComplementary(anchor,a),cb=Shipment.isComplementary(anchor,b);
            if(ca!=cb)return ca?-1:1;
            return Long.compare(b.updated,a.updated);
        });
        LinearLayout holder=sheet("合并同一件快递");
        LinearLayout currentCard=col();
        currentCard.setBackground(shape(surfaceAlt,14));
        pad(currentCard,14,12);
        fill(currentCard,single(anchor.title(),15,ink,true));gap(currentCard,4);
        TextView curMeta=text(mergeSummary(anchor),12,sub,false);
        curMeta.setFontFeatureSettings("tnum");curMeta.setLineSpacing(dp(3),1f);
        fill(currentCard,curMeta);
        fill(holder,currentCard);gap(holder,6);
        note(holder,"请选择同一件快递的另一条记录。单号或取件码冲突的记录已隐藏。");
        gap(holder,6);
        for(Shipment c:candidates){
            boolean recommended=Shipment.isComplementary(anchor,c);
            LinearLayout item=col();
            pad(item,14,12);
            Shipment keep=(!anchor.waybill.isEmpty()||c.waybill.isEmpty())?anchor:c;
            Shipment drop=keep==anchor?c:anchor;
            tapBordered(item,panel,border,16,()->confirm("确认是同一件快递吗？",
                keep.title()+"  ·  "+mergeSummary(keep)+"\n"+drop.title()+"  ·  "+mergeSummary(drop)
                +"\n\n合并后只保留一条记录，无法自动拆分。","合并",()->combineShipments(keep.id,drop.id)));
            LinearLayout top=row();
            flex(top,single(c.title(),15,ink,true));
            if(recommended){
                gap(top,8);
                TextView badge=text("推荐合并",11,deliverInk,true);
                badge.setBackground(shape(deliverWash,10));pad(badge,8,3);
                top.addView(badge);
            }
            fill(item,top);gap(item,4);
            TextView meta=text(mergeSummary(c),12,sub,false);
            meta.setFontFeatureSettings("tnum");meta.setLineSpacing(dp(3),1f);
            fill(item,meta);
            fill(holder,item);gap(holder,10);
        }
    }
    private void settings(){
        LinearLayout h=sheet("设置");
        section(h,"外观主题");
        LinearLayout themeRow=row();
        for(int i=0;i<Palette.NAMES.length;i++){
            final int idx=i;
            boolean selected=themeIndex==idx;
            LinearLayout tile=col();tile.setGravity(Gravity.CENTER);
            pad(tile,6,10);
            tapBordered(tile,selected?wash:surfaceAlt,selected?accent:border,16,()->{
                if(themeIndex!=idx){
                    prefs.edit().putInt("theme",idx).apply();
                    ParcelWidget.update(this);
                    close();
                    recreate();
                }
            });
            View swatch=new View(this);
            GradientDrawable sd=new GradientDrawable();
            sd.setShape(GradientDrawable.OVAL);
            sd.setColor(Palette.SWATCHES[idx]);
            if(selected)sd.setStroke(dp(2),panel);
            swatch.setBackground(sd);
            tile.addView(swatch,new LinearLayout.LayoutParams(dp(22),dp(22)));
            gap(tile,6);
            tile.addView(single(Palette.NAMES[idx],12,selected?accent:sub,selected));
            flex(themeRow,tile);
            if(i<Palette.NAMES.length-1)gap(themeRow,8);
        }
        fill(h,themeRow);gap(h,12);
        fill(h,action("短信与通知导入",1,this::sources));gap(h,8);
        fill(h,action("手动添加或粘贴包裹",1,this::addDialog));gap(h,8);
        if(CainiaoJob.enabled(this)){
            note(h,"已开启定时同步，约每 2 小时检查一次。");
            fill(h,action("停止定时同步",0,()->{CainiaoJob.disable(this,"");close();say("已停止定时同步");}));
            gap(h,8);
        }
        fill(h,action("桌面小组件",1,this::widget));
        gap(h,8);
        Switch secSw=new Switch(this);secSw.setText("防止截屏");secSw.setTextSize(15);secSw.setTextColor(ink);
        styleToggle(secSw);secSw.setMinHeight(dp(48));
        secSw.setChecked(prefs.getBoolean("secureScreen",false));
        secSw.setOnCheckedChangeListener((b,v)->{
            prefs.edit().putBoolean("secureScreen",v).apply();
            applySecureFlag(getWindow());
            if(sheet!=null)applySecureFlag(sheet.getWindow());
        });
        fill(h,secSw);
        note(h,"开启后，应用内页面和菜鸟同步页将禁止系统截屏或录屏。");
        gap(h,4);
        Switch updSw=new Switch(this);updSw.setText("自动检查更新");updSw.setTextSize(15);updSw.setTextColor(ink);
        styleToggle(updSw);updSw.setMinHeight(dp(48));
        updSw.setChecked(prefs.getBoolean("autoUpdate",true));
        updSw.setOnCheckedChangeListener((b,v)->prefs.edit().putBoolean("autoUpdate",v).apply());
        fill(h,updSw);
        fill(h,action("检查更新",1,this::manualCheckUpdate));
        gap(h,12);rule(h);gap(h,6);
        note(h,"包裹包裹  "+Updater.currentVersion(this)+"\n左右滑动切页，下拉刷新菜鸟物流。");
        LinearLayout extraRow=row();
        flex(extraRow,action("示例模式",0,this::changeDemo));
        gap(extraRow,8);
        flex(extraRow,action("开源许可",0,()->{
            LinearLayout a=sheet("开源许可");note(a,"取件码匹配规则改编自 ExpressAssistant v0.7.3 的 GoodsPresentation.kt。");
            try(java.util.Scanner sc=new java.util.Scanner(getAssets().open("license.txt"),"UTF-8")){
                sc.useDelimiter("\\A");note(a,sc.next());
            }catch(Exception e){say("许可文件读取失败");}
        }));
        fill(h,extraRow);
        fill(h,action("清空包裹记录",-1,()->confirm("清空本地记录","将删除所有包裹和取件码，无法撤销。自动导入设置将保留。","清空",()->{
            stopSync();CainiaoJob.disable(this,"");
            prefs.edit().putLong("ignoreBefore",System.currentTimeMillis()).remove("webSync").apply();tab=0;close();save(new ArrayList<>());
        })));
    }
    private void updateUpdateBanner(){
        if(updateBanner==null||updateGap==null||updateBannerText==null)return;
        Updater.Release rel=demo==null?Updater.cached(this):null;
        int vis=rel!=null?View.VISIBLE:View.GONE;
        updateBanner.setVisibility(vis);
        updateGap.setVisibility(vis);
        if(rel!=null)updateBannerText.setText("发现新版本 "+rel.tag);
    }
    private void manualCheckUpdate(){
        if(checkingUpdate){say("正在检查更新，请稍候");return;}
        checkingUpdate=true;say("正在检查更新…");
        Updater.check(this,true,(rel,err)->{
            checkingUpdate=false;
            if(isDestroyed())return;
            updateUpdateBanner();
            if(err!=null)say(err);
            else if(rel==null)say("已是最新版本（"+Updater.currentVersion(this)+"）");
            else showUpdateSheet(rel);
        });
    }
    private void showUpdateSheet(Updater.Release rel){
        LinearLayout h=sheet("发现新版本");
        LinearLayout verCard=col();
        verCard.setBackground(shape(surfaceAlt,14));
        pad(verCard,14,12);
        TextView ver=single("当前 "+Updater.currentVersion(this)+"  →  最新 "+rel.tag,15,ink,true);
        ver.setFontFeatureSettings("tnum");
        fill(verCard,ver);
        fill(h,verCard);gap(h,10);
        note(h,rel.notes.isEmpty()?"请前往 GitHub 查看本次更新说明。":rel.notes);
        gap(h,10);
        fill(h,action(!rel.apkUrl.isEmpty()?"下载安装包":"前往发布页",2,()->openBrowserUrl(!rel.apkUrl.isEmpty()?rel.apkUrl:rel.pageUrl)));
        if(!rel.apkUrl.isEmpty()){
            gap(h,8);
            fill(h,action("查看 GitHub 发布页",1,()->openBrowserUrl(rel.pageUrl)));
        }
        gap(h,8);
        fill(h,action("忽略此版本",0,()->{
            Updater.ignore(this,rel.tag);
            close();updateUpdateBanner();
            say("已忽略 "+rel.tag);
        }));
    }
    private void openBrowserUrl(String url){
        if(!UpdateCheck.trustedUrl(url))return;
        try{
            startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));
        }catch(ActivityNotFoundException|SecurityException ex){
            say("未找到可用的浏览器");
        }
    }
    private void toggle(LinearLayout holder,String title,String key,boolean def){
        Switch s=new Switch(this);s.setText(title);s.setTextSize(15);s.setTextColor(ink);
        styleToggle(s);
        s.setMinHeight(dp(48));s.setChecked(prefs.getBoolean(key,def));fill(holder,s);
        s.setOnCheckedChangeListener((b,v)->{prefs.edit().putBoolean(key,v).apply();ParcelWidget.update(this);});
    }
    private void sources(){
        LinearLayout h=sheet("短信与通知导入");
        section(h,"导入历史短信");
        note(h,"临时读取手机短信收件箱，只保留识别出的快递取件码、站点和单号，不保存短信原文。3 天前的记录默认归入「已取」。");
        LinearLayout smsRow=row();
        TextView sms30=action("近 30 天短信",1,()->startSmsImport(30));
        sms30.setMinHeight(dp(42));flex(smsRow,sms30);
        gap(smsRow,8);
        TextView sms90=action("近 90 天短信",1,()->startSmsImport(90));
        sms90.setMinHeight(dp(42));flex(smsRow,sms90);
        fill(h,smsRow);
        gap(h,12);rule(h);gap(h,8);
        section(h,"新通知自动导入");
        note(h,"开启系统的通知使用权后，包裹包裹能接触手机上的通知。程序只处理下方选中的来源，不保存通知原文。可以随时在系统设置撤销权限。");
        note(h,"只识别近 3 天通知栏里仍保留的消息和新通知。没有取件码或完整单号时可能跳过。不能读取平台订单列表。");
        for(int k=0;k<5;k++)toggle(h,k==4?"短信应用的快递通知":ParcelListener.NAMES[k],"source"+k,k<4);
        note(h,"短信支持三星信息、Google 信息和部分系统短信。验证码和一些被系统隐藏的内容无法识别。");
        boolean enabled=ParcelListener.allowed(this);
        fill(h,action(enabled?"管理系统通知使用权":"去系统开启通知使用权",2,()->{
            close();
            try{
                if(Build.VERSION.SDK_INT>=30){
                    startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,new ComponentName(this,ParcelListener.class).flattenToString()));
                }else startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            }catch(ActivityNotFoundException|SecurityException ex){
                try{startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}
                catch(Exception ignored){say("请在设置里搜索「通知使用权」");}
            }
        }));
        if(enabled)fill(h,action("检查通知栏",0,this::scan));
    }
    private void startSmsImport(int days){
        pendingSmsDays=days;
        if(!SmsImport.allowed(this)){
            requestPermissions(new String[]{android.Manifest.permission.READ_SMS},SMS_REQUEST);
            return;
        }
        previewSmsImport(days);
    }
    private void showSmsPermissionGuide(){
        confirm("需要短信读取权限",
            "读取旧短信需要授权短信权限。Android 13 及以上安装包可能会被限制，请在系统「应用信息 → 右上角允许受限设置 → 权限 → 短信」中开启。",
            "打开应用设置",()->{
                try{
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:"+getPackageName())));
                }catch(ActivityNotFoundException|SecurityException ex){
                    say("请在系统设置里找到「包裹包裹」并开启短信权限");
                }
            });
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){
        super.onRequestPermissionsResult(requestCode,permissions,grantResults);
        if(requestCode==SMS_REQUEST){
            if(grantResults.length>0&&grantResults[0]==android.content.pm.PackageManager.PERMISSION_GRANTED){
                previewSmsImport(pendingSmsDays);
            }else{
                showSmsPermissionGuide();
            }
        }
    }
    private void previewSmsImport(int days){
        List<Shipment> initial;
        try{
            initial=SmsImport.scan(this,days,true);
        }catch(SecurityException ex){
            showSmsPermissionGuide();return;
        }
        if(initial.isEmpty()){
            say("近 "+days+" 天短信里没有识别到快递记录");return;
        }
        @SuppressWarnings("unchecked")
        final List<Shipment>[] current=new List[]{initial};
        LinearLayout holder=sheet("历史短信导入预览");
        TextView summaryNote=text("",13,sub,false);
        summaryNote.setLineSpacing(dp(4),1f);pad(summaryNote,3,4);
        fill(holder,summaryNote);
        CheckBox archiveBox=new CheckBox(this);
        archiveBox.setText("3 天前的记录自动归入「已取」");
        archiveBox.setTextColor(ink);
        styleToggle(archiveBox);
        archiveBox.setChecked(true);
        archiveBox.setMinHeight(dp(46));
        fill(holder,archiveBox);
        LinearLayout listBox=col();
        fill(holder,listBox);
        gap(holder,10);
        TextView importBtn=action("导入 "+initial.size()+" 件",2,()->{
            List<Shipment> batch=current[0];
            boolean hasReady=false;
            for(Shipment s:batch)if(s.status==Shipment.READY){hasReady=true;break;}
            int n=Book.ingest(this,batch);
            tab=hasReady?Shipment.READY:Shipment.DONE;
            close();render(true);
            say(n>0?"已导入或合并 "+n+" 件":"这些快递都已经记录过了");
        });
        fill(holder,importBtn);
        Runnable populate=()->{
            List<Shipment> found=current[0];
            int activeCount=0,doneCount=0;
            for(Shipment s:found){
                if(s.status==Shipment.DONE)doneCount++;else activeCount++;
            }
            summaryNote.setText("近 "+days+" 天共识别 "+found.size()+" 件（待取/在途 "+activeCount+" 件，历史已取 "+doneCount+" 件）。");
            importBtn.setText("导入 "+found.size()+" 件");
            listBox.removeAllViews();
            int shown=Math.min(found.size(),15);
            for(int i=0;i<shown;i++){
                Shipment item=found.get(i);
                rule(listBox);gap(listBox,8);
                LinearLayout topRow=row();
                String head=!item.code.isEmpty()?item.code:(!item.waybill.isEmpty()?item.tail():item.title());
                TextView headView=single(head,15,item.status==Shipment.DONE?sub:ink,true);
                headView.setFontFeatureSettings("tnum");
                flex(topRow,headView);gap(topRow,8);
                boolean isDone=item.status==Shipment.DONE;
                TextView tag=text(isDone?"已取":"待取",11,isDone?sub:accent,true);
                tag.setBackground(shape(isDone?surfaceAlt:wash,10));pad(tag,8,3);
                topRow.addView(tag);
                fill(listBox,topRow);
                List<String> meta=new ArrayList<>();
                if(!item.place.isEmpty())meta.add(item.place);
                else if(!item.carrier.isEmpty())meta.add(item.carrier);
                meta.add(time(item.updated));
                note(listBox,String.join("  ·  ",meta));
            }
            if(found.size()>shown)note(listBox,"等共 "+found.size()+" 件快递记录。");
        };
        archiveBox.setOnCheckedChangeListener((b,checked)->{
            try{
                current[0]=SmsImport.scan(this,days,checked);
                populate.run();
            }catch(SecurityException ex){
                close();showSmsPermissionGuide();
            }
        });
        populate.run();
    }
    private void scan(){
        int n=ParcelListener.scan();
        if(n<0){say("通知服务未连接，请稍后再试或检查通知权限");return;}
        say(n==0?"通知栏里没有可新增的快递":"新增或更新了 "+n+" 件");
    }
    private void settingBar(LinearLayout holder,String label,String key,int min,int max,int def,String unit){
        TextView caption=text(label,14,ink,true);fill(holder,caption);
        SeekBar seek=new SeekBar(this);seek.setMax(max-min);seek.setMinimumHeight(dp(46));
        seek.setProgressTintList(ColorStateList.valueOf(accent));
        seek.setThumbTintList(ColorStateList.valueOf(accent));
        int initial=prefs.getInt(key,def);caption.setText(label+"    "+initial+unit);
        seek.setProgress(initial-min);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int progress,boolean user){caption.setText(label+"    "+(progress+min)+unit);}
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){prefs.edit().putInt(key,s.getProgress()+min).apply();ParcelWidget.update(MainActivity.this);}
        });
        fill(holder,seek);gap(holder,8);
    }
    private void widget(){
        LinearLayout h=sheet("桌面小组件");
        LinearLayout backdrop=col();
        backdrop.setBackground(shape(surfaceAlt,18));
        pad(backdrop,16,14);
        LinearLayout previewCard=row();
        pad(previewCard,12,10);
        previewCard.addView(cat(44));
        gap(previewCard,10);
        LinearLayout previewText=col();
        TextView previewCounts=single("",15,ink,true);
        TextView previewHint=single("",12,sub,false);
        fill(previewText,previewCounts);gap(previewText,2);fill(previewText,previewHint);
        flex(previewCard,previewText);
        fill(backdrop,previewCard);
        fill(h,backdrop);gap(h,10);
        int ready=0,moving=0;
        LinkedHashSet<String> stops=new LinkedHashSet<>();
        ArrayList<String> codes=new ArrayList<>();
        for(Shipment s:Book.load(this)){
            if(s.status==Shipment.MOVING)moving++;
            if(s.status==Shipment.READY){
                ready++;stops.add(s.stop());
                if(!s.code.isEmpty())codes.add(s.code);
            }
        }
        int fReady=ready,fMoving=moving;
        String stopsText=ready==0?(moving==0?"今天不用取件":"点开查看包裹"):String.join(" · ",stops);
        String codesText=codes.isEmpty()?"3-2-08  7-1-16":String.join("  ",codes);
        Runnable paintPreview=()->{
            boolean reveal=prefs.getBoolean("reveal",false);
            boolean white=prefs.getBoolean("white",false);
            int opacity=prefs.getInt("opacity",85);
            int font=prefs.getInt("font",15);
            Palette pal=Palette.of(themeIndex,white);
            backdrop.setBackground(shape(white?0xff262934:surfaceAlt,18));
            int alpha=opacity*255/100;
            int fill=(pal.panel&0x00ffffff)|(alpha<<24);
            int stroke=(pal.border&0x00ffffff)|(alpha<<24);
            previewCard.setBackground(bordered(fill,stroke,20));
            String head="待取 "+fReady;
            String tail="  ·  在途 "+fMoving;
            SpannableString label=new SpannableString(head+tail);
            label.setSpan(new ForegroundColorSpan(pal.accent),0,head.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            label.setSpan(new ForegroundColorSpan(pal.ink),head.length(),label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            previewCounts.setText(label);
            previewCounts.setTextSize(font);
            previewHint.setText(reveal&&!codes.isEmpty()?codesText:reveal?codesText:stopsText);
            previewHint.setTextColor(pal.sub);
            previewHint.setTextSize(Math.max(10,font-2));
        };
        paintPreview.run();
        note(h,"长按手机桌面空白处，在「小组件」里选择包裹包裹。点组件回到待取列表。");
        Switch revSw=new Switch(this);revSw.setText("桌面显示取件码");revSw.setTextSize(15);revSw.setTextColor(ink);
        styleToggle(revSw);revSw.setMinHeight(dp(48));revSw.setChecked(prefs.getBoolean("reveal",false));fill(h,revSw);
        revSw.setOnCheckedChangeListener((b,v)->{prefs.edit().putBoolean("reveal",v).apply();paintPreview.run();ParcelWidget.update(this);});
        Switch whiteSw=new Switch(this);whiteSw.setText("浅色文字，适合深色壁纸");whiteSw.setTextSize(15);whiteSw.setTextColor(ink);
        styleToggle(whiteSw);whiteSw.setMinHeight(dp(48));whiteSw.setChecked(prefs.getBoolean("white",false));fill(h,whiteSw);
        whiteSw.setOnCheckedChangeListener((b,v)->{prefs.edit().putBoolean("white",v).apply();paintPreview.run();ParcelWidget.update(this);});
        gap(h,12);
        TextView opCap=text("背景不透明度",14,ink,true);fill(h,opCap);
        SeekBar opSeek=new SeekBar(this);opSeek.setMax(100);opSeek.setMinimumHeight(dp(46));
        opSeek.setProgressTintList(ColorStateList.valueOf(accent));opSeek.setThumbTintList(ColorStateList.valueOf(accent));
        int opInit=prefs.getInt("opacity",85);opCap.setText("背景不透明度    "+opInit+"%");opSeek.setProgress(opInit);
        opSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int progress,boolean user){
                opCap.setText("背景不透明度    "+progress+"%");
                if(user){prefs.edit().putInt("opacity",progress).apply();paintPreview.run();}
            }
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){prefs.edit().putInt("opacity",s.getProgress()).apply();paintPreview.run();ParcelWidget.update(MainActivity.this);}
        });
        fill(h,opSeek);gap(h,8);
        TextView fCap=text("字号",14,ink,true);fill(h,fCap);
        SeekBar fSeek=new SeekBar(this);fSeek.setMax(8);fSeek.setMinimumHeight(dp(46));
        fSeek.setProgressTintList(ColorStateList.valueOf(accent));fSeek.setThumbTintList(ColorStateList.valueOf(accent));
        int fInit=prefs.getInt("font",15);fCap.setText("字号    "+fInit+" sp");fSeek.setProgress(fInit-12);
        fSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int progress,boolean user){
                fCap.setText("字号    "+(progress+12)+" sp");
                if(user){prefs.edit().putInt("font",progress+12).apply();paintPreview.run();}
            }
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){prefs.edit().putInt("font",s.getProgress()+12).apply();paintPreview.run();ParcelWidget.update(MainActivity.this);}
        });
        fill(h,fSeek);gap(h,8);
        android.appwidget.AppWidgetManager m=getSystemService(android.appwidget.AppWidgetManager.class);
        if(m.isRequestPinAppWidgetSupported())fill(h,action("添加到桌面",2,()->{
            try{
                if(!m.requestPinAppWidget(new ComponentName(this,ParcelWidget.class),null,null))say("请长按桌面添加");
            }catch(RuntimeException ex){say("请长按桌面添加");}
        }));
    }
}
