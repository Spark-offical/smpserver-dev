package jp.kestrel;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.joml.Matrix4f;

import static org.bukkit.Material.*;

/** The firing line looks north. The five faces and their hit tests share one layout. */
public final class Range {
    private static final NamespacedKey BUILT = NamespacedKey.fromString("kestrel:range_01_built");
    private static final String SIGN = "kestrel.range.sign";
    private static final int CENTRE = 81;
    private static final int[] SIDES = {-1, 1};
    private static final Material STEEL = POLISHED_DEEPSLATE;
    private static final Material TRIM = WAXED_OXIDIZED_CUT_COPPER;
    private static final Material GRATE = WAXED_WEATHERED_COPPER_GRATE;
    private static final TextColor ICE = TextColor.color(0xe7fbff);
    private static final TextColor AMBER = TextColor.color(0xff9b41);

    private record Plate(int x, int z) {}

    private static final Plate[] PLATES = {
        new Plate(0, -14), new Plate(-10, -17), new Plate(10, -24),
        new Plate(-9, -34), new Plate(10, -49)
    };

    private final World world;

    private Range(World world) {
        this.world = world;
    }

    public static Location spawn(World w) {
        return new Location(w, 0.5, 80, 0.5, 180f, 0f);
    }

    public static boolean contains(Location l) {
        return l != null && l.getWorld() != null && "world".equals(l.getWorld().getName())
            && l.getBlockX() >= -15 && l.getBlockX() <= 15
            && l.getBlockZ() >= -54 && l.getBlockZ() <= 6
            && l.getBlockY() >= 77 && l.getBlockY() <= 92;
    }

    private static Material face(int dx, int dy) {
        if (dx == 0 && dy == 0) return RED_CONCRETE;
        return dx == 0 || dy == 0 ? WHITE_CONCRETE : LIGHT_GRAY_CONCRETE;
    }

    public static boolean isTarget(Block b) {
        if (b == null || Math.abs(b.getY() - CENTRE) > 1 || !"world".equals(b.getWorld().getName())) {
            return false;
        }
        for (Plate p : PLATES) {
            int dx = b.getX() - p.x;
            if (b.getZ() == p.z && Math.abs(dx) <= 1) {
                return b.getType() == face(dx, b.getY() - CENTRE);
            }
        }
        return false;
    }

    public static boolean isBullseye(Block b) {
        return isTarget(b) && b.getType() == RED_CONCRETE;
    }

