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
    // Part order defines the model flags. Attachment names and rarities are independent of slots.
    enum Part {
        GRIP("グリップ","反動",Material.TRIPWIRE_HOOK),
        LASER("レーザー","腰撃ちの散布",Material.REDSTONE_TORCH),
        MAG("マガジン","装填時間",Material.IRON_INGOT);

        final String name,stat;
        final Material icon;
        Part(String name,String stat,Material icon) { this.name=name; this.stat=stat; this.icon=icon; }
        boolean fits(Weapon w) {
            return switch(this) {
                case GRIP -> w==Weapon.AKM || w==Weapon.MP5 || w==Weapon.M249;
                case LASER -> w!=Weapon.AWP;
                case MAG -> w!=Weapon.M870;
            };
        }
    }

    enum Rarity {
        COMMON("コモン",0xe2edf6), RARE("レア",0x77c4ff);
        final String name;
        final int color;
        Rarity(String name,int color) { this.name=name; this.color=color; }
    }

    enum Attachment {
        VERTICAL(Part.GRIP,"V1 グリップ",Rarity.COMMON,20),
        RED(Part.LASER,"L1 赤色レーザー",Rarity.COMMON,25),
        QUICK(Part.MAG,"Q1 クイックマグ",Rarity.COMMON,25);

        final Part slot;
        final String name;
        final Rarity rarity;
        final int reduction;
        Attachment(Part slot,String name,Rarity rarity,int reduction) {
            this.slot=slot;
            this.name=name;
            this.rarity=rarity;
            this.reduction=reduction;
        }
        boolean fits(Weapon gun) { return slot.fits(gun); }
        String effect() { return slot.stat+" −"+reduction+"%"; }
    }

    final EnumSet<Weapon> weapons=EnumSet.of(Weapon.G17);
    final Map<Attachment,Integer> bag=new EnumMap<>(Attachment.class);
    final Map<Weapon,EnumMap<Part,Attachment>> mounted=new EnumMap<>(Weapon.class);
    private final boolean unlimited;
    private int revision;

    Loadout() { this(false); }
    Loadout(boolean unlimited) {
        this.unlimited=unlimited;
        for (Weapon w:Weapon.ALL) mounted.put(w,new EnumMap<>(Part.class));
    }

    boolean unlimited() { return unlimited; }
    int revision() { return revision; }
    Attachment equipped(Weapon gun,Part slot) { return mounted.get(gun).get(slot); }
    float multiplier(Weapon gun,Part slot) {
        Attachment current=equipped(gun,slot);
        return current==null?1f:(100-current.reduction)/100f;
    }
    int count(Attachment item) { return bag.getOrDefault(item,0); }

    // A fitted item belongs to its weapon. Identical loose copies share a row.
    List<Attachment> options(Weapon gun,Part slot) {
        return Arrays.stream(Attachment.values())
                .filter(a->a.slot==slot && a.fits(gun))
                .filter(a->unlimited || a==equipped(gun,slot) || count(a)>0).toList();
    }

    // A null choice means an empty mount. Revalidate before moving either item.
    boolean change(Weapon gun,Part slot,Attachment next) {
        Attachment old=equipped(gun,slot);
        if (old==next || !slot.fits(gun)) return false;
        if (next!=null && (next.slot!=slot || !next.fits(gun) || (!unlimited && count(next)==0))) return false;
        if (!unlimited) {
            if (next!=null) bag.compute(next,(key,n)->n==1?null:n-1);
            if (old!=null) bag.merge(old,1,Integer::sum);
        }
        if (next==null) mounted.get(gun).remove(slot);
        else mounted.get(gun).put(slot,next);
        revision++;
        return true;
    }

    void collect(Attachment item) {
        bag.merge(item,1,Integer::sum);
        revision++;
        if (menu!=null) render();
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
        var current=equipped(editing,selectedSlot);
        option(0,Material.BARRIER,"装備なし",current==null?"現在の設定":current.name+"を外す",NamedTextColor.GOLD);
        option(8,Material.ARROW,"部位選択に戻る",selectedSlot.name,NamedTextColor.WHITE);
        if(page>0) option(3,Material.PAPER,"前のページ","",NamedTextColor.WHITE);
        if((page+1)*PAGE<options.size()) option(5,Material.PAPER,"次のページ","",NamedTextColor.WHITE);
        for(int i=page*PAGE;i<Math.min(options.size(),(page+1)*PAGE);i++) {
            var item=options.get(i);
            option(9+i%PAGE,item.slot.icon,item.name+(item==current?"  装備中":unlimited?"":"  ×"+count(item)),
                    item.rarity.name+"  "+item.effect(),TextColor.color(item.rarity.color));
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
                if (change(editing,selectedSlot,pos==0?null:items.get(i)))
                    p.playSound(p.getLocation(),Sound.ITEM_ARMOR_EQUIP_IRON,.6f,1.4f);
                selectedSlot=null;
            }
        }
        render();
    }
}
