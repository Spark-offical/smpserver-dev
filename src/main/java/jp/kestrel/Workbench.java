package jp.kestrel;

import java.util.Arrays;
import java.util.List;
import jp.kestrel.Loadout.Attachment;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import jp.kestrel.Loadout.Part;

/** Client-only, camera-relative 3D inspection table. Only a confirmed item selection changes the model. */
final class Workbench extends ScreenPanel {
    private final Loadout stock;
    private final Weapon gun;
    private final Part[] slots;
    private final ItemDisplay model;
    private static final int INK=0x0b1923;
    private final TextDisplay count,partName,hint,action,state,wheel,right;
    private final TextDisplay[] names,status;
    private final ItemDisplay[] cards;
    private final ItemDisplay button,canvas,arrow;
    private int firstRow;
    private boolean hot;
    private final BlockDisplay[] wires;
    private final ItemDisplay[] rows=new ItemDisplay[3];
    private final TextDisplay[] labels=new TextDisplay[3],tags=new TextDisplay[3];
    private int index;
    private boolean listing;
    private List<Attachment> options=List.of();
    // null is the explicit "no attachment" row. Keep identity when loot arrives during selection.
    private Attachment selected;
    private int revision;
    private float angle=60,tilt=5;

    Workbench(Player p,Weapon gun,Loadout stock,int fov) {
        super(p,fov,true);
        this.gun=gun;
        this.stock=stock;
        slots=Arrays.stream(Part.values()).filter(part->part.fits(gun)).toArray(Part[]::new);
        for (int i=0;i<slots.length;i++) {
            if (stock.equipped(gun,slots[i])!=null) { index=i; break; }
            if (stock.options(gun,slots[index]).isEmpty() && !stock.options(gun,slots[i]).isEmpty()) index=i;
        }
        canvas=image(272,144,544,288,0,"workbench");
        write(label(102,16,1.35f),gun+"   /   武器カスタム",WHITE);
        count=label(278,16,1.17f);
        state=label(451,16,1.15f);
        partName=label(451,57,1.24f);
        for(int i=0;i<rows.length;i++) {
            int y=93+i*31;
            rows[i]=image(451,y,152,24,1,null);
            labels[i]=label(433,y,1.03f);
            tags[i]=label(504,y,.98f);
        }
        hint=label(451,184,1.01f);
        button=image(451,219,152,32,1,"bench_action_off");
        action=label(461,219,1.13f);
        wheel=label(93,270,1.08f);
        write(label(187.5f,269,1.25f),"F",WHITE);
        write(label(280,270,1.07f),"カスタム終了",WHITE);
        right=label(466,270,1.08f);

        cards=new ItemDisplay[slots.length];
        names=new TextDisplay[slots.length];
        status=new TextDisplay[slots.length];
        wires=new BlockDisplay[slots.length];
        for (int i=0;i<slots.length;i++) {
            int x=tabX(slots[i]),y=tabY(slots[i]);
            cards[i]=image(x,y,144,32,1,null);
            names[i]=label(x+12,y-6.5f,.91f);
            status[i]=label(x+12,y+6,1.04f);
            wires[i]=bar(x,y,1,1,Material.LIGHT_GRAY_CONCRETE);
        }
        model=create(ItemDisplay.class);
        model.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
        model.setInterpolationDuration(2);
        hud.add(model);
        arrow=image(0,0,14,18,1,"bench_pointer");
        refresh();
        animate();
        hud.tick();
    }

    private int tabX(Part part) { return part==Part.MAG?273:93; }
    private int tabY(Part part) { return part==Part.LASER?61:223; }

