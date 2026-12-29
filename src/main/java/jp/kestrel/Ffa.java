package jp.kestrel;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Range free-for-all. Health is virtual, so lockers and vanilla death are never involved. */
final class Ffa {
    private static final double MAX_HP=20, HEADSHOT=1.5;
    private static final int PROTECT_TICKS=40;
    private static final int[][] SPAWNS={{-8,-8},{8,-8},{-8,-26},{8,-26},{-8,-44},{8,-44}};
    private static final TextColor RED=TextColor.color(0xff665a), MINT=TextColor.color(0x64f4d5);

    private static final class Fighter {
        final Shooter shooter;
        double hp=MAX_HP;
        int kills, deaths, protectedUntil;
        Fighter(Shooter shooter) { this.shooter=shooter; }
    }

    record Hit(Player victim,double distance,boolean head) {}

    private final Map<UUID,Fighter> fighters=new HashMap<>();

    boolean has(Player p) { return fighters.containsKey(p.getUniqueId()); }

    void join(Shooter s) {
        Player p=s.player();
        if (has(p)) return;
        Fighter f=new Fighter(s);
        fighters.put(p.getUniqueId(),f);
        respawn(f);
        broadcast(Component.text(p.getName()+" がFFAに参加しました（"+fighters.size()+"人）",MINT));
    }

    void leave(Player p) {
        Fighter f=fighters.remove(p.getUniqueId());
        if (f==null) return;
        Component result=Component.text("FFA終了   "+f.kills+" キル / "+f.deaths+" デス",MINT);
        p.sendMessage(result);
        broadcast(Component.text(p.getName()+" がFFAから抜けました",MINT));
    }

    /** Closest living opponent on this ray, no farther than the first solid block. */
    Hit trace(Player attacker,Location eye,Vector dir,double max) {
        if (!has(attacker)) return null;
        Hit best=null;
        for (var entry:fighters.entrySet()) {
            Fighter f=entry.getValue();
            Player p=f.shooter.player();
            if (p.equals(attacker) || !p.isOnline() || p.isDead() || p.getWorld()!=eye.getWorld()) continue;
            var result=p.getBoundingBox().rayTrace(eye.toVector(),dir,max);
            if (result==null) continue;
            Vector at=result.getHitPosition();
            double distance=at.distance(eye.toVector());
            if (best==null || distance<best.distance)
                best=new Hit(p,distance,at.getY()>=p.getEyeLocation().getY()-.25);
        }
        return best;
    }

    static double damage(Weapon weapon,boolean head) {
        double base=switch (weapon.spec.id()) {
            case "g17" -> 5;
            case "mp5" -> 4;
            case "akm" -> 6;
            case "m249" -> 5;
            case "awp" -> 20;
            case "m870" -> 3; // per pellet
            default -> 4;
        };
        return head?base*HEADSHOT:base;
    }

    void hurt(Player attacker,Player victim,double amount) {
        Fighter a=fighters.get(attacker.getUniqueId()), v=fighters.get(victim.getUniqueId());
        if (a==null || v==null) return;
        a.protectedUntil=0; // shooting someone ends your own spawn protection
        if (org.bukkit.Bukkit.getCurrentTick()<v.protectedUntil) return;
        v.hp-=amount;
        victim.playHurtAnimation(0);
        victim.playSound(victim.getLocation(),Sound.ENTITY_PLAYER_HURT,.8f,1f);
        if (v.hp>0) {
            victim.sendActionBar(Component.text("HP "+(int)Math.ceil(v.hp)+" / "+(int)MAX_HP,RED));
            return;
        }
        a.kills++;
        v.deaths++;
        a.hp=MAX_HP;
        attacker.sendActionBar(Component.text("キル！  "+a.kills+" K / "+a.deaths+" D",MINT));
        broadcast(Component.text(attacker.getName()+"  ▶  "+victim.getName(),RED));
        respawn(v);
    }

    private void respawn(Fighter f) {
        Player p=f.shooter.player();
        var world=p.getWorld();
        // Pick the spawn farthest from the nearest opponent; ties are random.
        List<int[]> order=new ArrayList<>(Arrays.asList(SPAWNS));
        Collections.shuffle(order,ThreadLocalRandom.current());
        Location best=null;
        double bestGap=-1;
        for (int[] s:order) {
            Location at=new Location(world,s[0]+.5,78,s[1]+.5,s[0]<0?-90f:90f,0f);
            double gap=fighters.values().stream().filter(o->o!=f)
                    .mapToDouble(o->o.shooter.player().getLocation().distanceSquared(at))
                    .min().orElse(Double.MAX_VALUE);
            if (gap>bestGap) { best=at; bestGap=gap; }
        }
        f.hp=MAX_HP;
        f.protectedUntil=org.bukkit.Bukkit.getCurrentTick()+PROTECT_TICKS;
        f.shooter.reset(false);
        p.teleport(best);
    }

    private void broadcast(Component message) {
        for (Fighter f:fighters.values()) f.shooter.player().sendMessage(message);
    }
}
