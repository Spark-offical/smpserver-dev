package jp.kestrel;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import jp.kestrel.Handset.Contact;
import jp.kestrel.Handset.Message;
import static jp.kestrel.Handset.Preference.*;
import org.bukkit.Sound;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

/** The device uses the same local coordinates as the 160 x 304 phone artwork. */
final class PhonePanel extends ScreenPanel {
    private static final int X=425,Y=34,WIDTH=160,HEIGHT=304,OPEN=8;
    private static final int PULSE=6, BACK=7, HOME_BAR=8;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("M月d日  E曜日",Locale.JAPANESE);
    private static final List<String> APPS=List.of("連絡先","メッセージ","射撃記録","時計","ガイド","設定");
    private enum Page { HOME, CONTACTS, INBOX, RANGE, CLOCK, GUIDE, SETTINGS, SEND }
    private final Handset phone;
    private final String[] stats;
    private final ItemDisplay glass,focus,arrow,badge;
    private final TextDisplay title,subtitle,clock,date;
    private final TextDisplay[] names=new TextDisplay[4],details=new TextDisplay[4];
    private Page page=Page.HOME, origin;
    private Contact recipient;
    private List<Contact> contacts=List.of();
    private List<Message> messages=List.of();
    private int app, hover=-1, revision, statusUntil;

    PhonePanel(Player owner,Handset phone,String weapon,int ammo,int shots,int hits,int bull,int fov) {
        super(owner,fov);
        this.phone=phone;
        phone.dialogs.attach(this);
        stats=new String[]{weapon+"   /   "+ammo,hits+" / "+shots,shots==0?"—":Math.round(100.0*hits/shots)+"%",String.valueOf(bull)};
        glass=image(X+80,Y+152,WIDTH,HEIGHT,0,null);
        focus=image(X+80,Y+152,42,48,1,null);
        badge=image(X+94,Y+130,12,12,1,null);
        arrow=image(X+80,Y+152,14,18,3,null);
        date=label(X+80,Y+44,1.04f);
        clock=label(X+80,Y+77,3.55f);
        title=label(X+84,Y+43,1.35f);
        subtitle=label(X+80,Y+61,.94f);
        for (int i=0;i<4;i++) {
            names[i]=label(X+80,Y+86+i*46,1.06f);
            details[i]=label(X+80,Y+101+i*46,1.02f);
        }
        pointer.snap(80,103);
        render();
        hud.slideFromBottom(360);
        hud.tick();
    }

    private void row(int i,String name,String value) {
        write(names[i],name,WHITE);
        write(details[i],value,MINT);
    }

    private void time() {
        var now=LocalDateTime.now();
        if (page==Page.HOME) {
            write(clock,now.format(Handset.TIME),WHITE);
            write(date,now.format(DATE),WHITE);
        } else if (page==Page.CLOCK) {
            long ms=phone.millis();
            row(0,now.format(DATE),now.format(Handset.TIME));
            row(1,"ストップウォッチ",String.format(Locale.ROOT,"%02d:%02d.%d",ms/60000,ms/1000%60,ms/100%10));
        }
    }

    private void render() {
        revision=phone.revision;
        boolean home=page==Page.HOME;
        texture(glass,!home?"phone_app":phone.enabled(BAY)?"phone_bay":"phone_dusk");
        texture(badge,home && phone.unread?"phone_dot":null);
        write(title,home?"":page==Page.SEND?"定型文を送信":APPS.get(app),WHITE);
        write(subtitle,"",DIM);
        write(clock,"",WHITE);
        write(date,"",WHITE);
        for (int i=0;i<4;i++) row(i,"","");
        switch (page) {
            case HOME -> time();
            case CONTACTS -> {
                contacts=phone.contacts();
                write(subtitle,"オンライン  /  "+contacts.size()+"人",MINT);
                if (contacts.isEmpty()) row(0,"ほかの接続者なし","右クリックで戻る");
                for (int i=0;i<contacts.size();i++) row(i,contacts.get(i).name(),"メッセージを送る");
            }
            case INBOX -> {
                messages=phone.messages();
                phone.unread=false;
                write(subtitle,"受信  /  最新4件",DIM);
                if (messages.isEmpty()) row(0,"受信したメッセージは","ありません");
                for (int i=0;i<messages.size();i++) {
                    var m=messages.get(i);
                    row(i,m.sender().name(),PulseFeed.preview(m.text(),12));
                }
            }
            case SEND -> {
                write(subtitle,recipient.name(),MINT);
                for (int i=0;i<4;i++) row(i,Handset.QUICK.get(i),"タップで送信");
            }
            case RANGE -> {
                write(subtitle,"RANGE  01",MINT);
                row(0,"武器  /  残弾",stats[0]);
                row(1,"命中  /  射撃",stats[1]);
                row(2,"命中率",stats[2]);
                row(3,"中心命中",stats[3]);
            }
            case CLOCK -> {
                time();
                row(2,phone.running()?"停止":"スタート","左クリック");
                row(3,"リセット","左クリック");
            }
            case GUIDE -> {
                row(0,"スマホ","Shift + Q   /phone");
                row(1,"マウス・ホイール","選択して左で決定");
                row(2,"武器カスタム","Shift + F");
                row(3,"右で戻る","F で閉じる");
            }
            case SETTINGS -> {
                row(0,"壁紙",phone.enabled(BAY)?"ベイサイド":"サンセット");
                row(1,"カーソル設定","感度  "+sensitivity(owner)+"%");
                row(2,"通知音・DM受信",phone.enabled(REJECT)?"受信オフ":"受信オン");
                row(3,"通知テスト","自分に送信");
            }
        }
        drawPointer();
    }

