package jp.kestrel;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.bukkit.*;
import org.bukkit.persistence.PersistentDataType;

import static org.bukkit.Material.*;

/** A reserved, elevated six-by-six chunk district in the dedicated flat range world. */
final class Depot {
    static final int X=256, Y=80;
    private static final int MIN=-48, MAX=47, HEIGHT=10;
    private static final NamespacedKey KEY=new NamespacedKey("kestrel","depot_v1");
    private final Kestrel plugin;
    private final World world;
    private final List<Chunk> chunks=new ArrayList<>();
    private final Material[][][] plan=new Material[96][96][HEIGHT];
    private CompletableFuture<Chunk> pending;
    private int section;
    boolean ready, failed;

    Depot(Kestrel plugin, World world) {
        this.plugin=plugin;
        this.world=world;
        planCity();
    }

    // Check the entire footprint before placing anything. Never bulldoze existing builds.
    void prepare() {
        if (ready || failed) return;
        int i=chunks.size();
        if (i<36) {
            if (pending==null) pending=world.getChunkAtAsync(13+i%6,-3+i/6);
            if (!pending.isDone()) return;
            if (pending.isCompletedExceptionally()) { fail("Chunk loading failed"); return; }
            Chunk c=pending.join();
            pending=null;
            c.addPluginChunkTicket(plugin);
            chunks.add(c);
            return;
        }
        if (world.getPersistentDataContainer().has(KEY,PersistentDataType.BYTE)) { ready=true; return; }
        int from=MIN+(section%48)*2;
        for (int x=from;x<from+2;x++) for (int z=MIN;z<=MAX;z++) for (int h=0;h<HEIGHT;h++) {
            Material m=plan[x-MIN][z-MIN][h];
            var b=world.getBlockAt(X+x,Y-1+h,z);
            if (b.getType()==m || m==null && b.isEmpty()) continue;
            if (!b.isEmpty()) { fail("Occupied arena at "+b.getLocation()); return; }
            if (section>=48 && m!=null) b.setType(m,false);
        }
        if (++section==96) {
            world.getPersistentDataContainer().set(KEY,PersistentDataType.BYTE,(byte)1);
            ready=true;
            plugin.getLogger().info("DEPOT 02 ready");
        }
    }

    private void fail(String why) {
        failed=true;
        plugin.getLogger().severe("DEPOT 02 disabled: "+why);
        close();
    }

    void close() {
        for (Chunk c:chunks) c.removePluginChunkTicket(plugin);
        chunks.clear();
    }

    Location at(int x,int z) { return new Location(world,X+x+.5,Y,z+.5); }
    boolean inside(Location l) {
        return l.getWorld()==world && Math.abs(l.getX()-X)<47 && Math.abs(l.getZ())<47
                && l.getY()>=Y-.5 && l.getY()<Y+11;
    }
    boolean open(int x,int z) {
        if (Math.abs(x)>44||Math.abs(z)>44) return false;
        for(int h=1;h<=2;h++) if(plan[x-MIN][z-MIN][h]!=null)return false;
        return true;
    }

    private void rect(int x,int z,int y,int w,int d,int h,Material m) {
        for (int a=x;a<x+w;a++) for(int b=z;b<z+d;b++)
            Arrays.fill(plan[a-MIN][b-MIN],y+1,y+1+h,m);
    }

