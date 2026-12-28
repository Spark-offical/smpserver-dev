package jp.kestrel;

import java.util.*;
import jp.kestrel.BattleRoyale.Pickup;
import jp.kestrel.Loadout.Attachment;
import jp.kestrel.Loadout.Part;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Selection is only a reference. Nothing leaves its source until a legal second click. */
final class BagMenu extends ScreenPanel {
    private static final int PAGE=6, BAG=6, EQUIP=12, BIN=20, EXIT=21;
    private static final int RED=0xff8e86;
    private final Shooter shooter;
    private final BattleRoyale battle;
    private final Loadout kit;
    private final int[] scroll=new int[2];
    private final Entry[] cells=new Entry[BIN];
    private List<Pickup> ground=List.of();
    private int bagCount,hp,revision,hover=-1,messageUntil;
    private String message="";
    private Entry held;
    final Inventory fallback;
    boolean closingInventory;
    private final Row[] rows=new Row[BIN];
    private final TextDisplay[] mounts=new TextDisplay[BIN];
    private TextDisplay status,near,capacity,tip,trash;
    private ItemDisplay arrow,ghost,meter;

    private enum Source { GROUND, BAG, WEAPON, MOUNT }
    // For a mounted part, gun is the owning weapon. Null part on a loose stack means first aid.
    private record Entry(Source source,Pickup pickup,Weapon gun,Attachment part) {
        boolean weapon() { return gun!=null && part==null; }
        boolean med() { return gun==null && part==null; }
        int color() { return weapon()?GOLD:med()?MINT:part.color; }
        String name() { return weapon()?gun.toString():med()?"救急キット":part.name; }
        ItemStack icon() {
            if (weapon()) return Kit.gun(gun,false);
            return ItemStack.of(med()?Material.GOLDEN_APPLE:part.slot.icon);
        }
    }

    BagMenu(Player player,Shooter shooter,BattleRoyale battle,int fov,boolean packed) {
        super(player,fov,packed);
        this.shooter=shooter;
        this.battle=battle;
        kit=shooter.kit;
        pointer.snap(262,79);
        fallback=packed?null:Bukkit.createInventory(null,54,Component.text("周辺   /   バッグ   /   装備"));
        if (packed) layout();
        refresh();
        if (packed) hud.tick();
        else player.openInventory(fallback);
    }

    private void refresh() {
        ground=battle.nearby(owner);
        hp=battle.hp(owner);
        revision=kit.revision();
        var loose=new ArrayList<Entry>();
        for (var part:Attachment.ALL) if (kit.count(part)>0) loose.add(new Entry(Source.BAG,null,null,part));
        if (kit.meds>0) loose.add(new Entry(Source.BAG,null,null,null));
        bagCount=loose.size();
        scroll[0]=Math.min(scroll[0],Math.max(0,ground.size()-PAGE));
        scroll[1]=Math.min(scroll[1],Math.max(0,bagCount-PAGE));
        Arrays.fill(cells,null);
        for (int i=0;i<PAGE;i++) {
            if (scroll[0]+i<ground.size()) {
                Pickup pick=ground.get(scroll[0]+i);
                cells[i]=new Entry(Source.GROUND,pick,pick.gun(),pick.part());
            }
            if (scroll[1]+i<bagCount) cells[BAG+i]=loose.get(scroll[1]+i);
        }
        for (int i=0;i<2;i++) {
            var gun=kit.gun(i);
            if (gun==null) continue;
            int pos=EQUIP+i*4;
            cells[pos]=new Entry(Source.WEAPON,null,gun,null);
            for (Part slot:Part.values()) {
                var part=kit.equipped(gun,slot);
                if (part!=null) cells[pos+1+slot.ordinal()]=new Entry(Source.MOUNT,null,gun,part);
            }
        }
        if (held!=null && held.pickup!=null && !ground.contains(held.pickup)) {
            held=null;
            notice("物資がなくなりました");
        }
        render();
    }

    private void notice(String text) { message=text; messageUntil=age+28; }

    private int hit() {
        if (pointer.over(495,16,86,24)) return EXIT;
        if (pointer.over(444,267,158,26)) return BIN;
        for (int i=0;i<PAGE;i++) {
            int y=79+29*i;
            if (pointer.over(90,y,158,26)) return i;
            if (pointer.over(262,y,158,26)) return BAG+i;
        }
        if (held!=null && pointer.over(262,151,158,174)) return BAG;
        for (int i=0;i<2;i++) {
            if (pointer.over(444,79+87*i,158,26)) return EQUIP+4*i;
            for (int j=0;j<3;j++) if (pointer.over(444,104+87*i+16*j,158,15)) return EQUIP+4*i+j+1;
        }
        return -1;
    }

