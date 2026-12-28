package jp.kestrel;

import java.util.List;
import jp.kestrel.Loadout.Attachment;
import jp.kestrel.Loadout.Part;

public final class LoadoutChecks {
    private static void check(boolean valid) {
        if (!valid) throw new AssertionError("Loadout check failed");
    }

    public static void main(String[] args) {
        check(Weapon.ALL.length==Catalog.DATA.weapons().size());
        check(Weapon.at(-1)==Weapon.ALL[Weapon.ALL.length-1]);
        check(new Loadout().weapons.equals(java.util.Set.of(Weapon.STARTER)));
        var roster=new Loadout();
        var spare=java.util.Arrays.stream(Weapon.ALL).filter(w->w!=Weapon.STARTER).findFirst().orElseThrow();
        check(!roster.place(1,Weapon.STARTER) && roster.gun(1)==null);
        check(roster.place(1,spare) && roster.gun(1)==spare && roster.gun(0)==Weapon.STARTER);
        check(!roster.place(2,spare));
        roster.weapons.addFirst(spare);
        check(roster.gun(1)==Weapon.STARTER && roster.gun(0)==spare);
        for (var weapon:Weapon.ALL) if (!roster.weapons.contains(weapon)) {
            check(roster.place(0,weapon) && roster.gun(0)==weapon);
            check(roster.weapons.size()==2 && roster.gun(1)==Weapon.STARTER);
        }
        var training=new Loadout(true);
        for (Weapon gun:Weapon.ALL) {
            check(Weapon.at(gun.slot)==gun);
            check(gun.model.value().equals(gun.spec.id()));
            for (Part slot:Part.values()) {
                var available=training.options(gun,slot);
                for (var item:Attachment.ALL) {
                    var kit=new Loadout();
                    check(kit.options(gun,slot).isEmpty());
                    check(!kit.change(gun,slot,item));
                    kit.collect(item);
                    if (slot!=item.slot || !item.spec.weapons().contains(gun.spec.id())) {
                        check(!available.contains(item));
                        check(!kit.change(gun,slot,item) && kit.count(item)==1);
                        continue;
                    }
                    check(available.contains(item) && slot.fits(gun));
                    check(training.change(gun,slot,item));
                    check(training.change(gun,slot,null));
                    check(kit.options(gun,slot).equals(List.of(item)));
                    check(kit.change(gun,slot,item) && kit.count(item)==0);
                    check(kit.options(gun,slot).equals(List.of(item)));
                    check(kit.multiplier(gun,slot)==(100-item.reduction)/100f);
                    for (Weapon other:Weapon.ALL) if (other!=gun) {
                        check(!kit.change(other,slot,item));
                        check(kit.options(other,slot).isEmpty());
                    }
                    // A full pack cannot silently destroy the old part.
                    while (kit.collect(null)) check(kit.used()<=Loadout.LIMIT);
                    check(kit.used()==Loadout.LIMIT && !kit.collect(item));
                    check(!kit.change(gun,slot,null) && kit.equipped(gun,slot)==item);
                    check(kit.discardMounted(gun,slot) && !kit.discardMounted(gun,slot));
                    check(kit.equipLoose(gun,item) && !kit.equipLoose(gun,item));
                    while (kit.take(null)) check(kit.used()>=0);
                    check(kit.used()==0 && kit.meds==0);
                    if (item.mass*2<=Loadout.LIMIT) {
                        check(kit.collect(item));
                        check(!kit.change(gun,slot,item) && kit.count(item)==1);
                        check(kit.options(gun,slot).equals(List.of(item)));
                        check(kit.change(gun,slot,null) && kit.count(item)==2);
                        check(!kit.change(gun,slot,null) && kit.multiplier(gun,slot)==1f);
                    }
                    for (var other:available) if (other!=item) {
                        var swap=new Loadout();
                        check(swap.equipLoose(gun,item));
                        check(swap.collect(other));
                        check(swap.change(gun,slot,other));
                        check(swap.count(item)==1 && swap.count(other)==0 && swap.equipped(gun,slot)==other);
                        check(swap.take(item) && swap.change(gun,slot,null));
                    }
                }
            }
        }
        check(training.bag.isEmpty());
        System.out.println("Loadout checks passed");
    }
}