    private void planCity() {
        for(int x=MIN;x<=MAX;x++) for(int z=MIN;z<=MAX;z++) {
            int a=Math.min(Math.abs(Math.abs(x)-15),Math.abs(Math.abs(z)-15));
            Material floor=a==0 && Math.floorMod(x+z,7)<3 ? YELLOW_CONCRETE :
                    a<=3 ? GRAY_CONCRETE : a==4 ? SMOOTH_STONE :
                    Math.floorMod(x+z,5)==0 ? ANDESITE : POLISHED_ANDESITE;
            rect(x,z,-1,1,1,1,floor);
            if (x==MIN||z==MIN||x==MAX||z==MAX) {
                boolean post=Math.floorMod(x+z,6)==0;
                rect(x,z,0,1,1,post?7:5,post?POLISHED_BASALT:DEEPSLATE_TILES);
                rect(x,z,3,1,1,1,post?SEA_LANTERN:CYAN_CONCRETE);
                rect(x,z,5,1,1,1,POLISHED_DEEPSLATE);
            }
        }
        for(int x=-30;x<=30;x+=30) for(int z=-30;z<=30;z+=30) {
            Material paint=x==0&&z==0?YELLOW_CONCRETE:z<0?CYAN_CONCRETE:
                    z>0?ORANGE_CONCRETE:x<0?RED_CONCRETE:LIME_TERRACOTTA;
            if(x==0||z==0) hall(x,z,paint);
            else {
                freight(x-6,z-5,false,paint);
                freight(x+6,z+5,false,paint);
                freight(x-4,z+6,true,WAXED_OXIDIZED_COPPER);
                freight(x+4,z-6,true,WHITE_CONCRETE);
                crate(x-1,z-1);
            }
            for(int s:new int[]{-1,1}) {
                crate(x+s*9-1,z-s*9-1);
                rect(x+s*10,z-2,0,1,5,1,POLISHED_DEEPSLATE);
                rect(x-2,z+s*10,0,5,1,1,POLISHED_DEEPSLATE);
            }
        }
        for(int x:new int[]{-15,15}) for(int z:new int[]{-15,15}) {
            rect(x-1,z-1,0,3,3,2,POLISHED_DEEPSLATE);
            rect(x,z,2,1,1,5,POLISHED_BASALT);
            rect(x-1,z,6,3,1,1,OCHRE_FROGLIGHT);
            rect(x-1,z,7,3,1,1,BLACK_CONCRETE);
        }
        for(int s:new int[]{-1,1}) for(int t:new int[]{-31,0,31}) {
            freight(s*15,t,true,s<0?CYAN_CONCRETE:ORANGE_CONCRETE);
            freight(t,s*15,false,s<0?ORANGE_CONCRETE:CYAN_CONCRETE);
        }
    }
    private void crate(int x,int z) {
        rect(x,z,0,2,2,2,STRIPPED_SPRUCE_LOG);
        rect(x,z,1,1,2,1,WAXED_CUT_COPPER);
    }
    private void freight(int x,int z,boolean alongX,Material paint) {
        for(int i=-4;i<=4;i++) {
            rect(alongX?x+i:x-1,alongX?z-1:z+i,0,alongX?1:3,alongX?3:1,3,
                    Math.abs(i)==4?POLISHED_DEEPSLATE:Math.abs(i)==3?LIGHT_GRAY_CONCRETE:paint);
        }
    }
    private void hall(int x,int z,Material paint) {
        rect(x-7,z-7,5,15,15,1,POLISHED_DEEPSLATE);
        rect(x-5,z-1,5,11,3,1,LIGHT_BLUE_STAINED_GLASS);
        for(int s:new int[]{-1,1}) {
            for(int i=-6;i<=6;i++) {
                int a=Math.abs(i);
                Material wall=a==6||a==2?POLISHED_BASALT:LIGHT_GRAY_CONCRETE;
                int start=a<2?3:0;
                rect(x+i,z+s*6,start,1,1,5-start,wall);
                rect(x+s*6,z+i,start,1,1,5-start,wall);
                if(a==4||a==5) {
                    rect(x+i,z+s*6,1,1,1,2,null);
                    rect(x+s*6,z+i,1,1,1,2,null);
                }
                rect(x+i,z+s*6,4,1,1,1,a==2?SEA_LANTERN:paint);
                rect(x+s*6,z+i,4,1,1,1,a==2?SEA_LANTERN:paint);
            }
            crate(x+s*3-1,z-s*3-1);
            rect(x-1,z+s*3,4,3,1,1,SEA_LANTERN);
        }
        rect(x-1,z-1,0,3,3,2,paint);
        rect(x,z,2,1,1,3,POLISHED_BASALT);
    }
}
