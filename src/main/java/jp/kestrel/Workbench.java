package jp.kestrel;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import jp.kestrel.Loadout.Part;

/** Client-only, camera-relative 3D inspection table. Preview state never changes a gun's stats. */
final class Workbench {
    private static final int WHITE=0xebf6fa, MINT=0x64f4d5, DIM=0xa1bbce, GOLD=0xffba69;
    private static final Display.Brightness LIT=new Display.Brightness(15,15);
    private final Player owner;
    private final ScreenHud hud;
    private final Loadout stock;
    private final Weapon gun;
    private final Part[] slots;
    private final ItemDisplay model;
    private final TextDisplay title,partName,quantity,hint,value,action,state;
    private final TextDisplay[] tabs;
    private final BlockDisplay[] wires;
    private final BlockDisplay meter;
    private int index,age,lastClick=-20,ignoreUntil;
    private boolean compare,committed;
    private int previousCount=-1;
    private float angle=60,tilt=5;

    Workbench(Player p,Weapon gun,Loadout stock,int fov) {
        this.owner=p;
        this.gun=gun;
        this.stock=stock;
        hud=ScreenHud.workbench(p,fov);
        slots=Arrays.stream(Part.values()).filter(part->part.fits(gun)).toArray(Part[]::new);
        for (int i=0;i<slots.length;i++) {
            if (stock.has(gun,slots[i]) || stock.available(slots[i])) { index=i; break; }
        }
        ItemStack panel=ItemStack.of(Material.PAPER);
        panel.setData(DataComponentTypes.ITEM_MODEL,Key.key("kestrel:workbench"));
        var canvas=create(ItemDisplay.class);
        canvas.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
        canvas.setItemStack(panel);
        canvas.setTransformation(frame(0,0,0,544,288,1));
        hud.add(canvas);

        title=label(-89,121,1.23f);
        state=label(179,121,1.1f);
        partName=label(179,77,1.45f);
        quantity=label(179,47,1.01f);
        hint=label(179,10,1.08f);
        value=label(179,-17,1.25f);
        action=label(179,-87,1.04f);
        write(label(0,-133,1.04f),"ホイール  部位変更     左  決定     Q  比較     右 / F  閉じる",WHITE);
        bar(116,-43,126,4,Material.GRAY_CONCRETE);
        meter=bar(116,-43,126,4,Material.CYAN_CONCRETE);
        tabs=new TextDisplay[slots.length];
        wires=new BlockDisplay[slots.length];
        for (int i=0;i<slots.length;i++) {
            Part part=slots[i];
            boolean above=part==Part.LASER;
            int x=part==Part.MAG?4:-179;
            int y=above?83:-84;
            tabs[i]=label(x,y-5,1.07f);
            wires[i]=bar(x,y,1,1,Material.LIGHT_GRAY_CONCRETE);
        }
        model=create(ItemDisplay.class);
        model.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
        model.setInterpolationDuration(2);
        hud.add(model);
        refresh();
        animate();
        hud.tick();
    }

    private <T extends Display> T create(Class<T> type) {
        T d=owner.getWorld().createEntity(owner.getEyeLocation(),type);
        d.setBrightness(LIT);
        return d;
    }
    private static Transformation frame(float x,float y,float z,float w,float h,float d) {
        return new Transformation(new Vector3f(x,y,z),new Quaternionf(),new Vector3f(w,h,d),new Quaternionf());
    }
    private TextDisplay label(float x,float y,float size) {
        var t=create(TextDisplay.class);
        t.setDefaultBackground(false);
        t.setBackgroundColor(Color.fromARGB(0));
        t.setLineWidth(1024);
        t.setShadowed(false);
        float s=size*40;
        t.setTransformation(frame(x,y,2,s,s,s));
        hud.add(t);
        return t;
    }
    private BlockDisplay bar(float x,float y,float w,float h,Material color) {
        var d=create(BlockDisplay.class);
        d.setBlock(color.createBlockData());
        d.setTransformation(frame(x,y,1,w,h,.3f));
        hud.add(d);
        return d;
    }
    private static void write(TextDisplay target,String text,int rgb) {
        target.text(Component.text(text,TextColor.color(rgb)));
    }

