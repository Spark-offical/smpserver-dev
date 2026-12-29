package jp.kestrel;

/** Raw mouse angles belong to the local player. Only right drags turn the phone's camera. */
final class PhoneLook {
    record Sample(float dx,float dy,boolean looking,boolean changed,boolean back) {}
    record Facing(float yaw,float pitch) {}
    private static final float DRAG_THRESHOLD=.35f;
    private float yaw,pitch,lastYaw,lastPitch,dx,dy,pendingYaw,pendingPitch;
    private boolean dragging;
    private long pressed;
    private boolean held,changed,back,leveling;

    PhoneLook(float yaw,float pitch) {
        this.yaw=lastYaw=yaw;
        this.pitch=lastPitch=pitch;
    }

    static float wrap(float angle) {
        float value=angle%360;
        return value>180?value-360:value< -180?value+360:value;
    }

    synchronized void press(long now,float y,float p) {
        if (!Float.isFinite(y) || !Float.isFinite(p)) return;
        // Use the angle at button-down, not a cursor sample from the previous tick.
        rotate(y,p);
        if (held) return;
        held=true;
        pressed=now;
        dragging=false;
        pendingYaw=pendingPitch=0;
        dx=dy=0;
    }

    synchronized void release(long now) {
        if (!held) return;
        held=false;
        if (dragging) changed=true;
        else if (now-pressed<250_000_000L) back=true;
    }

    // Keep headroom for vertical movement without ever turning the visible camera.
    synchronized boolean levelInput() {
        if (leveling || Math.abs(lastPitch)<60) return false;
        leveling=true;
        return true;
    }

    synchronized void rotate(float y,float p) {
        if (!Float.isFinite(y) || !Float.isFinite(p)) return;
        float x=wrap(y-lastYaw),v=p-lastPitch;
        if (leveling && Math.abs(p)<.001f) {
            leveling=false;
            v=0;
        }
        lastYaw=y;
        lastPitch=p;
        if (held) {
            // Reject click jitter. Once the drag starts, apply the entire motion
            // and pass even very small corrections through until button-up.
            if (!dragging) {
                pendingYaw+=x;
                pendingPitch+=v;
                if (Math.hypot(pendingYaw,pendingPitch)<DRAG_THRESHOLD) return;
                dragging=true;
                x=pendingYaw;
                v=pendingPitch;
            }
            yaw=wrap(yaw+x);
            pitch=Math.clamp(pitch+v,-90f,90f);
        } else {
            dx+=x;
            dy+=v;
        }
    }

    synchronized Facing facing() { return new Facing(yaw,pitch); }
    synchronized boolean looking() { return held; }

    synchronized Sample take() {
        var s=new Sample(dx,dy,held,changed,back);
        changed=back=false;
        dx=dy=0;
        return s;
    }
}
