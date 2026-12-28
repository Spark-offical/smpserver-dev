package jp.kestrel;

import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** The same named attachment travels from the ground to the bag, weapon and back. */
final class Loadout {
    static final int LIMIT=12, MED_MASS=3;

    // Part order defines the model flags. Attachment names and rarities are independent of slots.
    enum Part {
        GRIP("グリップ","反動",Material.TRIPWIRE_HOOK),
        LASER("レーザー","腰撃ちの散布",Material.REDSTONE_TORCH),
        MAG("マガジン","装填時間",Material.IRON_INGOT);

        final String name,stat;
        final Material icon;
        Part(String name,String stat,Material icon) { this.name=name; this.stat=stat; this.icon=icon; }
        boolean fits(Weapon w) {
            return w.spec.slots().contains(name().toLowerCase(Locale.ROOT));
        }
    }

    static final class Attachment {
        static final List<Attachment> ALL=Catalog.DATA.attachments().stream().map(Attachment::new).toList();
        final Catalog.Accessory spec;
        final Part slot;
        final String name;
        final String rarity;
        final int color, reduction, mass;
        private Attachment(Catalog.Accessory spec) {
            this.spec=spec;
            slot=Part.valueOf(spec.slot().toUpperCase(Locale.ROOT));
            name=spec.name();
            rarity=spec.rarity().name();
            color=Integer.parseInt(spec.rarity().color().substring(1),16);
            reduction=spec.reduction();
            mass=spec.mass();
        }
        boolean fits(Weapon gun) { return slot.fits(gun) && spec.weapons().contains(gun.spec.id()); }
        String effect() { return slot.stat+" −"+reduction+"%"; }
    }

    final LinkedHashSet<Weapon> weapons=new LinkedHashSet<>(List.of(Weapon.STARTER));
    final Map<Attachment,Integer> bag=new HashMap<>();
    int meds;
    final Map<Weapon,EnumMap<Part,Attachment>> mounted=new HashMap<>();
    private final boolean unlimited;
    private int revision;

    Loadout() { this(false); }
    Loadout(boolean unlimited) {
        this.unlimited=unlimited;
        for (Weapon w:Weapon.ALL) mounted.put(w,new EnumMap<>(Part.class));
    }

    Weapon gun(int index) {
        if (index<0 || index>=weapons.size()) return null;
        return index==0?weapons.getFirst():weapons.getLast();
    }

    // A round uses two compact hotbar positions, independent of the range catalog order.
    boolean place(int index,Weapon next) {
        if (index<0 || index>1 || weapons.contains(next) || next==null) return false;
        Weapon other=gun(1-index);
        weapons.clear();
        if (index==1 && other!=null) weapons.add(other);
        weapons.add(next);
        if (index==0 && other!=null) weapons.add(other);
        changed();
        return true;
    }

    boolean unlimited() { return unlimited; }
    int revision() { return revision; }
    Attachment equipped(Weapon gun,Part slot) { return mounted.get(gun).get(slot); }
    float multiplier(Weapon gun,Part slot) {
        Attachment current=equipped(gun,slot);
        return current==null?1f:(100-current.reduction)/100f;
    }
    // Only loose items use space. A null loose item denotes one first aid kit.
    int count(Attachment item) { return item==null?meds:bag.getOrDefault(item,0); }
    int used() {
        int total=meds*MED_MASS;
        for (var entry:bag.entrySet()) total+=entry.getKey().mass*entry.getValue();
        return total;
    }

    private void changed() {
        revision++;
        if (menu!=null) render();
    }

    boolean collect(Attachment item) {
        if (!unlimited && used()+(item==null?MED_MASS:item.mass)>LIMIT) return false;
        if (item==null) meds++;
        else bag.merge(item,1,Integer::sum);
        changed();
        return true;
    }

    private void removeCopy(Attachment item) {
        bag.compute(item,(key,n)->n==1?null:n-1);
    }

    boolean take(Attachment item) {
        if (count(item)==0) return false;
        if (item==null) meds--;
        else removeCopy(item);
        changed();
        return true;
    }

    // A fitted item belongs to its weapon. Identical loose copies share a row.
    List<Attachment> options(Weapon gun,Part slot) {
        return Attachment.ALL.stream()
                .filter(a->a.slot==slot && a.fits(gun))
                .filter(a->unlimited || a==equipped(gun,slot) || count(a)>0).toList();
    }

    // A null choice means an empty mount. Revalidate before moving either item.
    boolean change(Weapon gun,Part slot,Attachment next) {
        return replace(gun,slot,next,false);
    }

