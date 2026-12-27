package jp.kestrel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.MainHand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** One private instrument panel. All parts share a pivot so their motion stays in sync. */
final class Deck {
    private static final int WHITE = 0xEEFFF9, TEAL = 0x54F0D0, MUTED = 0x94B1B7;
    private static final int AMBER = 0xFFBC54, RED = 0xFF755E;
    private static final Display.Brightness LIT = new Display.Brightness(15, 15);
    private static final Color CLEAR = Color.fromARGB(0, 0, 0, 0);

    private final JavaPlugin plugin;
    private final Player owner;
    private final List<Display> parts = new ArrayList<>();
    private ScreenHud screen;
    private TextDisplay overlay;
    private boolean fixed=true, previousAim;
    private String placement="right";
    private int fov=70;
    private boolean enabled=true;
    private Weapon current;
    private Location pivot;
    private boolean shown;
    private TextDisplay mode, rounds, limit, accuracy, count, bull;
    private BlockDisplay fill;
    private int previousAmmo, previousCapacity, previousShots, previousHits, previousCriticals;
    private double previousProgress;

    Deck(JavaPlugin plugin, Player player) {
        this.plugin = plugin;
        this.owner = player;
        screen=new ScreenHud(owner,false,fov);
    }

    void configure(String option) {
        if (option.isEmpty()) enabled=!enabled;
        else if (option.equals("off")) enabled=false;
        else if (List.of("right","left","foot","3d").contains(option)) {
            fixed=option.equals("right") || option.equals("left");
            placement=option;
            enabled=true;
        } else if (option.matches("[0-9]{2,3}") && Integer.parseInt(option)>=30 && Integer.parseInt(option)<=110) {
            fov=Integer.parseInt(option);
            fixed=false;
            if (!placement.equals("left")) placement="3d";
            enabled=true;
        } else {
            owner.sendMessage("/range ui  right・left・3d・foot・off  または立体表示の視野角 30～110");
            return;
        }
        close();
        screen=placement.equals("foot") ? null : new ScreenHud(owner,placement.equals("left"),fov);
        String label=switch(placement) { case "left" -> "左上"; case "foot" -> "足元"; default -> "右上"; };
        owner.sendMessage("成績パネル  "+(!enabled ? "OFF" : label+(screen==null?"":fixed?"  /  自動調整":"  /  3D  視野角 "+fov)));
    }

    void tick(Weapon weapon,int ammo, int capacity, double reloadProgress, int shots, int hits, int criticals, boolean aiming) {
        if (current!=weapon) { previousCapacity=-1; current=weapon; }
        if (!enabled) return;
        if (!owner.isOnline()) {
            close();
            return;
        }
        if (owner.isDead()) {
            visibility(false);
            return;
        }
        if (fixed) {
            if (overlay==null) {
                overlay=owner.getWorld().createEntity(owner.getEyeLocation(),TextDisplay.class);
                overlay.setDefaultBackground(false);
                overlay.setBackgroundColor(CLEAR);
                overlay.setLineWidth(2048);
                overlay.setSeeThrough(true);
                overlay.setShadowed(false);
                overlay.setBrightness(LIT);
                // Only the shader places this run on screen. Keep the underlying
                // geometry tiny when the client has not finished loading the pack.
                overlay.setTransformation(new Transformation(new Vector3f(0,0,-.75f),
                        new Quaternionf(),new Vector3f(.0001f),new Quaternionf()));
                screen.overlay(overlay);
            }
            if (!shown || ammo!=previousAmmo || capacity!=previousCapacity || reloadProgress!=previousProgress
                    || shots!=previousShots || hits!=previousHits || criticals!=previousCriticals || aiming!=previousAim) {
                overlay.text(PanelText.draw(placement.equals("left"),weapon,ammo,capacity,reloadProgress,shots,hits,criticals,aiming));
                previousAmmo=ammo; previousCapacity=capacity; previousProgress=reloadProgress;
                previousShots=shots; previousHits=hits; previousCriticals=criticals; previousAim=aiming;
            }
            visibility(true);
            return;
        } else if (screen!=null) {
            if (parts.isEmpty()) {
                pivot=owner.getEyeLocation();
                build();
            }
        } else if (!moveDeck()) return;
        update(ammo,capacity,reloadProgress,shots,hits,criticals);
        visibility(true);
    }

