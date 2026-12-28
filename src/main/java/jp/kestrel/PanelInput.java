package jp.kestrel;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.network.protocol.game.*;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.world.InteractionHand;
import java.util.List;

/** A detached camera can pick its own player. Paper rejects that hit before Bukkit events. */
final class PanelInput extends ChannelInboundHandlerAdapter {
    enum Button { LEFT, RIGHT }
    private static final String NAME="kestrel_panel";
    private final int self;
    private volatile PhoneLook look;
    private final ChannelPipeline pipeline;
    private final AtomicReference<Button> pending=new AtomicReference<>();

    PanelInput(ChannelPipeline pipeline,int self,PhoneLook look) {
        this.look=look;
        this.pipeline=pipeline;
        this.self=self;
        // Serialize installation and removal on the connection's own event loop.
        pipeline.channel().eventLoop().execute(()->{
            if (!pipeline.channel().isActive()) return;
            if (pipeline.get(NAME)==null) pipeline.addBefore("packet_handler",NAME,this);
            else pipeline.replace(NAME,NAME,this);
        });
    }

    @Override public void channelRead(ChannelHandlerContext ctx,Object msg) {
        if (msg instanceof ServerboundInteractPacket hit && hit.getEntityId()==self) {
            pending.set(hit.isAttack()?Button.LEFT:Button.RIGHT);
            return;
        }
        PhoneLook phone=look;
        if (phone!=null) {
            if (msg instanceof ServerboundPongPacket pong && phone.acknowledge(pong.getId())) return;
            if (msg instanceof ServerboundUseItemPacket use && use.getHand()==InteractionHand.MAIN_HAND)
                phone.press(System.nanoTime());
            if (msg instanceof ServerboundPlayerActionPacket action &&
                    action.getAction()==ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM)
                phone.release(System.nanoTime());
            if (msg instanceof ServerboundMovePlayerPacket move && move.hasRotation()
                    && Float.isFinite(move.yRot) && Float.isFinite(move.xRot)) {
                var r=phone.rotate(move.yRot,move.xRot,System.nanoTime());
                if (r!=null) {
                    // Preserve movement, ground state and collision. Only pin the look axes.
                    msg=move.hasPosition()?new ServerboundMovePlayerPacket.PosRot(move.x,move.y,move.z,
                            r.yaw(),r.pitch(),move.isOnGround(),move.horizontalCollision()):
                            new ServerboundMovePlayerPacket.Rot(r.yaw(),r.pitch(),move.isOnGround(),move.horizontalCollision());
                    if (r.correction()!=0) ctx.writeAndFlush(new ClientboundBundlePacket(List.of(
                            new ClientboundPingPacket(r.correction()),
                            new ClientboundPlayerRotationPacket(r.yaw(),false,r.pitch(),false))));
                }
            }
        }
        ctx.fireChannelRead(msg);
    }

    Button poll() { return pending.getAndSet(null); }

    void close() {
        look=null;
        // The screen stops polling immediately. Absorb clicks already in flight
        // while the client restores its camera, without removing a newer screen.
        pipeline.channel().eventLoop().schedule(()->{
            if (pipeline.get(NAME)==this) pipeline.remove(this);
        },500,TimeUnit.MILLISECONDS);
    }
}
