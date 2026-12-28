package jp.kestrel;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** A small server-side rendering of the world, never a capture of the player's desktop. */
final class CityCamera {
    static final int W=80,H=44;
    private record Subject(BoundingBox box,int color) {}
    private final List<Subject> subjects=new ArrayList<>();
    private final Location eye;
    private final Vector forward,right,up;
    private final byte[] data=new byte[W*H*3];
    private int index;

    CityCamera(Player owner,Location view) {
        eye=view.clone();
        forward=eye.getDirection();
        double a=Math.toRadians(eye.getYaw());
        right=new Vector(-Math.cos(a),0,-Math.sin(a));
        up=right.clone().crossProduct(forward);
        for (Player p:owner.getWorld().getPlayers()) {
            if (p==owner || !owner.canSee(p) || p.isInvisible() || p.getHeight()<1.1 || p.getLocation().distanceSquared(eye)>64*64) continue;
            // Several people can spawn on the exact same spot. Do not photograph from inside a head.
            if (p.getBoundingBox().expand(.1).contains(eye.toVector())) continue;
            var pos=p.getLocation();
            double x=pos.getX(),y=pos.getY(),z=pos.getZ(),h=p.getHeight();
            int shirt=0x506060|(p.getUniqueId().hashCode()&0x8f9f9f);
            subjects.add(new Subject(new BoundingBox(x-.24,y+h-.47,z-.24,x+.24,y+h,z+.24),0xf1b888));
            subjects.add(new Subject(new BoundingBox(x-.32,y+.62,z-.23,x+.32,y+h-.47,z+.23),shirt));
            subjects.add(new Subject(new BoundingBox(x-.21,y,z-.2,x+.21,y+.62,z+.2),0x334463));
        }
    }

    // Stay within a small tick budget even when several players photograph the range.
    byte[] advance() {
        long start=System.nanoTime();
        for (int n=0;index<W*H && n<320;n++,index++) {
            if (n>0 && n%16==0 && System.nanoTime()-start>1_800_000) break;
            int x=index%W,y=index/W;
            Vector ray=forward.clone().add(right.clone().multiply((x+.5-W/2.)/48))
                    .add(up.clone().multiply((H/2.-y-.5)/48)).normalize();
            var hit=eye.getWorld().rayTraceBlocks(eye,ray,64,FluidCollisionMode.NEVER,true);
            int color=0x8fbfe4;
            double distance=64,light=1;
            if (hit!=null && hit.getHitBlock()!=null) {
                var b=hit.getHitBlock();
                distance=hit.getHitPosition().distance(eye.toVector());
                color=b.getBlockData().getMapColor().asRGB();
                if (color==0) color=0x455366;
                light=(.58+.44*b.getLightLevel()/15.)*switch(hit.getHitBlockFace()) {
                    case UP -> 1.16; case EAST, WEST -> .78; case DOWN -> .65; default -> 1;
                };
            }
            for (var s:subjects) {
                var at=s.box.rayTrace(eye.toVector(),ray,distance);
                if (at!=null) {
                    distance=at.getHitPosition().distance(eye.toVector());
                    color=s.color;
                    light=1;
                }
            }
            for (int c=0;c<3;c++) {
                int value=(color>>(16-c*8))&255;
                data[index*3+c]=(byte)Math.min(255,Math.round(value*light));
            }
        }
        return index==W*H?data:null;
    }

    static Component render(byte[] pixels) {
        if (pixels.length!=W*H*3) return Component.empty();
        var img=Component.text().font(Key.key("kestrel:photo"));
        for (int y=0;y<H;y++) {
            if (y>0) img.append(Component.newline());
            for (int x=0;x<W;) {
                int i=(y*W+x)*3;
                int rgb=(pixels[i]&255)<<16|(pixels[i+1]&255)<<8|(pixels[i+2]&255);
                int end=x+1;
                while (end<W) {
                    int j=(y*W+end)*3;
                    if (pixels[j]!=pixels[i] || pixels[j+1]!=pixels[i+1] || pixels[j+2]!=pixels[i+2]) break;
                    end++;
                }
                img.append(Component.text("\ue000\ue001".repeat(end-x),TextColor.color(rgb)));
                x=end;
            }
        }
        return img.build();
    }
}
