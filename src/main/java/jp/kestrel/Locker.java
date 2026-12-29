package jp.kestrel;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Backups live in the same player save as the temporary inventory, never a second database. */
final class Locker {
    private static final NamespacedKey RANGE=new NamespacedKey("kestrel","range_locker_v1");
    private static final NamespacedKey PHONE=new NamespacedKey("kestrel","phone_hand_v1");

    private static void store(Player p,NamespacedKey key,ItemStack[] items) {
        var data=p.getPersistentDataContainer();
        if (data.has(key)) throw new IllegalStateException("Locker already occupied");
        byte[] payload=ItemStack.serializeItemsAsBytes(items);
        byte[] record=new byte[payload.length+1];
        record[0]=(byte)p.getInventory().getHeldItemSlot();
        System.arraycopy(payload,0,record,1,payload.length);
        data.set(key,PersistentDataType.BYTE_ARRAY,record);
    }

    static boolean training(Player p) {
        return p.getPersistentDataContainer().has(RANGE);
    }

    static void enter(Player p) {
        var inv=p.getInventory();
        store(p,RANGE,inv.getContents());
        inv.clear();
    }

    static void showPhone(Player p) {
        var inv=p.getInventory();
        store(p,PHONE,new ItemStack[]{inv.getItemInMainHand()});
        inv.setItemInMainHand(Kit.phone());
    }

    private static boolean restore(Player p,NamespacedKey key) {
        var data=p.getPersistentDataContainer();
        byte[] bytes=data.get(key,PersistentDataType.BYTE_ARRAY);
        if (bytes==null) return false;
        var inv=p.getInventory();
        var items=ItemStack.deserializeItemsFromBytes(java.util.Arrays.copyOfRange(bytes,1,bytes.length));
        int slot=bytes[0];
        if (slot<0 || slot>8 || items.length!=(key==RANGE?inv.getSize():1))
            throw new IllegalStateException("Unexpected inventory snapshot");
        if (key==RANGE) {
            inv.setContents(items);
            inv.setHeldItemSlot(slot);
        } else inv.setItem(slot,items[0]);
        data.remove(key);
        return true;
    }

    static void hidePhone(Player p) { restore(p,PHONE); }

    static boolean exit(Player p) {
        hidePhone(p);
        return restore(p,RANGE);
    }

    static boolean recover(Player p) {
        boolean returning=exit(p);
        // Before the split every range model was a loan, including retired IDs.
        if (!returning) {
            var inv=p.getInventory();
            for (int i=0;i<inv.getSize();i++)
                if (Kit.isRangeItem(inv.getItem(i))) inv.setItem(i,null);
        }
        return returning;
    }
}
