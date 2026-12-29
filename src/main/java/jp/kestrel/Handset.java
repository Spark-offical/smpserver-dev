package jp.kestrel;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

/** One connected player's phone. Conversations live in the local city database. */
final class Handset {
    enum Preference {
        BAY, SILENT, REJECT, RAW, LINEAR;
        final NamespacedKey key=new NamespacedKey("kestrel","phone_"+name().toLowerCase(java.util.Locale.ROOT));
    }
    record Contact(UUID id,String name) {}
    static final int DM_LIMIT=200;
    static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("HH:mm");
    static final List<String> QUICK=List.of("今から遊ぼう！","射撃場に集合！","準備できたよ","了解！");
    final Kestrel plugin;
    final CityStore store;
    private java.time.LocalDate rewarded;
    private long nextPhoto;
    private final Player owner;
    final PhoneDialogs dialogs;
    final PhoneCalculator calculator=new PhoneCalculator();
    private long nextSend, started, elapsed;
    boolean unread;
    int revision;

    Handset(Kestrel plugin,Player owner) {
        this.plugin=plugin;
        this.owner=owner;
        store=plugin.city;
        unread=store.unread(owner.getUniqueId());
        dialogs=new PhoneDialogs(owner,this,plugin.pulse);
    }

    boolean enabled(Preference pref) {
        return owner.getPersistentDataContainer().has(pref.key,PersistentDataType.BYTE);
    }

    void toggle(Preference pref) {
        var data=owner.getPersistentDataContainer();
        if (enabled(pref)) data.remove(pref.key);
        else data.set(pref.key,PersistentDataType.BYTE,(byte)1);
    }

    private Contact contact() { return new Contact(owner.getUniqueId(),owner.getName()); }

    List<Contact> contacts() {
        return plugin.getServer().getOnlinePlayers().stream()
                .filter(p->p!=owner && owner.canSee(p) && p.canSee(owner))
                .map(p->new Contact(p.getUniqueId(),p.getName()))
                .sorted(java.util.Comparator.comparing(Contact::name)).limit(4).toList();
    }

    boolean atm() { return plugin.atATM(owner); }
    void rangeHit() {
        var day=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Tokyo"));
        if (!day.equals(rewarded) && store.rangeHit(owner.getUniqueId(),day)) {
            rewarded=day;
            notifyBank("射撃報酬  現金 +"+CityStore.yen(plugin.prize));
        }
    }
    void notifyBank(String note) {
        revision++;
        owner.sendMessage(Component.text("銀行  /  "+note,TextColor.color(0x67f3cd)));
    }
    boolean startCamera() {
        long now=System.currentTimeMillis();
        if (now<nextPhoto) return false;
        nextPhoto=now+3000;
        return true;
    }

    String send(Contact to,String input) { return send(to,input,0); }
    String send(Contact to,String input,long photo) {
        String text=photo==0?PulseFeed.clean(input,DM_LIMIT):"写真";
        if (text.isEmpty()) return "本文を入力してください";
        var other=plugin.handset(to.id());
        if (other==null || other==this || !other.owner.isOnline() ||
                !owner.canSee(other.owner) || !other.owner.canSee(owner)) return "相手はオフラインです";
        if (other.enabled(Preference.REJECT)) return "相手は受信オフです";
        long now=System.currentTimeMillis();
        if (now<nextSend) return "少し待ってください";
        nextSend=now+3000;
        store.send(owner.getUniqueId(),to.id(),text,photo);
        revision++;
        other.receive(contact(),text);
        return "送信しました";
    }

    void test() { receive(new Contact(null,"REDLINE RUN"),"通知テストです"); }

    private void receive(Contact from,String text) {
        revision++;
        if (from.id()!=null) unread=true;
        owner.sendMessage(Component.text("▣  "+from.name()+"  ",TextColor.color(0x67f3cd))
                .append(Component.text((from.id()==null?text:"新着メッセージ")+"   /phone",TextColor.color(0xf0f4ff))));
        if (!enabled(Preference.SILENT))
            owner.playSound(owner.getLocation(),Sound.BLOCK_NOTE_BLOCK_CHIME,.55f,1.55f);
    }

    boolean running() { return started!=0; }
    long millis() { return (elapsed+(running()?System.nanoTime()-started:0))/1_000_000; }
    void startStop() {
        if (running()) {
            elapsed+=System.nanoTime()-started;
            started=0;
        } else started=System.nanoTime();
    }
    void resetWatch() { elapsed=started=0; }
}
