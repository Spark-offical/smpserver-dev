package jp.kestrel;

import java.util.*;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Switch;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.joml.Matrix4f;

/** One opt-in lobby and one isolated round. All transitions run on the server thread. */
final class BattleRoyale {
    private final Kestrel plugin;
    private final World world;
    private final Depot depot;
    private final Random random=new Random();
    private final Set<Player> queue=new LinkedHashSet<>();
    private final Map<Player,Runner> live=new LinkedHashMap<>();
    private final List<Pickup> loot=new ArrayList<>();
    private final BossBar lobby=BossBar.bossBar(Component.empty(),1,BossBar.Color.BLUE,BossBar.Overlay.PROGRESS);
    private final Map<UUID,Integer> presses=new HashMap<>();
    private final TextDisplay board;
    private Circle circle;
    private int countdown, ticks;
    private boolean practice;
    private static final int GRACE=100;
    private static final List<Weapon> GUNS=pool(Arrays.asList(Weapon.ALL),w->w.spec.weight());
    private static final List<Loadout.Attachment> DROPS=pool(Loadout.Attachment.ALL,a->a.spec.weight());

    // Weights are small integers (0..100). Build each draw table once.
    private static <T> List<T> pool(List<T> options,java.util.function.ToIntFunction<T> weight) {
        var pool=new ArrayList<T>();
        for (T option:options) pool.addAll(Collections.nCopies(weight.applyAsInt(option),option));
        return List.copyOf(pool);
    }
    private static final BoundingBox BUTTON=new BoundingBox(.04,81.02,4.72,.96,81.98,5.03);
    record Pickup(Item item,Weapon gun,Loadout.Attachment part,int rounds) {}
    // The owner can pick a discarded item manually, but never auto-grabs it while standing over it.
    private final Map<Pickup,UUID> discarded=new HashMap<>();
    private static final class Runner {
        final Loadout kit=new Loadout();
        final BossBar hud=BossBar.bossBar(Component.empty(),1,BossBar.Color.GREEN,BossBar.Overlay.PROGRESS);
        int hp=100,kills;
    }

    BattleRoyale(Kestrel plugin,World world) {
        this.plugin=plugin;
        this.world=world;
        depot=new Depot(plugin,world);
        world.addPluginChunkTicket(0,0,plugin);
        var button=(Switch)Material.WARPED_BUTTON.createBlockData();
        button.setFacing(BlockFace.NORTH);
        button.setAttachedFace(org.bukkit.block.data.FaceAttachable.AttachedFace.WALL);
        world.getBlockAt(0,81,4).setBlockData(button,false);
        board=world.spawn(new Location(world,.5,82.13,4.96,180,0),TextDisplay.class,t->{
            t.setPersistent(false);
            t.setInvulnerable(true);
            t.setBrightness(new Display.Brightness(15,15));
            t.setBillboard(Display.Billboard.FIXED);
            t.setBackgroundColor(Color.fromARGB(218,8,24,33));
            t.setTransformationMatrix(new Matrix4f().scaling(1.36f));
        });
        updateBoard();
    }

    private void updateBoard() {
        String state=depot.failed?"マップ準備失敗":!live.isEmpty()?(practice?"下見中  /  ボタンで合流":"試合中  残り "+live.size()+"人"):
            queue.isEmpty()?"右クリックで参加  ▼": "受付中 "+queue.size()+"/5  ・  "+(depot.ready?(countdown+19)/20+"秒":"準備中");
        board.text(Component.text("  BATTLE ROYALE  /  02  \n",NamedTextColor.AQUA)
                .append(Component.text(state,NamedTextColor.WHITE))
                .append(Component.text("\n1人で下見  ・  2〜5人で対戦",NamedTextColor.GOLD)));
    }

    boolean press(Player p,Block clicked) {
        if (active(p)||p.getWorld()!=world) return false;
        Location eye=p.getEyeLocation();
        if ((clicked==null||clicked.getX()!=0||clicked.getY()!=81||clicked.getZ()!=4)
                && BUTTON.rayTrace(eye.toVector(),eye.getDirection(),4.6)==null) return false;
        Integer last=presses.put(p.getUniqueId(),Bukkit.getCurrentTick());
        if (last==null||Bukkit.getCurrentTick()-last>10) {
            p.playSound(p.getLocation(),Sound.BLOCK_STONE_BUTTON_CLICK_ON,.8f,1.15f);
            command(p,"join");
        }
        return true;
    }