    // The caller consumes the ground pickup only on success.
    boolean equipLoose(Weapon gun,Attachment item) {
        return item!=null && replace(gun,item.slot,item,true);
    }

    private boolean replace(Weapon gun,Part slot,Attachment next,boolean fromGround) {
        Attachment old=equipped(gun,slot);
        if (old==next || !slot.fits(gun)) return false;
        if (next!=null && (next.slot!=slot || !next.fits(gun))) return false;
        if (!unlimited) {
            boolean fromBag=next!=null && !fromGround;
            if (fromBag && count(next)==0) return false;
            int after=used()-(fromBag?next.mass:0)+(old==null?0:old.mass);
            if (after>LIMIT) return false;
            if (fromBag) removeCopy(next);
            if (old!=null) bag.merge(old,1,Integer::sum);
        }
        if (next==null) mounted.get(gun).remove(slot);
        else mounted.get(gun).put(slot,next);
        changed();
        return true;
    }

    boolean discardMounted(Weapon gun,Part slot) {
        if (mounted.get(gun).remove(slot)==null) return false;
        changed();
        return true;
    }

    // The vanilla inventory fallback uses the same ownership and compatibility checks.
    Inventory menu;
    private Weapon editing;
    private Part selectedSlot;
    private int page;
    private static final int PAGE=18;
    void open(Player p,Weapon gun) {
        p.closeInventory();
        editing=gun;
        selectedSlot=null;
        menu=Bukkit.createInventory(null,27,Component.text(gun+"  /  武器カスタム"));
        render();
        p.openInventory(menu);
    }

    private void option(int pos,Material icon,String label,String detail,TextColor color) {
        var stack=ItemStack.of(icon);
        stack.editMeta(meta->{
            meta.displayName(Component.text(label,color));
            meta.lore(List.of(Component.text(detail,NamedTextColor.GRAY)));
        });
        menu.setItem(pos,stack);
    }
    private void render() {
        menu.clear();
        if (selectedSlot==null) {
            for (Part slot:Part.values()) {
                if (!slot.fits(editing)) continue;
                var on=equipped(editing,slot);
                option(11+slot.ordinal()*2,slot.icon,slot.name+"  /  "+(on==null?"装備なし":on.name),
                        "クリックで一覧を開く",on==null?NamedTextColor.WHITE:NamedTextColor.GREEN);
            }
            return;
        }
        var options=options(editing,selectedSlot);
        page=Math.min(page,Math.max(0,options.size()-1)/PAGE);
        var current=equipped(editing,selectedSlot);
        option(0,Material.BARRIER,"装備なし",current==null?"現在の設定":current.name+"を外す",NamedTextColor.GOLD);
        option(8,Material.ARROW,"部位選択に戻る",selectedSlot.name,NamedTextColor.WHITE);
        if(page>0) option(3,Material.PAPER,"前のページ","",NamedTextColor.WHITE);
        if((page+1)*PAGE<options.size()) option(5,Material.PAPER,"次のページ","",NamedTextColor.WHITE);
        for(int i=page*PAGE;i<Math.min(options.size(),(page+1)*PAGE);i++) {
            var item=options.get(i);
            option(9+i%PAGE,item.slot.icon,item.name+(item==current?"  装備中":unlimited?"":"  ×"+count(item)),
                    item.rarity+"  "+item.effect(),TextColor.color(item.color));
        }
    }

    void toggle(Player p,int pos) {
        if (pos<0 || pos>=menu.getSize()) return;
        if (selectedSlot==null) {
            for (Part slot:Part.values()) if (pos==11+slot.ordinal()*2 && slot.fits(editing)) {
                selectedSlot=slot;
                page=0;
            }
        } else {
            var items=options(editing,selectedSlot);
            int i=page*PAGE+pos-9;
            if (pos==8) selectedSlot=null;
            else if (pos==3 && page>0) page--;
            else if (pos==5 && (page+1)*PAGE<items.size()) page++;
            else if (pos==0 || pos>=9 && i<items.size()) {
                var next=pos==0?null:items.get(i);
                if (change(editing,selectedSlot,next))
                    p.playSound(p.getLocation(),Sound.ITEM_ARMOR_EQUIP_IRON,.6f,1.4f);
                else if (equipped(editing,selectedSlot)!=next)
                    p.sendMessage("バックパックの空きが足りません。");
                selectedSlot=null;
            }
        }
        render();
    }
}
