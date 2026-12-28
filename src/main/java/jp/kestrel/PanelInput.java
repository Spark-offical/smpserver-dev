package jp.kestrel;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;

/** A detached camera can pick its own player. Paper rejects that hit before Bukkit events. */
final class PanelInput extends ChannelInboundHandlerAdapter {
    enum Button { LEFT, RIGHT }
    private static final String NAME="kestrel_panel";
    private final int self;
    private final ChannelPipeline pipeline;
    private final AtomicReference<Button> pending=new AtomicReference<>();

    PanelInput(ChannelPipeline pipeline,int self) {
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
        ctx.fireChannelRead(msg);
    }

    Button poll() { return pending.getAndSet(null); }

    void close() {
        // The screen stops polling immediately. Absorb clicks already in flight
        // while the client restores its camera, without removing a newer screen.
        pipeline.channel().eventLoop().schedule(()->{
            if (pipeline.get(NAME)==this) pipeline.remove(this);
        },500,TimeUnit.MILLISECONDS);
    }
}