    private void animate() {
        Part active=slots[index];
        angle+=(switch(active){case LASER->68;case GRIP->80;case MAG->99;}-angle)*.32f;
        tilt+=((active==Part.LASER?13:-8)-tilt)*.3f;
        float px=switch(gun.spec.model()){case "g17"->8.4f;case "mp5"->8.1f;case "awp"->6.8f;default->7.2f;};
        // Compress only camera depth. The visible surface stays clear of the backing panel.
        float scale=15*px*(.86f+.14f*Math.min(age/7f,1));
        var rotation=new Quaternionf().rotationXYZ((float)Math.toRadians(tilt),(float)Math.toRadians(angle),0);
        var origin=new Vector3f(-83,gun.spec.model().equals("g17")?20:13,23);
        hud.resize(model,new Transformation(origin,new Quaternionf(),new Vector3f(scale,scale,scale*.32f),
                new Quaternionf(rotation).rotateY((float)Math.PI)));
        model.setInterpolationDelay(0);
        for (int i=0;i<slots.length;i++) {
            Part part=slots[i];
            float x=tabX(part)-272,y=144-tabY(part)+(part==Part.LASER?-16:16);
            Vector3f pin=switch(part) {
                case LASER -> gun.spec.model().equals("g17")?new Vector3f(0,-2.4f,-3.7f):new Vector3f(-2,.5f,-8.77f);
                case GRIP -> new Vector3f(0,-4,-9);
                case MAG -> switch(gun.spec.model()){
                    case "akm" -> new Vector3f(0,-9,-6.2f);
                    case "mp5" -> new Vector3f(0,-8.7f,-4);
                    case "g17" -> new Vector3f(0,-7.35f,5);
                    case "m249" -> new Vector3f(0,-7,-2.6f);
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

    private static String nameOf(Attachment item) { return item==null?"装備なし":item.name; }
    private String detail(Attachment item) {
        return item==null?"":item.rarity+"   "+item.effect();
    }

    private void refresh() {
        Part slot=slots[index];
        var equipped=stock.equipped(gun,slot);
        options=stock.options(gun,slot);
        if (selected!=null && !options.contains(selected)) selected=equipped;
        revision=stock.revision();

        // Never substitute the highlighted option for the actual model.
        ItemStack current=Kit.gun(gun,false);
        Kit.setParts(current,stock.mounted.get(gun));
        model.setItemStack(current);
        write(count,"装着数  "+stock.mounted.get(gun).size()+" / "+slots.length,WHITE);
        write(state,listing?"02   アイテム選択":"01   部位選択",MINT);
        boolean movable=listing?!options.isEmpty():slots.length>1;
        texture(canvas,movable?"workbench":"workbench_single");
        write(wheel,listing?"アイテム選択":movable?"ホイールで選択":"対応は1部位",WHITE);
        write(right,listing?"右クリックで戻る":"右クリックで閉じる",WHITE);
        for (int i=0;i<slots.length;i++) {
            Part tab=slots[i];
            var item=stock.equipped(gun,tab);
            boolean focus=i==index;
            String style=item!=null?"on":stock.options(gun,tab).isEmpty()?"locked":"off";
            texture(cards[i],"bench_"+style+(focus?"_focus":""));
            write(names[i],tab.name+(item!=null?"  /  装備中":""),item!=null?MINT:DIM);
            write(status[i],nameOf(item),item!=null||focus?WHITE:DIM);
            wires[i].setBlock((focus?Material.WHITE_CONCRETE:item!=null?Material.CYAN_CONCRETE:Material.GRAY_CONCRETE).createBlockData());
        }

        if (listing) renderOptions(slot,equipped);
        else renderSlot(slot,equipped);
        if (!pointer.mouse) {
            if (listing) pointer.snap(491,93+31*(cursor()-firstRow)+3);
            else pointer.snap(tabX(slot)+47,tabY(slot)+6);
        }
        drawPointer();
    }

    private void row(int i,String style,String text,int tint,String tag,int tagColor) {
        texture(rows[i],style==null?null:"bench_"+style);
        write(labels[i],text,tint);
        write(tags[i],tag,tagColor);
    }

    private void action(String style,String text) {
        texture(button,"bench_action_"+style);
        write(action,text,style.equals("locked")?WHITE:INK);
    }

    private void renderSlot(Part slot,Attachment equipped) {
        write(partName,slot.name,WHITE);
        row(0,null,"現在の装備",DIM,"",WHITE);
        row(1,"field",nameOf(equipped),equipped==null?WHITE:MINT,"",WHITE);
        row(2,null,options.isEmpty()?"対応品なし":stock.unlimited()?"試射用":"装備可能",DIM,options.size()+" 種",WHITE);
        write(hint,equipped!=null?detail(equipped):options.isEmpty()?"マップで拾えます":"",DIM);
        if (options.isEmpty()) action("locked","手持ちなし");
        else action("off","左クリックで一覧");
    }

    private int cursor() { return selected==null?0:options.indexOf(selected)+1; }
    private void renderOptions(Part slot,Attachment equipped) {
        int cursor=cursor(),size=options.size()+1;
        // Wheel selection can page the list. Hover must never slide rows under the tip.
        if (!pointer.mouse || cursor<firstRow || cursor>=firstRow+rows.length)
            firstRow=Math.clamp(cursor-1,0,Math.max(0,size-rows.length));
        write(partName,slot.name+"   "+(cursor+1)+" / "+size,WHITE);
        for (int i=0;i<rows.length;i++) {
            int pos=firstRow+i;
            if (pos>=size) { row(i,null,"",WHITE,"",WHITE); continue; }
            Attachment item=pos==0?null:options.get(pos-1);
            boolean worn=item==equipped;
            String tag=worn?(item==null?"現在":"装備中"):item==null||stock.unlimited()?"":"×"+stock.count(item);
            row(i,pos==cursor?"cursor":"row",nameOf(item),item==null?WHITE:item.color,tag,worn?MINT:DIM);
        }
        write(hint,selected!=null?detail(selected):equipped!=null?"装備を外す":"装備なし",
                selected==null?DIM:selected.color);
        if (!stock.unlimited() && stock.used()+(equipped==null?0:equipped.mass)
                -(selected==null?0:selected.mass)>Loadout.LIMIT) {
            write(hint,"バッグに空きが必要です",GOLD);
            action("locked","容量不足");
        } else if (selected==equipped) action("off","左クリックで戻る");
        else if (selected==null) action("on","左クリックで外す");
        else action("off",equipped==null?"左クリックで装備":"左クリックで交換");
    }

    private int cardAtTip() {
        for (int i=0;i<slots.length;i++)
            if (pointer.over(tabX(slots[i]),tabY(slots[i]),144,32)) return i;
        return -1;
    }

    private void drawPointer() {
        boolean active=pointer.exit() || pointer.back() || cardAtTip()>=0 ||
                (pointer.action() && !options.isEmpty()) || (listing ? pointer.row(firstRow,options.size())>=0 :
                pointer.field() && !options.isEmpty());
        if (active!=hot) {
            hot=active;
            texture(arrow,hot?"bench_pointer_hot":"bench_pointer");
        }
        hud.pointer(arrow,pointer.x,pointer.y);
    }

    private void movePointer() {
        if (!pointer.move(owner.getYaw(),owner.getPitch())) return;
        if (listing) {
            int row=pointer.row(firstRow,options.size());
            if (row>=0 && row!=cursor()) {
                selected=row==0?null:options.get(row-1);
                refresh();
                return;
            }
        } else {
            int card=cardAtTip();
            if (card>=0 && card!=index) {
                index=card;
                refresh();
                return;
            }
        }
        drawPointer();
    }

    void scroll(int delta) {
        pointer.mouse=false;
        if (listing) {
            int next=Math.floorMod(cursor()+delta,options.size()+1);
            selected=next==0?null:options.get(next-1);
        } else {
            index=Math.floorMod(index+delta,slots.length);
        }
        owner.playSound(owner.getLocation(),Sound.UI_BUTTON_CLICK,.2f,1.55f);
        refresh();
    }


    // Vanilla repeats use every four ticks. A held right button should only go back one level.
    boolean back() {
        int gap=age-lastBack;
        lastBack=age;
        if (gap<=5) return false;
        if (!listing) return true;
        listing=false;
        selected=null;
        ignoreUntil=age+3;
        refresh();
        return false;
    }

    Click confirm() {
        if (age<ignoreUntil || age<4) return Click.NONE;
        int gap=age-lastClick;
        lastClick=age;
        if (gap<6) return Click.NONE;
        // Look and swing may arrive between two consecutive ticks.
        movePointer();
        if (pointer.mouse) {
            if (pointer.exit()) return Click.CLOSE;
            if (pointer.back()) return back()?Click.CLOSE:Click.NONE;
            int card=cardAtTip();
            if (card>=0 && listing) {
                boolean same=card==index;
                index=card;
                listing=false;
                selected=null;
                refresh();
                if (same) return Click.NONE;
            } else if (listing) {
                int row=pointer.row(firstRow,options.size());
                if (row>=0) selected=row==0?null:options.get(row-1);
                else if (!pointer.action()) return Click.NONE;
            } else if (card<0 && !pointer.action() && !pointer.field()) return Click.NONE;
        }
        Part slot=slots[index];
        if (!listing) {
            if (options.isEmpty()) {
                owner.playSound(owner.getLocation(),Sound.BLOCK_NOTE_BLOCK_BASS,.6f,1.4f);
                return Click.NONE;
            }
            listing=true;
            selected=stock.equipped(gun,slot);
            if (selected==null) selected=options.getFirst();
            firstRow=Math.clamp(cursor()-1,0,Math.max(0,options.size()+1-rows.length));
            owner.playSound(owner.getLocation(),Sound.UI_BUTTON_CLICK,.3f,1.2f);
            refresh();
            return Click.NONE;
        }
        boolean changed=stock.change(gun,slot,selected);
        if (!changed && stock.equipped(gun,slot)!=selected) {
            owner.playSound(owner.getLocation(),Sound.BLOCK_NOTE_BLOCK_BASS,.5f,1.2f);
            refresh();
            return Click.NONE;
        }
        listing=false;
        selected=null;
        if (changed) owner.playSound(owner.getLocation(),Sound.ITEM_ARMOR_EQUIP_IRON,.6f,1.4f);
        refresh();
        return changed?Click.UPDATE:Click.NONE;
    }

    void tick() {
        age++;
        if (revision!=stock.revision()) refresh();
        movePointer();
        if (age%2==0) animate();
        hud.tick();
    }
}
