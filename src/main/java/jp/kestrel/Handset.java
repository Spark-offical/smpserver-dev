package jp.kestrel;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

/** One connected player's phone. Only preferences survive reconnects. */
final class Handset {
    enum Preference {
        BAY, SILENT, REJECT, RAW, LINEAR;
        final NamespacedKey key=new NamespacedKey("kestrel","phone_"+name().toLowerCase(java.util.Locale.ROOT));
    }
    record Contact(UUID id,String name) {}
    record Message(Contact sender,String text,String time) {}
    record Exchange(UUID other,String from,String text,String time) {}
    static final int DM_LIMIT=200;
    static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("HH:mm");
    static final List<String> QUICK=List.of("今から遊ぼう！","射撃場に集合！","準備できたよ","了解！");
    private final Kestrel plugin;
    private final Player owner;
    private final List<Message> inbox=new ArrayList<>();
    private final List<Exchange> history=new ArrayList<>();
    final PhoneDialogs dialogs;
    private long nextSend, started, elapsed;
    boolean unread;
    int revision;

    Handset(Kestrel plugin,Player owner) {
        this.plugin=plugin;
        this.owner=owner;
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

    List<Message> messages() { return List.copyOf(inbox); }

    List<Exchange> recent(Contact to) {
        return history.stream().filter(e->e.other().equals(to.id())).limit(6).toList().reversed();
    }

    private void remember(Contact other,String from,String text) {
        if (history.size()>=48) history.removeLast();
        history.addFirst(new Exchange(other.id(),from,text,LocalTime.now().format(TIME)));
    }

    String send(Contact to,String input) {
        String text=PulseFeed.clean(input,DM_LIMIT);
        if (text.isEmpty()) return "本文を入力してください";
        var other=plugin.handset(to.id());
        if (other==null || other==this || !other.owner.isOnline() ||
                !owner.canSee(other.owner) || !other.owner.canSee(owner)) return "相手はオフラインです";
        if (other.enabled(Preference.REJECT)) return "相手は受信オフです";
        long now=System.currentTimeMillis();
        if (now<nextSend) return "少し待ってください";
        nextSend=now+3000;
        remember(to,"自分",text);
        other.receive(contact(),text);
        return "送信しました";
    }

    void test() { receive(new Contact(null,"KESTREL"),"通知テストです"); }

    private void receive(Contact from,String text) {
        if (from.id()!=null) remember(from,from.name(),text);
        if (inbox.size()>=4) inbox.removeLast();
        inbox.addFirst(new Message(from,text,LocalTime.now().format(TIME)));
        revision++;
        unread=true;
        owner.sendMessage(Component.text("▣  "+from.name()+"  ",TextColor.color(0x67f3cd))
                .append(Component.text(text+"   /phone",TextColor.color(0xf0f4ff))));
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