    private boolean active(int i) {
        return switch (page) {
            case HOME, SETTINGS, SEND -> true;
            case CONTACTS -> i<contacts.size();
            case INBOX -> i<messages.size() && messages.get(i).sender().id()!=null;
            case CLOCK -> i>=2;
            default -> false;
        };
    }

    private int hit() {
        if (pointer.over(80,293,62,13)) return HOME_BAR;
        if (page==Page.HOME) {
            if (pointer.over(80,237,134,23)) return PULSE;
            for (int i=0;i<6;i++) if (pointer.over(34+i%3*46,147+i/3*53,42,48)) return i;
        } else {
            if (pointer.over(24,43,22,22)) return BACK;
            for (int i=0;i<4;i++) if (active(i) && pointer.over(80,93+46*i,134,40)) return i;
        }
        return -1;
    }

    private void drawPointer() {
        if (age<OPEN) return;
        hover=hit();
        texture(arrow,hover<0?"bench_pointer":"bench_pointer_hot");
        hud.pointer(arrow,X+pointer.x,Y+pointer.y);
        if (hover<0 || hover==HOME_BAR) { texture(focus,null); return; }
        if (hover==PULSE) {
            texture(focus,"phone_row");
            hud.resize(focus,frame(X+80-272,144-Y-237,1,134,23,1));
            return;
        }
        boolean home=page==Page.HOME, back=hover==BACK;
        int x=back?24:home?34+hover%3*46:80;
        int y=back?43:home?147+hover/3*53:93+hover*46;
        texture(focus,back?"phone_back":home?"phone_focus":"phone_row");
        hud.resize(focus,frame(X+x-272,144-Y-y,1,back?22:home?42:134,back?22:home?48:40,1));
    }

    void scroll(int delta) {
        if (age<OPEN || delta==0) return;
        int count=page==Page.HOME?7:5;
        int pos=hover<0 || hover==HOME_BAR?(delta>0?-1:0):hover==BACK?4:hover;
        do pos=Math.floorMod(pos+delta,count); while (pos!=4 && !active(pos));
        if (pos==PULSE) pointer.snap(80,237);
        else if (page==Page.HOME) pointer.snap(34+pos%3*46,147+pos/3*53);
        else if (pos==4) pointer.snap(24,43);
        else pointer.snap(80,93+pos*46);
        drawPointer();
    }

    private void open(Page next) {
        page=next;
        statusUntil=0;
        if (page==Page.HOME) pointer.snap(34+app%3*46,147+app/3*53);
        else pointer.snap(80,60);
        render();
    }

    void status(String message) {
        write(subtitle,message,GOLD);
        statusUntil=age+38;
    }

    void quick(Contact to) {
        recipient=to;
        origin=page;
        open(Page.SEND);
    }

    void dialogClosed() {
        ignoreUntil=age+4;
        render();
    }

    @Override void close() {
        phone.dialogs.close();
        super.close();
    }

    boolean back() {
        int gap=age-lastBack;
        lastBack=age;
        if (gap<=5 || age<OPEN) return false;
        if (page==Page.HOME) return true;
        ignoreUntil=age+3;
        open(page==Page.SEND?origin:Page.HOME);
        return false;
    }

    Click confirm() {
        if (age<OPEN || age<ignoreUntil || age-lastClick<5) return Click.NONE;
        lastClick=age;
        move();
        int i=hit();
        if (i<0) return Click.NONE;
        if (!phone.enabled(SILENT)) owner.playSound(owner.getLocation(),Sound.UI_BUTTON_CLICK,.17f,1.5f);
        if (i==HOME_BAR) {
            if (page==Page.HOME) return Click.CLOSE;
            open(Page.HOME);
        } else if (i==PULSE) phone.dialogs.timeline(false,0);
        else if (i==BACK) back();
        else switch (page) {
            case HOME -> { app=i; open(Page.values()[i+1]); }
            case INBOX, CONTACTS -> {
                Contact to=page==Page.INBOX?messages.get(i).sender():contacts.get(i);
                phone.dialogs.direct(to);
            }
            case SEND -> {
                String result=phone.send(recipient,Handset.QUICK.get(i));
                open(origin);
                status(result);
            }
            case CLOCK -> {
                if (i==2) phone.startStop(); else phone.resetWatch();
                render();
            }
            case SETTINGS -> {
                if (i==1) phone.dialogs.cursor();
                else if (i==2) phone.dialogs.notifications();
                else if (i==3) phone.test();
                else phone.toggle(BAY);
                render();
                if (i==3) status("テストを送信しました");
            }
            default -> {}
        }
        return Click.NONE;
    }

    private void move() {
        if (moved(WIDTH,HEIGHT)) drawPointer();
    }

    void tick() {
        age++;
        if (age<=OPEN) {
            float t=1-age/(float)OPEN;
            hud.slideFromBottom(360*t*t*t);
            if (age==OPEN) drawPointer();
        }
        move();
        if (age==statusUntil || phone.revision!=revision && (page==Page.HOME || page==Page.INBOX)) render();
        else if (age%20==0 && page==Page.CONTACTS && !contacts.equals(phone.contacts())) render();
        else if (age%20==0 || page==Page.CLOCK && phone.running() && age%2==0) time();
        hud.tick();
    }
}
