package jp.kestrel;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Five cards centred on the selected hotbar slot. One private display per player. */
final class ArsenalBar {
    private static final Key FONT=Key.key("kestrel","arsenal");
    private final Kestrel plugin;
    private final Player owner;
    private TextDisplay display;
    private int hideAt;
    private boolean pinned;

    ArsenalBar(Kestrel plugin,Player owner) {
        this.plugin=plugin;
        this.owner=owner;
    }

    void toggle(Weapon current,int clock) {
        pinned=!pinned;
        if (pinned) show(current,clock);
        else close();
        owner.sendMessage(pinned?"武器選択バーを固定しました。":"持ち替え時のみ表示します。");
    }

    void show(Weapon current,int clock) {
        hideAt=clock+48;
        var glyphs=Component.text().font(FONT);
        for(int i=0;i<5;i++) {
            int weapon=Weapon.at(current.ordinal()+i-2).ordinal();
            // PUA rows contain idle and active artwork in Weapon order.
            char glyph=(char)(0xe100+weapon+(i==2?Weapon.ALL.length:0));
            glyphs.append(Component.text(String.valueOf(glyph),TextColor.color(201,i,241)));
        }
        if (display==null || !display.isValid()) {
            owner.sendActionBar(Component.empty());
            display=owner.getWorld().spawn(owner.getEyeLocation(),TextDisplay.class,d->{
                d.setVisibleByDefault(false);
                d.setPersistent(false);
                d.setDefaultBackground(false);
                d.setBackgroundColor(Color.fromARGB(0,0,0,0));
                d.setLineWidth(2048);
                d.setSeeThrough(true);
                d.setShadowed(false);
                d.setTransformation(new Transformation(new Vector3f(),new Quaternionf(),
                        new Vector3f(.0001f),new Quaternionf()));
                d.text(glyphs.build());
            });
            owner.showEntity(plugin,display);
        } else display.text(glyphs.build());
    }

    void tick(int clock) {
        if (display==null) return;
        if (!pinned && clock>=hideAt) close();
        else if (clock%10==0 && display.getLocation().distanceSquared(owner.getLocation())>64)
            display.teleport(owner.getEyeLocation());
    }

    boolean visible() { return display!=null; }

    void close() {
        if (display!=null) display.remove();
        display=null;
    }
}
