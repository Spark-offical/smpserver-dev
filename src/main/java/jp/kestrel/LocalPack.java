package jp.kestrel;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.codec.http.*;
import io.papermc.paper.network.ChannelInitializeListenerHolder;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** One immutable ZIP on the same TCP endpoint the player used to join. */
final class LocalPack implements AutoCloseable {
    static final UUID PACK_ID = UUID.fromString("ef4207d9-9d67-4d79-98f7-66422edaf232");
    private static final Key HOOK = Key.key("kestrel","pack");
    private final byte[] zip;
    private final String hash, path;
    private final JavaPlugin plugin;

    LocalPack(JavaPlugin plugin) throws IOException {
        this.plugin = plugin;
        try (var stream = plugin.getResource("Kestrel-Pack.zip")) {
            if (stream == null) throw new IOException("Missing Kestrel-Pack.zip in plugin jar");
            zip = stream.readAllBytes();
        }
        try {
            hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(zip));
        } catch (NoSuchAlgorithmException ex) {
            throw new IOException("Minecraft requires a SHA-1 pack hash", ex);
        }
        path = "/kestrel-" + hash + ".zip";
        ChannelInitializeListenerHolder.addListener(HOOK, channel -> {
            var pipeline = channel.pipeline();
            if (pipeline.get("timeout") != null)
                pipeline.addAfter("timeout", "kestrel_route", new Route());
            else pipeline.addFirst("kestrel_route", new Route());
        });
        plugin.getLogger().info("Kestrel pack: http://127.0.0.1:" + plugin.getServer().getPort() + path);
    }

    // Removing the decoder forwards all bytes, including fragmented game handshakes.
    private final class Route extends ByteToMessageDecoder {
        @Override protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
            int start = in.readerIndex();
            int first = in.getUnsignedByte(start);
            if (first == 'G' || first == 'H') {
                String prefix = first == 'G' ? "GET " : "HEAD ";
                for (int i=1; i<prefix.length(); i++) {
                    if (i >= in.readableBytes()) return;
                    if (in.getByte(start+i) != prefix.charAt(i)) {
                        ctx.pipeline().remove(this);
                        return;
                    }
                }
                ctx.pipeline().addAfter(ctx.name(), "kestrel_http", new HttpServerCodec(1024,8192,8192));
                ctx.pipeline().addAfter("kestrel_http", "kestrel_zip", new Download());
            }
            ctx.pipeline().remove(this);
        }
    }

    private final class Download extends SimpleChannelInboundHandler<HttpObject> {
        private boolean responded;
        @Override protected void channelRead0(ChannelHandlerContext ctx, HttpObject msg) {
            if (responded || !(msg instanceof HttpRequest req)) return;
            responded = true;
            boolean get = HttpMethod.GET.equals(req.method());
            boolean ok = req.decoderResult().isSuccess() && path.equals(req.uri())
                    && (get || HttpMethod.HEAD.equals(req.method()));
            var response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1,
                    ok ? HttpResponseStatus.OK : HttpResponseStatus.NOT_FOUND,
                    ok && get ? Unpooled.wrappedBuffer(zip) : Unpooled.EMPTY_BUFFER);
            response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
            if (ok) response.headers().set(HttpHeaderNames.CONTENT_TYPE, "application/zip");
            HttpUtil.setContentLength(response, ok ? zip.length : 0);
            ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
        }
    }

    void send(Player player) {
        // The TCP peer is loopback through SSN. Only echo a player's own endpoint
        // back to them. Never resolve it here or reuse it for another player.
        var host = player.getConnection().getVirtualHost();
        try {
            if (host == null || host.getPort() == 0) throw new URISyntaxException("", "missing endpoint");
            URI url = new URI("http", null, host.getHostString(), host.getPort(), path, null, null);
            if (url.getRawUserInfo()!=null || !path.equals(url.getRawPath()) || url.getPort()!=host.getPort())
                throw new URISyntaxException("", "invalid host");
            player.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                    .packs(ResourcePackInfo.resourcePackInfo(PACK_ID, url, hash))
                    .replace(false).required(false)
                    .prompt(Component.text("REDLINE RUN  /  スマホ、"+Weapon.ALL.length+"丁の3Dモデル、武器選択UIと専用サウンドを読み込みますか？")).build());
        } catch (URISyntaxException ex) {
            plugin.getLogger().warning("Invalid pack endpoint for " + player.getName());
            player.sendMessage("配布先を取得できません。サーバーアドレスとポートを指定して入り直してください。");
        }
    }

    @Override public void close() {
        ChannelInitializeListenerHolder.removeListener(HOOK);
    }
}
