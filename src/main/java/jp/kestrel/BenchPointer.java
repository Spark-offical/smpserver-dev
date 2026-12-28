package jp.kestrel;

/** Logical coordinates on the 544 x 288 workbench. Only the arrow tip hits a control. */
final class BenchPointer {
    private static final float SPEED=6;
    private float yaw,pitch;
    private boolean leveling;
    float x,y;
    boolean mouse;

    BenchPointer(float yaw,float pitch) {
        this.yaw=yaw;
        this.pitch=pitch;
        leveling=Math.abs(pitch)>40;
    }

    boolean move(float nextYaw,float nextPitch) {
        return move(nextYaw,nextPitch,544,288);
    }

    boolean move(float nextYaw,float nextPitch,int width,int height) {
        if (!Float.isFinite(nextYaw) || !Float.isFinite(nextPitch)) return false;
        // An extreme opening pitch is recentered once behind the fixed camera.
        if (leveling && Math.abs(nextPitch)<40) {
            pitch=0;
            leveling=false;
        }
        float dx=(nextYaw-yaw)%360, dy=nextPitch-pitch;
        if (dx>180) dx-=360;
        if (dx< -180) dx+=360;
        yaw=nextYaw;
        pitch=nextPitch;
        if (Math.abs(dx)+Math.abs(dy)<.001f) return false;
        x=Math.clamp(x+dx*SPEED,0f,width-1f);
        y=Math.clamp(y+dy*SPEED,0f,height-1f);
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