    boolean active(Player p) { return live.containsKey(p); }
    private void tell(Player p,String message) {
        p.sendMessage(Component.text("BR  /  ",NamedTextColor.AQUA).append(Component.text(message,NamedTextColor.WHITE)));
    }
    private void notice(String message) {
        for (Player p:world.getPlayers()) tell(p,message);
    }
    void command(Player p,String action) {
        if ("bag".equals(action)) {
            if (active(p)) plugin.users.get(p.getUniqueId()).openBag();
            else tell(p,"バッグは対戦中・下見中に使えます。/br join で参加");
            return;
        }
        if ("leave".equals(action)) { leave(p,false); return; }
        if ("status".equals(action)) {
            tell(p,live.isEmpty()?"参加受付 "+queue.size()+"/5  /br join で参加":practice?"下見中  /br join で対戦受付へ":"試合中  残り "+live.size()+"人");
            return;
        }
        if (!"join".equals(action)) { tell(p,"/br join  ・  /br leave  ・  /br status  ・  /br bag"); return; }
        if (depot.failed) { tell(p,"マップを準備できません。"); return; }
        if (active(p)) { tell(p,"/br leave で射撃場へ戻ります。"); return; }
        if (practice&&!live.isEmpty()) {
            for (Player scout:List.copyOf(live.keySet())) {
                restore(scout);
                queue.add(scout);
                scout.showBossBar(lobby);
            }
            cleanup();
            countdown=200;
        }
        if (!live.isEmpty()) { tell(p,"試合中です。終了後に参加できます。"); return; }
        if (queue.contains(p)) { tell(p,"参加済みです。取り消しは /br leave"); return; }
        if (queue.size()>=5) { tell(p,"定員は5人です。"); return; }
        queue.add(p);
        p.showBossBar(lobby);
        countdown=Math.max(countdown,queue.size()==1?200:80);
        notice(p.getName()+" が参加  "+queue.size()+"/5  後ろのボタンで参加  /br leave で取消");
        updateBoard();
    }

    void leave(Player p,boolean quitting) {
        presses.remove(p.getUniqueId());
        if (queue.remove(p)) {
            p.hideBossBar(lobby);
            notice(p.getName()+" が参加を取り消しました。");
        } else if (active(p)) {
            if (!practice) notice(p.getName()+" が離脱しました。");
            restore(p);
            resolve();
        } else if (!quitting) tell(p,"射撃場の後ろのボタンか /br join で参加");
        updateBoard();
    }

    private void start() {
        practice=queue.size()==1;
        circle=new Circle(depot,random);
        ticks=0;
        List<Location> spots=new ArrayList<>();
        for(int x=-40;x<=40;x++) for(int z=-40;z<=40;z++) {
            if (Math.max(Math.abs(x),Math.abs(z))>=31 && depot.open(x,z)) spots.add(depot.at(x,z));
        }
        Collections.shuffle(spots,random);
        for (Player p:queue) {
            Location spawn=spots.getFirst();
            spots.removeIf(l->l.distanceSquared(spawn)<24*24);
            spawn.setDirection(depot.at(0,0).subtract(spawn).toVector());
            p.hideBossBar(lobby);
            Runner runner=new Runner();
            live.put(p,runner);
            p.closeInventory();
            plugin.users.get(p.getUniqueId()).enter(runner.kit);
            p.teleport(spawn);
            p.showBossBar(runner.hud);
            p.showTitle(Title.title(Component.text(practice?"DEPOT 02":"BATTLE ROYALE",NamedTextColor.AQUA),
                    Component.text(practice?"下見モード  /br leave で帰還":"5秒間はダメージ無効",NamedTextColor.WHITE)));
            tell(p,"Shift＋Q  バッグ  /  1・2  武器切替  /  Shift＋F  カスタム");
            tell(p,"近づくと自動回収。武器が2枠埋まったらバッグで交換。/br bag");
            tell(p,practice?"もう1人参加すると対戦受付に戻ります。":"赤線の外はダメージ。緑線が次の安全地帯です。");
        }
        queue.clear();
        scatter();
        updateBoard();
    }