    private boolean moveDeck() {
        Location here = owner.getLocation();
        double yaw = Math.toRadians(here.getYaw());
        double side = owner.getMainHand() == MainHand.RIGHT ? -.36 : .36;
        Location next = place(here, yaw, side, .82);
        // Pull the deck in at the firing rail. Never draw labels through walls.
        if (blocked(next, yaw)) {
            next = place(here, yaw, side * .4, .44);
            if (blocked(next, yaw)) {
                visibility(false);
                return false;
            }
        }
        if (pivot == null || pivot.getWorld() != next.getWorld() || parts.stream().anyMatch(d -> !d.isValid())) {
            close();
            pivot = next;
            build();
        } else if (pivot.distanceSquared(next) > .000025 || Math.abs(pivot.getYaw() - next.getYaw()) > .5) {
            pivot = next;
            for (Display part : parts) part.teleport(pivot);
        }
        return true;
    }

    private void update(int ammo,int capacity,double reloadProgress,int shots,int hits,int criticals) {
        if (!shown || ammo != previousAmmo || capacity != previousCapacity || reloadProgress != previousProgress) {
            updateMagazine(ammo, capacity, reloadProgress);
            previousAmmo = ammo;
            previousCapacity = capacity;
            previousProgress = reloadProgress;
        }
        if (!shown || shots != previousShots || hits != previousHits || criticals != previousCriticals) {
            write(accuracy, shots == 0 ? "--" : Math.round(hits * 100.0 / shots) + "%", TEAL);
            write(count, score(hits) + " / " + score(shots), WHITE);
            write(bull, score(criticals), AMBER);
            previousShots = shots;
            previousHits = hits;
            previousCriticals = criticals;
        }
    }

    private static Location place(Location feet, double yaw, double side, double forward) {
        double x = feet.getX() - Math.sin(yaw) * forward - Math.cos(yaw) * side;
        double z = feet.getZ() + Math.cos(yaw) * forward - Math.sin(yaw) * side;
        return new Location(feet.getWorld(), x, feet.getY() + .35, z, feet.getYaw() - 180, 0);
    }

    private static boolean blocked(Location center, double yaw) {
        World world = center.getWorld();
        double sin = Math.sin(yaw), cos = Math.cos(yaw);
        for (int i = -1; i <= 1; i++) {
            double x = center.getX() + cos * i * .56 - sin * .20;
            double z = center.getZ() + sin * i * .56 + cos * .20;
            if (!world.getBlockAt((int) Math.floor(x), center.getBlockY(), (int) Math.floor(z)).isPassable()) {
                return true;
            }
        }
        return false;
    }

    private void build() {
        // Dimensions in 7 mm units. Lower left is (0,0), raised elements face the viewer.
        box(Material.GRAY_CONCRETE, 0, 0, -7, 160, 68, 6);
        box(Material.BLACK_CONCRETE, 2, 2, -1, 156, 64, 2);
        box(Material.CYAN_CONCRETE, 0, 11, 0, 3, 46, 2);
        box(Material.GRAY_CONCRETE, 74, 9, 1, 1, 50, 1);
        box(Material.GRAY_CONCRETE, 10, 10, 1, 56, 6, 1);
        fill = box(Material.CYAN_CONCRETE, 10, 10, 2, 56, 6, 1);
        if (screen==null) fill.setInterpolationDuration(2);

        mode = label(38, 50, .78f);
        rounds = label(27, 19, 3.0f);
        limit = label(56, 21, 1.0f);
        write(label(94, 46, .87f), "命中率", MUTED);
        write(label(94, 27, .87f), "命中数", MUTED);
        write(label(94, 8, .87f), "中心", MUTED);
        accuracy = label(131, 43, 1.65f);
        count = label(131, 27, .74f);
        bull = label(131, 7, 1.1f);
    }

