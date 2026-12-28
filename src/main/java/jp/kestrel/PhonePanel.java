package jp.kestrel;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import jp.kestrel.Handset.Contact;
import java.util.UUID;
import jp.kestrel.CityStore.*;
import static jp.kestrel.CityStore.yen;
import static jp.kestrel.CityStore.Action.*;
import org.bukkit.Location;
import static jp.kestrel.Handset.Preference.*;
import org.bukkit.Sound;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

/** The device uses the same local coordinates as the 160 x 304 phone artwork. */
final class PhonePanel extends ScreenPanel {
    private static final int X=425,Y=34,WIDTH=160,HEIGHT=304,OPEN=3;
    private static final int PULSE=7, BACK=9, HOME_BAR=10, PREV=11, NEXT=12;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("M月d日  E曜日",Locale.JAPANESE);
    private static final List<String> APPS=List.of("連絡先","メッセージ","射撃記録","時計","ガイド","設定","銀行","PULSE","カメラ");
    private enum Page { HOME, CONTACTS, INBOX, RANGE, CLOCK, GUIDE, SETTINGS, BANK, PULSE_APP, CAMERA,
        THREAD, SEND, TARGET, CASH, CONFIRM, RECEIPT, HISTORY, ALBUM, SHARE, CHECK_PHOTO, VIEW }
    private static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("MM/dd HH:mm").withZone(java.time.ZoneId.of("Asia/Tokyo"));
    private static String stamp(long time) { return STAMP.format(java.time.Instant.ofEpochMilli(time)); }
    private final Handset phone;
    private final String[] stats;
    private final ItemDisplay glass,focus,arrow,badge;
    private final TextDisplay title,subtitle,clock,date;
    private final TextDisplay[] names=new TextDisplay[4],details=new TextDisplay[4];
    private Page page=Page.HOME, origin;
    private Contact recipient;
    private List<Contact> contacts=List.of();
    private List<ThreadHead> threads=List.of();
    private List<Entry> entries=List.of();
    private List<Chat> messages=List.of();
    private final ItemDisplay[] bubbles=new ItemDisplay[3];
    private final TextDisplay preview;
    private final ItemDisplay pager;
    private final Location view;
    private final UUID me;
    private CityCamera camera;
    private Photo photo;
    private Order order;
    private int offset, albumIndex, threadIndex;
    private boolean more;
    private int app, hover=-1, revision, statusUntil;

