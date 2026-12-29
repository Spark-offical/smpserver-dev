package jp.kestrel;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import io.papermc.paper.event.player.AsyncChatEvent;

/** Discord channel chat bridge. The bot token posts Minecraft chat to Discord;
 *  a localhost-only endpoint receives Discord messages from discord_bridge.py. */
final class DiscordRelay implements Listener {
    private static final int MAX_DISCORD=2000, MAX_NAME=64, MAX_TEXT=200;
    private final JavaPlugin plugin;
    private final Gson gson=new Gson();
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final BlockingQueue<String> outbox=new LinkedBlockingQueue<>();
    private HttpServer server;
    private Thread sender;
    private String token="",channel="";

    DiscordRelay(JavaPlugin plugin) { this.plugin=plugin; }

    void start() {
        token=plugin.getConfig().getString("discord-bot-token","");
        channel=plugin.getConfig().getString("discord-channel-id","");
        int port=plugin.getConfig().getInt("discord-bridge-port",25620);
        if (token.isBlank() || channel.isBlank()) return;
        try {
            server=HttpServer.create(new InetSocketAddress("127.0.0.1",port),0);
            server.createContext("/chat",exchange->{
                try {
                    if (!"POST".equals(exchange.getRequestMethod())) {
                        exchange.sendResponseHeaders(405,-1);
                        return;
                    }
                    var body=new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
                    var json=gson.fromJson(body,JsonObject.class);
                    String name=json.has("name")?json.get("name").getAsString():"";
                    String text=json.has("text")?json.get("text").getAsString():"";
                    if (name.length()>MAX_NAME) name=name.substring(0,MAX_NAME);
                    if (text.length()>MAX_TEXT) text=text.substring(0,MAX_TEXT);
                    if (!name.isBlank() && !text.isBlank()) {
                        String line="[Discord] "+name+": "+text;
                        Bukkit.getScheduler().runTask(plugin,()->Bukkit.broadcast(
                                Component.text(line,NamedTextColor.WHITE),null));
                    }
                    exchange.sendResponseHeaders(204,-1);
                } catch (Exception e) {
                    plugin.getLogger().log(Level.WARNING,"Discord bridge request failed",e);
                    exchange.sendResponseHeaders(500,-1);
                } finally {
                    exchange.close();
                }
            });
            server.setExecutor(Executors.newCachedThreadPool());
            server.start();
            sender=new Thread(this::pump,"discord-relay");
            sender.setDaemon(true);
            sender.start();
            plugin.getLogger().info("Discord chat bridge ready on 127.0.0.1:"+port+" / channel "+channel);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING,"Discord bridge port "+port+" unavailable",e);
        }
    }

    void close() {
        if (server!=null) server.stop(0);
        if (sender!=null) sender.interrupt();
    }

    private void pump() {
        while (!Thread.currentThread().isInterrupted()) {
            String content;
            try { content=outbox.take(); }
            catch (InterruptedException e) { return; }
            try {
                var json=new JsonObject();
                json.addProperty("content",content);
                var request=HttpRequest.newBuilder(
                        URI.create("https://discord.com/api/v10/channels/"+channel+"/messages"))
                        .timeout(Duration.ofSeconds(10))
                        .header("Authorization","Bot "+token)
                        .header("User-Agent","DiscordBot (Kestrel,1.0)")
                        .header("Content-Type","application/json; charset=utf-8")
                        .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(json),StandardCharsets.UTF_8))
                        .build();
                var response=http.send(request,HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode()==429) {
                    // Stay under the channel limit instead of dropping chat.
                    Thread.sleep(1200);
                    outbox.offer(content);
                } else if (response.statusCode()>=400) {
                    plugin.getLogger().warning("Discord post failed: HTTP "+response.statusCode()+" "+response.body());
                }
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING,"Discord post failed",e);
            }
        }
    }

    @EventHandler
    public void chat(AsyncChatEvent e) {
        String text=PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        if (text.isEmpty()) return;
        String line=e.getPlayer().getName()+": "+text;
        if (line.length()>MAX_DISCORD) line=line.substring(0,MAX_DISCORD-1)+"…";
        outbox.offer(line);
    }
}
