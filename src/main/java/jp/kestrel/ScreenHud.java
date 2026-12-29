package jp.kestrel;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Client-only display passengers. CENTER applies camera rotation to the whole local transform. */
final class ScreenHud {
    private static final float DEPTH=.76f;
    private final CraftPlayer owner;
    private final float side, unit, depth, top;
    private final boolean workbench,handheld;
    private final Entity camera,seat;
    private final Location opening;
    private final Location view;
    private final List<Part> parts=new ArrayList<>();
    private float lastPitch=Float.NaN, lastHeight;
    private boolean visible;
    private boolean fixed;
    private PanelInput input;
    final PhoneLook phoneLook;
    private float slide;
    boolean smoothPointer;

    private record Part(Display display, Entity entity, Transformation local) {}

    ScreenHud(Player owner, boolean left, int fov) {
        this(owner,left?-234:234,146,DEPTH,fov,false);
    }

    static ScreenHud workbench(Player owner,int fov) {
        return new ScreenHud(owner,0,0,.48f,fov,false);
    }

    static ScreenHud phone(Player owner,int fov) {
        // Only the display entities ride the player. Keep the local camera and HUD.
        return new ScreenHud(owner,0,0,.48f,fov,true);
    }

    private ScreenHud(Player owner,float side,float top,float depth,int fov,boolean handheld) {
        this.handheld=handheld;
        phoneLook=handheld?new PhoneLook(owner.getYaw(),owner.getPitch()):null;
        this.owner=(CraftPlayer)owner;
        this.side=side;
        this.top=top;
        this.depth=depth;
        workbench=side==0 && !handheld;
        if (workbench) {
            opening=owner.getLocation();
            // Empty displays have zero height. One is the fixed lens and UI anchor.
            // The other keeps the vanilla passenger look stream active while spectating.
            view=owner.getEyeLocation();
            if (owner.isOnGround() && opening.clone().add(0,1.62,0).getBlock().isPassable())
                view.setY(opening.getY()+1.62);
            var forward=view.getDirection().multiply(.43);
            if (view.clone().add(forward).getBlock().isPassable()) view.add(forward);
            camera=emptyDisplay(view);
            seat=emptyDisplay(opening);
        } else {
            opening=view=null;
            camera=seat=null;
        }
        // 1080 virtual pixels high, deck 160 x 68 units, 2.25 px/unit.
        unit=(float)(depth*Math.tan(Math.toRadians(fov*.5))/240);
    }

    private static Entity emptyDisplay(Location location) {
        return ((CraftEntity)location.getWorld().createEntity(location,ItemDisplay.class)).getHandle();
    }

    // Place the pointer closer than the 3D model. Scale its XY coordinates and size
    // by the same ratio as its depth so its tip stays on the hit-tested panel pixel.
    void pointer(ItemDisplay arrow,float x,float y) {
        // Let the client draw intermediate frames across one server tick, without
        // accumulating latency or filtering clicks and scroll snaps on the server.
        arrow.setInterpolationDuration(smoothPointer && visible?1:0);
        arrow.setInterpolationDelay(0);
        if (handheld) {
            // Keep the arrow next to the glass. position() projects every phone
            // layer, including its (1,1) hotspot, onto the same design grid.
            resize(arrow,ScreenPanel.frame(x+6-272,144-y-8,4,14,18,1));
            return;
        }
        float ratio=.48f;
        resize(arrow,new Transformation(new Vector3f((x+6-272)*ratio,(144-y-8)*ratio,depth*(1-ratio)/unit),
                new Quaternionf(),new Vector3f(14*ratio,18*ratio,1),new Quaternionf()));
    }

