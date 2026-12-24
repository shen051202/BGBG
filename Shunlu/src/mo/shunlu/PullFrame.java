package mo.shunlu;

import android.content.res.ColorStateList;
import android.view.*;
import android.widget.*;

final class PullFrame extends FrameLayout {
    private final UI ui;
    private final View target;
    private final Pull pull;
    private final Runnable refresh;
    private final Runnable onCancel;
    private final LinearLayout badge;
    private final TextView message;
    private final ProgressBar progress;
    private final TextView cancelBtn;
    private boolean busy,blocked,consume;
    private int offset;
    PullFrame(UI ui,View target,Runnable refresh){
        this(ui,target,refresh,null);
    }
    PullFrame(UI ui,View target,Runnable refresh,Runnable onCancel){
        super(ui);this.ui=ui;this.target=target;this.refresh=refresh;this.onCancel=onCancel;
        pull=new Pull(ViewConfiguration.get(ui).getScaledTouchSlop(),ui.dp(66));
        addView(target,new LayoutParams(-1,-1));
        badge=ui.row();ui.pad(badge,14,9);badge.setBackground(ui.bordered(ui.panel,ui.border,24));
        badge.setElevation(ui.dp(6));badge.setClickable(true);badge.setVisibility(GONE);
        progress=new ProgressBar(ui,null,android.R.attr.progressBarStyleSmall);
        progress.setIndeterminateTintList(ColorStateList.valueOf(ui.accent));
        badge.addView(progress,ui.dp(17),ui.dp(17));
        message=ui.text("",13,ui.accent,true);ui.pad(message,8,1);
        badge.addView(message);
        cancelBtn=ui.text("取消",12,ui.sub,true);
        ui.pad(cancelBtn,10,4);
        ui.tap(cancelBtn,ui.surfaceAlt,14,()->{if(this.onCancel!=null)this.onCancel.run();});
        cancelBtn.setVisibility(GONE);
        badge.addView(cancelBtn);
        badge.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(badge,new LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
    }
    private void reveal(int px,float f,String label){
        offset=px;
        badge.animate().cancel();
        badge.setTranslationY(target.getPaddingTop()+px-ui.dp(46));
        badge.setAlpha(Math.min(1f,0.25f+f*0.75f));
        float scale=0.94f+0.06f*f;
        badge.setScaleX(scale);badge.setScaleY(scale);
        message.setTextColor(f>=1f?ui.accent:ui.sub);
        message.setText(label);badge.setVisibility(VISIBLE);
    }
    void loading(String text){
        busy=true;pull.reset();
        badge.animate().cancel();
        progress.setVisibility(VISIBLE);
        cancelBtn.setVisibility(onCancel!=null?VISIBLE:GONE);
        message.setTextColor(ui.ink);
        message.setText(text);
        if(badge.getVisibility()!=VISIBLE){
            badge.setTranslationY(target.getPaddingTop()-ui.dp(44));
            badge.setAlpha(0f);badge.setScaleX(0.92f);badge.setScaleY(0.92f);
            badge.setVisibility(VISIBLE);
        }
        badge.animate().translationY(target.getPaddingTop()+ui.dp(14))
            .alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start();
    }
    void stop(){
        busy=false;pull.reset();offset=0;
        badge.animate().cancel();
        if(badge.getVisibility()==VISIBLE){
            badge.animate().translationY(target.getPaddingTop()-ui.dp(48))
                .alpha(0f).scaleX(0.92f).scaleY(0.92f).setDuration(160)
                .withEndAction(()->{if(!busy&&!pull.dragging)badge.setVisibility(GONE);}).start();
        }
    }
    void block(boolean value){blocked=value;if(value)stop();}
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            consume=false;
            if(!busy&&!blocked)pull.start(e.getX(),e.getY(),!target.canScrollVertically(-1));
            else pull.reset();
        }
        if(action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_CANCEL){
            pull.reset();if(!busy&&offset!=0)stop();
        }
        if(action==MotionEvent.ACTION_MOVE&&e.getPointerCount()==1&&pull.eligible){
            float f=pull.move(e.getX(),e.getY(),!target.canScrollVertically(-1));
            if(pull.dragging){
                if(!consume){
                    MotionEvent cancel=MotionEvent.obtain(e);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
                    consume=true;
                }
                progress.setVisibility(GONE);
                cancelBtn.setVisibility(GONE);
                reveal(ui.dp(18+Math.round(f*45)),f,f>=1?"松开刷新":"↓  下拉刷新");
            }
        }
        if(action==MotionEvent.ACTION_UP&&pull.eligible){
            boolean fire=pull.finish();
            if(consume&&!busy){
                if(fire)refresh.run();
                else stop();
            }
        }
        if(consume)return true;
        return super.dispatchTouchEvent(e);
    }
}