    private void animate() {
        Part active=slots[index];
        angle+=(switch(active){case LASER->68;case GRIP->80;case MAG->99;}-angle)*.32f;
        tilt+=((active==Part.LASER?13:-8)-tilt)*.3f;
        float px=switch(gun){case G17->8.4f;case MP5->8.1f;case AWP->6.8f;default->7.2f;};
        // Compress only camera depth. The visible surface stays clear of the backing panel.
        float scale=16*px*(.86f+.14f*Math.min(age/7f,1));
        var rotation=new Quaternionf().rotationXYZ((float)Math.toRadians(tilt),(float)Math.toRadians(angle),0);
        var origin=new Vector3f(-83,gun==Weapon.G17?23:16,23);
        hud.resize(model,new Transformation(origin,new Quaternionf(),new Vector3f(scale,scale,scale*.32f),
                new Quaternionf(rotation).rotateY((float)Math.PI)));
        model.setInterpolationDelay(0);
        for (int i=0;i<slots.length;i++) {
            Part part=slots[i];
            float x=part==Part.MAG?4:-179,y=part==Part.LASER?73:-70;
            Vector3f pin=switch(part) {
                case LASER -> gun==Weapon.G17?new Vector3f(0,-2.4f,-3.7f):new Vector3f(-2,.5f,-8.77f);
                case GRIP -> new Vector3f(0,-4,-9);
                case MAG -> switch(gun){
                    case AKM -> new Vector3f(0,-9,-6.2f);
                    case MP5 -> new Vector3f(0,-8.7f,-4);
                    case G17 -> new Vector3f(0,-7.35f,5);
                    case M249 -> new Vector3f(0,-7,-2.6f);
                    default -> new Vector3f(0,-5,-2);
                };
            };
            pin.rotate(rotation).mul(scale/16).add(origin);
            float dx=pin.x-x,dy=pin.y-y;
            hud.resize(wires[i],new Transformation(new Vector3f(x,y,1.3f),
                    new Quaternionf().rotateZ((float)Math.atan2(dy,dx)),
                    new Vector3f((float)Math.hypot(dx,dy),i==index?1.6f:.8f,.2f),new Quaternionf()));
        }
    }

    private void refresh() {
        Part part=slots[index];
        boolean installed=stock.has(gun,part),canFit=installed||stock.available(part);
        boolean trial=!compare&&!committed;
        var parts=EnumSet.copyOf(stock.mounted.get(gun));
        if (trial) { if (installed) parts.remove(part); else parts.add(part); }
        ItemStack preview=Kit.gun(gun,false);
        Kit.setParts(preview,parts);
        model.setItemStack(preview);
        int count=stock.bag.getOrDefault(part,0);
        previousCount=stock.bag.hashCode();
        write(title,"KESTREL   /   "+gun+"    武器カスタム    "+stock.mounted.get(gun).size()+" / "+slots.length,WHITE);
        write(state,compare?"現在の装備":committed?"変更済み":installed?"取り外しプレビュー":"装着プレビュー",MINT);
        write(partName,part.name,WHITE);
        write(quantity,(installed?"装着中":"標準")+"   /   "+(stock.unlimited()?"試射用":("所持 "+count)),canFit?DIM:GOLD);
        for(int i=0;i<slots.length;i++) {
            Part tab=slots[i];
            boolean on=stock.has(gun,tab);
            write(tabs[i],(i==index?"▶ ":"") +tab.name+"  "+(on?"装着中":stock.available(tab)?"＋":"未所持"),
                    i==index?MINT:on?WHITE:DIM);
            wires[i].setBlock((i==index?Material.CYAN_CONCRETE:Material.GRAY_CONCRETE).createBlockData());
        }
        write(hint,part.effect,DIM);
        String standard=part==Part.MAG?seconds(gun.reload):"100%";
        String improved=switch(part){case LASER->"75%";case GRIP->"80%";case MAG->seconds(Math.round(gun.reload*.75f));};
        String before=installed?improved:standard;
        boolean after=parts.contains(part);
        write(value,trial?before+" → "+(after?improved:standard):before,trial&&!after?GOLD:MINT);
        float fraction=after?(part==Part.GRIP?.80f:.75f):1;
        hud.resize(meter,frame(116,-43,1.5f,126*fraction,4,.3f));
        write(action,compare?"Q  プレビューに戻る":committed?"左  再プレビュー":
                !canFit?"未所持  /  拾って装着":installed?"左  取り外す":"左  装着する",canFit?MINT:GOLD);
    }

    private static String seconds(int ticks) { return String.format(Locale.ROOT,"%.2f秒",ticks/20.0); }
    void scroll(int delta) {
        index=Math.floorMod(index+delta,slots.length);
        compare=committed=false;
        owner.playSound(owner.getLocation(),Sound.UI_BUTTON_CLICK,.20f,1.55f);
        refresh();
    }
    void compare() {
        ignoreUntil=age+5; // Q also generates a swing on vanilla clients.
        if (committed) committed=false;
        else compare=!compare;
        refresh();
    }
    boolean confirm() {
        if (age<ignoreUntil || age-lastClick<7 || age<4) return false;
        lastClick=age;
        Part part=slots[index];
        if (compare||committed) {
            compare=committed=false;
            refresh();
            return false;
        }
        boolean success=stock.change(gun,part,!stock.has(gun,part));
        owner.playSound(owner.getLocation(),success?Sound.ITEM_ARMOR_EQUIP_IRON:Sound.BLOCK_NOTE_BLOCK_BASS,.6f,1.4f);
        committed=success;
        refresh();
        return success;
    }
    void tick() {
        age++;
        if (previousCount!=stock.bag.hashCode()) refresh();
        if (age%2==0) animate();
        hud.tick();
    }
    void close() { hud.clear(); }
}