    // Only retire an unmodified, plugin-generated v1 arena. The button and the
    // arena were saved in the same world as the range, unlike the temporary sign.
    static void removeLegacyArena(World w,java.util.logging.Logger log) {
        if (!"world".equals(w.getName())) return;
        var data=w.getPersistentDataContainer();
        var key=new NamespacedKey("kestrel","depot_v1");
        if (!data.has(BUILT,PersistentDataType.BYTE) || !data.has(key,PersistentDataType.BYTE)) return;
        var button=w.getBlockAt(0,81,4);
        if (button.getType()==WARPED_BUTTON && button.getBlockData() instanceof org.bukkit.block.data.type.Switch sw
                && sw.getFacing()==org.bukkit.block.BlockFace.NORTH
                && sw.getAttachedFace()==org.bukkit.block.data.FaceAttachable.AttachedFace.WALL) {
            button.setType(AIR,false);
            log.info("Removed legacy lobby button.");
        }

        // Fingerprint of the original generator's material names in X/Z/Y order.
        java.security.MessageDigest digest;
        try { digest=java.security.MessageDigest.getInstance("SHA-256"); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
        var blocks=new java.util.ArrayList<Block>();
        for (int x=208;x<304;x++) for (int z=-48;z<48;z++) for (int y=79;y<89;y++) {
            Block b=w.getBlockAt(x,y,z);
            Material type=b.getType();
            digest.update((type.name()+"\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            if (!type.isAir()) blocks.add(b);
        }
        if (!java.util.HexFormat.of().formatHex(digest.digest()).equals(
                "8363a2ddb98cb79b0839cb4cba4f788bb7b6c3de0a2e6024126030f1401ea782")) {
            log.warning("Legacy arena differs from the generated layout. Leaving blocks intact.");
            return;
        }
        for (Block block:blocks) block.setType(AIR,false);
        data.remove(key);
        log.info("Removed legacy arena ("+blocks.size()+" blocks).");
    }

    public static void build(World w) {
        if (!"world".equals(w.getName()) || w.getPersistentDataContainer().has(BUILT, PersistentDataType.BYTE)) {
            return;
        }
        Range range = new Range(w);
        range.shell();
        range.pit();
        range.gantry();
        range.booth();
        for (Plate plate : PLATES) range.target(plate);
        w.getPersistentDataContainer().set(BUILT, PersistentDataType.BYTE, (byte) 1);
    }

    public static void reset(World w) {
        // The faces are static. Shooting does not alter any blocks or create a new set of signs.
    }

    private void put(int x, int y, int z, Material material) {
        Block b = world.getBlockAt(x, y, z);
        if (b.getType() != material) b.setType(material, false);
    }

    private void fill(int x0, int y0, int z0, int x1, int y1, int z1, Material material) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y <= y1; y++) put(x, y, z, material);
            }
        }
    }

    private void shell() {
        // Raised roof monitor, glazed clerestories and alternating steel wall bays.
        for (int z = -54; z <= 6; z++) {
            int bay = Math.floorMod(z + 3, 8);
            for (int x = -15; x <= 15; x++) {
                int a = Math.abs(x);
                boolean glass = a >= 2 && a <= 5 && bay != 0 && bay != 4;
                put(x, a < 7 ? 92 : 90, z, glass ? LIGHT_BLUE_STAINED_GLASS : STEEL);
            }
            for (int side : SIDES) {
                int x = side * 15;
                fill(x, 77, z, x, 81, z, bay == 0 ? STEEL : GRAY_CONCRETE);
                put(x, 82, z, CYAN_CONCRETE);
                put(x, 83, z, TRIM);
                fill(x, 84, z, x, 87, z, bay % 4 == 0 ? POLISHED_BASALT : CYAN_STAINED_GLASS);
                fill(x, 88, z, x, 89, z, STEEL);
                fill(side * 7, 90, z, side * 7, 92, z, bay == 0 ? STEEL : GLASS);
                put(side * 6, 91, z, POLISHED_BASALT);
                put(side * 13, 87, z, CYAN_CONCRETE);
                put(side * 9, 89, z, bay >= 2 && bay <= 5 ? SEA_LANTERN : STEEL);
            }
            if (bay == 0) truss(z);
        }
        for (int x = -14; x <= 14; x++) {
            int a = Math.abs(x);
            int roof = a <= 6 ? 92 : 90;
            fill(x, 79, 6, x, roof - 1, 6, GRAY_CONCRETE);
            fill(x, 77, -54, x, roof - 1, -54, a % 4 == 0 ? POLISHED_BASALT : DEEPSLATE_TILES);
            put(x, 85, -53, CYAN_CONCRETE);
            put(x, 86, -53, a % 4 == 2 ? SEA_LANTERN : TRIM);
            fill(x, 78, -53, x, 80, -53, POLISHED_BLACKSTONE);
            put(x, 78, -52, STEEL);
        }
    }

    private void truss(int z) {
        fill(-14, 88, z, 14, 88, z, STEEL);
        for (int side : SIDES) {
            int post = side * 14;
            fill(post, 79, z, post, 89, z, POLISHED_BASALT);
            put(post, 81, z, ORANGE_CONCRETE);
            put(post, 82, z, OCHRE_FROGLIGHT);
            for (int i = 1; i <= 3; i++) {
                int x = side * (14 - i);
                fill(x, 84 + i, z, x, 87, z, STEEL);
                put(x, 84 + i, z, TRIM);
            }
            for (int i = 0; i <= 6; i++) {
                put(side * i, 91 - Math.min(i, 6 - i), z, POLISHED_BASALT);
            }
            put(side * 4, 87, z, SEA_LANTERN);
        }
    }

    private void pit() {
        // A sunken service bed with two wheel tracks and a raised walkway on either side.
        for (int z = -53; z <= -4; z++) {
            int bay = Math.floorMod(z + 3, 8);
            for (int x = -12; x <= 12; x++) {
                int a = Math.abs(x);
                Material base = bay == 0 ? STEEL : GRAY_CONCRETE;
                if (a == 3 || a == 11) base = POLISHED_BASALT;
                if (a == 4 || a == 10) base = POLISHED_ANDESITE;
                if (a == 0 && bay < 3) base = CYAN_CONCRETE;
                if (a == 6 && bay == 4) base = SEA_LANTERN;
                put(x, 77, z, base);
            }
            for (int side : SIDES) {
                int edge = 13 * side;
                fill(edge, 77, z, edge, 78, z, STEEL);
                put(edge, 79, z, bay == 4 ? OCHRE_FROGLIGHT : TRIM);
                put(14 * side, 79, z, GRATE);
                if (bay == 0 || bay == 4) put(edge, 80, z, POLISHED_BLACKSTONE);
                else put(edge, 80, z, POLISHED_BLACKSTONE_SLAB);
            }
        }
        fill(-14, 77, -3, 14, 78, -3, STEEL);
        // Corrugated freight containers at the back of the bay.
        for (int side : SIDES) {
            for (int i = 0; i < 7; i++) {
                int x = side * (2 + i);
                Material paint = side < 0 ? CYAN_CONCRETE : WAXED_EXPOSED_CUT_COPPER;
                fill(x, 78, -52, x, 81, -50, i % 3 == 0 ? STEEL : paint);
                put(x, 82, -50, STEEL);
                put(x, 78, -50, POLISHED_BLACKSTONE);
                if (i % 3 == 0) put(x, 81, -50, ORANGE_CONCRETE);
            }
        }
    }

    private void gantry() {
        // A dock crane carries the range ID. Keep every suspended part above the plates.
        int z = -20;
        for (int x = -13; x <= 13; x++) {
            fill(x, 87, z - 1, x, 88, z, CYAN_CONCRETE);
            put(x, 86, z, Math.floorMod(x, 4) < 2 ? ORANGE_CONCRETE : POLISHED_BLACKSTONE);
            put(x, 88, z + 1, TRIM);
        }
        fill(-6, 86, z + 1, 6, 87, z + 1, BLACK_CONCRETE);
        for (int side : SIDES) {
            int x = 6 * side;
            fill(x, 86, z + 1, x, 87, z + 1, TRIM);
            put(side * 8, 85, z, OCHRE_FROGLIGHT);
            fill(side * 11, 84, z, side * 11, 85, z, IRON_CHAIN);
            put(side * 11, 83, z, WAXED_CUT_COPPER);
        }
        label(0, 87, z + 1, 4.6f, Component.text("KESTREL", ICE, TextDecoration.BOLD)
            .append(Component.text("  /  01", AMBER)));
    }

    private void booth() {
        for (int x = -14; x <= 14; x++) {
            int a = Math.abs(x);
            fill(x, 79, -3, x, 79, 5, a < 3 ? GRAY_CONCRETE : STEEL);
            put(x, 79, -3, a % 4 < 2 ? ORANGE_CONCRETE : BLACK_CONCRETE);
            if (a > 4) {
                fill(x, 80, -3, x, 84, -3, CYAN_CONCRETE);
                fill(x, 81, -3, x, 82, -3, a % 4 == 0 ? STEEL : CYAN_STAINED_GLASS);
                put(x, 83, -3, TRIM);
            }
            fill(x, 85, -3, x, 85, 5, a == 2 ? SEA_LANTERN : POLISHED_BLACKSTONE);
        }
        fill(-3, 80, -3, 3, 80, -3, POLISHED_DEEPSLATE_SLAB);
        fill(-3, 84, -3, 3, 84, -3, STEEL);
        for (int side : SIDES) {
            int x = 5 * side;
            fill(x, 80, -3, x, 84, 5, STEEL);
            fill(x, 81, -1, x, 82, 4, CYAN_STAINED_GLASS);
            fill(x, 80, 2, x, 84, 2, POLISHED_BASALT);
            fill(4 * side, 80, -3, 4 * side, 84, -3, POLISHED_BASALT);
            put(4 * side, 81, -3, TRIM);
            put(4 * side, 82, -3, SEA_LANTERN);
            put(3 * side, 80, -3, WAXED_CUT_COPPER_SLAB);
            fill(3 * side, 79, -2, 3 * side, 79, 4, TRIM);
            fill(2 * side, 80, 5, 2 * side, 84, 5, POLISHED_BASALT);
            put(2 * side, 82, 5, ORANGE_CONCRETE);
            fill(9 * side, 80, -2, 9 * side, 82, 5, CYAN_TERRACOTTA);
            fill(9 * side, 83, -2, 9 * side, 83, 5, TRIM);
            for (int z = -1; z <= 4; z += 3) {
                fill(8 * side, 80, z, 8 * side, 82, z, STEEL);
                put(8 * side, 81, z, OCHRE_FROGLIGHT);
                put(7 * side, 80, z, GRATE);
            }
        }
        // Roller shutter, kick plate and overhead pilot light behind the firing line.
        for (int y = 80; y <= 83; y++) {
            fill(-1, y, 5, 1, y, 5, y % 2 == 0 ? POLISHED_ANDESITE : SMOOTH_STONE);
        }
        fill(-1, 84, 5, 1, 84, 5, SEA_LANTERN);
        // Flush weapon mount on the east wall. Clear display centre at (4.8, 81.55, 0.5).
        fill(5, 80, -1, 5, 82, 1, LIGHT_GRAY_CONCRETE);
        fill(5, 83, -1, 5, 83, 1, TRIM);
        fill(4, 80, -1, 4, 80, 1, POLISHED_BLACKSTONE_SLAB);
        fill(4, 83, -1, 4, 83, 1, SEA_LANTERN);
        for (int z : new int[] {-2, 2}) {
            fill(5, 80, z, 5, 83, z, BLACK_CONCRETE);
            put(5, 82, z, ORANGE_CONCRETE);
        }
    }

    private void target(Plate p) {
        int x = p.x;
        int z = p.z;
        fill(x - 1, 78, z - 1, x + 1, 78, z, STEEL);
        fill(x, 79, z - 1, x, 83, z - 1, POLISHED_BASALT);
        put(x, 79, z, TRIM);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                put(x + dx, CENTRE + dy, z, face(dx, dy));
            }
            put(x + dx, 83, z, BLACK_CONCRETE);
            put(x + dx, 84, z, POLISHED_BLACKSTONE_SLAB);
            put(x + dx, 78, z + 1, dx == 0 ? SEA_LANTERN : POLISHED_BLACKSTONE_SLAB);
        }
        long metres = Math.round(Math.hypot(x, z));
        label(x, 83.5, z, metres <= 20 ? 2.7f : 3.4f,
            Component.text(Long.toString(metres), ICE, TextDecoration.BOLD).append(Component.text(" m", AMBER)));
    }

    /** Paint directly on the south face of the backing plate, with no billboard rotation. */
    private void label(int x, double centreY, int z, float scale, Component text) {
        Location at = new Location(world, x + 0.5, centreY - scale * 0.125, z + 1.015);
        // If initial generation was interrupted, do not duplicate a label already saved in its chunk.
        for (TextDisplay old : world.getNearbyEntitiesByType(TextDisplay.class, at, 0.4)) {
            if (old.getScoreboardTags().contains(SIGN)) return;
        }
        world.spawn(at, TextDisplay.class, sign -> {
            sign.addScoreboardTag(SIGN);
            sign.text(text);
            sign.setPersistent(true);
            sign.setInvulnerable(true);
            sign.setBillboard(Display.Billboard.FIXED);
            sign.setTransformationMatrix(new Matrix4f().scaling(scale));
            sign.setBrightness(new Display.Brightness(15, 15));
            sign.setDefaultBackground(false);
            sign.setBackgroundColor(Color.fromARGB(0));
            sign.setViewRange(1.6f);
        });
    }
}
