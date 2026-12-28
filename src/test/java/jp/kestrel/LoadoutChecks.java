package jp.kestrel;

import jp.kestrel.Loadout.Attachment;
import jp.kestrel.Loadout.Part;

public final class LoadoutChecks {
    private static void check(boolean valid) {
        if (!valid) throw new AssertionError("Loadout check failed");
    }

    public static void main(String[] args) {
        check(Weapon.ALL.length==Catalog.DATA.weapons().size());
        check(Weapon.at(-1)==Weapon.ALL[Weapon.ALL.length-1]);
        var training=new Loadout();
        var otherPlayer=new Loadout();
        for (Weapon gun:Weapon.ALL) {
            check(Weapon.at(gun.slot)==gun);
            check(gun.model.value().equals(gun.spec.id()));
            for (Part slot:Part.values()) {
                var available=training.options(gun,slot);
                for (var item:Attachment.ALL) {
                    boolean fits=item.slot==slot && slot.fits(gun) && item.spec.weapons().contains(gun.spec.id());
                    check(available.contains(item)==fits);
                    check(training.change(gun,slot,item)==fits);
                    if (!fits) continue;
                    check(!training.change(gun,slot,item));
                    check(training.equipped(gun,slot)==item);
                    check(otherPlayer.equipped(gun,slot)==null);
                    check(training.multiplier(gun,slot)==(100-item.reduction)/100f);
                    for (Weapon other:Weapon.ALL) if (other!=gun && item.fits(other)) {
                        check(training.change(other,slot,item));
                        check(training.change(other,slot,null));
                        check(training.equipped(gun,slot)==item);
                    }
                    check(training.change(gun,slot,null));
                    check(training.multiplier(gun,slot)==1f);
                    check(training.options(gun,slot).equals(available));
                }
            }
        }
    }
}