    private void scatter() {
        for (int x=-40;x<=40;x+=16) for (int z=-40;z<=40;z+=16) {
            List<Location> cells=new ArrayList<>();
            for(int a=x-6;a<=x+6;a++) for(int b=z-6;b<=z+6;b++) if (depot.open(a,b)) cells.add(depot.at(a,b));
            if (cells.isEmpty()) continue;
            Collections.shuffle(cells,random);
            Location first=cells.removeFirst();
            drop(first,GUNS.get(random.nextInt(GUNS.size())),null);
            cells.stream().filter(l->l.distanceSquared(first)>12).findFirst().ifPresent(l->{
                drop(l,null,DROPS.isEmpty() || random.nextInt(4)==0?null:DROPS.get(random.nextInt(DROPS.size())));
            });
        }
    }

    private void drop(Location loc,Weapon gun,Loadout.Attachment part) {
        spawnLoot(loc,gun,part,gun==null?0:gun.capacity,null);
    }

    private void spawnLoot(Location loc,Weapon gun,Loadout.Attachment part,int rounds,Player owner) {
        String name=gun!=null?gun.toString():part!=null?part.rarity+"  "+part.name:"救急キット +35";
        ItemStack stack=gun!=null?Kit.gun(gun,false):ItemStack.of(part!=null?part.slot.icon:Material.GOLDEN_APPLE);
        if (part!=null) stack.editMeta(meta->{
            meta.displayName(Component.text(part.name,net.kyori.adventure.text.format.TextColor.color(part.color)));
            meta.lore(List.of(Component.text(part.rarity+"  /  "+part.effect())));
        });
        Item item=world.dropItem(loc.clone().add(0,.18,0),stack,it->{
            it.addScoreboardTag("kestrel.br.loot");
            it.setPersistent(false);
            it.setInvulnerable(true);
            it.setUnlimitedLifetime(true);
            it.setCanMobPickup(false);
            it.setCanPlayerPickup(false);
            it.setGravity(false);
            it.setVelocity(new org.bukkit.util.Vector());
            it.customName(Component.text(name,part!=null?net.kyori.adventure.text.format.TextColor.color(part.color):gun!=null?NamedTextColor.GOLD:NamedTextColor.GREEN));
            it.setCustomNameVisible(true);
        });
        var entry=new Pickup(item,gun,part,rounds);
        loot.add(entry);
        if (owner!=null) discarded.put(entry,owner.getUniqueId());
    }

    int hp(Player p) { return live.get(p).hp; }

    private boolean reachable(Player p,Pickup pick,double radius) {
        if (!pick.item.isValid() || p.getWorld()!=world) return false;
        var at=pick.item.getLocation();
        if (at.distanceSquared(p.getLocation())>radius*radius) return false;
        var eye=p.getEyeLocation();
        var delta=at.toVector().subtract(eye.toVector());
        return delta.lengthSquared()<=.01 ||
                world.rayTraceBlocks(eye,delta,delta.length(),FluidCollisionMode.NEVER,true)==null;
    }

    List<Pickup> nearby(Player p) {
        return loot.stream().filter(l->reachable(p,l,3.5)).toList();
    }

    private void consume(Pickup pick) {
        loot.remove(pick);
        discarded.remove(pick);
        pick.item.remove();
    }

    boolean heal(Player p) {
        Runner r=live.get(p);
        if (r==null || r.hp<=0 || r.hp>=100 || !r.kit.take(null)) return false;
        r.hp=Math.min(100,r.hp+35);
        p.playSound(p.getLocation(),Sound.ENTITY_PLAYER_LEVELUP,.3f,1.8f);
        return true;
    }

