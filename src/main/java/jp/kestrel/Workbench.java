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
    private static final int INK=0x0b1923;
    private final TextDisplay count,partName,quantity,hint,before,after,action,state,change,compareKey,trialLabel;
    private final TextDisplay[] names,status;
    private final ItemDisplay[] cards;
    private final ItemDisplay button,trialBanner;
    private final BlockDisplay[] wires;
    private final BlockDisplay meter,nextMeter;
    private int index,age,lastClick=-20,ignoreUntil;
    private boolean trial;
    private int previousCount=-1;
    private float angle=60,tilt=5;

    Workbench(Player p,Weapon gun,Loadout stock,int fov) {
        this.owner=p;
        this.gun=gun;
        this.stock=stock;
        hud=ScreenHud.workbench(p,fov);
        slots=Arrays.stream(Part.values()).filter(part->part.fits(gun)).toArray(Part[]::new);
        for (int i=0;i<slots.length;i++) {
            if (stock.has(gun,slots[i])) { index=i; break; }
            if (!stock.available(slots[index]) && stock.available(slots[i])) index=i;
        }
        image(272,144,544,288,0,slots.length>1?"workbench":"workbench_single");
        write(label(102,16,1.35f),gun+"   /   武器カスタム",WHITE);
        count=label(278,16,1.17f);
        state=label(451,16,1.15f);

        // The right column always distinguishes what is fitted from what a click would change.
        partName=label(451,60,1.55f);
        quantity=label(451,90,1.03f);
        write(label(412,126,1.04f),"現在",DIM);
        change=label(490,126,1.04f);
        before=label(412,144,1.16f);
        after=label(490,144,1.16f);
        bar(382,159,60,4,Material.GRAY_CONCRETE);
        bar(460,159,60,4,Material.GRAY_CONCRETE);
        meter=bar(382,159,60,4,Material.LIGHT_GRAY_CONCRETE);
        nextMeter=bar(460,159,60,4,Material.CYAN_CONCRETE);
        hint=label(451,185,1.10f);
        button=image(451,219,152,32,1,"bench_action_off");
        action=label(461,219,1.13f);

        if (slots.length>1) write(label(93,270,1.08f),"ホイールで選択",WHITE);
        else write(label(77,270,1.08f),"対応部位は1つ",DIM);
        write(label(187.5f,269,1.25f),"Q",WHITE);
        compareKey=label(280,270,1.07f);
        write(label(466,270,1.08f),"右クリックで閉じる",WHITE);

        trialBanner=image(273,61,144,24,1,null);
        trialLabel=label(273,61,1.1f);
        cards=new ItemDisplay[slots.length];
        names=new TextDisplay[slots.length];
        status=new TextDisplay[slots.length];
        wires=new BlockDisplay[slots.length];
        for (int i=0;i<slots.length;i++) {
            Part part=slots[i];
            int x=tabX(part),y=tabY(part);
            cards[i]=image(x,y,144,32,1,null);
            names[i]=label(x-11,y,1.02f);
            status[i]=label(x+46,y,1.01f);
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

    private int tabX(Part part) { return part==Part.MAG?273:93; }
    private int tabY(Part part) { return part==Part.LASER?61:223; }

    private <T extends Display> T create(Class<T> type) {
        T d=owner.getWorld().createEntity(owner.getEyeLocation(),type);
        d.setBrightness(LIT);
        return d;
    }
    private static Transformation frame(float x,float y,float z,float w,float h,float d) {
        return new Transformation(new Vector3f(x,y,z),new Quaternionf(),new Vector3f(w,h,d),new Quaternionf());
    }
    // Author in the texture's 544 x 288 coordinate space. Keep all panels on parallel planes.
    private void texture(ItemDisplay image,String name) {
        if (name==null) { image.setItemStack(ItemStack.empty()); return; }
        var stack=ItemStack.of(Material.PAPER);
        stack.setData(DataComponentTypes.ITEM_MODEL,Key.key("kestrel:"+name));
        image.setItemStack(stack);
    }
    private ItemDisplay image(float x,float y,int w,int h,float z,String name) {
        var d=create(ItemDisplay.class);
        d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
        texture(d,name);
        d.setTransformation(frame(x-272,144-y,z,w,h,1));
        hud.add(d);
        return d;
    }
    private TextDisplay label(float x,float y,float size) {
        var t=create(TextDisplay.class);
        t.setDefaultBackground(false);
        t.setBackgroundColor(Color.fromARGB(0));
        t.setLineWidth(1024);
        t.setShadowed(false);
        float s=size*40;
        t.setTransformation(frame(x-272,144-y-size*5,2,s,s,s));
        hud.add(t);
        return t;
    }
    private BlockDisplay bar(float x,float y,float w,float h,Material color) {
        var d=create(BlockDisplay.class);
        d.setBlock(color.createBlockData());
        d.setTransformation(frame(x-272,144-y-h,1,w,h,.3f));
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
        float scale=15*px*(.86f+.14f*Math.min(age/7f,1));
        var rotation=new Quaternionf().rotationXYZ((float)Math.toRadians(tilt),(float)Math.toRadians(angle),0);
        var origin=new Vector3f(-83,gun==Weapon.G17?20:13,23);
        hud.resize(model,new Transformation(origin,new Quaternionf(),new Vector3f(scale,scale,scale*.32f),
                new Quaternionf(rotation).rotateY((float)Math.PI)));
        model.setInterpolationDelay(0);
        for (int i=0;i<slots.length;i++) {
            Part part=slots[i];
            float x=tabX(part)-272,y=144-tabY(part)+(part==Part.LASER?-16:16);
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
            hud.resize(wires[i],new Transformation(new Vector3f(x,y,.6f),
                    new Quaternionf().rotateZ((float)Math.atan2(dy,dx)),
                    new Vector3f((float)Math.hypot(dx,dy),i==index?1.6f:.8f,.2f),new Quaternionf()));
        }
    }

    private String statusOf(Part part) {
        return stock.has(gun,part)?"on":stock.available(part)?"off":"locked";
    }

    private void refresh() {
        Part part=slots[index];
        boolean installed=stock.has(gun,part),canFit=installed||stock.available(part);
        var parts=EnumSet.copyOf(stock.mounted.get(gun));
        if (trial) { if (installed) parts.remove(part); else parts.add(part); }
        ItemStack preview=Kit.gun(gun,false);
        Kit.setParts(preview,parts);
        model.setItemStack(preview);
        previousCount=stock.bag.hashCode();
        write(count,"装着数  "+stock.mounted.get(gun).size()+" / "+slots.length,WHITE);
        write(state,trial?"試着中  /  未確定":"現在の装備",trial?GOLD:MINT);
        texture(trialBanner,trial?"bench_trial":null);
        write(trialLabel,trial?(installed?"取り外し後の姿":"装着後の姿"):"",GOLD);
        write(partName,part.name,WHITE);
        String supply=stock.unlimited()?"試射用":"予備 "+stock.bag.getOrDefault(part,0);
        write(quantity,(installed?"装着中":"未装着")+"   /   "+supply,installed?MINT:WHITE);
        for(int i=0;i<slots.length;i++) {
            Part tab=slots[i];
            boolean on=stock.has(gun,tab),focus=i==index;
            texture(cards[i],"bench_"+statusOf(tab)+(focus?"_focus":""));
            write(names[i],tab.name,focus||on?WHITE:DIM);
            write(status[i],on?"装着中":stock.available(tab)?"未装着":"未所持",on?MINT:DIM);
            wires[i].setBlock((focus?Material.WHITE_CONCRETE:on?Material.CYAN_CONCRETE:Material.GRAY_CONCRETE).createBlockData());
        }

        // These two columns never flip when previewing: left is the saved state, right the next click.
        write(change,installed?"解除後":"装着後",installed?GOLD:MINT);
        String standard=part==Part.MAG?seconds(gun.reload):"100%";
        String improved=switch(part){case LASER->"75%";case GRIP->"80%";case MAG->seconds(Math.round(gun.reload*.75f));};
        write(before,installed?improved:standard,WHITE);
        write(after,installed?standard:improved,installed?GOLD:MINT);
        float fraction=switch(part) {
            case GRIP -> .8f;
            case LASER -> .75f;
            case MAG -> Math.round(gun.reload*.75f)/(float)gun.reload;
        };
        hud.resize(meter,frame(110,-19,1.5f,60*(installed?fraction:1),4,.3f));
        hud.resize(nextMeter,frame(188,-19,1.5f,60*(installed?1:fraction),4,.3f));
        nextMeter.setBlock((installed?Material.ORANGE_CONCRETE:Material.CYAN_CONCRETE).createBlockData());
        write(hint,part==Part.GRIP?"反動":part==Part.LASER?"腰撃ちのばらつき":"装填時間",DIM);
        texture(button,"bench_action_"+statusOf(part));
        write(action,!canFit?"未所持  /  拾って装着":installed?"左クリックで外す":"左クリックで装着",canFit?INK:WHITE);
        write(compareKey,trial?"現在の装備に戻す":installed?"外した姿を見る":"装着を試す",trial?GOLD:WHITE);
    }

    private static String seconds(int ticks) { return String.format(Locale.ROOT,"%.2f秒",ticks/20.0); }
    void scroll(int delta) {
        if (slots.length==1) return;
        index=Math.floorMod(index+delta,slots.length);
        trial=false;
        owner.playSound(owner.getLocation(),Sound.UI_BUTTON_CLICK,.20f,1.55f);
        refresh();
    }
    void compare() {
        ignoreUntil=age+5; // Q also generates a swing on vanilla clients.
        trial=!trial;
        refresh();
    }
    boolean confirm() {
        if (age<ignoreUntil || age<4) return false;
        int gap=age-lastClick;
        lastClick=age;
        if (gap<7) return false; // Holding attack must not repeatedly equip and unequip.
        Part part=slots[index];
        boolean success=stock.change(gun,part,!stock.has(gun,part));
        owner.playSound(owner.getLocation(),success?Sound.ITEM_ARMOR_EQUIP_IRON:Sound.BLOCK_NOTE_BLOCK_BASS,.6f,1.4f);
        if (success) trial=false;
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
