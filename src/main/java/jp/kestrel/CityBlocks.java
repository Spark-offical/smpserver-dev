package jp.kestrel;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.joml.Matrix4f;
import static org.bukkit.Material.*;

/** Street level is Y=80. All features use local coordinates relative to one building or street. */
final class CityBlocks {
    private static final int RED=0xff574d,MINT=0x66ffcc,WHITE=0xf4f5ee;
    private final World w;
    private final int ox,oz;

    private CityBlocks(World world,int x,int z) { w=world;ox=x;oz=z; }
    private void box(int x,int y,int z,int endX,int endY,int endZ,Material mat) {
        for (int i=x;i<=endX;i++) for (int k=z;k<=endZ;k++) for (int j=y;j<=endY;j++) {
            var b=w.getBlockAt(ox+i,80+j,oz+k);
            if (b.getType()!=mat) b.setType(mat,false);
        }
    }

    private void sign(double x,double y,double z,float yaw,float scale,int color,String text) {
        var at=new Location(w,ox+x+.5,80+y,oz+z+.5,yaw,0);
        for (var old:w.getNearbyEntitiesByType(TextDisplay.class,at,.15))
            if (old.getScoreboardTags().contains(Range.SIGN)) return;
        w.spawn(at,TextDisplay.class,d->{
            d.setPersistent(true);
            d.setInvulnerable(true);
            d.addScoreboardTag(Range.SIGN);
            d.setBrightness(new Display.Brightness(15,15));
            d.setBackgroundColor(Color.fromARGB(211,16,19,25));
            d.setTransformationMatrix(new Matrix4f().scale(scale));
            d.setLineWidth(360);
            d.text(Component.text("  "+text+"  ",TextColor.color(color)));
        });
    }

    static void build(World w) {
        CityBlocks b=new CityBlocks(w,District.X,0);
        if (w.getBlockAt(District.X,78,0).getType()!=RED_GLAZED_TERRACOTTA) {
            b.avenue();
            b.box(0,-2,0,0,-2,0,RED_GLAZED_TERRACOTTA);
        }
        var range=new CityBlocks(w,0,0);
        range.box(-4,-1,4,-3,-1,4,RED_CONCRETE);
        range.sign(-3.5,1.6,4.42,180,1.3f,RED,"住宅街へ  ▼");
        // The original range was generated once and its overhead sign survives restarts.
        for (var board:w.getNearbyEntitiesByType(TextDisplay.class,Range.spawn(w),64)) {
            if (board.getScoreboardTags().contains(Range.SIGN) &&
                    board.text() instanceof net.kyori.adventure.text.TextComponent t && t.content().equals("KESTREL")) {
                board.text(Component.text("REDLINE RUN",TextColor.color(RED)));
            }
        }
    }