    private void updateMagazine(int ammo, int capacity, double progress) {
        boolean reloading = progress >= 0, low = ammo * 4 <= capacity;
        double ratio = reloading ? progress : (double) ammo / Math.max(1, capacity);
        int ink = reloading ? AMBER : ammo == 0 ? RED : low ? AMBER : TEAL;
        String status = reloading ? "RELOAD " + Math.round(100 * ratio) + "%"
                : ammo == 0 ? "EMPTY" : current+" / "+current.mode;
        write(mode, status, ink);
        write(rounds, ammo < 10 ? "0" + ammo : Integer.toString(ammo), low || reloading ? ink : WHITE);
        write(limit, "/" + capacity, MUTED);
        Material tint = reloading || low ? Material.ORANGE_CONCRETE : Material.CYAN_CONCRETE;
        if (fill.getBlock().getMaterial() != tint) fill.setBlock(tint.createBlockData());
        float width = Math.clamp((float) ratio * 56, .01f, 56f);
        Transformation size=frame(10,10,2,width,6,1);
        if (screen!=null) screen.resize(fill,size);
        else {
            fill.setTransformation(size);
            fill.setInterpolationDelay(0);
        }
    }

    private static String score(int value) {
        return value > 999 ? "999+" : Integer.toString(value);
    }

    private static void write(TextDisplay text, String value, int rgb) {
        Component content = Component.text(value, TextColor.color(rgb));
        if (!content.equals(text.text())) text.text(content);
    }

    private Transformation frame(int x, int y, int z, float w, float h, float d) {
        if (screen!=null) return new Transformation(new Vector3f(x-80,y-34,z),
                new Quaternionf(),new Vector3f(w,h,d),new Quaternionf());
        // Keep rotation explicit so the magazine's interpolated width cannot swap scale axes.
        Quaternionf tilt = new Quaternionf().rotationX((float) Math.toRadians(-56));
        Vector3f offset = new Vector3f(x - 80, y - 34, z).mul(.007f).rotate(tilt);
        return new Transformation(offset, tilt, new Vector3f(w, h, d).mul(.007f), new Quaternionf());
    }

    private BlockDisplay box(Material material, int x, int y, int z, int width, int height, int depth) {
        return spawn(BlockDisplay.class, block -> {
            block.setBlock(material.createBlockData());
            block.setTransformation(frame(x, y, z, width, height, depth));
        });
    }

    private TextDisplay label(int x, int y, float pixelSize) {
        return spawn(TextDisplay.class, text -> {
            text.setDefaultBackground(false);
            text.setBackgroundColor(CLEAR);
            text.setLineWidth(400);
            text.setShadowed(false);
            text.setSeeThrough(false);
            float scale = pixelSize * 40;
            text.setTransformation(frame(x, y, 3, scale, scale, scale));
        });
    }

    private <T extends Display> T spawn(Class<T> type, Consumer<T> configure) {
        if (screen!=null) {
            T display=pivot.getWorld().createEntity(pivot,type);
            display.setBrightness(LIT);
            configure.accept(display);
            parts.add(display);
            screen.add(display);
            return display;
        }
        T part = pivot.getWorld().spawn(pivot, type, display -> {
            // Set before insertion into the world, including for future joiners.
            display.setVisibleByDefault(false);
            display.setPersistent(false);
            display.setInvulnerable(true);
            display.setBillboard(Display.Billboard.FIXED);
            display.setBrightness(LIT);
            display.setTeleportDuration(1);
            configure.accept(display);
        });
        parts.add(part);
        return part;
    }

    private void visibility(boolean visible) {
        if (screen!=null) {
            if (visible) screen.tick();
            else screen.hide();
            shown=visible;
            return;
        }
        if (visible == shown) return;
        for (Display part : parts) {
            if (visible) owner.showEntity(plugin, part);
            else owner.hideEntity(plugin, part);
        }
        shown = visible;
    }

    void close() {
        overlay=null;
        if (screen!=null) screen.clear();
        else for (Display part : parts) part.remove();
        parts.clear();
        pivot = null;
        shown = false;
    }
}
