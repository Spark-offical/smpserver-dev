package jp.kestrel;

import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.*;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Pointer controls and drawing units shared by the phone and workbench. */
abstract class ScreenPanel {
    static final NamespacedKey SENSITIVITY=new NamespacedKey("kestrel","cursor_speed");
    static final int WHITE=0xebf6fa, MINT=0x64f4d5, DIM=0xa1bbce, GOLD=0xffba69;
    private static final Display.Brightness LIT=new Display.Brightness(15,15);
    final Player owner;
    final ScreenHud hud;
    final BenchPointer pointer;
    enum Click { NONE, UPDATE, CLOSE }
    int age, lastClick=-20, ignoreUntil, lastBack=-20;

    ScreenPanel(Player owner,int fov) {
        this(owner,ScreenHud.workbench(owner,fov),true);
    }

    ScreenPanel(Player owner,ScreenHud hud,boolean fixedCamera) {
        this.owner=owner;
        this.hud=hud;
        pointer=new BenchPointer(owner.getYaw(),owner.getPitch(),fixedCamera);
        configurePointer();
    }

    static int sensitivity(Player owner) {
        return owner.getPersistentDataContainer().getOrDefault(SENSITIVITY,PersistentDataType.INTEGER,100);
    }

    void configurePointer() {
        var data=owner.getPersistentDataContainer();
        pointer.configure(sensitivity(owner),!data.has(Handset.Preference.LINEAR.key,PersistentDataType.BYTE));
        hud.smoothPointer=!data.has(Handset.Preference.RAW.key,PersistentDataType.BYTE);
    }

    boolean moved(int width,int height) {
        boolean moved=pointer.move(owner.getYaw(),owner.getPitch(),width,height);
        if (pointer.recenterPitch()) hud.levelPitch();
        return moved;
    }

    abstract void scroll(int delta);
    abstract void tick();
    abstract Click confirm();
    abstract boolean back();
    void ignoreDropSwing() { ignoreUntil=age+5; }
    void close() { hud.clear(); }

    <T extends Display> T create(Class<T> type) {
        T d=owner.getWorld().createEntity(owner.getEyeLocation(),type);
        d.setBrightness(LIT);
        return d;
    }
    static Transformation frame(float x,float y,float z,float w,float h,float d) {
        return new Transformation(new Vector3f(x,y,z),new Quaternionf(),new Vector3f(w,h,d),new Quaternionf());
    }
    // Author in the texture's 544 x 288 coordinate space. Keep all panels on parallel planes.
    void texture(ItemDisplay image,String name) {
        if (name==null) { image.setItemStack(ItemStack.empty()); return; }
        var stack=ItemStack.of(Material.PAPER);
        stack.setData(DataComponentTypes.ITEM_MODEL,Key.key("kestrel:"+name));
        image.setItemStack(stack);
    }
    ItemDisplay image(float x,float y,int w,int h,float z,String name) {
        var d=create(ItemDisplay.class);
        d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
        texture(d,name);
        d.setTransformation(frame(x-272,144-y,z,w,h,1));
        hud.add(d);
        return d;
    }
    TextDisplay label(float x,float y,float size) {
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
    BlockDisplay bar(float x,float y,float w,float h,Material color) {
        var d=create(BlockDisplay.class);
        d.setBlock(color.createBlockData());
        d.setTransformation(frame(x-272,144-y-h,1,w,h,.3f));
        hud.add(d);
        return d;
    }
    static void write(TextDisplay target,String text,int rgb) {
        target.text(Component.text(text,TextColor.color(rgb)));
    }

}
