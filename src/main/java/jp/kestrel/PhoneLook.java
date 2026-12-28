package jp.kestrel;

/** Mouse deltas arrive on the connection thread. Only the game thread consumes them. */
final class PhoneLook {
    record Sample(float dx,float dy,boolean looking,boolean changed,boolean back) {}
    private float yaw,pitch,lastYaw,lastPitch,dx,dy,travel,resetYaw,resetPitch;
    private long pressed,requested;
    private boolean held,changed,back,waiting;
    private int token;

    PhoneLook(float yaw,float pitch) {
        this.yaw=lastYaw=yaw;
        this.pitch=lastPitch=pitch;
    }

    static float wrap(float angle) {
        float value=angle%360;
        return value>180?value-360:value< -180?value+360:value;
    }

    synchronized void press(long now) {
        if (held) return;
        held=true;
        pressed=now;
        travel=0;
        dx=dy=0;
    }

    synchronized void release(long now) {
        if (!held) return;
        held=false;
        if (travel<.35f && now-pressed<250_000_000L) back=true;
        else changed=true;
    }

    // The pong immediately before a rotation marks the boundary between old
    // in-flight look samples and the new coordinate origin on the client.
    synchronized boolean acknowledge(int id) {
        if (!waiting || token!=id) return false;
        waiting=false;
        lastYaw=resetYaw;
        lastPitch=resetPitch;
        return true;
    }

    record Rotation(float yaw,float pitch,int correction) {}
    synchronized Rotation rotate(float y,float p,long now) {
        float x=wrap(y-lastYaw),v=p-lastPitch;
        lastYaw=y;
        lastPitch=p;
        if (held) {
            travel+=Math.abs(x)+Math.abs(v);
            yaw=y;
            pitch=p;
            return null;
        }
        dx+=x;
        dy+=v;
        if (Math.abs(wrap(y-yaw))+Math.abs(p-pitch)<.0001f) return null;
        if (waiting && now-requested<500_000_000L) return new Rotation(yaw,pitch,0);
        waiting=true;
        requested=now;
        resetYaw=yaw;
        resetPitch=pitch;
        token=java.util.concurrent.ThreadLocalRandom.current().nextInt(Integer.MIN_VALUE,-100000);
        return new Rotation(yaw,pitch,token);
    }

    synchronized boolean looking() { return held; }

    synchronized Sample take() {
        var s=new Sample(dx,dy,held,changed,back);
        changed=back=false;
        dx=dy=0;
        return s;
    }
}