    private boolean isGunRow(int cell) { return cell>=EQUIP && cell<BIN && (cell-EQUIP)%4==0; }

    // Return the reason a move would be rejected, for both target highlights and clicks.
    private String blocked(int target) {
        if (target==BIN) {
            if (held.source==Source.GROUND) return "すでに地面にあります";
            if (held.weapon() && kit.weapons.size()==1) return "最後の1丁は残してください";
            return null;
        }
        if (target<BAG) return "捨てるには右下のゴミ箱へ";
        if (target<EQUIP) {
            if (held.weapon()) return "銃は右側の武器枠へ";
            if (held.source==Source.BAG) return "右側の武器を選択";
            return kit.used()+(held.med()?Loadout.MED_MASS:held.part.mass)>Loadout.LIMIT?"バッグの容量不足":null;
        }
        if (held.med()) return "救急キットはバッグで使用";
        Weapon gun=kit.gun((target-EQUIP)/4);
        if (held.weapon()) {
            if (!isGunRow(target)) return "武器名の枠を選択";
            if (held.source==Source.WEAPON) return gun==null?"空き枠です":null;
            return kit.weapons.contains(held.gun)?"同じ銃は1丁まで":null;
        }
        if (gun==null || !held.part.fits(gun)) return "この武器には装着できません";
        if (!isGunRow(target) && (target-EQUIP)%4!=held.part.slot.ordinal()+1) return "対応する部位を選択";
        var old=kit.equipped(gun,held.part.slot);
        if (old==held.part) return "すでに装着中です";
        int after=kit.used()+(old==null?0:old.mass)-(held.source==Source.BAG?held.part.mass:0);
        return after>Loadout.LIMIT?"外すパーツの空きがありません":null;
    }

    private boolean transfer(int target) {
        if (target==BIN) {
            if (held.weapon()) return battle.discardGun(owner,held.gun);
            if (held.source==Source.MOUNT) {
                if (!kit.discardMounted(held.gun,held.part.slot)) return false;
                shooter.syncGuns(null,0);
            } else if (!kit.take(held.part)) return false;
            battle.discard(owner,held.part);
            return true;
        }
        int dst=target<EQUIP?-1:(target-EQUIP)/4;
        if (held.source==Source.GROUND) return battle.claim(owner,held.pickup,dst);
        if (held.source==Source.WEAPON) {
            kit.weapons.addFirst(kit.gun(1));
        } else if (dst<0) {
            if (!kit.change(held.gun,held.part.slot,null)) return false;
        } else if (held.source==Source.MOUNT) {
            if (kit.equipped(held.gun,held.part.slot)!=held.part || !kit.equipLoose(kit.gun(dst),held.part)) return false;
            kit.discardMounted(held.gun,held.part.slot);
        } else if (!kit.change(kit.gun(dst),held.part.slot,held.part)) return false;
        shooter.syncGuns(null,0);
        return true;
    }

    private void click(int pos) {
        if (pos<0 || pos>BIN) return;
        Entry entry=pos<BIN?cells[pos]:null;
        messageUntil=0;
        if (held==null) {
            if (entry==null) return;
            held=entry;
            owner.playSound(owner.getLocation(),Sound.UI_BUTTON_CLICK,.35f,1.4f);
        } else if (held.equals(entry)) {
            if (held.source==Source.BAG && held.med()) notice(battle.heal(owner)?"HPを回復しました":"HPは満タンです");
            held=null;
        } else {
            String problem=blocked(pos);
            if (problem!=null) {
                notice(problem);
                owner.playSound(owner.getLocation(),Sound.BLOCK_NOTE_BLOCK_BASS,.4f,1.2f);
            } else {
                if (transfer(pos)) owner.playSound(owner.getLocation(),Sound.ITEM_ARMOR_EQUIP_IRON,.5f,1.3f);
                else notice("物資を移動できませんでした");
                held=null;
            }
        }
        refresh();
    }

