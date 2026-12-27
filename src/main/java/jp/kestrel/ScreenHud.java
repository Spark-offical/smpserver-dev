package jp.kestrel;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Client-only display passengers. CENTER applies camera rotation to the whole local transform. */
final class ScreenHud {
    private static final float DEPTH=.76f;
    private final CraftPlayer owner;
    private final float side, unit, depth, top;
    private final boolean centered;
    private final List<Part> parts=new ArrayList<>();
    private float lastPitch=Float.NaN, lastHeight;
    private boolean visible;
    private boolean fixed;

    private record Part(Display display, Entity entity, Transformation local) {}

    ScreenHud(Player owner, boolean left, int fov) {
        this(owner,left?-234:234,146,DEPTH,fov);
    }

    static ScreenHud workbench(Player owner,int fov) {
        return new ScreenHud(owner,0,0,.48f,fov);
    }

    private ScreenHud(Player owner,float side,float top,float depth,int fov) {
        this.owner=(CraftPlayer)owner;
        this.side=side;
        this.top=top;
        this.depth=depth;
        centered=side==0;
        // 1080 virtual pixels high, deck 160 x 68 units, 2.25 px/unit.
        unit=(float)(depth*Math.tan(Math.toRadians(fov*.5))/240);
    }

    void add(Display display) {
        display.setBillboard(Display.Billboard.CENTER);
        parts.add(new Part(display,((CraftEntity)display).getHandle(),display.getTransformation()));
    }

    void overlay(Display display) {
        fixed=true;
        add(display);
    }

    void resize(Display display, Transformation local) {
        for (int i=0;i<parts.size();i++) {
            Part p=parts.get(i);
            if (p.display!=display) continue;
            parts.set(i,new Part(display,p.entity,local));
            position(parts.get(i));
            return;
        }
    }

    private void position(Part part) {
        if (Float.isNaN(lastPitch)) return;
        // The passenger attaches at the top of the player. Express the vertical
        // correction back to eye height in the camera's coordinate system.
        double angle=Math.toRadians(lastPitch);
        Vector3f offset=new Vector3f(part.local.getTranslation()).add(side,top,0).mul(unit);
        if (!centered) offset.z*=.18f;
        offset.y-=lastHeight*(float)Math.cos(angle);
        offset.z-=depth+lastHeight*(float)Math.sin(angle);
        Vector3f scale=new Vector3f(part.local.getScale()).mul(unit);
        if (!centered && part.display instanceof org.bukkit.entity.BlockDisplay) scale.z*=.18f;
        part.display.setTransformation(new Transformation(offset,part.local.getLeftRotation(),scale,part.local.getRightRotation()));
    }

    void tick() {
        float pitch=owner.getPitch();
        float height=(float)(owner.getHeight()-owner.getEyeHeight());
        // The client already handles walking, yaw and pitch. Only refresh the
        // small head-to-eye offset if the elevation changed appreciably.
        if (!fixed && (!visible || Math.abs(pitch-lastPitch)>.7f || height!=lastHeight)) {
            lastPitch=pitch;
            lastHeight=height;
            for (Part part:parts) position(part);
        }
        List<Packet<? super ClientGamePacketListener>> packets=new ArrayList<>();
        var at=owner.getEyeLocation();
        for (Part p:parts) {
            Entity e=p.entity;
            if (!visible) packets.add(new ClientboundAddEntityPacket(e.getId(),e.getUUID(),
                    at.getX(),at.getY(),at.getZ(),0,0,e.getType(),0,Vec3.ZERO,0));
            var data=e.getEntityData();
            var changes=data.packDirty();
            if (!visible) changes=data.getNonDefaultValues();
            if (changes!=null && !changes.isEmpty())
                packets.add(new ClientboundSetEntityDataPacket(e.getId(),changes));
        }
        if (!visible) packets.add(passengers());
        if (!packets.isEmpty()) owner.getHandle().connection.send(new ClientboundBundlePacket(packets));
        visible=true;
    }

    // Never actually mount anything on the server, or advertise the UI to other clients.
    private ClientboundSetPassengersPacket passengers() {
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            var player=owner.getHandle();
            buf.writeVarInt(player.getId());
            buf.writeVarInt(player.getPassengers().size()+parts.size());
            for (Entity e:player.getPassengers()) buf.writeVarInt(e.getId());
            for (Part p:parts) buf.writeVarInt(p.entity.getId());
            return ClientboundSetPassengersPacket.STREAM_CODEC.decode(buf);
        } finally {
            buf.release();
        }
    }

    void hide() {
        if (visible && owner.isOnline()) owner.getHandle().connection.send(
                new ClientboundRemoveEntitiesPacket(parts.stream().mapToInt(p->p.entity.getId()).toArray()));
        visible=false;
    }

    void clear() {
        hide();
        parts.clear();
    }
}
