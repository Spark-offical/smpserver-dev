package jp.kestrel;

import java.util.List;
import static jp.kestrel.Loadout.Attachment.*;
import static jp.kestrel.Loadout.Part.*;
import static jp.kestrel.Weapon.*;

public final class LoadoutChecks {
    private static void check(boolean valid) {
        if (!valid) throw new AssertionError("Loadout check failed");
    }

    public static void main(String[] args) {
        var kit=new Loadout();
        check(kit.options(AKM,GRIP).isEmpty());
        check(!kit.change(AKM,GRIP,VERTICAL));
        kit.collect(VERTICAL);
        kit.collect(QUICK);
        kit.collect(RED);
        check(kit.options(AKM,GRIP).equals(List.of(VERTICAL)));
        check(kit.options(AWP,LASER).isEmpty());
        check(kit.options(M870,MAG).isEmpty());
        check(!kit.change(G17,GRIP,VERTICAL));
        check(!kit.change(AKM,GRIP,RED));
        check(kit.change(AKM,GRIP,VERTICAL));
        check(kit.count(VERTICAL)==0);
        check(kit.options(AKM,GRIP).equals(List.of(VERTICAL)));
        check(kit.options(MP5,GRIP).isEmpty());
        check(!kit.change(MP5,GRIP,VERTICAL));
        check(!kit.change(AKM,GRIP,QUICK));
        check(kit.equipped(AKM,GRIP)==VERTICAL);
        check(kit.multiplier(AKM,GRIP)==.80f);
        kit.collect(VERTICAL);
        check(kit.options(AKM,GRIP).equals(List.of(VERTICAL)));
        check(!kit.change(AKM,GRIP,VERTICAL));
        check(kit.count(VERTICAL)==1);
        check(kit.change(MP5,GRIP,VERTICAL));
        check(kit.count(VERTICAL)==0);
        check(kit.change(AKM,GRIP,null));
        check(!kit.change(AKM,GRIP,null));
        check(kit.count(VERTICAL)==1);
        check(kit.equipped(MP5,GRIP)==VERTICAL);
        check(kit.multiplier(AKM,GRIP)==1f);
        var training=new Loadout(true);
        check(training.options(AKM,GRIP).equals(List.of(VERTICAL)));
        check(training.options(AKM,LASER).equals(List.of(RED)));
        check(training.options(AKM,MAG).equals(List.of(QUICK)));
        for (Weapon gun:Weapon.ALL) for (Loadout.Part slot:Loadout.Part.values()) {
            var items=training.options(gun,slot);
            check(items.isEmpty()!=slot.fits(gun));
            for (var item:items) {
                check(item.slot==slot && item.fits(gun));
                check(training.change(gun,slot,item));
                check(training.change(gun,slot,null));
            }
        }
        check(training.bag.isEmpty());
        System.out.println("Loadout checks passed");
    }
}
