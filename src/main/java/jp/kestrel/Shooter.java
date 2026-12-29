package jp.kestrel;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Matrix4f;

final class Shooter {
    private static final int INSPECT=46;
    private Weapon weapon=Weapon.at(0);
    private final int[] magazines=new int[Weapon.ALL.length], readyAt=new int[Weapon.ALL.length];
    private final ArsenalBar bar;
    private static final int[] FIRE_POSES={4,6,100,102,104,106,108};
    private static final int MINT=0x64f4d5, AMBER=0xffb85a, WHITE=0xeaf0f4, DIM=0x90acb7;
    private final Player player;
    private final Kestrel plugin;
    private BlockDisplay impact;
    private int impactUntil;
    private final World world;
    private final Deck deck;
    private final List<Casing> cases=new ArrayList<>();
    private final Random rng=ThreadLocalRandom.current();
    private int ammo, shots, hits, criticals, burst, cooldown, indicator, flash, clock;
    private int reload=-1, inspect=-1, pose=-1, scopeUntil, lastShot=-100;
    private int ignoreSwingUntil;
    private boolean zoomed, packReady;
    private float returnPitch, returnYaw, preShotPitch;
    private final MiningInput input;
    private static final NamespacedKey SCOPE=new NamespacedKey("kestrel","scope");
    private String feedback="";
    private record Casing(ItemDisplay entity, Location start, Vector velocity, int born) {}

    Shooter(Kestrel plugin,Player player,World world) {
        this.plugin=plugin;
        this.player=player;
        this.world=world;
        deck=new Deck(plugin,player);
        bar=new ArsenalBar(plugin,player);
        input=new MiningInput(player);
        phone=new Handset(plugin,player);
        district=new District(world,player,plugin.city.account(player.getUniqueId()));
    }

    final Loadout loadout=new Loadout();
    final Handset phone;
    final District district;
    boolean practice() { return Locker.training(player); }
    Player player() { return player; }

    void endPractice() {
        plugin.ffa.leave(player);
        closeBench();
        release();
        reload=inspect=-1;
        ammo=0;
        pose=-1;
        deck.close();
        bar.close();
        for (Casing c:cases) c.entity.remove();
        cases.clear();
    }
    private ScreenPanel workbench;
    private int ignoreUseUntil,benchFov=70;
    boolean editing() { return workbench!=null; }
    void scroll(int delta) { workbench.scroll(delta); }
    void closeBench() {
        if (!editing()) return;
        var current=workbench;
        if (phoneOpen()) {
            player.clearActiveItem();
            Locker.hidePhone(player);
        }
        workbench=null;
        current.close();
        release();
        pose(0);
        ignoreSwingUntil=clock+6;
        ignoreUseUntil=clock+6;
        if (practice()) bar.show(weapon,clock);
    }
    void updateParts() {
        ItemStack stack=player.getInventory().getItemInMainHand();
        if (!Kit.isGun(stack)) return;
        Kit.setParts(stack,loadout.mounted.get(weapon));
        player.getInventory().setItemInMainHand(stack);
    }
    void ignoreDrop() {
        ignoreSwingUntil=clock+5;
        if (editing()) workbench.ignoreDropSwing();
    }

    boolean phoneOpen() { return workbench instanceof PhonePanel; }

    void togglePhone() {
        if (workbench instanceof PhonePanel) { closeBench(); return; }
        if (!packReady) {
            player.sendMessage("スマホには専用リソースパックが必要です。 /range pack で再取得できます。");
            return;
        }
        if (player.isDead() || !player.getItemOnCursor().isEmpty()) return;
        if (editing() || loadout.menu!=null) {
            player.sendActionBar(ink("操作を終えてからスマホを開いてください",AMBER));
            return;
        }
        inspect=reload=-1;
        release();
        player.setSneaking(false);
        player.clearActiveItem();
        player.closeInventory();
        deck.close();
        bar.close();
        if (practice()) pose(Kit.PHONE);
        else Locker.showPhone(player);
        workbench=new PhonePanel(player,phone,practice()?weapon.toString():"未装備",ammo,shots,hits,criticals,benchFov);
    }
    void customize() {
        if (editing()) { closeBench(); return; }
        if (loadout.menu!=null || !held()) return;
        if (reload>=0 || cooldown>0 || inspect>=0 || zoomed || input.pressed(clock)) {
            player.sendActionBar(ink("射撃・照準・装填・点検の終了後に開けます",AMBER));
            return;
        }
        release();
        if (!packReady) {
            loadout.open(player,weapon);
            return;
        }
        player.closeInventory();
        deck.close();
        bar.close();
        pose(Kit.WORKBENCH);
        workbench=new Workbench(player,weapon,loadout,benchFov);
    }
    private int reloadDuration() { return Math.max(1,Math.round(weapon.reload*loadout.multiplier(weapon,Loadout.Part.MAG))); }

