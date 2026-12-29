package jp.kestrel;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** Each permanent account has a separate interior. Only the street is shared. */
final class District {
    static final int X=128;
    enum Zone { ROOM, STREET, STATION, RANGE, OUTSIDE }
    private final World world;
    private final Player player;
    private final Address room;
    record Address(int x,int z) {
        static Address of(CityStore.Account account,java.util.UUID resident) {
            if (!account.id().equals(resident)) throw new IllegalArgumentException("Wrong resident");
            long index=account.number()-100001;
            return new Address(512+24*(int)(index%32),512+24*Math.toIntExact(index/32));
        }

        Zone cityZone(int px,int y,int pz) {
            if (y>=80 && y<85 && Math.abs(px-x)<=4 && Math.abs(pz-z)<=4) return Zone.ROOM;
            if (y>=80 && y<94 && Math.abs(px-X)<=10 && pz>=-34 && pz<=14)
                return pz<=-10?Zone.STATION:Zone.STREET;
            return Zone.OUTSIDE;
        }
    }
    private Zone last;
    private Location lastStreet;

    District(World world,Player player,CityStore.Account account) {
        this.world=world;
        this.player=player;
        room=Address.of(account,player.getUniqueId());
        CityBlocks.room(world,room.x,room.z);
    }

    Location home() { return new Location(world,room.x+.5,80,room.z-2.5,0,0); }
    private Location street() { return new Location(world,X+.5,80,11.5,180,0); }
    private Location reception() { return new Location(world,X-6.5,80,6.5,-90,0); }

    Zone zone(Location l) {
        if (l.getWorld()!=world) return Zone.OUTSIDE;
        if (Range.contains(l)) return Zone.RANGE;
        return room.cityZone(l.getBlockX(),l.getBlockY(),l.getBlockZ());
    }

    boolean validDestination(Location to) {
        var dest=zone(to);
        return Locker.training(player)?dest==Zone.RANGE:dest!=Zone.OUTSIDE && dest!=Zone.RANGE;
    }

    void join() {
        var pos=player.getLocation();
        boolean returning=Locker.recover(player);
        if (returning) player.teleport(reception());
        else if (!player.hasPlayedBefore() || !validDestination(pos)) player.teleport(home());
        // Vanilla persists the exact street position. A reconnect is not a way home.
        player.setInvulnerable(false);
        announce(zone(player.getLocation()));
    }

    boolean atDesk() {
        Location l=player.getLocation();
        return zone(l)==Zone.STREET && l.getBlockX()<=X-7 && Math.abs(l.getBlockZ()-6)<=2;
    }

    void enter(Shooter s) {
        if (Locker.training(player) || !atDesk()) {
            player.sendMessage("住宅街の赤い射撃場受付で入場できます。");
            return;
        }
        if (player.isDead() || player.isInsideVehicle() || !player.getItemOnCursor().isEmpty()) return;
        s.closeBench();
        player.closeInventory();
        player.clearActiveItem();
        Locker.enter(player);
        if (!player.teleport(Range.spawn(world))) {
            Locker.exit(player);
            return;
        }
        player.setInvulnerable(true);
        s.reset(false);
        announce(Zone.RANGE);
        player.sendMessage("私物をお預かりしました。背面の赤い出口か /range leave で返却します。");
        Kestrel.help(player);
    }

    void leave(Shooter s) {
        if (!Locker.training(player)) return;
        player.closeInventory();
        s.endPractice();
        Locker.exit(player);
        player.setInvulnerable(false);
        if (!player.teleport(reception())) player.teleport(street());
        announce(Zone.STREET);
        player.sendMessage("貸出品を返却し、私物を元の枠に戻しました。");
    }

    void tick(Shooter s) {
        if (player.isDead()) return;
        Location l=player.getLocation();
        int x=l.getBlockX(),z=l.getBlockZ();
        if (Locker.training(player)) {
            if (Range.contains(l) && x<=-3 && z>=4) leave(s);
            return;
        }
        var here=zone(l);
        if (here==Zone.OUTSIDE || here==Zone.RANGE) {
            player.teleport(lastStreet==null?home():lastStreet);
            return;
        }
        if (last!=here) announce(here);
        if (here==Zone.ROOM) {
            if (z==room.z+4 && Math.abs(x-room.x)<=1) player.teleport(street());
        } else if (z==14 && Math.abs(x-X)<=1) {
            player.teleport(home());
        } else if (x==X-10 && Math.abs(z-6)<=1) {
            enter(s);
        } else if (lastStreet==null || !lastStreet.getBlock().equals(l.getBlock())) {
            lastStreet=l;
        }
    }

    private void announce(Zone zone) {
        last=zone;
        String title=switch (zone) {
            case ROOM -> "自室   /   緑の玄関から外へ";
            case STREET -> "住宅街   /   安全区域";
            case STATION -> "駅前   /   遠征区域・下見";
            case RANGE -> "RANGE 01   /   貸出装備";
            default -> "";
        };
        player.sendActionBar(Component.text(title,TextColor.color(zone==Zone.STATION?0xff946f:0x7ffade)));
        player.playSound(player.getLocation(),Sound.UI_BUTTON_CLICK,.25f,zone==Zone.STATION?.72f:1.35f);
    }
}
