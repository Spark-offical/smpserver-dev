package jp.kestrel;

import java.util.Set;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.craftbukkit.entity.CraftPlayer;

/** Keep the standing player and the phone lens together without a passenger seat. */
final class PhoneView {
    private static final Set<Relative> KEEP_LOOK=Set.of(Relative.X_ROT,Relative.Y_ROT);
    private final CraftPlayer owner;
    private double vertical;

    PhoneView(CraftPlayer owner) {
        this.owner=owner;
        vertical=owner.getVelocity().getY();
    }

    Location eye(PhoneLook.Facing facing) {
        var at=owner.getEyeLocation();
        at.setYaw(facing.yaw());
        at.setPitch(facing.pitch());
        return at;
    }

    Location lens(PhoneLook.Facing facing) {
        var at=eye(facing);
        // Clear the local player's head, but don't put the lens through a wall.
        var forward=at.getDirection();
        var wall=at.getWorld().rayTraceBlocks(at,forward,.44,org.bukkit.FluidCollisionMode.NEVER,true);
        double distance=wall==null?.43:Math.max(0,wall.getHitPosition().distance(at.toVector())-.06);
        return at.add(forward.multiply(distance));
    }

    void tick(PhoneLook.Facing facing) {
        var p=owner.getHandle();
        p.setYRot(facing.yaw());
        p.setYHeadRot(facing.yaw());
        p.setXRot(facing.pitch());

        // While the camera belongs to a display vanilla still sends key changes,
        // but no longer runs the normal walk input or sends walking positions.
        var keys=owner.getCurrentInput();
        int forward=(keys.isForward()?1:0)-(keys.isBackward()?1:0);
        int right=(keys.isRight()?1:0)-(keys.isLeft()?1:0);
        if (forward==0 && right==0 && !keys.isJump() && p.onGround() && vertical==0) return;
        double radians=Math.toRadians(facing.yaw());
        double speed=owner.getWalkSpeed()*(keys.isSprint()?1.3:1)/Math.max(1,Math.hypot(forward,right));
        double x=(-Math.sin(radians)*forward-Math.cos(radians)*right)*speed;
        double z=(Math.cos(radians)*forward-Math.sin(radians)*right)*speed;
        if (keys.isJump() && p.onGround()) vertical=.42;
        else vertical=(vertical-.08)*.98;

        var before=p.position();
        p.move(MoverType.PLAYER,new Vec3(x,vertical,z));
        if (p.verticalCollision) vertical=0;
        if (before.distanceToSqr(p.position())<1e-10) return;
        // Use the server's collision result and normal teleport acknowledgement.
        // The hidden player's raw angles must not be reset by walking.
        p.connection.internalTeleport(new PositionMoveRotation(p.position(),Vec3.ZERO,0,0),KEEP_LOOK);
        p.connection.resetPosition();
    }
}