    // Validate the same world entity at commit time, even when another player has the list open.
    boolean claim(Player p,Pickup pick,int target) {
        Runner r=live.get(p);
        if (r==null || r.hp<=0 || !loot.contains(pick) || !reachable(p,pick,3.5)) return false;
        var s=plugin.users.get(p.getUniqueId());
        var kit=r.kit;
        if (pick.gun!=null) {
            Weapon old=kit.gun(target);
            if (!kit.place(target,pick.gun)) return false;
            if (old!=null) releaseGun(p,s,old);
            s.syncGuns(pick.gun,pick.rounds);
        } else if (target>=0) {
            Weapon gun=kit.gun(target);
            if (gun==null || !kit.equipLoose(gun,pick.part)) return false;
            s.syncGuns(null,0);
        } else if (!kit.collect(pick.part)) return false;
        consume(pick);
        return true;
    }

    private void releaseGun(Player p,Shooter s,Weapon gun) {
        spawnLoot(p.getLocation(),gun,null,s.rounds(gun),p);
        for (var part:s.kit.mounted.get(gun).values()) discard(p,part);
        s.kit.mounted.get(gun).clear();
    }

    boolean discardGun(Player p,Weapon gun) {
        var s=plugin.users.get(p.getUniqueId());
        if (s.kit.weapons.size()<2 || !s.kit.weapons.remove(gun)) return false;
        releaseGun(p,s,gun);
        s.syncGuns(null,0);
        return true;
    }

    void discard(Player p,Loadout.Attachment part) {
        spawnLoot(p.getLocation(),null,part,0,p);
    }

    private void pickup(Player p,Runner r,Location here) {
        var shooter=plugin.users.get(p.getUniqueId());
        if (shooter.bag()!=null) return;
        for (var pick:List.copyOf(loot)) {
            if (!pick.item.isValid()) { consume(pick); continue; }
            if (p.getUniqueId().equals(discarded.get(pick))) {
                if (pick.item.getLocation().distanceSquared(here)<=12.25) continue;
                discarded.remove(pick);
            }
            if (!reachable(p,pick,1.5)) continue;
            String msg;
            if (pick.gun!=null) {
                if (shooter.editing() || r.kit.weapons.size()>=2 || !claim(p,pick,1)) continue;
                msg=pick.gun+"  [2] で装備";
            } else if (pick.part==null && r.hp<100) {
                r.hp=Math.min(100,r.hp+35);
                consume(pick);
                msg="回復  HP "+r.hp;
            } else {
                if (!claim(p,pick,-1)) continue;
                msg=pick.part==null?"救急キット  Shift＋Q で使用":pick.part.name+"  Shift＋F で装着";
            }
            tell(p,"＋ "+msg);
            p.playSound(here,Sound.ENTITY_ITEM_PICKUP,.6f,1.25f);
        }
    }

    void tick() {
        boolean ready=depot.ready;
        depot.prepare();
        if (ready!=depot.ready) updateBoard();
        if (depot.failed) {
            if (!queue.isEmpty()) {
                for (Player p:queue) p.hideBossBar(lobby);
                queue.clear();
                notice("マップ準備に失敗しました。");
            }
            if (ticks++==0) updateBoard();
            return;
        }
        if (!queue.isEmpty()) {
            lobby.name(Component.text(!depot.ready?"マップを準備中":(queue.size()==1?"下見":"対戦")+"まで "+(countdown+19)/20+"秒    "+queue.size()+"/5    /br leave で取消")).progress(countdown/200f);
            if (!depot.ready) return;
            if (--countdown%20==0) {
                updateBoard();
                if (countdown<=60) for(Player p:queue) p.playSound(p.getLocation(),Sound.BLOCK_NOTE_BLOCK_HAT,.5f,1.5f);
            }
            if(countdown<=0) start();
        }
        if (live.isEmpty()) return;
        ticks++;
        boolean second=ticks%20==0;
        int storm=second&&!practice&&ticks>GRACE ? circle.advance(depot):0;
        for (var entry:live.entrySet()) {
            Player p=entry.getKey();
            Runner r=entry.getValue();
            Location l=p.getLocation();
            if (!depot.inside(l)) {
                if (practice) p.teleport(depot.at(0,4));
                else r.hp=0;
                continue;
            }
            if (storm>0 && circle.outside(l)) hurt(p,r,storm,null);
            if (r.hp<=0) continue;
            if (ticks%4==0) pickup(p,r,l);
            if (ticks%10==0&&!practice) circle.paint(p,l);
            if (ticks%4==0||ticks==1) {
                String status=practice?"下見中  /br leave で帰還":
                        ticks<GRACE?"保護中 "+((GRACE-ticks+19)/20)+"秒":circle.status(l);
                r.hud.progress(r.hp/100f).name(Component.text("HP "+r.hp+"   "+(practice?"":live.size()+"人生存   ")+status))
                        .color(!practice&&circle.outside(l)||r.hp<30?BossBar.Color.RED:BossBar.Color.GREEN);
            }
        }
        // Resolve all deaths together, including a final-circle tie. Never teleport inside a weapon trace.
        for(Player p:List.copyOf(live.keySet())) {
            Runner r=live.get(p);
            if (r.hp>0) continue;
            Location at=p.getLocation();
            if (depot.inside(at)) {
                for (Weapon gun:r.kit.weapons) if(gun!=Weapon.STARTER)
                    spawnLoot(at,gun,null,plugin.users.get(p.getUniqueId()).rounds(gun),null);
                for (int i=0;i<r.kit.meds;i++) drop(at,null,null);
                for (var parts:r.kit.mounted.values()) for (var part:parts.values()) drop(at,null,part);
                r.kit.bag.forEach((part,count)->{for(int i=0;i<count;i++) drop(at,null,part);});
            }
            restore(p);
            p.showTitle(Title.title(Component.text("脱落",NamedTextColor.RED),Component.text(r.kills+" キル")));
        }
        resolve();
    }

