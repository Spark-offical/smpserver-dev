package jp.kestrel;

import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Only the ground pickup has an entity. Loose and fitted parts belong to this round. */
final class Loadout {
    enum Part {
        GRIP("グリップ","反動 −20%",Material.TRIPWIRE_HOOK),
        LASER("レーザー","腰撃ちのばらつき −25%",Material.REDSTONE_TORCH),
        MAG("クイックマグ","装填時間 −25%",Material.IRON_INGOT);

        final String name,effect;
        final Material icon;
        Part(String name,String effect,Material icon) { this.name=name; this.effect=effect; this.icon=icon; }
        boolean fits(Weapon w) {
            return switch(this) {
                case GRIP -> w==Weapon.AKM || w==Weapon.MP5 || w==Weapon.M249;
                case LASER -> w!=Weapon.AWP;
                case MAG -> w!=Weapon.M870;
            };
        }
    }

    final EnumSet<Weapon> weapons=EnumSet.of(Weapon.G17);
    final Map<Part,Integer> bag=new EnumMap<>(Part.class);
    final Map<Weapon,EnumSet<Part>> mounted=new EnumMap<>(Weapon.class);
    Inventory menu;
    private Weapon editing;
    private final boolean unlimited;

    Loadout() { this(false); }
    Loadout(boolean unlimited) {
        this.unlimited=unlimited;
        for (Weapon w:Weapon.ALL) mounted.put(w,EnumSet.noneOf(Part.class));
    }

    boolean unlimited() { return unlimited; }
    boolean available(Part part) { return unlimited || bag.getOrDefault(part,0)>0; }
    boolean change(Weapon gun,Part part,boolean equip) {
        if (!part.fits(gun) || has(gun,part)==equip) return false;
        if (equip) {
            if (!available(part)) return false;
            if (!unlimited) bag.merge(part,-1,Integer::sum);
            mounted.get(gun).add(part);
        } else {
            mounted.get(gun).remove(part);
            if (!unlimited) bag.merge(part,1,Integer::sum);
        }
        return true;
    }

    boolean has(Weapon w,Part part) { return mounted.get(w).contains(part); }
    void collect(Part part) {
        bag.merge(part,1,Integer::sum);
        if (menu!=null) render();
    }

    void open(Player p,Weapon gun) {
        p.closeInventory();
        editing=gun;
        menu=Bukkit.createInventory(null,9,Component.text(gun+"  /  装着・取り外し"));
        render();
        p.openInventory(menu);
    }

    private void render() {
        for (Part part:Part.values()) {
            boolean on=has(editing,part), fits=part.fits(editing);
            int count=bag.getOrDefault(part,0);
            var icon=ItemStack.of(fits?part.icon:Material.BARRIER);
            icon.editMeta(meta->{
                meta.displayName(Component.text(part.name+"  "+(on?"装着中":!fits?"非対応":unlimited?"試射用":"所持 "+count),
                        on?NamedTextColor.GREEN:fits&&available(part)?NamedTextColor.AQUA:NamedTextColor.GRAY));
                meta.lore(List.of(Component.text(part.effect),Component.text(!fits?"この銃には装着できません":
                    on?"クリックで取り外す":available(part)?"クリックで装着":"マップ上で拾えます")));
            });
            menu.setItem(2+part.ordinal()*2,icon);
        }
    }

    void toggle(Player p,int slot) {
        for (Part part:Part.values()) {
            if (slot!=2+part.ordinal()*2 || !part.fits(editing)) continue;
            if (!change(editing,part,!has(editing,part))) return;
            p.playSound(p.getLocation(),Sound.ITEM_ARMOR_EQUIP_IRON,.6f,1.4f);
            render();
        }
    }
}