    void reset(boolean clearStats) {
        if (!practice()) return;
        closeBench();
        release();
        player.clearActiveItem();
        stopScope();
        if (clearStats) shots=hits=criticals=0;
        burst=cooldown=indicator=flash=0;
        reload=inspect=-1;
        var inv=player.getInventory();
        var storage=inv.getStorageContents();
        List<ItemStack> keep=new ArrayList<>();
        for (int i=0;i<storage.length;i++) {
            ItemStack item=storage[i];
            if (Kit.isRangeItem(item)) storage[i]=null;
            else if (i<Weapon.ALL.length && item!=null && !item.isEmpty()) keep.add(item);
        }
        for (int i=Weapon.ALL.length;i<storage.length && !keep.isEmpty();i++)
            if (storage[i]==null || storage[i].isEmpty()) storage[i]=keep.removeFirst();
        if (!keep.isEmpty()) { player.sendMessage("装備用にあと"+keep.size()+"枠空けてください。"); return; }
        for (Weapon w:Weapon.ALL) {
            magazines[w.slot]=w.capacity;
            storage[w.slot]=Kit.gun(w,packReady);
            Kit.setParts(storage[w.slot],loadout.mounted.get(w));
        }
        Arrays.fill(readyAt,0);
        inv.setStorageContents(storage);
        inv.setHeldItemSlot(weapon.slot);
        ammo=weapon.capacity;
        pose=0;
        if (packReady) bar.packLoaded(weapon,clock);
        else bar.show(weapon,clock);
        for (Casing c:cases) c.entity.remove();
        cases.clear();
    }

    String stats() {
        return weapon+"   残弾 "+ammo+"/"+weapon.capacity+"   命中 "+hits+"/"+shots+"   中心 "+criticals
                +"   命中率 "+(shots>0?Math.round(100.0*hits/shots)+"%":"—");
    }

    void panel(String option) {
        if (option.matches("[0-9]{2,3}")) benchFov=Math.clamp(Integer.parseInt(option),30,110);
        deck.configure(option);
    }
    void configureBar(String option) { bar.configure(option,weapon,clock); }
    void packReady(boolean loaded) {
        // Never ask a client without the texture to draw a full-screen image.
        closeBench();
        packReady=loaded;
        if (!practice()) return;
        var inventory=player.getInventory();
        for (Weapon w:Weapon.ALL) {
            ItemStack gun=inventory.getItem(w.slot);
            if (!Kit.isGun(gun)) continue;
            Kit.setPose(gun,w,w==weapon?pose:0,loaded);
            inventory.setItem(w.slot,gun);
        }
        if (loaded) bar.packLoaded(weapon,clock);
    }

    private void sound(String id, float volume, float pitch) {
        player.playSound(player.getEyeLocation(),"kestrel:"+id,SoundCategory.PLAYERS,volume,pitch);
    }
    private boolean held() { return practice() && Kit.isGun(player.getInventory().getItemInMainHand()); }
    private void pose(int frame) {
        if (!practice() || pose==frame) return;
        ItemStack gun=player.getInventory().getItemInMainHand();
        if (!Kit.isGun(gun)) return;
        Kit.setPose(gun,weapon,frame,packReady);
        player.getInventory().setItemInMainHand(gun);
        pose=frame;
    }

    // Passive use repeats every four client ticks. The pack reads key.use directly
    // for immediate sight release; this short lease drives server-side accuracy and zoom.
    void scopePulse() {
        if (phoneOpen()) return;
        if (editing()) {
            if (workbench.back()) closeBench();
            return;
        }
        if (clock<ignoreUseUntil || reload>=0 || loadout.menu!=null) return;
        inspect=-1;
        scopeUntil=clock+5;
    }