    void levelPitch() {
        owner.getHandle().connection.send(new ClientboundPlayerRotationPacket(0,true,0,false));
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

    void slideFromBottom(float remaining) {
        slide=remaining;
        for (Part part:parts) position(part);
    }

    private void position(Part part) {
        if (Float.isNaN(lastPitch)) return;
        // The passenger attaches at the top of the player. Express the vertical
        // correction back to eye height in the camera's coordinate system.
        double angle=Math.toRadians(lastPitch);
        Vector3f offset=new Vector3f(part.local.getTranslation()).add(side,top-slide,0).mul(unit);
        if (!workbench && !handheld) offset.z*=.18f;
        offset.z-=depth;
        Vector3f scale=new Vector3f(part.local.getScale()).mul(unit);
        if (!workbench && part.display instanceof org.bukkit.entity.BlockDisplay) scale.z*=.18f;
        if (handheld) {
            // Moving a layer toward the lens magnifies its size AND its offset
            // from the screen center. Compensate for both, including the focus ring.
            float ratio=-offset.z/depth;
            offset.x*=ratio;
            offset.y*=ratio;
            scale.mul(ratio,ratio,1);
        }
        // Correct the player mount point after projection, equally for every layer.
        offset.y-=lastHeight*(float)Math.cos(angle);
        offset.z-=lastHeight*(float)Math.sin(angle);
        part.display.setTransformation(new Transformation(offset,part.local.getLeftRotation(),scale,part.local.getRightRotation()));
    }

    void tick() {
        float pitch=workbench?0:owner.getPitch();
        float height=workbench?0:(float)(owner.getHeight()-owner.getEyeHeight());
        // The client already handles walking, yaw and pitch. Only refresh the
        // small head-to-eye offset if the elevation changed appreciably.
        if (!fixed && (!visible || Math.abs(pitch-lastPitch)>.7f || height!=lastHeight)) {
            lastPitch=pitch;
            lastHeight=height;
            for (Part part:parts) position(part);
        }
        List<Packet<? super ClientGamePacketListener>> packets=new ArrayList<>();
        var at=workbench?view:owner.getEyeLocation();
        if (workbench && !visible) {
            var player=owner.getHandle();
            var offset=player.getVehicleAttachmentPoint(seat);
            var base=opening.clone().add(offset.x,offset.y,offset.z);
            packets.add(spawn(seat,base));
            packets.add(spawn(camera,view));
            packets.add(passengers(seat.getId(),new int[]{player.getId()}));
        }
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
        if (!visible) {
            var anchor=workbench?camera:owner.getHandle();
            int[] ids=java.util.stream.IntStream.concat(anchor.getPassengers().stream().mapToInt(Entity::getId),
                    parts.stream().mapToInt(p->p.entity.getId())).toArray();
            packets.add(passengers(anchor.getId(),ids));
            if (workbench || handheld)
                input=new PanelInput(owner.getHandle().connection.connection.channel.pipeline(),owner.getEntityId(),phoneLook);
            if (workbench) {
                packets.add(new ClientboundSetCameraPacket(camera));
                if (Math.abs(opening.getPitch())>40)
                    packets.add(new ClientboundPlayerRotationPacket(0,true,0,false));
            }
        }
        if (!packets.isEmpty()) owner.getHandle().connection.send(new ClientboundBundlePacket(packets));
        visible=true;
    }

    // Never actually mount anything on the server, or advertise the UI to other clients.
    private static ClientboundAddEntityPacket spawn(Entity e,Location at) {
        return new ClientboundAddEntityPacket(e.getId(),e.getUUID(),at.getX(),at.getY(),at.getZ(),
                at.getPitch(),at.getYaw(),e.getType(),0,Vec3.ZERO,at.getYaw());
    }

    private static ClientboundSetPassengersPacket passengers(int vehicle,int[] riders) {
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeVarInt(vehicle);
            buf.writeVarIntArray(riders);
            return ClientboundSetPassengersPacket.STREAM_CODEC.decode(buf);
        } finally {
            buf.release();
        }
    }

    PanelInput.Button pollClick() { return input==null?null:input.poll(); }

    void hide() {
        if (input!=null) {
            input.close();
            input=null;
        }
        if (visible && owner.isOnline()) {
            var player=owner.getHandle();
            var remove=new ClientboundRemoveEntitiesPacket(parts.stream().mapToInt(p->p.entity.getId()).toArray());
            if (workbench) {
                // Restore the camera before destroying its target. No server-side seat or gamemode change.
                player.connection.send(new ClientboundBundlePacket(List.of(
                        new ClientboundSetCameraPacket(player),passengers(seat.getId(),new int[0]),
                        remove,new ClientboundRemoveEntitiesPacket(camera.getId(),seat.getId()),
                        new ClientboundPlayerRotationPacket(opening.getYaw(),false,opening.getPitch(),false))));
            } else player.connection.send(remove);
        }
        visible=false;
    }

    void clear() {
        hide();
        parts.clear();
    }
}
