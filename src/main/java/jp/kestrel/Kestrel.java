package jp.kestrel;

import java.io.IOException;
import java.util.*;
import java.util.logging.Level;
import io.papermc.paper.event.player.PlayerArmSwingEvent;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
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
    private final Map<UUID,Shooter> users = new HashMap<>();
    PulseFeed pulse;
    CityStore city;
    long prize;
    private org.bukkit.entity.TextDisplay atm;
    boolean atATM(Player player) {
        if (player.getWorld()!=world) return false;
        var l=player.getLocation();
        return l.distanceSquared(new Location(world,.5,80,4.6))<=6.25 ||
                l.distanceSquared(new Location(world,District.X+10,80,6.5))<=6.25;
    }

    void bankUpdate(UUID player,String note) {
        var phone=handset(player);
        if (phone!=null) phone.notifyBank(note);
    }

    @EventHandler public void phoneAction(PlayerCustomClickEvent event) {
        if (!event.getIdentifier().namespace().equals("kestrel") ||
                !(event.getCommonConnection() instanceof PlayerGameConnection connection)) return;
        var player=connection.getPlayer();
        var phone=handset(player.getUniqueId());
        if (phone!=null) phone.dialogs.respond(event.getIdentifier(),event.getDialogResponseView());
    }

    private void savePulse() {
        try { if (pulse!=null) pulse.flush(); }
        catch (IOException e) { getLogger().log(Level.WARNING,"Cannot save PULSE",e); }
    }
    Handset handset(UUID id) {
        Shooter s=users.get(id);
        return s==null?null:s.phone;
    }
    private World world;
    final Ffa ffa=new Ffa();
    private DiscordRelay discord;
    private ItemDisplay showcase;
    private LocalPack pack;
    private static final List<String> COMMANDS = List.of("enter","leave","ffa","home","ui","inspect","stats","reset","pack");

    @Override public void onEnable() {
        // Only generate the city in the dedicated opt-in flat world.
        if (!Boolean.getBoolean("kestrel.range") || !"127.0.0.1".equals(getServer().getIp())) {
            getLogger().severe("Requires -Dkestrel.range=true and server-ip=127.0.0.1 in the dedicated range server.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        try {
            pulse=new PulseFeed(getDataFolder().toPath().resolve("pulse.json"));
            getServer().getScheduler().runTaskTimer(this,this::savePulse,100,100);
        } catch (IOException | RuntimeException ex) {
            getLogger().log(Level.WARNING,"PULSE unavailable. Existing posts will not be overwritten.",ex);
        }
        try {
            saveDefaultConfig();
            long welcome=getConfig().getLong("opening-balance",10000);
            prize=getConfig().getLong("daily-range-reward",1000);
            if (welcome<0 || welcome>CityStore.MAX || prize<0 || prize>CityStore.MAX)
                throw new IllegalArgumentException("Invalid economy config");
            Class.forName("org.sqlite.JDBC");
            city=new CityStore(getDataFolder().toPath().resolve("city.sqlite"),welcome,prize);
        } catch (Exception e) {
            getLogger().log(Level.SEVERE,"City database unavailable",e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        world = getServer().getWorlds().getFirst();
        Range.build(world);
        Range.removeLegacyArena(world,getLogger());
        CityBlocks.build(world);
        world.setSpawnLocation(new Location(world,District.X+.5,80,11.5,180,0));
        world.setTime(4500);
        world.setStorm(false);
        world.setThundering(false);
        world.setClearWeatherDuration(1000000);
        atm=world.spawn(new Location(world,.5,81.65,4.88,180,0),org.bukkit.entity.TextDisplay.class,d->{
            d.setPersistent(false);
            d.setInvulnerable(true);
            d.setBackgroundColor(Color.fromARGB(240,8,28,38));
            d.setBrightness(new org.bukkit.entity.Display.Brightness(15,15));
            d.text(Component.text("  ¥   REDLINE RUN   ATM  \n  8 → 銀行 → 入出金  ",TextColor.color(0x72ffe2)));
        });
        showcase = Kit.exhibit(new Location(world,4.76,81.63,.52));
        try {
            pack = new LocalPack(this);
        } catch (IOException ex) {
            getLogger().log(Level.WARNING,"Manual pack install needed: build/libs/Kestrel-Pack.zip", ex);
        }
        discord=new DiscordRelay(this);
        discord.start();
        getServer().getPluginManager().registerEvents(discord,this);
        getServer().getPluginManager().registerEvents(this,this);
        for (Player p:getServer().getOnlinePlayers()) start(p);
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (Shooter s : users.values()) {
                try { s.tick(); }
                catch (CityStore.StoreError ex) {
                    s.closeBench();
                    getLogger().log(Level.SEVERE,"City data unavailable",ex);
                }
            }
            if (Bukkit.getCurrentTick() % 1000 == 0) world.setTime(4500);
        },1,1);
        getLogger().info("REDLINE RUN / RANGE 01 ready");
    }

    @Override public void onDisable() {
        savePulse();
        if (discord!=null) discord.close();
        for (Player p:getServer().getOnlinePlayers()) ObserverGrip.remove(p);
        for (Shooter s: users.values()) s.close();
        users.clear();
        if (showcase != null) showcase.remove();
        if (atm!=null) atm.remove();
        if (pack != null) pack.close();
        try { if (city!=null) city.close(); }
        catch (java.sql.SQLException e) { getLogger().log(Level.WARNING,"Closing city database",e); }
    }

    private void start(Player p) {
        city.register(p.getUniqueId(),p.getName());
        ObserverGrip.install(p);
        var prior = users.remove(p.getUniqueId());
        if (prior != null) prior.close();
        p.setGameMode(GameMode.ADVENTURE);
        p.setFoodLevel(20);
        Shooter s = new Shooter(this,p,world);
        users.put(p.getUniqueId(),s);
        s.district.join();
        getServer().getScheduler().runTaskLater(this, () -> {
            if (users.get(p.getUniqueId()) == s) {
                p.sendMessage(Component.text("REDLINE RUN   /   中央駅前",TextColor.color(0xff665a)));
                p.sendMessage("緑の床で自室と住宅街を移動。射撃場は住宅街の赤い受付から。");
                p.sendMessage("スマホ  8キー・/phone   |   銀行・DM・カメラ・PULSE");
                sendPack(p);
            }
        }, 12);
    }

    private void sendPack(Player p) {
        if (pack != null) pack.send(p);
        else p.sendMessage("専用リソパを手動で適用してください。build/libs/Kestrel-Pack.zip");
    }

    static void help(Player p) {
        p.sendMessage(Component.text("▰  REDLINE RUN   /   01   ", TextColor.color(0x6ef6cf))
                .append(Component.text("試射レーン  /  "+Weapon.ALL.length+" WEAPONS",NamedTextColor.WHITE)));
        p.sendMessage("ホイールまたは1〜"+Weapon.ALL.length+"で武器変更。画面下中央の選択バーは /guns で固定、/guns auto で自動非表示。");
        p.sendMessage("左クリック  射撃・AUTOは長押しで連射    右長押し  スコープ    F  再装填    Q  銃を見る");
        p.sendMessage("Shift＋F  武器カスタム　マウスかホイールで選択、左で一覧・確定、右で戻る、Fで閉じる");
        p.sendMessage("スマホ  8キー・Shift＋Q・/phone　銀行・DM・カメラ・PULSE");
        p.sendMessage("成績パネルはウィンドウに自動調整。/range ui で表示切替、/range ui left で左上、/range ui 3d で立体表示。");
    }

    @EventHandler public void join(PlayerJoinEvent e) { start(e.getPlayer()); }
    @EventHandler public void leave(PlayerQuitEvent e) {
        var s=users.remove(e.getPlayer().getUniqueId());
        if (s!=null) s.close();
    }
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
    public void restrictEntry(PlayerTeleportEvent e) {
        var s=users.get(e.getPlayer().getUniqueId());
        if (s!=null && !s.district.validDestination(e.getTo())) e.setCancelled(true);
    }

    // A street/room transition must not leave the client looking through a
    // display in the old chunk. Phone walking uses internal position sync.
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void closePhoneForTeleport(PlayerTeleportEvent e) {
        var s=users.get(e.getPlayer().getUniqueId());
        if (s!=null && s.phoneOpen()) s.closeBench();
    }

    @EventHandler(ignoreCancelled=true)
    public void protect(org.bukkit.event.entity.EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        var s=users.get(p.getUniqueId());
        if (s!=null && s.district.zone(p.getLocation())!=District.Zone.STATION) e.setCancelled(true);
    }

    @EventHandler public void death(org.bukkit.event.entity.PlayerDeathEvent e) {
        var s=users.get(e.getEntity().getUniqueId());
        if (s==null) return;
        s.closeBench();
        // This district is a walkthrough until the loss rules ship.
        e.getDrops().clear();
        e.setKeepInventory(true);
    }

    @EventHandler public void respawn(PlayerRespawnEvent e) {
        var s=users.get(e.getPlayer().getUniqueId());
        if (s!=null) e.setRespawnLocation(s.practice()?Range.spawn(world):s.district.home());
    }

    @EventHandler(ignoreCancelled=true)
    public void pickup(org.bukkit.event.entity.EntityPickupItemEvent e) {
        var s=users.get(e.getEntity().getUniqueId());
        if (s!=null && (s.practice() || Kit.isRangeItem(e.getItem().getItemStack()) ||
                Kit.isPhone(e.getItem().getItemStack()))) e.setCancelled(true);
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
    @EventHandler public void phoneInteract(PlayerInteractEntityEvent e) {
        Shooter s=users.get(e.getPlayer().getUniqueId());
        if (s==null || !s.phoneOpen()) return;
        e.setCancelled(true);
        if (e.getHand()==EquipmentSlot.HAND) s.scopePulse();
    }

    @EventHandler public void preventPhoneConsumption(PlayerItemConsumeEvent e) {
        var s=users.get(e.getPlayer().getUniqueId());
        if (s!=null && s.phoneOpen()) e.setCancelled(true);
    }

    @EventHandler public void phoneAttack(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player player)) return;
        var s=users.get(player.getUniqueId());
        if (s!=null && s.phoneOpen()) e.setCancelled(true);
    }

    @EventHandler public void use(PlayerInteractEvent e) {
        if (e.getHand()!=EquipmentSlot.HAND || !e.getAction().isRightClick() ||
                !(Kit.isGun(e.getItem()) || Kit.isPhone(e.getItem()))) return;
        var s=users.get(e.getPlayer().getUniqueId());
        if (s==null) return;
        e.setUseInteractedBlock(Event.Result.DENY);
        if (s.phoneOpen()) {
            e.setUseItemInHand(Event.Result.ALLOW);
            return;
        }
        e.setUseItemInHand(Event.Result.DENY);
        s.scopePulse();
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
        // Slot eight is never a scroll neighbour of the six range guns.
        if (slot==7 && (!s.practice() || Weapon.ALL.length<=6) && (s.phoneOpen() || !s.editing())) {
            e.setCancelled(true);
            s.togglePhone();
            return;
        }
        if (s.editing() || s.loadout.menu!=null) {
            e.setCancelled(true);
            if (s.editing()) s.scroll(Integer.signum(Math.floorMod(slot-e.getPreviousSlot()+4,9)-4));
            return;
        }
        if (!s.practice()) return;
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
        if (s!=null && (s.phoneOpen() || s.practice() && Kit.isGun(e.getPlayer().getInventory().getItemInMainHand()))) {
            e.setCancelled(true);
            s.swing();
        }
    }
    @EventHandler public void swap(PlayerSwapHandItemsEvent e) {
        Shooter s=users.get(e.getPlayer().getUniqueId());
        if (s!=null && (s.phoneOpen() || s.practice() && Kit.isGun(e.getOffHandItem()))) {
            e.setCancelled(true);
            if (e.getPlayer().isSneaking()) s.customize();
            else s.reload();
        }
    }
    @EventHandler public void sneak(PlayerToggleSneakEvent e) {
        var s=users.get(e.getPlayer().getUniqueId());
        if (e.isSneaking() && s!=null && s.phoneOpen()) e.setCancelled(true);
    }
    @EventHandler public void drop(PlayerDropItemEvent e) {
        if (!Kit.isRangeItem(e.getItemDrop().getItemStack()) && !Kit.isPhone(e.getItemDrop().getItemStack())) return;
        e.setCancelled(true);
        var s=users.get(e.getPlayer().getUniqueId());
        if (s==null) return;
        if (e.getPlayer().isSneaking() || s.phoneOpen() && e.getPlayer().getCurrentInput().isSneak()) {
            // Bukkit restores the cancelled drop after the event. Suppress its companion swing now.
            s.ignoreDrop();
            getServer().getScheduler().runTask(this,()->{
                if (users.get(e.getPlayer().getUniqueId())==s) s.togglePhone();
            });
        } else s.dropInspect();
    }
    @EventHandler public void closeMenu(org.bukkit.event.inventory.InventoryCloseEvent e) {
        Shooter s=users.get(e.getPlayer().getUniqueId());
        if (s!=null && e.getInventory()==s.loadout.menu) s.loadout.menu=null;
    }
    @EventHandler public void click(InventoryClickEvent e) {
        Shooter s=users.get(e.getWhoClicked().getUniqueId());
        if (s!=null && (s.editing() || s.loadout.menu!=null)) {
            e.setCancelled(true);
            if (s.loadout.menu==e.getInventory() && e.getClick()==org.bukkit.event.inventory.ClickType.LEFT) {
                s.loadout.toggle((Player)e.getWhoClicked(),e.getRawSlot());
                s.updateParts();
            }
            return;
        }
        if ((s!=null && s.practice()) || Kit.isRangeItem(e.getCurrentItem()) || Kit.isRangeItem(e.getCursor()) ||
                Kit.isPhone(e.getCurrentItem()) || Kit.isPhone(e.getCursor())) e.setCancelled(true);
    }
    @EventHandler public void drag(InventoryDragEvent e) {
        Shooter s=users.get(e.getWhoClicked().getUniqueId());
        if ((s!=null && (s.editing() || s.practice() || s.loadout.menu!=null)) || Kit.isRangeItem(e.getOldCursor()))
            e.setCancelled(true);
    }
    @Override public boolean onCommand(CommandSender src, Command cmd, String label, String[] args) {
        if (!(src instanceof Player p)) { src.sendMessage("RANGE 01  "+ users.size()+" player(s)"); return true; }
        Shooter s=users.get(p.getUniqueId());
        if (s==null) return true;
        if (cmd.getName().equals("phone")) { s.togglePhone(); return true; }
        if (s.editing()) s.closeBench();
        String request=args.length==0?"":args[0].toLowerCase(Locale.ROOT);
        if (cmd.getName().equals("range")) {
            if (request.equals("pack")) { sendPack(p); return true; }
            if (request.equals("enter")) { s.district.enter(s); return true; }
            if (request.equals("leave") && s.practice()) { s.district.leave(s); return true; }
            if (request.equals("stats")) { p.sendMessage(s.stats()); return true; }
        }
        if (!s.practice()) {
            p.sendMessage("射撃場専用です。住宅街の赤い受付から入場してください。");
            return true;
        }
        if (cmd.getName().equals("guns")) {
            s.configureBar(args.length==0?"":args[0].toLowerCase(Locale.ROOT));
            return true;
        }
        if (ffa.has(p) && (request.equals("reset") || request.equals("home"))) {
            p.sendMessage("FFA中は使えません。/range ffa で抜けてください。");
            return true;
        }
        switch (request) {
            case "ffa" -> {
                if (ffa.has(p)) { ffa.leave(p); s.reset(false); p.teleport(Range.spawn(world)); }
                else ffa.join(s);
            }
            case "reset" -> { p.teleport(Range.spawn(world)); s.reset(true); p.sendMessage("試射記録をリセットしました。"); }
            case "home" -> { s.release(); p.teleport(Range.spawn(world)); }
            case "ui" -> s.panel(args.length>1?args[1].toLowerCase(Locale.ROOT):"");
            case "inspect" -> s.inspect();
            default -> help(p);
        }
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender s,Command c,String name,String[] a) {
        if (c.getName().equals("phone")) return List.of();
        if (c.getName().equals("guns")) return a.length==1 ?
                List.of("auto","screen").stream().filter(v->v.startsWith(a[0])).toList() : List.of();
        if (a.length==2 && "ui".equalsIgnoreCase(a[0]))
            return List.of("right","left","3d","foot","off","70","90").stream().filter(v->v.startsWith(a[1])).toList();
        return a.length==1 ? COMMANDS.stream().filter(v->v.startsWith(a[0])).toList() : List.of();
    }
}
