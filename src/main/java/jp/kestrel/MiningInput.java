package jp.kestrel;

import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Light;
import org.bukkit.entity.Player;

/**
 * A light block is invisible, passable and unbreakable. Its selection box exists
 * only while holding a light item. Keep a small volume over the firing line so
 * a mouse hold over distant targets becomes a vanilla start/abort dig pair.
 * The server needs the matching state to validate the adventure-mode predicate.
 */
final class MiningInput {
    // All accesses are on the server thread. Overlapping players share sensors
    // until the last user moves away, reloads or leaves.
    private static final Map<Block,Integer> USERS=new HashMap<>();
    private final Player owner;
    private final Light sensor=(Light)Material.LIGHT.createBlockData();
    private final Set<Block> placed=new HashSet<>();
    private Block center, target;
    private int until;

    MiningInput(Player owner) {
        this.owner=owner;
        sensor.setLevel(0);
    }

    void track() {
        Block eye=owner.getEyeLocation().getBlock();
        if (eye.equals(center)) return;
        center=eye;
        Set<Block> next=new HashSet<>();
        for (int dx=-1; dx<=1; dx++) for (int dz=-1; dz<=1; dz++) {
            Block block=eye.getRelative(dx,0,dz);
            if (!placed.contains(block)) {
                if (block.getType()==Material.AIR) block.setBlockData(sensor,false);
                // Reclaim our zero-level sensor if the range stopped before player quit.
                // Ordinary light sources and waterlogged blocks stay untouched.
                else if (!USERS.containsKey(block) && !(block.getType()==Material.LIGHT
                        && Range.contains(block.getLocation()) && block.getBlockData().equals(sensor))) continue;
                USERS.merge(block,1,Integer::sum);
            }
            next.add(block);
        }
        placed.removeAll(next);
        for (Block old:placed) restore(old);
        placed.clear();
        placed.addAll(next);
        if (!placed.contains(target)) target=null;
    }

    private void restore(Block b) {
        if (USERS.computeIfPresent(b,(key,count)->count>1 ? count-1 : null)!=null) return;
        if (b.getBlockData().equals(sensor)) b.setType(Material.AIR,false);
    }

    boolean start(Block b,int tick,int maxTicks) {
        if (!placed.contains(b)) return false;
        target=b;
        // A held trigger cannot outlast a magazine even if an abort never arrives.
        until=tick+maxTicks;
        return true;
    }

    boolean pressed(int tick) { return target!=null && tick<until; }
    void abort(Block b) { if (b.equals(target)) target=null; }

    void clear() {
        target=center=null;
        for (Block b:placed) restore(b);
        placed.clear();
    }
}
