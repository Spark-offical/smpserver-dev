package jp.kestrel;

/** Separate pointer gestures from native right drags without changing the camera entity. */
final class PhoneLook {
    record Sample(float dx,float dy,boolean looking,boolean changed,boolean back) {}
    record Facing(float yaw,float pitch) {
        // Two RGB outline tags. The low 16 bits carry an angle, not a cursor position.
        int yawTag() { return 0xd60000 | (Math.round(wrap(yaw)*65536f/360f)&0xffff); }
        int pitchTag() { return 0xd70000 | Math.round((Math.clamp(pitch,-90f,90f)+90f)*65535f/180f); }
    }
    record Motion(Facing facing,boolean correct,boolean echo) {}
    private static final float DRAG_THRESHOLD=.35f;
    private Facing locked, pending;
    private float lastYaw,lastPitch,startYaw,startPitch,dx,dy;
    private long pressed,sent;
    private boolean held,dragging,changed,back;

    PhoneLook(float yaw,float pitch) {
        locked=new Facing(yaw,pitch);
        lastYaw=yaw;
        lastPitch=pitch;
    }

    private static float wrap(float angle) {
        float value=angle%360;
        return value>180?value-360:value< -180?value+360:value;
    }

    private static boolean matches(Facing at,float y,float p) {
        return Math.abs(wrap(y-at.yaw))<.001f && Math.abs(p-at.pitch)<.001f;
    }

    synchronized void press(long now,float y,float p) {
        if (held || !Float.isFinite(y) || !Float.isFinite(p)) return;
        held=true;
        pressed=now;
        dragging=false;
        dx=dy=0;
        startYaw=lastYaw=y;
        startPitch=lastPitch=p;
        locked=new Facing(y,p);
    }

    synchronized void release(long now) {
        if (!held) return;
        held=false;
        if (dragging) changed=true;
        else if (now-pressed<250_000_000L) back=true;
    }

    synchronized Motion rotate(float y,float p,long now) {
        // A rotation correction is echoed by vanilla. Rebase the mouse there
        // without moving the pointer back or generating another correction.
        boolean echo=pending!=null && matches(pending,y,p);
        if (echo || now-sent>500_000_000L) pending=null;
        if (held) {
            // Use the real final angle as the next lock, including across +/-180.
            locked=new Facing(y,p);
            if (echo && !dragging) {
                startYaw=y;
                startPitch=p;
            }
            if (!echo && Math.hypot(wrap(y-startYaw),p-startPitch)>=DRAG_THRESHOLD) dragging=true;
        } else if (!echo) {
            dx+=wrap(y-lastYaw);
            dy+=p-lastPitch;
        }
        lastYaw=y;
        lastPitch=p;
        boolean correct=!held && !echo && pending==null && !matches(locked,y,p);
        if (correct) {
            pending=locked;
            sent=now;
        }
        return new Motion(locked,correct,echo);
    }

    synchronized boolean looking() { return held; }

    synchronized Facing stabilization() { return held ? null : locked; }

    synchronized Sample take() {
        var s=new Sample(dx,dy,held,changed,back);
        changed=back=false;
        dx=dy=0;
        return s;
    }
}
