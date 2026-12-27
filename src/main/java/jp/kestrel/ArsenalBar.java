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

/** Five cards centred on the selected slot, visible only to the owner. */
final class ArsenalBar {
    private static final Key FONT=Key.key("kestrel","arsenal");
    private final Kestrel plugin;
    private final Player owner;
    private TextDisplay display;
    private int hideAt;
    private enum Mode { AUTO, PIN, SCREEN }
    private Mode mode=Mode.AUTO;
    private boolean loaded;
    private Component overlay;

    ArsenalBar(Kestrel plugin,Player owner) {
        this.plugin=plugin;
        this.owner=owner;
    }

    void configure(String option,Weapon current,int clock) {
        switch(option) {
            case "" -> mode=Mode.PIN;
            case "auto" -> mode=Mode.AUTO;
            case "screen" -> mode=Mode.SCREEN;
            default -> { owner.sendMessage("/guns [auto|screen]"); return; }
        }
        close();
        show(current,clock);
        owner.sendMessage(switch(mode) {
            case PIN -> "画面下中央、ホットバーの上に武器選択バーを固定しました。/guns auto で自動非表示。";
            case AUTO -> "持ち替え時に武器選択バーを表示します。";
            case SCREEN -> "Screen UI で表示します。見えない場合は /guns で通常表示に戻せます。";
        });
    }

    void packLoaded(Weapon current,int clock) {
        loaded=true;
        close();
        show(current,clock);
        hideAt=clock+160;
    }

    void show(Weapon current,int clock) {
        hideAt=clock+70;
        if (mode!=Mode.SCREEN || !loaded) {
            // Vanilla HUD rendering works even if a client replaces core shaders.
            var line=new StringBuilder();
            for(int i=-2;i<=2;i++) {
                Weapon w=Weapon.at(current.ordinal()+i);
                if (loaded) line.append((char)(0xe100+w.ordinal()+(i==0?Weapon.ALL.length:0)));
                else line.append(i==0?"  [ "+w+" ]  ":" "+w+" ");
            }
            overlay=Component.text(line.toString());
            if (loaded) overlay=overlay.font(FONT);
            owner.sendActionBar(overlay);
            return;
        }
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
        if (!visible()) return;
        if (mode==Mode.AUTO && clock>=hideAt) close();
        else if (clock%15==0 && overlay!=null) owner.sendActionBar(overlay);
        else if (clock%10==0 && display!=null && display.getLocation().distanceSquared(owner.getLocation())>64)
            display.teleport(owner.getEyeLocation());
    }

    boolean visible() { return display!=null || overlay!=null; }

    void close() {
        if (display!=null) display.remove();
        display=null;
        if (overlay!=null && owner.isOnline()) owner.sendActionBar(Component.empty());
        overlay=null;
    }
}