    private void zoom(boolean enabled) {
        if (zoomed==enabled) return;
        var speed=player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed==null) return;
        speed.removeModifier(SCOPE);
        if (enabled) speed.addTransientModifier(new AttributeModifier(SCOPE,-weapon.zoom,AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        zoomed=enabled;
    }

    private void stopScope() {
        scopeUntil=0;
        zoom(false);
    }

    void beginMining(Block b) {
        if (!editing() && clock>=ignoreSwingUntil && reload<0 && input.start(b,clock,weapon.capacity*weapon.delay+1)) trigger();
    }

    void endMining(Block b) { input.abort(b); }

    void swing() {
        if (editing()) {
            var action=workbench.confirm();
            if (action==ScreenPanel.Click.CLOSE) closeBench();
            else if (action==ScreenPanel.Click.UPDATE) updateParts();
            return;
        }
        if (clock>=ignoreSwingUntil && inspect<0 && (weapon.auto() || !input.pressed(clock))) trigger();
    }

    // Vanilla also sends a main-hand swing after dropping an item. Disarm the
    // fallback now, before Bukkit restores the cancelled drop to the slot.
    void dropInspect() {
        ignoreDrop();
        if (editing()) return;
        if (reload>=0) return;
        release();
        inspect=0;
        sound("out",.25f,1.35f);
    }

    void switchSlot(Weapon next) {
        if (weapon==next) { bar.show(weapon,clock); return; }
        bar.slide(weapon,next,clock);
        magazines[weapon.slot]=ammo;
        readyAt[weapon.slot]=clock+cooldown;
        pose(0);
        release();
        weapon=next;
        ammo=magazines[next.slot];
        cooldown=Math.max(0,readyAt[next.slot]-clock);
        lastShot=-100;
        reload=inspect=-1;
        pose=indicator=0;
        ignoreSwingUntil=clock+1;
        sound("in",.28f,1.45f);
    }

    void release() {
        clearImpact();
        input.clear();
        stopScope();
        burst=0;
        flash=0;
        returnPitch=returnYaw=0;
    }

    void trigger() {
        if (!practice() || reload>=0 || ammo==0 || editing() || loadout.menu!=null) return;
        inspect=-1;
        if (cooldown==0) shoot();
    }

    void reload() {
        if (editing()) { closeBench(); return; }
        if (!held() || reload>=0 || ammo>=weapon.capacity) return;
        release();
        player.clearActiveItem();
        inspect=-1;
        reload=0;
    }

    void inspect() {
        if (!held() || reload>=0 || !player.isOnline()) return;
        player.clearActiveItem();
        dropInspect();
    }

    void tick() {
        if (player.isDead()) return;
        clock++;
        district.tick(this);
        if (!practice() && !editing()) return;
        if (practice()) bar.tick(clock);
        if (impact!=null && clock>=impactUntil) clearImpact();
        if (cooldown>0) cooldown--;
        if (indicator>0) indicator--;
        Location loc=player.getLocation();
        if (practice() && (!Range.contains(loc) ||
                !plugin.ffa.has(player) && (loc.getZ() < -3.1 || loc.getY()<79.9))) {
            release();
            player.teleport(Range.spawn(world));
        }
        animateBrass();
        if (editing()) {
            if ((!phoneOpen() && !held()) || player.isDead() || !player.isOnline()) closeBench();
            else {
                if (phoneOpen() && player.isSneaking()) player.setSneaking(false);
                workbench.tick();
                if (workbench instanceof PhonePanel panel && panel.takeBack()) {
                    if (panel.back()) closeBench();
                    return;
                }
                // Use the same main-thread click guards as arm swings and item use.
                var button=workbench.hud.pollClick();
                if (button==PanelInput.Button.LEFT) swing();
                else if (button==PanelInput.Button.RIGHT) scopePulse();
            }
            return;
        }
        if (loadout.menu!=null) return;
        boolean equipped=held();
        // Finish the last muzzle flash first. Re-equipping an empty gun starts from zero.
        if (equipped && ammo==0 && reload<0 && flash<=FIRE_POSES.length-2) reload();
        if (equipped && reload<0 && inspect<0) {
            input.track();
            settle(loc.getPitch());
        } else {
            input.clear();
            returnPitch=returnYaw=0;
        }
        // Vanilla may stop repeating use packets during a block attack. Preserve
        // an existing scoped burst until ABORT, but never turn hip fire into ADS.
        if (input.pressed(clock) && scopeUntil>=clock && ammo>0) scopeUntil=clock+5;
        if (weapon.auto() && input.pressed(clock) && ammo>0 && cooldown==0) shoot();
        boolean aim=equipped && clock<scopeUntil && reload<0 && inspect<0;
        zoom(aim);
        if (!equipped) {
            reload=inspect=pose=-1;
            scopeUntil=0;
            burst=0;
        } else if (reload>=0) {
            pose(10+reload*36/reloadDuration());
            if (reload==reloadDuration()*5/36) sound("out",.85f,weapon.tone);
            if (reload==reloadDuration()*21/36) sound("in",.88f,weapon.tone);
            if (reload==reloadDuration()*28/36) sound("bolt",.8f,weapon.tone);
            if (++reload==reloadDuration()) {
                reload=-1;
                ammo=weapon.capacity;
                pose(0);
            }
        } else if (inspect>=0) {
            pose(50+inspect);
            if (++inspect==INSPECT) inspect=-1;
        } else {
            if ((weapon.manual()) && clock-lastShot==8)
                sound("bolt",.7f,weapon.mode.equals("PUMP")?.85f:1.12f);
            int frame=aim ? 1 : ammo==0 ? 3 : player.isSprinting() ? 2 : 0;
            if (flash>0) {
                frame=FIRE_POSES[FIRE_POSES.length-flash]+(aim?1:0);
            }
            pose(frame);
        }
        // A press can arrive between ticks. Retire the flash only after its first visible pose.
        if (flash>0) flash--;
        deck.tick(weapon,ammo,weapon.capacity,reload<0?-1:reload/(double)reloadDuration(),shots,hits,criticals,aim);
        if (!bar.visible() && (clock%5==0 || flash==FIRE_POSES.length-1 || indicator==1 || reload>=0)) hud(equipped,aim);
    }

    private static Component ink(String s,int color) { return Component.text(s,TextColor.color(color)); }
    private void hud(boolean held,boolean aim) {
        if (!held) { player.sendActionBar(ink("1–"+Weapon.ALL.length+"    武器を装備      /      試射レーン 01",MINT)); return; }
        int progress=Math.max(0,reload*9/reloadDuration());
        String state=reload>=0 ? "装填  "+"▰".repeat(progress)+"▱".repeat(9-progress)
                : ammo==0 ? "F  再装填" : inspect>=0 ? "INSPECT" : aim ? "ADS" : weapon.mode;
        Component line=ink(weapon.category+"   "+weapon+"   ",DIM).append(ink((ammo<10?"0":"")+ammo,ammo*4>weapon.capacity?WHITE:AMBER))
                .append(ink(" / "+weapon.capacity+"    ",DIM)).append(ink(state,ammo==0||reload>=0?AMBER:MINT));
        if (indicator>0 && reload<0) line=line.append(ink("     "+feedback,feedback.startsWith("✦")?AMBER:WHITE));
        player.sendActionBar(line);
    }

    // Relative look packets compose with mouse input without a teleport or position lock.
    private void rotate(float yaw,float pitch) {
        ((CraftPlayer)player).getHandle().connection.send(
                new ClientboundPlayerRotationPacket(yaw,true,pitch,true));
    }

    private void kick(boolean aim,float pitch) {
        float ramp=Math.min(1f,(burst-1)/7f);
        float scale=weapon.recoil*loadout.multiplier(weapon,Loadout.Part.GRIP)*(aim?.55f:1f)*(player.isSneaking()?.85f:1f);
        float lift=Math.min(Math.max(0,pitch+90),scale*(1.08f+.42f*ramp));
        float drift=scale*(float)(.22*Math.sin((burst-1)*.82)+rng.nextDouble(-.09,.09));
        rotate(drift,-lift);
        // Recover the mechanical kick, leaving sustained climb for the player to control.
        returnPitch=Math.min(1.55f*scale,returnPitch+lift*(burst==1?.95f:.58f));
        returnYaw-=drift*.70f;
        preShotPitch=pitch;
    }

    private void settle(float pitch) {
        if (returnPitch==0 && returnYaw==0) return;
        // Stop pulling down if the player has already compensated with the mouse.
        if (pitch>preShotPitch+.15f) returnPitch=0;
        float dy=returnPitch*.40f, dx=returnYaw*.40f;
        if (returnPitch<.055f) dy=returnPitch;
        if (Math.abs(returnYaw)<.025f) dx=returnYaw;
        returnPitch-=dy;
        returnYaw-=dx;
        if (dx!=0 || dy!=0) rotate(dx,dy);
    }

    private void shoot() {
        boolean aim=clock<scopeUntil;
        if (clock-lastShot>6) burst=0;
        lastShot=clock;
        cooldown=weapon.delay;
        flash=FIRE_POSES.length;
        burst++; shots++; ammo--;
        Location eye=player.getEyeLocation();
        Vector forward=eye.getDirection();
        Vector right=new Vector(-Math.cos(Math.toRadians(eye.getYaw())),0,-Math.sin(Math.toRadians(eye.getYaw())));
        Vector up=right.clone().crossProduct(forward);
        double spread=(aim?weapon.aimed:weapon.hip)+Math.min(10,burst-1)*(aim?.00022:.00065);
        if (!aim) spread*=loadout.multiplier(weapon,Loadout.Part.LASER);
        kick(aim,eye.getPitch());
        Location muzzle=eye.clone().add(forward.clone().multiply(1.12))
                .add(right.clone().multiply(aim?0:.16)).subtract(up.clone().multiply(aim?.085:.16));
        float tone=weapon.tone*(.98f+rng.nextFloat()*.04f);
        sound("shot",.92f,tone);
        if (weapon.manual()) sound("far",.5f,tone*1.12f);
        List<Player> viewers=world.getNearbyPlayers(eye,136).stream().toList();
        for (Player listener:viewers) {
            if (listener.equals(player)) continue;
            listener.playSound(eye,listener.getLocation().distanceSquared(eye)>225?"kestrel:far":"kestrel:shot",
                    SoundCategory.PLAYERS,3.2f,tone);
        }
        // The entire tracer projects into the optic in ADS. Keep the effects
        // for observers, without changing hit detection or audio for the shooter.
        if (aim) viewers=viewers.stream().filter(p->!p.equals(player)).toList();
        for (Player viewer:viewers) {
            viewer.spawnParticle(Particle.SMOKE,muzzle,2,.015,.02,.015,.013);
            viewer.spawnParticle(Particle.FLAME,muzzle,1,0,0,0,.004);
        }
        eject(eye,forward,right,up);
        clearImpact();
        int pellets=weapon.spec.pellets(), onTarget=0;
        Location point=null;
        boolean target=false, bull=false;
        Map<Player,Double> wounds=new HashMap<>();
        for (int i=0;i<pellets;i++) {
            Vector dir=forward.clone().add(right.clone().multiply(rng.nextGaussian()*spread))
                    .add(up.clone().multiply(rng.nextGaussian()*spread)).normalize();
            RayTraceResult hit=world.rayTraceBlocks(eye,dir,68,FluidCollisionMode.NEVER,true);
            double wall=hit==null?68:hit.getHitPosition().distance(eye.toVector());
            Ffa.Hit body=plugin.ffa.trace(player,eye,dir,wall);
            if (body!=null) {
                wounds.merge(body.victim(),Ffa.damage(weapon,body.head()),Double::sum);
                onTarget++;
                if (point==null || !target || body.head()&&!bull)
                    point=eye.clone().add(dir.clone().multiply(body.distance()));
                target=true;
                bull|=body.head();
                continue;
            }
            if (hit==null) continue;
            Location at=hit.getHitPosition().toLocation(world).subtract(dir.multiply(.04));
            boolean landed=Range.isTarget(hit.getHitBlock());
            boolean center=Range.isBullseye(hit.getHitBlock());
            if (landed) onTarget++;
            if (point==null || landed&&!target || center&&!bull) point=at;
            target|=landed;
            bull|=center;
            if (pellets>1) for (Player viewer:viewers) viewer.spawnParticle(Particle.CRIT,at,1,0,0,0,0);
        }
        if (point==null) return;
        if (aim) markImpact(eye,point);
        for (Player viewer:viewers) {
            viewer.spawnParticle(Particle.ELECTRIC_SPARK,point,target?6:2,.06,.06,.06,.12);
            viewer.spawnParticle(Particle.CRIT,point,4,.04,.04,.04,.08);
        }
        if (target) {
            hits++;
            if (wounds.isEmpty()) phone.rangeHit(); // no daily cash for hitting players
            if (bull) criticals++;
            soundHit(point,bull);
            indicator=13;
            feedback=(bull?"✦  中心":"×  命中")+(pellets>1?"  "+onTarget+"/"+pellets:"")+"  "+Math.round(eye.distance(point))+"m";
        } else indicator=0;
        wounds.forEach((victim,amount)->plugin.ffa.hurt(player,victim,amount));
        if (viewers.isEmpty()) return;
        Vector path=point.toVector().subtract(muzzle.toVector());
        double length=path.length();
        if (length>2) {
            Particle.DustOptions dust=new Particle.DustOptions(Color.fromRGB(255,192,101),.55f);
            for (int i=1;i<=12;i++) {
                Location at=muzzle.clone().add(path.clone().multiply(.16+.056*i));
                for (Player viewer:viewers) viewer.spawnParticle(Particle.DUST,at,1,0,0,0,0,dust);
            }
        }
    }
    // One stationary, shooter-only spot at the actual ray hit, including spread.
    private void markImpact(Location eye,Location point) {
        float size=(float)eye.distance(point)*.007f;
        impact=world.spawn(point,BlockDisplay.class,d->{
            d.setVisibleByDefault(false);
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBlock(Material.YELLOW_CONCRETE.createBlockData());
            d.setBrightness(new Display.Brightness(15,15));
            d.setTransformationMatrix(new Matrix4f().translation(-size/2,-size/2,0).scale(size,size,.002f));
        });
        player.showEntity(plugin,impact);
        impactUntil=clock+6;
    }

    private void clearImpact() {
        if (impact!=null) impact.remove();
        impact=null;
    }

    private void soundHit(Location location, boolean bull) {
        player.playSound(location, Sound.BLOCK_NOTE_BLOCK_HAT,SoundCategory.PLAYERS,3.6f,bull?1.8f:1.1f);
        player.playSound(player.getLocation(),Sound.BLOCK_NOTE_BLOCK_PLING,SoundCategory.PLAYERS,bull?.20f:.10f,bull?1.55f:.88f);
    }
    private void eject(Location eye,Vector f,Vector right,Vector up) {
        Location start=eye.clone().add(f.clone().multiply(.56)).add(right.clone().multiply(.22))
                .subtract(up.clone().multiply(.13));
        start.setYaw(0); start.setPitch(0);
        ItemDisplay entity=world.spawn(start,ItemDisplay.class,d->{
            d.setPersistent(false);
            ItemStack brass=ItemStack.of(Material.GOLD_NUGGET);
            brass.setData(io.papermc.paper.datacomponent.DataComponentTypes.ITEM_MODEL,net.kyori.adventure.key.Key.key("kestrel:brass"));
            d.setItemStack(brass);
            d.setTeleportDuration(1);
            d.setInterpolationDuration(1);
            d.setBrightness(new Display.Brightness(15,15));
        });
        cases.add(new Casing(entity,start,right.clone().multiply(.10+rng.nextDouble()*.05)
                .add(new Vector(0,.075+rng.nextDouble()*.05,0)).subtract(f.clone().multiply(.035)),clock));
    }
    private void animateBrass() {
        for (var it=cases.iterator();it.hasNext();) {
            Casing c=it.next();
            int t=clock-c.born;
            var pos=c.start.clone().add(c.velocity.clone().multiply(t)).subtract(0,.021*t*t,0);
            if (pos.getY()<80.04 || t>=16 || !c.entity.isValid()) {
                c.entity.remove(); it.remove();
                player.playSound(pos,"kestrel:brass",SoundCategory.PLAYERS,.26f,.92f+rng.nextFloat()*.17f);
            } else {
                c.entity.teleport(pos);
                c.entity.setTransformationMatrix(new Matrix4f().rotateXYZ(.55f*t,.28f*t,.35f*t));
                c.entity.setInterpolationDelay(0);
            }
        }
    }
    void close() {
        plugin.ffa.leave(player);
        closeBench();
        release();
        if (packReady) packReady(false);
        bar.close();
        deck.close();
        for (Casing c:cases) c.entity.remove();
        cases.clear();
    }
}