    private void avenue() {
        box(-11,-1,-35,11,-1,15,SMOOTH_STONE);
        box(-3,-1,-28,3,-1,1,GRAY_CONCRETE);
        for (int z=-26;z<=0;z+=5) box(0,-1,z,0,-1,z+1,YELLOW_TERRACOTTA);
        for (int x=-3;x<=3;x+=2) box(x,-1,-4,x,-1,-2,WHITE_CONCRETE);
        for (int side:new int[]{-1,1}) {
            int x=side*11;
            box(side*4,-1,-29,side*4,-1,2,POLISHED_ANDESITE);
            for (int z=-34;z<=14;z++) {
                int bay=(z+34)/7;
                int h=8+(bay*5+side*3+12)%7;
                box(x,0,z,x,h,z,bay%2==0?DEEPSLATE_TILES:LIGHT_GRAY_CONCRETE);
                box(x-side,4,z,x-side,4,z,POLISHED_BLACKSTONE);
                if ((z+34)%7>0) {
                    for (int floor=1;floor<h-1;floor+=4) {
                        box(x,floor,z,x,floor+1,z,GRAY_STAINED_GLASS);
                        box(x+side,floor,z,x+side,floor+1,z,(floor+bay+side)%4==0?OCHRE_FROGLIGHT:CYAN_TERRACOTTA);
                    }
                }
            }
            for (int z:new int[]{-24,-14,-5,10}) {
                int a=side*6;
                box(a,0,z,a,3,z,POLISHED_BLACKSTONE_WALL);
                box(a,4,z,a,4,z,SEA_LANTERN);
                box(a,5,z,a,5,z,POLISHED_BLACKSTONE_SLAB);
                int tree=side*8;
                box(tree,0,z+1,tree,0,z+1,POLISHED_ANDESITE);
                box(tree,1,z+1,tree,2,z+1,DARK_OAK_LOG);
                for (int i=tree-1;i<=tree+1;i++) for (int k=z;k<=z+2;k++) {
                    var leaf=(org.bukkit.block.data.type.Leaves)OAK_LEAVES.createBlockData();
                    leaf.setPersistent(true);
                    w.getBlockAt(ox+i,83,oz+k).setBlockData(leaf,false);
                }
            }
        }
        // Apartment entrance, matching the door inside each unit.
        box(-11,0,15,11,12,15,QUARTZ_BRICKS);
        for (int x=-10;x<=10;x+=4) for (int y=1;y<=9;y+=4)
            box(x,y,15,x+2,y+1,15,LIGHT_BLUE_STAINED_GLASS);
        box(-3,0,15,3,4,15,STRIPPED_DARK_OAK_LOG);
        door(15);
        sign(0,3.2,14.42,180,2.3f,WHITE,"01   /   RESIDENCE");
        sign(0,1.7,14.4,180,1.5f,MINT,"共用玄関  •  自室へ");
        box(-1,-1,14,1,-1,14,LIME_CONCRETE);
        // Training desk and cash machine face each other across the plaza.
        box(-11,0,4,-11,3,8,BLACK_CONCRETE);
        box(-10,3,4,-10,3,8,RED_CONCRETE);
        box(-10,-1,5,-10,-1,7,RED_CONCRETE);
        sign(-10.4,1.5,6,-90,1.6f,WHITE,"射撃場  /  受付");
        sign(-9.42,3.15,6,-90,2f,WHITE,"RANGE 01");
        box(10,0,5,10,2,7,POLISHED_BLACKSTONE);
        box(10,1,6,10,1,6,SEA_LANTERN);
        sign(9.42,2.1,6,90,1.5f,MINT,"ATM  /  8 → 銀行");
        sign(0,2.45,1,0,1.65f,WHITE,"← 射撃場     ↑ 駅前      ATM →");
        box(-10,-1,-10,10,-1,-10,RED_CONCRETE);
        sign(0,2.55,-10,0,1.65f,RED,"ここから先は遠征区域  /  駅前");
        sign(0,2.55,-10.3,180,1.65f,MINT,"住宅街  /  共用玄関 ↑");
        box(-11,0,-35,11,10,-35,DEEPSLATE_TILES);
        box(-7,0,-35,7,3,-35,BLACK_STAINED_GLASS);
        box(-7,0,-36,7,3,-36,GRAY_CONCRETE);
        for (int x=-6;x<=6;x+=3) box(x,0,-35,x,3,-35,POLISHED_ANDESITE);
        box(-10,5,-34,10,5,-29,SMOOTH_QUARTZ);
        box(-10,5,-29,10,5,-29,RED_CONCRETE);
        for (int side:new int[]{-1,1}) {
            box(side*8,0,-30,side*8,4,-30,QUARTZ_PILLAR);
            box(side*5,5,-34,side*5,5,-30,SEA_LANTERN);
        }
        box(-9,-1,-31,9,-1,-31,YELLOW_CONCRETE);
        sign(0,5.1,-28.4,0,2.6f,WHITE,"REDLINE RUN   /   01");
        sign(0,2.4,-34.4,0,2.4f,WHITE,"中央駅   •   CENTRAL");
        sign(0,1.4,-34.4,0,1.25f,MINT,"駅前広場  /  折り返して住宅街へ");
    }

    private void door(int z) {
        box(-1,0,z,1,2,z,POLISHED_BLACKSTONE);
        box(0,0,z,0,2,z,CYAN_CONCRETE);
        box(0,3,z,0,3,z,SEA_LANTERN);
    }

    static void room(World w,int x,int z) {
        if (w.getBlockAt(x,78,z).getType()==LIME_GLAZED_TERRACOTTA) return;
        var b=new CityBlocks(w,x,z);
        b.box(-5,-1,-5,5,-1,5,SPRUCE_PLANKS);
        b.box(-5,5,-5,5,5,5,SMOOTH_QUARTZ);
        for (int side:new int[]{-5,5}) {
            b.box(side,0,-5,side,4,5,WHITE_CONCRETE);
            b.box(-5,0,side,5,4,side,WHITE_CONCRETE);
        }
        b.box(-5,1,-3,-5,3,3,BLACK_STAINED_GLASS);
        b.box(-6,1,-3,-6,3,3,LIGHT_BLUE_CONCRETE);
        b.box(-5,3,0,-5,3,0,SEA_LANTERN);
        b.box(-3,5,0,3,5,0,OCHRE_FROGLIGHT);
        b.box(-2,0,-1,2,0,2,GRAY_CARPET);
        b.box(4,0,-3,4,0,1,STRIPPED_DARK_OAK_LOG);
        b.box(4,1,-3,4,3,1,BOOKSHELF);
        b.box(-4,0,-3,-3,0,0,CYAN_WOOL);
        b.box(-4,1,-3,-3,1,-3,SMOOTH_QUARTZ_SLAB);
        b.box(-4,0,3,-3,0,3,SPRUCE_SLAB);
        b.box(-3,0,5,3,4,5,STRIPPED_DARK_OAK_LOG);
        b.door(5);
        b.box(-1,-1,4,1,-1,4,LIME_CONCRETE);
        b.sign(0,3.25,4.43,180,1.9f,WHITE,"REDLINE RUN   /   HOME");
        b.sign(0,1.65,4.43,180,1.55f,MINT,"住宅街へ  ▼");
        b.sign(0,1.1,4.43,180,1.1f,WHITE,"緑の床に乗って退出");
        b.box(0,-2,0,0,-2,0,LIME_GLAZED_TERRACOTTA);
    }
}