    PhonePanel(Player owner,Handset phone,String weapon,int ammo,int shots,int hits,int bull,int fov) {
        super(owner,fov);
        this.phone=phone;
        me=owner.getUniqueId();
        view=owner.getEyeLocation();
        phone.dialogs.attach(this);
        stats=new String[]{weapon+"   /   "+ammo,hits+" / "+shots,shots==0?"—":Math.round(100.0*hits/shots)+"%",String.valueOf(bull)};
        glass=image(X+80,Y+152,WIDTH,HEIGHT,0,null);
        for (int i=0;i<3;i++) bubbles[i]=image(X+80,Y+93+i*46,134,40,.4f,null);
        preview=label(X+80,Y+154,.157f);
        pager=image(X+80,Y+269,134,30,.5f,null);
        focus=image(X+80,Y+152,42,48,1,null);
        badge=image(X+94,Y+102,12,12,1,null);
        arrow=image(X+80,Y+152,14,18,3,null);
        date=label(X+80,Y+38,1.04f);
        clock=label(X+80,Y+70,3.1f);
        title=label(X+84,Y+43,1.35f);
        subtitle=label(X+80,Y+61,.94f);
        for (int i=0;i<4;i++) {
            names[i]=label(X+80,Y+86+i*46,1.06f);
            details[i]=label(X+80,Y+101+i*46,1.02f);
        }
        pointer.snap(80,88);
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
        more=false;
        texture(glass,switch (page) {
            case HOME -> phone.enabled(BAY)?"phone_bay":"phone_dusk";
            case BANK, RECEIPT -> "phone_bank";
            case THREAD -> "phone_chat";
            case ALBUM, VIEW, CHECK_PHOTO -> "phone_gallery";
            default -> "phone_app";
        });
        texture(badge,home && phone.unread?"phone_dot":null);
        for (var bubble:bubbles) texture(bubble,null);
        write(preview,"",WHITE);
        write(title,switch (page) {
            case HOME -> "";
            case SEND -> "定型文を送信";
            case THREAD -> recipient.name();
            case TARGET -> "振込先";
            case CASH -> "ATM";
            case HISTORY -> "利用明細";
            case CONFIRM -> operation(order.kind())+"確認";
            case RECEIPT -> operation(order.kind())+"完了";
            case ALBUM -> "アルバム";
            case VIEW -> "写真";
            case SHARE, CHECK_PHOTO -> "写真を送る";
            default -> APPS.get(app);
        },WHITE);
        write(subtitle,"",DIM);
        write(clock,"",WHITE);
        write(date,"",WHITE);
        for (int i=0;i<4;i++) row(i,"","");
        switch (page) {
            case HOME -> time();
            case CONTACTS, SHARE -> {
                contacts=phone.contacts();
                write(subtitle,"オンライン  /  "+contacts.size()+"人",MINT);
                if (contacts.isEmpty()) row(0,"ほかの接続者なし","右クリックで戻る");
                for (int i=0;i<contacts.size();i++) row(i,contacts.get(i).name(),page==Page.SHARE?"送信先に選ぶ":"会話を開く");
            }
            case INBOX -> {
                threads=phone.store.threads(me,offset);
                more=threads.size()>4;
                write(subtitle,"会話  /  新着順",DIM);
                if (threads.isEmpty()) row(0,"まだ会話はありません","連絡先から新規作成");
                for (int i=0;i<Math.min(4,threads.size());i++) {
                    var t=threads.get(i);
                    var m=t.last();
                    row(i,(m.unread() && m.to().equals(me)?"●  ":"")+t.other().name(),PulseFeed.preview(m.text(),11));
                }
            }
            case THREAD -> {
                messages=phone.store.thread(me,recipient.id(),offset);
                more=messages.size()>3;
                phone.unread=phone.store.unread(me);
                write(subtitle,messages.isEmpty()?"最初のメッセージを送ろう":"タップで全文表示",DIM);
                for (int i=0;i<Math.min(3,messages.size());i++) {
                    var m=messages.get(i);
                    boolean mine=me.equals(m.from());
                    texture(bubbles[2-i],mine?"phone_outgoing":"phone_incoming");
                    row(2-i,(mine?"自分":"相手")+"  "+stamp(m.time()),m.photo()==0?PulseFeed.preview(m.text(),10):"▣  写真を見る");
                }
                row(3,"＋  メッセージ","自由入力・定型文");
            }
            case BANK, TARGET, CASH, CONFIRM, RECEIPT, HISTORY -> bank();
            case CAMERA -> {
                write(subtitle,"スマホを開いた向き",MINT);
                row(0,camera==null?"撮影する":"撮影中…","80 × 44  /  ドット絵");
                row(1,"アルバム","見る・DMで送る");
                row(2,"撮影のヒント","F で閉じて向きを変更");
                row(3,"8 で開く","正面の景色を撮影");
            }
            case ALBUM, VIEW, CHECK_PHOTO -> {
                if (page==Page.ALBUM) {
                    photo=phone.store.album(me,offset);
                    more=photo!=null && phone.store.album(me,offset+1)!=null;
                }
                if (photo==null) {
                    row(0,"写真がありません","");
                    row(3,"カメラへ","戻る");
                } else {
                    write(subtitle,stamp(photo.time()),MINT);
                    preview.text(CityCamera.render(photo.pixels()));
                    if (page==Page.CHECK_PHOTO) {
                        row(2,recipient.name(),"この写真を送信");
                        row(3,"キャンセル","送信先に戻る");
                    } else if (page==Page.ALBUM) {
                        row(2,"写真を送る","DMの宛先を選択");
                        row(3,"カメラへ","戻る");
                    } else row(3,"会話に戻る",recipient.name());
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
                row(0,"スマホ","8   Shift + Q   /phone");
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
        texture(pager,paged()?"phone_pager":null);
        drawPointer();
    }

    static String operation(Action kind) {
        return switch (kind) { case TRANSFER -> "振込"; case DEPOSIT -> "入金"; case WITHDRAW -> "出金"; };
    }

    private void bank() {
        var a=phone.store.account(me);
        String balance="預金  "+yen(a.bank()), cash="現金  "+yen(a.cash());
        write(subtitle,"口座番号  "+a.number(),MINT);
        switch (page) {
            case BANK -> {
                row(0,balance,cash);
                row(1,"振込","相手・口座番号から");
                row(2,"利用明細","取引履歴を見る");
                row(3,"ATM  /  入出金",phone.atm()?"利用できます":"射撃場の後ろへ");
            }
            case TARGET -> {
                contacts=phone.contacts();
                more=contacts.size()>offset+3;
                row(0,"口座番号で振込","オフラインにも対応");
                for (int i=0;i<3 && i+offset<contacts.size();i++)
                    row(i+1,contacts.get(i+offset).name(),"振込金額を入力");
            }
            case CASH -> {
                row(0,balance,cash);
                row(1,"預け入れ","現金 → 預金");
                row(2,"引き出し","預金 → 現金");
                row(3,"銀行へ戻る","キャンセル");
            }
            case CONFIRM, RECEIPT -> {
                var to=order.kind()==TRANSFER?phone.store.account(order.to()):null;
                row(0,to!=null?to.name():"ATM",to!=null?"口座  "+to.number():operation(order.kind()));
                long delta=order.kind()==DEPOSIT?order.amount():-order.amount();
                row(1,operation(order.kind())+"額",yen(order.amount()));
                if (page==Page.CONFIRM) {
                    row(2,operation(order.kind())+"を確定",a.bank()+delta<0?"残高不足":"取引後  "+yen(a.bank()+delta));
                    row(3,"キャンセル","戻る");
                } else {
                    row(2,balance,cash);
                    row(3,"銀行トップへ","完了");
                }
            }
            case HISTORY -> {
                entries=phone.store.history(me,offset);
                more=entries.size()>4;
                for (int i=0;i<Math.min(4,entries.size());i++) {
                    var e=entries.get(i);
                    long delta=e.bank()==0?e.cash():e.bank();
                    row(i,PulseFeed.preview(e.title(),15),stamp(e.time()).substring(0,5)+"  "+(e.bank()==0?"現金 ":"")+
                            (delta>=0?"+":"-")+yen(Math.abs(delta)));
                }
            }
            default -> throw new IllegalStateException();
        }
    }

    void confirmOrder(Order request) {
        order=request;
        open(Page.CONFIRM);
        ignoreUntil=age+7;
    }

    private void settle() {
        if (order.kind()!=TRANSFER && !phone.atm()) { status("ATMに近づいてください"); return; }
        String error=phone.store.settle(order);
        if (error!=null) { status(error); return; }
        if (order.kind()==TRANSFER)
            phone.plugin.bankUpdate(order.to(),owner.getName()+" から入金  +"+yen(order.amount()));
        open(Page.RECEIPT);
    }

    private boolean active(int i) {
        return switch (page) {
            case HOME, SETTINGS, SEND -> true;
            case CONTACTS, SHARE -> i<contacts.size();
            case INBOX -> i<threads.size() || i==0 && threads.isEmpty();
            case THREAD -> i==3 || 2-i<messages.size();
            case HISTORY -> i<entries.size();
            case BANK, CASH -> i!=0;
            case TARGET -> i==0 || offset+i-1<contacts.size();
            case CONFIRM, CHECK_PHOTO, CLOCK -> i>=2;
            case ALBUM -> i==3 || i==2 && photo!=null;
            case VIEW, RECEIPT -> i==3;
            case CAMERA -> i<2 && camera==null;
            default -> false;
        };
    }

    private boolean paged() { return offset>0 || more; }
    private int step() {
        return switch(page) { case TARGET, THREAD -> 3; case ALBUM -> 1; default -> 4; };
    }

    private int hit() {
        if (pointer.over(80,293,62,13)) return HOME_BAR;
        if (page==Page.HOME) {
            for (int i=0;i<9;i++) if (pointer.over(34+i%3*46,115+i/3*50,42,48)) return i;
        } else {
            if (pointer.over(24,43,22,22)) return BACK;
            if (paged() && pointer.over(80,269,134,30)) {
                if (pointer.x<58) return offset>0?PREV:-1;
                if (pointer.x>102) return more?NEXT:-1;
                return BACK;
            }
            for (int i=0;i<4;i++) if (active(i) && pointer.over(80,93+46*i,134,40)) return i;
        }
        return -1;
    }

    private int cx(int i) {
        return switch(i) { case BACK -> 24; case PREV -> 36; case NEXT -> 124;
            default -> page==Page.HOME?34+i%3*46:80; };
    }
    private int cy(int i) {
        return switch(i) { case BACK -> 43; case PREV, NEXT -> 269;
            default -> page==Page.HOME?115+i/3*50:93+i*46; };
    }

    private void drawPointer() {
        if (age<OPEN) return;
        hover=hit();
        texture(arrow,hover<0?"bench_pointer":"bench_pointer_hot");
        hud.pointer(arrow,X+pointer.x,Y+pointer.y);
        if (hover<0 || hover==HOME_BAR) { texture(focus,null); return; }
        boolean home=page==Page.HOME, back=hover==BACK, nav=hover==PREV || hover==NEXT;
        texture(focus,back?"phone_back":home?"phone_focus":"phone_row");
        hud.resize(focus,frame(X+cx(hover)-272,144-Y-cy(hover),1,back?22:home||nav?42:134,back?22:nav?28:home?48:40,1));
    }

    void scroll(int delta) {
        if (age<OPEN || delta==0) return;
        var items=new java.util.ArrayList<Integer>();
        for (int i=0;i<(page==Page.HOME?9:4);i++) if (active(i)) items.add(i);
        if (offset>0) items.add(PREV);
        if (more) items.add(NEXT);
        if (page!=Page.HOME) items.add(BACK);
        int pos=items.indexOf(hover);
        if (pos<0 && delta<0) pos=0;
        int key=items.get(Math.floorMod(pos+Integer.signum(delta),items.size()));
        pointer.snap(cx(key),cy(key));
        drawPointer();
    }

    private void open(Page next) { open(next,0); }
    private void open(Page next,int index) {
        camera=null;
        page=next;
        offset=index;
        statusUntil=0;
        if (page==Page.HOME) pointer.snap(cx(app),cy(app));
        else pointer.snap(80,60);
        render();
    }

    void status(String message) {
        write(subtitle,message,GOLD);
        statusUntil=age+38;
    }

    void quick(Contact to) {
        recipient=to;

        open(Page.SEND);
    }

    void sent() {
        open(Page.THREAD);
        status("送信しました");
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
        switch (page) {
            case SEND -> open(Page.THREAD);
            case THREAD -> open(origin);
            case CONFIRM -> open(order.kind()==TRANSFER?Page.TARGET:Page.CASH);
            case CASH, TARGET, RECEIPT, HISTORY -> open(Page.BANK);
            case ALBUM -> open(Page.CAMERA);
            case SHARE -> open(Page.ALBUM,albumIndex);
            case CHECK_PHOTO -> open(Page.SHARE);
            case VIEW -> open(Page.THREAD,threadIndex);
            default -> open(Page.HOME);
        }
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
        else if (i==PREV || i==NEXT) open(page,offset+(i==NEXT?step():-step()));
        else switch (page) {
            case HOME -> { app=i; open(Page.values()[i+1]); }
            case CONTACTS -> {
                recipient=contacts.get(i);
                origin=page;
                open(Page.THREAD);
            }
            case INBOX -> {
                if (threads.isEmpty()) { app=0; open(Page.CONTACTS); break; }
                var other=threads.get(i).other();
                recipient=new Contact(other.id(),other.name());
                origin=Page.INBOX;
                open(Page.THREAD);
            }
            case THREAD -> {
                if (i==3) phone.dialogs.direct(recipient);
                else {
                    var m=messages.get(2-i);
                    if (m.photo()==0) phone.dialogs.read(m.from().equals(me)?"自分":recipient.name(),m);
                    else {
                        photo=phone.store.received(me,m.photo());
                        threadIndex=offset;
                        open(Page.VIEW);
                    }
                }
            }
            case SEND -> {
                String result=phone.send(recipient,Handset.QUICK.get(i));
                open(Page.THREAD);
                status(result);
            }
            case BANK -> {
                if (i==1) open(Page.TARGET);
                else if (i==2) open(Page.HISTORY);
                else if (phone.atm()) open(Page.CASH);
                else status("射撃場の後ろのATMへ");
            }
            case TARGET -> phone.dialogs.amount(TRANSFER,i==0?null:contacts.get(offset+i-1));
            case CASH -> {
                if (i==3) open(Page.BANK);
                else phone.dialogs.amount(i==1?DEPOSIT:WITHDRAW,null);
            }
            case CONFIRM -> { if (i==2) settle(); else back(); }
            case HISTORY -> phone.dialogs.statement(entries.get(i));
            case RECEIPT -> open(Page.BANK);
            case CAMERA -> {
                if (i==1) open(Page.ALBUM);
                else if (!phone.startCamera()) status("少し待ってください");
                else { camera=new CityCamera(owner,view); render(); }
            }
            case ALBUM -> {
                if (i==3) open(Page.CAMERA);
                else { albumIndex=offset; open(Page.SHARE); }
            }
            case SHARE -> {
                recipient=contacts.get(i);
                open(Page.CHECK_PHOTO);
            }
            case CHECK_PHOTO -> {
                if (i==3) open(Page.SHARE);
                else {
                    String result=phone.send(recipient,"",photo.id());
                    if ("送信しました".equals(result)) { app=1; origin=Page.INBOX; sent(); }
                    else status(result);
                }
            }
            case VIEW -> open(Page.THREAD,threadIndex);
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
        if (camera!=null) {
            byte[] pixels=camera.advance();
            if (pixels!=null) {
                camera=null;
                phone.store.capture(me,pixels);
                open(Page.ALBUM);
                status("写真を保存しました");
            }
        }
        if (age==statusUntil || phone.revision!=revision && switch (page) {
            case HOME, INBOX, THREAD, BANK, CASH, HISTORY, CONFIRM, RECEIPT -> true;
            default -> false;
        }) render();
        else if (age%20==0 && (page==Page.CONTACTS || page==Page.SHARE || page==Page.TARGET)
                && !contacts.equals(phone.contacts())) {
            if (page==Page.TARGET) offset=0;
            render();
        }
        else if (age%20==0 || page==Page.CLOCK && phone.running() && age%2==0) time();
        hud.tick();
    }
}
