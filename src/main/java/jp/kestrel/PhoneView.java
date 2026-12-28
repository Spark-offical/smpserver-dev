package jp.kestrel;

import org.bukkit.Location;
import org.bukkit.craftbukkit.entity.CraftPlayer;

/** Place the screen anchor just far enough to clear the player's head. */
final class PhoneView {
    private final CraftPlayer owner;

    PhoneView(CraftPlayer owner) {
        this.owner=owner;
    }

    Location lens(PhoneLook.Facing facing) {
        var at=owner.getEyeLocation();
        at.setYaw(facing.yaw());
        at.setPitch(facing.pitch());
        // Clear the local player's head, but don't put the lens through a wall.
        var forward=at.getDirection();
        var wall=at.getWorld().rayTraceBlocks(at,forward,.44,org.bukkit.FluidCollisionMode.NEVER,true);
        double distance=wall==null?.43:Math.max(0,wall.getHitPosition().distance(at.toVector())-.06);
        return at.add(forward.multiply(distance));
    }
}