    Click confirm() {
        if (fallback!=null || age<4 || age<ignoreUntil || age-lastClick<4) return Click.NONE;
        lastClick=age;
        move();
        if (hover==EXIT) return Click.CLOSE;
        click(hover);
        return Click.NONE;
    }
    boolean back() {
        int gap=age-lastBack;
        lastBack=age;
        if (gap<=5) return false;
        if (held==null) return true;
        held=null;
        messageUntil=0;
        ignoreUntil=age+3;
        render();
        return false;
    }
    void scroll(int delta) {
        int col=pointer.x<176?0:1;
        scroll[col]=Math.clamp(scroll[col]+delta,0,Math.max(0,(col==0?ground.size():bagCount)-PAGE));
        refresh();
    }
    private void move() {
        if (!pointer.move(owner.getYaw(),owner.getPitch())) return;
        if (hit()!=hover) render();
        else drawArrow();
    }
    void tick() {
        age++;
        if (hud!=null) move();
        if (age%4==0 && (revision!=kit.revision() || hp!=battle.hp(owner) || !battle.nearby(owner).equals(ground))) refresh();
        else if (age==messageUntil) render();
        if (hud!=null) hud.tick();
    }
    void close() {
        super.close();
        if (fallback!=null && !closingInventory && owner.getOpenInventory().getTopInventory().equals(fallback))
            owner.closeInventory();
    }

