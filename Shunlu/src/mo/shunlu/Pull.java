package mo.shunlu;

// Single-pointer, downward-only gesture. A drag that began halfway down the list never refreshes.
final class Pull {
    final float slop, threshold;
    boolean eligible,dragging;
    private float x,y,dy;
    Pull(float slop,float threshold){this.slop=slop;this.threshold=threshold;}
    void start(float x,float y,boolean top){
        reset();this.x=x;this.y=y;eligible=top;
    }
    float move(float currentX,float currentY,boolean top){
        if(!eligible)return 0;
        float dx=Math.abs(currentX-x),dist=currentY-y;
        if(!dragging){
            if(!top||dist < -slop||dx>slop&&dx>Math.abs(dist)){eligible=false;return 0;}
            if(dist<=slop||dist<dx*1.4f)return 0;
            dragging=true;
        }
        dy=Math.max(0,dist-slop);
        return Math.min(1f,dy/threshold);
    }
    boolean finish(){
        boolean fire=dragging&&dy>=threshold;reset();return fire;
    }
    void reset(){eligible=false;dragging=false;dy=0;}
}