    boolean target(Player shooter,Entity entity) {
        return entity instanceof Player p && shooter!=p && live.get(shooter).hp>0 && live.containsKey(p) && live.get(p).hp>0;
    }

    boolean hit(Player shooter,RayTraceResult hit,Weapon gun) {
        Player victim=(Player)hit.getHitEntity();
        Runner r=live.get(victim);
        boolean head=hit.getHitPosition().getY()>=victim.getEyeLocation().getY()-.22;
        if (ticks>=GRACE && !practice && r!=null && r.hp>0) {
            int base=gun.spec.damage();
            hurt(victim,r,head?base*3/2:base,shooter);
        }
        return head;
    }

    private void hurt(Player victim,Runner runner,int damage,Player attacker) {
        if (runner.hp<=0) return;
        runner.hp=Math.max(0,runner.hp-damage);
        victim.playSound(victim.getLocation(),Sound.ENTITY_PLAYER_HURT,.8f,1);
        victim.sendHurtAnimation(0);
        if (runner.hp==0) {
            if (attacker!=null) live.get(attacker).kills++;
            notice(victim.getName()+" が脱落  /  "+(attacker==null?"エリア外":attacker.getName()));
        }
    }

    private void resolve() {
        if (live.size()==1&&!practice) {
            Player winner=live.keySet().iterator().next();
            Runner r=live.get(winner);
            notice("★ "+winner.getName()+" が優勝！  "+r.kills+" キル");
            restore(winner);
            winner.showTitle(Title.title(Component.text("VICTORY",NamedTextColor.GOLD),Component.text(r.kills+" キル")));
            winner.playSound(winner.getLocation(),Sound.UI_TOAST_CHALLENGE_COMPLETE,.7f,1);
        } else if (live.isEmpty()&&!practice&&circle!=null) notice("引き分け");
        if (live.isEmpty()) cleanup();
        else if (ticks%20==0) updateBoard();
    }

    private void restore(Player p) {
        Runner r=live.remove(p);
        p.hideBossBar(r.hud);
        if(r.kit.menu!=null) p.closeInventory();
        Shooter s=plugin.users.get(p.getUniqueId());
        if(s!=null) s.exit();
        if(p.isOnline()) p.teleport(Range.spawn(world));
    }

    private void cleanup() {
        for (Pickup l:loot) l.item.remove();
        loot.clear();
        discarded.clear();
        practice=false;
        circle=null;
        updateBoard();
    }

    void close() {
        for (Player p:queue) p.hideBossBar(lobby);
        for (Player p:List.copyOf(live.keySet())) restore(p);
        cleanup();
        board.remove();
        world.removePluginChunkTicket(0,0,plugin);
        depot.close();
    }
}