    private final class Row {
        final ItemDisplay panel,icon;
        final TextDisplay name,tag;
        Row(int x,int y) {
            panel=image(x,y,158,26,1,null);
            icon=image(x-62,y,17,17,4,null);
            icon.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GUI);
            name=label(x-3,y,.94f);
            tag=label(x+58,y,.84f);
        }
    }
    private void layout() {
        image(272,144,544,288,0,"bag_board");
        write(label(86,16,1.17f),"DEPOT  /  バッグ",WHITE);
        status=label(290,16,1.05f);
        write(label(495,16,1),"F   閉じる",WHITE);
        near=label(90,49,1.02f);
        capacity=label(262,49,1.02f);
        meter=image(184,64,1,2,1,"bag_meter");
        write(label(444,49,1.02f),"装備    /    1・2 で切替",WHITE);
        for (int i=0;i<EQUIP;i++) rows[i]=new Row(i<BAG?90:262,79+i%6*29);
        for (int i=0;i<2;i++) {
            int start=EQUIP+4*i;
            rows[start]=new Row(444,79+87*i);
            for (int j=0;j<3;j++) mounts[start+1+j]=label(444,104+i*87+j*16,.95f);
        }
        tip=label(182,267,.97f);
        trash=label(455,267,1.03f);
        ghost=image(0,0,16,16,4,null);
        ghost.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GUI);
        arrow=image(0,0,14,18,1,"bench_pointer");
    }

    private void drawArrow() {
        hud.pointer(arrow,pointer.x,pointer.y);
        if (held!=null) hud.dragIcon(ghost,pointer.x,pointer.y);
    }

    private String hint() {
        if (age<messageUntil) return message;
        if (held==null) {
            if (hover>=0 && hover<BIN && cells[hover]!=null) {
                var entry=cells[hover];
                if (entry.weapon()) return entry.source==Source.GROUND?"左クリックで持つ   →   武器枠へ":"左クリックで持つ   →   入替・破棄";
                if (entry.med()) return entry.source==Source.BAG?"同じ行を2回クリックで HP +35":"バッグへ移動    /    重さ 3";
                return entry.part.rarity+"    "+entry.part.effect()+"    /    重さ "+entry.part.mass;
            }
            return "左クリックで持つ・置く    /    ホイールで一覧移動";
        }
        if (held.source==Source.BAG && held.med()) return "同じ行をクリックで回復   /   右で取消";
        if (hover==BIN && blocked(BIN)==null) return held.weapon()?"銃と装着パーツを足元に落とす":"足元に1個落とす";
        if (hover>=0 && hover<BIN && held.equals(cells[hover])) return "左クリックで選択解除    /    右で取消";
        if (hover>=BAG && hover<=BIN && blocked(hover)!=null) return blocked(hover);
        if (held.weapon()) return held.source==Source.GROUND?"武器枠に置くと元の銃とパーツは地面へ":"もう一方の枠で入替   /   右で取消";
        return "バッグか銃をクリックで移動   /   右で取消";
    }

    private String page(int col,int size) {
        return size>PAGE?(scroll[col]+1)+"–"+(scroll[col]+PAGE)+"/"+size:"";
    }

    private void render() {
        if (fallback!=null) { renderInventory(); return; }
        hover=hit();
        write(status,held==null?"HP  "+hp+"    /    左クリックで選択":held.name()+"   →   移動先を選択",held==null?DIM:GOLD);
        write(near,"周辺  "+ground.size()+"     "+page(0,ground.size()),WHITE);
        write(capacity,"バッグ   "+kit.used()+" / "+Loadout.LIMIT+"   "+page(1,bagCount),MINT);
        float width=156f*kit.used()/Loadout.LIMIT;
        hud.resize(meter,frame(184+width/2-272,80,1,Math.max(.01f,width),2,1));
        for (int i=0;i<BIN;i++) {
            Entry e=cells[i];
            boolean focus=i==hover,selected=e!=null && e.equals(held);
            boolean valid=held!=null && i>=BAG && !selected && blocked(i)==null;
            if (mounts[i]!=null) {
                Weapon w=kit.gun((i-EQUIP)/4);
                var slot=Part.values()[(i-EQUIP)%4-1];
                String text=w==null?"":!slot.fits(w)?slot.name+"   ─":e==null?slot.name+"   空き":slot.name+"    "+e.name();
                write(mounts[i],text,selected?GOLD:valid?MINT:focus?WHITE:e==null?DIM:e.color());
                continue;
            }
            boolean active=isGunRow(i) && e!=null && e.gun==shooter.current();
            Row row=rows[i];
            String style=selected?"selected":valid?"target":focus && held!=null?"denied":
                    focus?"hover":active?"current":isGunRow(i)?"slot":"row";
            texture(row.panel,"bag_"+style);
            ItemStack icon=e==null?ItemStack.empty():e.icon();
            if (isGunRow(i) && e!=null) Kit.setParts(icon,kit.mounted.get(e.gun));
            row.icon.setItemStack(icon);
            String empty=isGunRow(i)?"空き枠":i==0?"周辺に物資なし":i==BAG?"ここに収納":"";
            String text=e==null?empty:e.name();
            if (isGunRow(i)) text=(i==EQUIP?"1  ":"2  ")+text;
            write(row.name,text,e==null?DIM:e.color());
            String tag=e==null?"":isGunRow(i)?(active?"使用中":shooter.rounds(e.gun)+"発"):
                    i>=BAG?"×"+kit.count(e.part):e.weapon()?e.gun.category:e.med()?"+35":e.part.rarity;
            write(row.tag,tag,active?MINT:DIM);
        }
        write(tip,hint(),age<messageUntil?GOLD:WHITE);
        write(trash,"ここに捨てる",hover==BIN?WHITE:RED);
        texture(arrow,hover<0?"bench_pointer":"bench_pointer_hot");
        ghost.setItemStack(held==null?ItemStack.empty():held.icon());
        drawArrow();
    }

    // The fallback maps chest slots to the exact same two-click operations.
    private static final int[] SLOTS={9,10,18,19,27,28,12,13,21,22,30,31,15,24,33,42,16,25,34,43,52};
    private void option(int pos,ItemStack stack,String name,int color) {
        stack.editMeta(m->m.displayName(Component.text(name,TextColor.color(color))));
        fallback.setItem(pos,stack);
    }
    private void renderInventory() {
        option(0,ItemStack.of(Material.COMPASS),"周辺 "+page(0,ground.size()),WHITE);
        option(3,ItemStack.of(Material.CHEST),"バッグ "+kit.used()+"/"+Loadout.LIMIT+" "+page(1,bagCount),MINT);
        option(6,ItemStack.of(Material.IRON_SWORD),"装備   1 / 2",WHITE);
        option(49,ItemStack.of(Material.PAPER),(held==null?"":held.name()+"  ")+hint(),GOLD);
        for (int slot:new int[]{36,37,39,40}) option(slot,ItemStack.of(Material.ARROW),slot%9%3==0?"前へ":"次へ",WHITE);
        for (int i=0;i<=BIN;i++) {
            Entry e=i<BIN?cells[i]:null;
            String empty=i==BIN?"捨てる":i<EQUIP?i<BAG?"周辺":"収納":isGunRow(i)?"武器枠":Part.values()[(i-EQUIP)%4-1].name;
            String name=e==null?empty:e.name()+(i>=BAG && i<EQUIP?" ×"+kit.count(e.part):"");
            option(SLOTS[i],e==null?ItemStack.of(i==BIN?Material.BARRIER:Material.GRAY_STAINED_GLASS_PANE):e.icon(),
                    e!=null && e.equals(held)?"選択中  "+name:name,i==BIN?RED:e==null?DIM:e.color());
        }
    }
    void inventoryClick(int raw,boolean right) {
        if (right) { held=null; render(); return; }
        if (raw==36 || raw==37 || raw==39 || raw==40) {
            pointer.x=raw<39?90:262;
            scroll(raw%9%3==0?-PAGE:PAGE);
            return;
        }
        for (int i=0;i<SLOTS.length;i++) if (SLOTS[i]==raw) { click(i); return; }
    }
}
