package jp.kestrel;

import java.util.Locale;
import net.kyori.adventure.key.Key;

/** Inventory order and tuning for the range. Times are in game ticks. */
enum Weapon {
    //       class  mag delay reload  fire     recoil  hip    aimed    zoom   tone
    AKM    ("AR",   30,  3,   40,   "AUTO",   1.14f, .005,  .0014,   .48,  .87f),
    MP5    ("SMG",  30,  2,   32,   "AUTO",    .61f, .004,  .0020,   .36, 1.25f),
    M870   ("SG",    6, 15,   52,   "PUMP",   2.10f, .036,  .0230,   .33,  .66f),
    AWP    ("SR",    5, 24,   54,   "BOLT",   2.35f, .028,  .0002,   .89,  .56f),
    M249   ("LMG",  80,  2,   72,   "AUTO",   1.26f, .009,  .0030,   .45,  .77f),
    G17    ("HG",   17,  4,   26,   "SEMI",    .78f, .003,  .0019,   .27, 1.45f);

    static final Weapon[] ALL=values();
    final String category, mode;
    final Key model;
    final int capacity, delay, reload;
    final float recoil, tone;
    final double hip, aimed, zoom;
    Weapon(String category,int capacity,int delay,int reload,String mode,float recoil,
           double hip,double aimed,double zoom,float tone) {
        this.category=category;
        this.mode=mode;
        this.capacity=capacity;
        this.delay=delay;
        this.reload=reload;
        this.recoil=recoil;
        this.hip=hip;
        this.aimed=aimed;
        this.zoom=zoom;
        this.tone=tone;
        model=Key.key("kestrel",name().toLowerCase(Locale.ROOT));
    }
    boolean auto() { return mode.equals("AUTO"); }
    static Weapon at(int slot) { return ALL[Math.floorMod(slot,ALL.length)]; }
}
