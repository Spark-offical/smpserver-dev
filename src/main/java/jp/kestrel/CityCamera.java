package jp.kestrel;

import java.util.concurrent.CompletableFuture;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.type.Slab;
import org.bukkit.entity.Player;

/** Collect the visible district on the main thread, then trace the immutable scene on a worker. */
final class CityCamera {
    private final World world;
    private final PhotoScene scene;
    private int cursor;
    private CompletableFuture<byte[]> render;

    CityCamera(Player owner,Location eye) {
        world=eye.getWorld();
        scene=new PhotoScene(eye.getX(),eye.getY(),eye.getZ(),eye.getYaw(),eye.getPitch());
        for (var sign:world.getNearbyEntitiesByType(org.bukkit.entity.TextDisplay.class,eye,64)) {
            if (!sign.getScoreboardTags().contains(Range.SIGN) || !owner.canSee(sign)) continue;
            var pos=sign.getLocation();
            String text=net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                    .serialize(sign.text());
            scene.sign(pos.getX(),pos.getY(),pos.getZ(),sign.getTransformation().getScale().y,text);
        }
        for (Player p:world.getPlayers()) {
            if (p==owner || !owner.canSee(p) || p.isInvisible() || p.getHeight()<1.1 ||
                    p.getLocation().distanceSquared(eye)>64*64 || p.getBoundingBox().expand(.1).contains(eye.toVector())) continue;
            var pos=p.getLocation();
            scene.person(pos.getX(),pos.getY(),pos.getZ(),pos.getYaw(),p.getHeight(),p.getUniqueId().hashCode());
        }
    }

    byte[] advance() {
        if (render!=null) return render.getNow(null);
        long start=System.nanoTime();
        while (cursor<scene.blocks.length) {
            int i=cursor++;
            int x=scene.minX+i%PhotoScene.W;
            int y=PhotoScene.Y+i/PhotoScene.W%PhotoScene.H;
            int z=scene.minZ+i/(PhotoScene.W*PhotoScene.H);
            // Don't cause terrain generation for a photograph.
            if (world.isChunkLoaded(x>>4,z>>4)) {
                var block=world.getBlockAt(x,y,z);
                var type=block.getType();
                if (type.isAir() || type==Material.LIGHT) {
                    scene.light[i]=block.getLightLevel();
                } else {
                    var data=block.getBlockData();
                    int shape=0;
                    if (data instanceof Slab slab) shape=switch(slab.getType()) {
                        case TOP -> 1; case BOTTOM -> 2; default -> 0;
                    };
                    scene.blocks[i]=PhotoScene.surface(type.name(),shape,data.getMapColor().asRGB());
                }
            }
            if ((cursor&127)==0 && System.nanoTime()-start>1_600_000) return null;
        }
        var captured=scene;
        render=CompletableFuture.supplyAsync(captured::render);
        return null;
    }
}
