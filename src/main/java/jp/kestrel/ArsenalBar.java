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
    private static final int STEP=16;
    private final Kestrel plugin;
    private final Player owner;
    private TextDisplay display;
    private int hideAt;
    private enum Mode { AUTO, PIN, SCREEN }
    private Mode mode=Mode.AUTO;
    private boolean loaded;
    private Component overlay;
    private int position, target;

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
        position=target=current.ordinal()*STEP;
        render();
    }

    void slide(Weapon from,Weapon to,int clock) {
        if (!loaded) { show(to,clock); return; }
        if (!visible()) show(from,clock);
        hideAt=clock+70;
        // Keep the in-flight position, including when reversing or wrapping.
        int delta=to.ordinal()-from.ordinal();
        int count=Weapon.ALL.length;
        if (Math.abs(delta)>count/2) delta-=Integer.signum(delta)*count;
        target+=delta*STEP;
    }

    private void advance() {
        int distance=Math.abs(target-position);
        // One notch takes seven ticks. Catch up faster on successive inputs.
        int speed=distance>STEP ? (distance+3)/4 :
                distance==STEP ? 2 : distance>=12 ? 3 : distance>=8 ? 4 :
                distance>=5 ? 3 : distance>=3 ? 2 : 1;
        position+=Integer.signum(target-position)*speed;
        if (position==target) position=target=Math.floorMod(target,STEP*Weapon.ALL.length);
        render();
    }

    // The font in tools/cards.py provides a clipped left/right pair and a
    // partially highlighted card for each sixteenth of a step.
    private static char glyph(int index,int phase,int weapon) {
        int code=0xe100;
        if (phase==0) {
            if (index==2) code+=6;
        } else {
            int base=0xe110+(phase-1)*18;
            code=switch(index) {
                case 0 -> base;
                case 5 -> base+6;
                case 2 -> 0xe110+(STEP-phase-1)*18+12;
                case 3 -> base+12;
                default -> code;
            };
        }
        return (char)(code+weapon);
    }

    private void render() {
        int phase=Math.floorMod(position,STEP);
        int first=Math.floorDiv(position,STEP)-2;
        int count=phase==0?5:6;
        var line=new StringBuilder();
        for (int i=0;i<count;i++) {
            Weapon w=Weapon.at(first+i);
            if (loaded) line.append(glyph(i,phase,w.ordinal()));
            else line.append(i==2?"  [ "+w+" ]  ":" "+w+" ");
        }
        if (mode!=Mode.SCREEN || !loaded) {
            // Vanilla HUD rendering works even if a client replaces core shaders.
            overlay=Component.text(line.toString());
            if (loaded) overlay=overlay.font(FONT);
            owner.sendActionBar(overlay);
            return;
        }
        var glyphs=Component.text().font(FONT);
        for(int i=0;i<count;i++) {
            glyphs.append(Component.text(String.valueOf(line.charAt(i)),TextColor.color(201,i*STEP+phase,241)));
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
        else if (position!=target) advance();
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
