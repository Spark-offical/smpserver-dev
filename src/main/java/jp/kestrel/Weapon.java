package jp.kestrel;

import java.util.stream.IntStream;
import net.kyori.adventure.key.Key;

/** Weapon identities are stable for the lifetime of this plugin. */
final class Weapon {
    static final Weapon[] ALL=IntStream.range(0,Catalog.DATA.weapons().size())
            .mapToObj(i->new Weapon(i,Catalog.DATA.weapons().get(i))).toArray(Weapon[]::new);
    static final Weapon STARTER=java.util.Arrays.stream(ALL).filter(w->w.spec.starter()).findFirst().orElseThrow();

    final Catalog.Gun spec;
    final int slot;
    final String category, mode;
    final Key model;
    final int capacity, delay, reload;
    final float recoil, tone;
    final double hip, aimed, zoom;

    private Weapon(int index,Catalog.Gun spec) {
        this.spec=spec;
        slot=index;
        category=spec.category();
        mode=spec.mode();
        capacity=spec.capacity();
        delay=spec.delayTicks();
        reload=spec.reloadTicks();
        recoil=spec.recoil();
        tone=spec.tone();
        hip=spec.hipSpread();
        aimed=spec.aimSpread();
        zoom=spec.zoom();
        model=Key.key("kestrel",spec.id());
    }
    @Override public String toString() { return spec.name(); }
    boolean manual() { return mode.equals("PUMP") || mode.equals("BOLT"); }
    boolean auto() { return mode.equals("AUTO"); }
    static Weapon at(int slot) { return ALL[Math.floorMod(slot,ALL.length)]; }
}
