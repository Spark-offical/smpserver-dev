package jp.kestrel;

import com.mojang.datafixers.util.Pair;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.util.ArrayList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

/** A charged crossbow selects the vanilla two-handed pose on observing clients only. */
final class ObserverGrip extends ChannelDuplexHandler {
    private static final String NAME="kestrel_observer";
    private static final java.util.Map<Identifier,Identifier> HELD=new java.util.HashMap<>();
    static {
        for (Weapon w:Weapon.ALL) HELD.put(Identifier.parse(w.model.asString()),Identifier.parse(w.model.asString()+"_held"));
    }
    private final int self;

    private ObserverGrip(int self) { this.self=self; }

    static void install(Player player) {
        var pipeline=((CraftPlayer)player).getHandle().connection.connection.channel.pipeline();
        if (pipeline.get(NAME)==null)
            pipeline.addAfter("encoder",NAME,new ObserverGrip(player.getEntityId()));
    }

    static void remove(Player player) {
        var pipeline=((CraftPlayer)player).getHandle().connection.connection.channel.pipeline();
        if (pipeline.get(NAME)!=null) pipeline.remove(NAME);
    }

    @Override public void write(ChannelHandlerContext ctx,Object msg,ChannelPromise promise) throws Exception {
        if (msg instanceof ClientboundSetEquipmentPacket equipment && equipment.getEntity()!=self) {
            var slots=equipment.getSlots();
            for (int i=0;i<slots.size();i++) {
                var slot=slots.get(i);
                var gun=slot.getSecond();
                if (slot.getFirst()!=EquipmentSlot.MAINHAND || !gun.is(Items.LIGHT)) continue;
                Identifier model=HELD.get(gun.get(DataComponents.ITEM_MODEL));
                if (model==null) continue;
                var data=gun.get(DataComponents.CUSTOM_MODEL_DATA);
                boolean phone=data!=null && !data.floats().isEmpty() && data.floats().getFirst()==Kit.PHONE;
                var visual=new ItemStack(phone?Items.PAPER:Items.CROSSBOW);
                visual.set(DataComponents.ITEM_MODEL,phone?Identifier.parse("kestrel:phone_hand"):model);
                if (!phone) {
                    visual.set(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.of(new ItemStack(Items.ARROW)));
                    visual.set(DataComponents.CUSTOM_MODEL_DATA,data);
                }
                var copy=new ArrayList<>(slots);
                copy.set(i,Pair.of(EquipmentSlot.MAINHAND,visual));
                msg=new ClientboundSetEquipmentPacket(equipment.getEntity(),copy);
                break;
            }
        }
        ctx.write(msg,promise);
    }
}
