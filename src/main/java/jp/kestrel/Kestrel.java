package jp.kestrel;

import java.io.IOException;
import java.util.*;
import java.util.logging.Level;
import io.papermc.paper.event.player.PlayerArmSwingEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;

public final class Kestrel extends JavaPlugin implements Listener {
    final Map<UUID,Shooter> users = new HashMap<>();
    private World world;
    private ItemDisplay showcase;
    private LocalPack pack;
    BattleRoyale battle;
    private static final List<String> COMMANDS = List.of("home","ui","inspect","stats","reset","pack");

    @Override public void onEnable() {
        // Deliberate opt-in. Accidentally dropping this demo jar into an existing world must do nothing.
        if (!Boolean.getBoolean("kestrel.range") || !"127.0.0.1".equals(getServer().getIp())) {
            getLogger().severe("Requires -Dkestrel.range=true and server-ip=127.0.0.1 in the dedicated range server.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        world = getServer().getWorlds().getFirst();
        Range.build(world);
        battle=new BattleRoyale(this,world);
        world.setSpawnLocation(Range.spawn(world));
        world.setTime(4500);
        world.setStorm(false);
        world.setThundering(false);
        world.setClearWeatherDuration(1000000);
        showcase = Kit.exhibit(new Location(world,4.76,81.63,.52));
        try {
            pack = new LocalPack(this);
        } catch (IOException ex) {
            getLogger().log(Level.WARNING,"Manual pack install needed: build/libs/Kestrel-Pack.zip", ex);
        }
        getServer().getPluginManager().registerEvents(this,this);
        for (Player p:getServer().getOnlinePlayers()) start(p);
        getServer().getScheduler().runTaskTimer(this, () -> {
            battle.tick();
            for (Shooter s : users.values()) s.tick();
            if (Bukkit.getCurrentTick() % 1000 == 0) world.setTime(4500);
        },1,1);
        getLogger().info("KESTREL / RANGE 01 ready");
    }

    @Override public void onDisable() {
        if (battle!=null) battle.close();
        for (Player p:getServer().getOnlinePlayers()) ObserverGrip.remove(p);
        for (Shooter s: users.values()) s.close();
        users.clear();
        if (showcase != null) showcase.remove();
        if (pack != null) pack.close();
    }

    private void start(Player p) {
        ObserverGrip.install(p);
        var prior = users.remove(p.getUniqueId());
        if (prior != null) prior.close();
        p.setGameMode(GameMode.ADVENTURE);
        p.setInvulnerable(true);
        p.setFoodLevel(20);
        p.teleport(Range.spawn(world));
        Shooter s = new Shooter(this,p,world);
        users.put(p.getUniqueId(),s);
        s.reset();
        getServer().getScheduler().runTaskLater(this, () -> {
            if (users.get(p.getUniqueId()) == s) {
                help(p);
                sendPack(p);
            }
        }, 12);
    }

    private void sendPack(Player p) {
        if (pack != null) pack.send(p);
        else p.sendMessage("専用リソパを手動で適用してください。build/libs/Kestrel-Pack.zip");
    }

    static void help(Player p) {
        p.sendMessage(Component.text("▰  KESTREL   /   01   ", TextColor.color(0x6ef6cf))
                .append(Component.text("試射レーン  /  "+Weapon.ALL.length+" WEAPONS",NamedTextColor.WHITE)));
        p.sendMessage("ホイールまたは1〜"+Weapon.ALL.length+"で武器変更。画面下中央の選択バーは /guns で固定、/guns auto で自動非表示。");
        p.sendMessage("左クリック  射撃・AUTOは長押しで連射    右長押し  スコープ    F  再装填    Q  銃を見る");
        p.sendMessage("Shift＋F  武器カスタム　マウスかホイールで選択、左で一覧・確定、右で戻る、Fで閉じる");
        p.sendMessage("後ろのボタンでバトロワ参加  /br join   1人は下見、2〜5人で対戦  /br leave で帰還");
        p.sendMessage("成績パネルはウィンドウに自動調整。/range ui で表示切替、/range ui left で左上、/range ui 3d で立体表示。");
    }

    @EventHandler public void preventLootMerge(org.bukkit.event.entity.ItemMergeEvent e) {
        if (e.getEntity().getScoreboardTags().contains("kestrel.br.loot") ||
                e.getTarget().getScoreboardTags().contains("kestrel.br.loot")) e.setCancelled(true);
    }
    @EventHandler public void join(PlayerJoinEvent e) { start(e.getPlayer()); }
    @EventHandler public void leave(PlayerQuitEvent e) {
        battle.leave(e.getPlayer(),true);
        var s=users.remove(e.getPlayer().getUniqueId());
        if (s!=null) s.close();
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void teleport(PlayerTeleportEvent e) {
        var shooter=users.get(e.getPlayer().getUniqueId());
        if (shooter!=null && shooter.editing()) shooter.closeBench();
    }
    @EventHandler public void loaded(PlayerResourcePackStatusEvent e) {
        if (!LocalPack.PACK_ID.equals(e.getID())) return;
        Player p = e.getPlayer();
        getLogger().info("Range pack / " + p.getName() + " / " + e.getStatus());
        Shooter shooter=users.get(p.getUniqueId());
        switch (e.getStatus()) {
            case SUCCESSFULLY_LOADED -> {
                p.sendMessage(Component.text("●  装備完了",NamedTextColor.AQUA));
                if (shooter!=null) shooter.packReady(true);
            }
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> {
                if (shooter!=null) shooter.packReady(false);
                if (e.getStatus()==PlayerResourcePackStatusEvent.Status.DECLINED)
                    p.sendMessage(Component.text("サーバーリソースパックを「有効」にして入り直してください。",NamedTextColor.GOLD));
                else p.sendMessage(Component.text("専用リソパを読み込めませんでした。/range pack で再取得できます。",NamedTextColor.GOLD));
            }
            default -> {}
        }
    }
    @EventHandler public void use(PlayerInteractEvent e) {
        if (e.getHand()!=EquipmentSlot.HAND || !Kit.isGun(e.getItem()) || !e.getAction().isRightClick()) return;
        var s=users.get(e.getPlayer().getUniqueId());
        if (s==null) return;
        e.setUseInteractedBlock(Event.Result.DENY);
        e.setUseItemInHand(Event.Result.DENY);
        if (s.editing() || !battle.press(e.getPlayer(),e.getClickedBlock())) s.scopePulse();
    }
    @EventHandler(ignoreCancelled=true) public void down(BlockDamageEvent e) {
        Shooter s=users.get(e.getPlayer().getUniqueId());
        if (s!=null && Kit.isGun(e.getItemInHand())) s.beginMining(e.getBlock());
    }
    @EventHandler public void up(BlockDamageAbortEvent e) {
        Shooter s=users.get(e.getPlayer().getUniqueId());
        if (s!=null) s.endMining(e.getBlock());
    }
    @EventHandler(ignoreCancelled=true) public void slot(PlayerItemHeldEvent e) {
        Shooter s=users.get(e.getPlayer().getUniqueId());
        if (s==null) return;
        int slot=e.getNewSlot();
        if (s.editing() || s.inventory().menu!=null) {
            e.setCancelled(true);
            if (s.editing()) s.scroll(Integer.signum(Math.floorMod(slot-e.getPreviousSlot()+4,9)-4));
            return;
        }
        if (s.kit!=null) {
            int dst=s.battleSlot(e.getPreviousSlot(),slot);
            if (dst!=slot) {
                e.setCancelled(true);
                if (dst!=e.getPreviousSlot()) {
                    s.switchSlot(s.kit.gun(dst));
                    e.getPlayer().getInventory().setHeldItemSlot(dst);
                }
            } else s.switchSlot(s.kit.gun(dst));
            return;
        }
        // Vanilla scroll wraps over nine slots. Fold the unused part back into the available roster.
        if (slot>=Weapon.ALL.length) {
            e.setCancelled(true);
            int step=Math.floorMod(slot-e.getPreviousSlot()+4,9)-4;
            int dest=Weapon.at(e.getPreviousSlot()+step).slot;
            s.switchSlot(Weapon.at(dest));
            e.getPlayer().getInventory().setHeldItemSlot(dest);
        } else s.switchSlot(Weapon.at(slot));
    }
    // Swings also cover quick taps or crossing the edge of the input volume.
    @EventHandler public void swing(PlayerArmSwingEvent e) {
        if (e.getHand()!=EquipmentSlot.HAND) return;
        Shooter s=users.get(e.getPlayer().getUniqueId());
        if (s!=null && Kit.isGun(e.getPlayer().getInventory().getItemInMainHand())) {
            e.setCancelled(true);
            s.swing();
        }
    }
    @EventHandler public void swap(PlayerSwapHandItemsEvent e) {
        Shooter s=users.get(e.getPlayer().getUniqueId());
        if (s!=null && Kit.isGun(e.getOffHandItem())) {
            e.setCancelled(true);
            if (e.getPlayer().isSneaking()) s.customize();
            else s.reload();
        }
    }
    @EventHandler public void drop(PlayerDropItemEvent e) {
        if (!Kit.isGun(e.getItemDrop().getItemStack())) return;
        e.setCancelled(true);
        var s=users.get(e.getPlayer().getUniqueId());
        if (s==null) return;
        s.dropInspect();
        // Bukkit restores the cancelled item after this event. Open on the next tick.
        if (s.kit!=null && e.getPlayer().isSneaking()) {
            var round=s.kit;
            getServer().getScheduler().runTask(this,()->{
                if (s.kit==round && e.getPlayer().isOnline()) s.openBag();
            });
        }
    }
    @EventHandler public void closeMenu(org.bukkit.event.inventory.InventoryCloseEvent e) {
        Shooter s=users.get(e.getPlayer().getUniqueId());
        if (s!=null && s.bag()!=null && e.getInventory().equals(s.bag().fallback)) {
            s.bag().closingInventory=true;
            s.closeBench();
        }
        if (s!=null && e.getInventory()==s.inventory().menu) s.inventory().menu=null;
    }
    @EventHandler public void click(InventoryClickEvent e) {
        Shooter s=users.get(e.getWhoClicked().getUniqueId());
        if (s!=null && (s.kit!=null || s.editing() || s.inventory().menu!=null)) {
            e.setCancelled(true);
            if (s.bag()!=null && e.getInventory().equals(s.bag().fallback) && e.getRawSlot()>=0 && e.getRawSlot()<54) {
                s.bag().inventoryClick(e.getRawSlot(),e.isRightClick());
                return;
            }
            if (s.inventory().menu==e.getInventory() && e.getClick()==org.bukkit.event.inventory.ClickType.LEFT) {
                s.inventory().toggle((Player)e.getWhoClicked(),e.getRawSlot());
                s.updateParts();
            }
            return;
        }
        if (Kit.isGun(e.getCurrentItem()) || Kit.isGun(e.getCursor()) ||
            e.getHotbarButton()>=0 && e.getHotbarButton()<Weapon.ALL.length &&
            users.containsKey(e.getWhoClicked().getUniqueId())) e.setCancelled(true);
    }
    @EventHandler public void drag(InventoryDragEvent e) {
        Shooter s=users.get(e.getWhoClicked().getUniqueId());
        if (s!=null && (s.kit!=null || s.editing() || s.inventory().menu!=null) || Kit.isGun(e.getOldCursor()))
            e.setCancelled(true);
    }
    @Override public boolean onCommand(CommandSender src, Command cmd, String label, String[] args) {
        if (!(src instanceof Player p)) { src.sendMessage("RANGE 01  "+ users.size()+" player(s)"); return true; }
        Shooter s=users.get(p.getUniqueId());
        if (s==null) return true;
        if (cmd.getName().equals("br")) {
            battle.command(p,args.length==0?"status":args[0].toLowerCase(Locale.ROOT));
            return true;
        }
        if (s.editing()) s.closeBench();
        if (battle.active(p) && ("guns".equals(cmd.getName()) || args.length>0 &&
                Set.of("reset","home").contains(args[0].toLowerCase(Locale.ROOT)))) {
            p.sendMessage("バトロワ中です。射撃場に戻るには /br leave");
            return true;
        }
        if (cmd.getName().equals("guns")) {
            s.configureBar(args.length==0?"":args[0].toLowerCase(Locale.ROOT));
            return true;
        }
        switch (args.length==0 ? "" : args[0].toLowerCase(Locale.ROOT)) {
            case "reset" -> { p.teleport(Range.spawn(world)); s.reset(); p.sendMessage("試射記録をリセットしました。"); }
            case "home" -> { s.release(); p.teleport(Range.spawn(world)); }
            case "ui" -> s.panel(args.length>1?args[1].toLowerCase(Locale.ROOT):"");
            case "inspect" -> s.inspect();
            case "stats" -> p.sendMessage(s.stats());
            case "pack" -> sendPack(p);
            default -> help(p);
        }
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender s,Command c,String name,String[] a) {
        if (c.getName().equals("br")) return a.length==1 ? List.of("join","leave","status","bag") : List.of();
        if (c.getName().equals("guns")) return a.length==1 ?
                List.of("auto","screen").stream().filter(v->v.startsWith(a[0])).toList() : List.of();
        if (a.length==2 && "ui".equalsIgnoreCase(a[0]))
            return List.of("right","left","3d","foot","off","70","90").stream().filter(v->v.startsWith(a[1])).toList();
        return a.length==1 ? COMMANDS.stream().filter(v->v.startsWith(a[0])).toList() : List.of();
    }
}
