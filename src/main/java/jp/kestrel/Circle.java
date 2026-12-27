package jp.kestrel;

import java.util.Random;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** Each new disc stays inside the last one. The final collapse leaves no permanent safe tile. */
final class Circle {
    private static final int[] RADIUS={67,36,20,9,3,0};
    private static final int[] REST={22,16,12,8,5};
    private static final int[] MOVE={24,22,19,14,10};
    private final Random random;
    private int phase, elapsed;
    private double startX=Depot.X,startZ,x=startX,z,r=RADIUS[0],nextX,nextZ;

    Circle(Depot map,Random random) {
        this.random=random;
        choose(map);
    }

    private void choose(Depot map) {
        double reach=RADIUS[phase]-RADIUS[phase+1];
        for (int i=0;i<60;i++) {
            double a=random.nextDouble()*2*Math.PI,d=random.nextDouble() * Math.min(reach,11);
            double cx=startX+Math.cos(a)*d,cz=startZ+Math.sin(a)*d;
            if (Math.abs(cx-Depot.X)>28 || Math.abs(cz)>28 ||
                    !map.open((int)Math.floor(cx-Depot.X),(int)Math.floor(cz))) continue;
            nextX=cx; nextZ=cz; return;
        }
        nextX=startX; nextZ=startZ;
    }

    int advance(Depot map) {
        if (closed()) return 25;
        elapsed++;
        double f=Math.clamp((elapsed-REST[phase])/(double)MOVE[phase],0,1);
        x=startX+(nextX-startX)*f;
        z=startZ+(nextZ-startZ)*f;
        r=RADIUS[phase]+(RADIUS[phase+1]-RADIUS[phase])*f;
        if (f>=1) {
            startX=x; startZ=z; elapsed=0; phase++;
            if (!closed()) choose(map);
        }
        return 4+phase*3;
    }

    private boolean closed() { return phase==MOVE.length; }
    boolean outside(Location l) { return closed() || Math.hypot(l.getX()-x,l.getZ()-z)>r; }

    String status(Location l) {
        if (closed()) return "最終決戦  全域ダメージ";
        int wait=REST[phase]-elapsed;
        double dx=nextX-l.getX(), dz=nextZ-l.getZ();
        int yaw=Math.floorMod((int)Math.round((Math.toDegrees(Math.atan2(-dx,dz))-l.getYaw())/45),8);
        String arrow=String.valueOf("↑↗→↘↓↙←↖".charAt(yaw));
        return (outside(l)?"圏外！ ":"")+(wait>0?"収縮まで "+wait:"収縮中 "+(wait+MOVE[phase]))+
                "秒  "+(int)Math.ceil(r)+"→"+RADIUS[phase+1]+"m   次の中心 "+arrow+" "+Math.round(Math.hypot(dx,dz))+"m";
    }

    void paint(Player p,Location l) {
        if (closed()) return;
        draw(p,l,x,z,r,0xff5940);
        if (RADIUS[phase+1]>0) draw(p,l,nextX,nextZ,RADIUS[phase+1],0x45ffd7);
    }
    private void draw(Player p,Location l,double cx,double cz,double radius,int color) {
        if (Math.abs(Math.hypot(l.getX()-cx,l.getZ()-cz)-radius)>20) return;
        var dust=new Particle.DustOptions(Color.fromRGB(color),1.25f);
        int steps=(int)(radius*5)+10;
        for (int i=0;i<steps;i++) {
            double angle=i*Math.PI*2/steps;
            double px=cx+Math.cos(angle)*radius,pz=cz+Math.sin(angle)*radius;
            if (Math.hypot(px-l.getX(),pz-l.getZ())>20) continue;
            p.spawnParticle(Particle.DUST,px,Depot.Y+1,pz,3,.03,.63,.03,0,dust);
        }
    }
}
