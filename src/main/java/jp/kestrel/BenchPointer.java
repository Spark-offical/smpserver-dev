package jp.kestrel;

/** Screen-local coordinates. Only the arrow tip hits a control. */
final class BenchPointer {
    private float speed=6;
    private boolean precision;
    private float yaw,pitch;
    private boolean leveling;
    float x,y;
    boolean mouse;

    BenchPointer(float yaw,float pitch) {
        this(yaw,pitch,true);
    }

    BenchPointer(float yaw,float pitch,boolean fixedCamera) {
        this.yaw=yaw;
        this.pitch=pitch;
        leveling=fixedCamera && Math.abs(pitch)>40;
    }

    void configure(int percent,boolean precision) {
        speed=6f*Math.clamp(percent,40,200)/100;
        this.precision=precision;
    }

    boolean recenterPitch() {
        if (leveling || Math.abs(pitch)<65) return false;
        leveling=true;
        return true;
    }

    boolean move(float nextYaw,float nextPitch) {
        return move(nextYaw,nextPitch,544,288);
    }

    boolean move(float nextYaw,float nextPitch,int width,int height) {
        if (!Float.isFinite(nextYaw) || !Float.isFinite(nextPitch)) return false;
        // Ignore old vertical samples until the client acknowledges a pitch reset.
        if (leveling) {
            if (Math.abs(nextPitch)<40) {
                pitch=0;
                leveling=false;
            } else nextPitch=pitch;
        }
        float dx=(nextYaw-yaw)%360, dy=nextPitch-pitch;
        if (dx>180) dx-=360;
        if (dx< -180) dx+=360;
        yaw=nextYaw;
        pitch=nextPitch;
        return shift(dx,dy,width,height);
    }

    boolean shift(float dx,float dy,int width,int height) {
        if (Math.abs(dx)+Math.abs(dy)<.001f) return false;
        // Reduce gain only for tiny adjustments. Keep fractional movement and direction.
        double t=precision?Math.min(1,Math.hypot(dx,dy)*speed/12):1;
        float gain=(float)(speed*(.48+.52*t*t*(3-2*t)));
        x=Math.clamp(x+dx*gain,0f,width-1f);
        y=Math.clamp(y+dy*gain,0f,height-1f);
        mouse=true;
        return true;
    }

    void snap(float x,float y) {
        this.x=x;
        this.y=y;
        mouse=false;
    }

    boolean over(int cx,int cy,int width,int height) {
        return Math.abs(x-cx)<=width*.5f && Math.abs(y-cy)<=height*.5f;
    }

    int row(int start,int options) {
        for (int i=0;i<3 && start+i<=options;i++)
            if (over(451,93+i*31,152,24)) return start+i;
        return -1;
    }

    boolean action() { return over(451,219,152,32); }
    boolean field() { return over(451,124,152,24); }
    boolean exit() { return over(259,270,204,34); }
    boolean back() { return over(455,270,176,34); }
}
