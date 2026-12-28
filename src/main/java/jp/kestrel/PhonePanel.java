package jp.kestrel;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.text.Component;
import jp.kestrel.Handset.Contact;
import java.util.UUID;
import jp.kestrel.CityStore.*;
import static jp.kestrel.CityStore.yen;
import static jp.kestrel.CityStore.Action.*;
import static jp.kestrel.Handset.Preference.*;
import org.bukkit.Sound;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;

/** The device uses the same local coordinates as the 160 x 304 phone artwork. */
final class PhonePanel extends ScreenPanel {
    private static final int X=425,Y=34,WIDTH=160,HEIGHT=304,OPEN=3;
    private static final int BACK=100, HOME_BAR=101, PREV=102, NEXT=103, SEARCH=104, COMPOSE=105,
            ATTACH=106, TIME_WIDGET=107, BANK_WIDGET=108, FOOT_BACK=109, ALL_POSTS=110;
    private static final int INK=0x18181c, BLUE=0x0074ed, GRAY=0x626269;
    private static final int[] GRID={9,6,3,5,10,11,2,4,0,1,7,8};
    private final java.util.List<Button> buttons=new java.util.ArrayList<>();
    private record Button(int key,int x,int y,int w,int h,String focus) {}
    private List<PulseFeed.Post> posts=List.of();
    private boolean attach, fromCamera;
    private byte[] snapshot;
    private final ItemDisplay compose;
    private final TextDisplay statusTime,widget;
    private final TextDisplay[] noteLines=new TextDisplay[12];
    private static final DateTimeFormatter SHORT_DATE=DateTimeFormatter.ofPattern("M/d (E)",Locale.JAPANESE);
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("M月d日  E曜日",Locale.JAPANESE);
    static final List<String> APPS=List.of("連絡先","メッセージ","射撃記録","時計","ガイド","設定","銀行","PULSE","カメラ","写真","メモ","電卓");
    private enum Page { HOME, CONTACTS, INBOX, RANGE, CLOCK, GUIDE, SETTINGS, BANK, PULSE_APP, CAMERA, ALBUM, NOTES, CALC,
        THREAD, SEND, TARGET, CASH, CONFIRM, RECEIPT, HISTORY, SHARE, CHECK_PHOTO, VIEW }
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
    private final ItemDisplay[] bubbles=new ItemDisplay[4];
    private final TextDisplay[] strips=new TextDisplay[PhonePhoto.STRIPS];
    private CompletableFuture<Component[]> developing;
    private byte[] displayed;
    private int lastBase;
    private final ItemDisplay pager;
    private boolean tapBack;
    private static final int BAR_Y=360, SLOT_STEP=32;
    private final ItemDisplay[] slots=new ItemDisplay[9];
    private final ItemDisplay selection;
    private int heldSlot=-1;
    private int inactive;
    private final UUID me;
    private CityCamera camera;
    private Photo photo;
    private Order order;
    private int offset, albumIndex, threadIndex;
    private boolean more;
    private int app, hover=-1, revision, statusUntil;

    PhonePanel(Player owner,Handset phone,String weapon,int ammo,int shots,int hits,int bull,int fov) {
        super(owner,ScreenHud.phone(owner,fov),false);
        this.phone=phone;
        me=owner.getUniqueId();
        phone.dialogs.attach(this);
        stats=new String[]{weapon+"   /   "+ammo,hits+" / "+shots,shots==0?"—":Math.round(100.0*hits/shots)+"%",String.valueOf(bull)};
        glass=image(X+80,Y+152,WIDTH,HEIGHT,0,null);
        for (int i=0;i<4;i++) bubbles[i]=image(X+80,Y+93+i*46,134,40,.4f,null);
        for (int i=0;i<strips.length;i++) {
            strips[i]=label(X+80,Y+154,PhonePhoto.SCALE);
            strips[i].setLineWidth(2048);
        }
        pager=image(X+80,Y+269,134,30,.5f,null);
        focus=image(X+80,Y+152,42,48,1,null);
        badge=image(X+75,Y+251,12,12,1,null);
        compose=image(X+135,Y+43,22,22,1,null);
        statusTime=label(X+32,Y+15,1.03f);
        widget=label(X+115,Y+62,1.1f);
        arrow=image(X+80,Y+152,14,18,3,null);
        date=label(X+45,Y+79,.84f);
        clock=label(X+45,Y+60,1.65f);
        title=label(X+80,Y+43,1.25f);
        subtitle=label(X+80,Y+61,.94f);
        for (int i=0;i<4;i++) {
            names[i]=label(X+80,Y+86+i*46,1.06f);
            details[i]=label(X+80,Y+101+i*46,1.02f);
        }
        for (int i=0;i<noteLines.length;i++) noteLines[i]=label(X+80,Y+86+i*13,1);
        // Vanilla skips the hotbar while the camera is attached to a non-player.
        image(272,BAR_Y,291,35,0,"phone_hotbar");
        selection=image(272,BAR_Y,38,38,.6f,"phone_selected");
        for (int i=0;i<slots.length;i++) {
            var icon=slots[i]=create(ItemDisplay.class);
            icon.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GUI);
            icon.setTransformation(frame((i-4)*SLOT_STEP,144-BAR_Y,1.6f,20,20,1));
            hud.add(icon);
        }
        refreshHotbar();
        pointer.snap(80,202);
        render();
        hud.slideFromBottom(360);
        hud.tick();
    }

    private void refreshHotbar() {
        var inventory=owner.getInventory();
        if (heldSlot!=inventory.getHeldItemSlot()) {
            heldSlot=inventory.getHeldItemSlot();
            hud.resize(selection,frame((heldSlot-4)*SLOT_STEP,144-BAR_Y,.6f,38,38,1));
        }
        for (int i=0;i<slots.length;i++) {
            var stack=inventory.getItem(i);
            if (stack==null) stack=ItemStack.empty();
            if (!slots[i].getItemStack().equals(stack)) slots[i].setItemStack(stack);
        }
    }

    private boolean dark() {
        return switch (page) {
            case HOME, CAMERA, ALBUM, VIEW, CHECK_PHOTO, CLOCK, CALC -> true;
            default -> false;
        };
    }

    private void place(TextDisplay t,int x,float y,float size) {
        hud.resize(t,frame(X+x-272,144-Y-y-size*5,2,40*size,40*size,40*size));
    }

    private void row(int i,String name,String value) {
        int x=80, y=93+i*46, fg=dark()?WHITE:INK, secondary=dark()?DIM:GRAY;
        float scale=1.02f, small=.91f;
        if (page==Page.THREAD && i<3 && !name.isEmpty()) {
            boolean mine=messages.get(2-i).from().equals(me);
            x=mine?89:71;
            fg=mine?0xd1ebff:GRAY;
            secondary=mine?0xffffff:INK;
            scale=.8f;
            small=1.06f;
        } else if ((page==Page.BANK || page==Page.RECEIPT) && i==0) {
            fg=0xffffff;
            secondary=0xddebff;
            scale=1.23f;
        } else if (page==Page.BANK || page==Page.SETTINGS || personRow(i)) {
            x=88; scale=.96f; small=.86f;
        } else if (active(i)) {
            fg=dark()?0x62b5ff:BLUE;
        }
        place(names[i],x,y-7,scale);
        place(details[i],x,y+8,small);
        write(names[i],name,fg);
        write(details[i],value,secondary);
    }

    private boolean personRow(int i) {
        return switch (page) {
            case INBOX -> i<threads.size();
            case SHARE,CONTACTS -> i<contacts.size();
            case PULSE_APP -> i<posts.size();
            default -> false;
        };
    }

    private void time() {
        var now=LocalDateTime.now();
        write(statusTime,now.format(Handset.TIME),dark()?0xffffff:INK);
        if (page==Page.HOME) {
            write(clock,now.format(Handset.TIME),INK);
            write(date,now.format(SHORT_DATE),GRAY);
        } else if (page==Page.CLOCK) {
            long ms=phone.millis();
            write(clock,String.format(Locale.ROOT,"%02d:%02d.%d",ms/60000,ms/1000%60,ms/100%10),WHITE);
        }
    }

    private void note() {
        String value=phone.dialogs.note();
        int i=0;
        for (String paragraph:(value.isBlank()?"新規メモ":value).split("\n",-1)) {
            int pos=0;
            do {
                if (i==noteLines.length) return;
                int end=paragraph.offsetByCodePoints(pos,Math.min(13,paragraph.codePointCount(pos,paragraph.length())));
                write(noteLines[i++],paragraph.substring(pos,end),value.isBlank()?GRAY:INK);
                pos=end;
            } while (pos<paragraph.length());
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
            case INBOX, CONTACTS, SHARE -> "phone_people";
            case PULSE_APP -> "phone_pulse";
            case NOTES -> "phone_notes";
            case SETTINGS -> "phone_settings";
            case CAMERA -> "phone_camera";
            case CLOCK -> "phone_clock";
            case CALC -> "phone_calc";
            case ALBUM, VIEW, CHECK_PHOTO -> "phone_gallery";
            default -> "phone_app";
        });
        texture(badge,home && phone.unread?"phone_dot":null);
        texture(compose,page==Page.INBOX || page==Page.PULSE_APP?"phone_compose":null);
        for (var bubble:bubbles) texture(bubble,null);
        for (var line:noteLines) write(line,"",INK);
        write(widget,"",WHITE);
        byte[] image=null;
        write(title,switch (page) {
            case HOME -> "";
            case SEND -> "定型文を送信";
            case THREAD -> recipient.name();
            case TARGET -> "振込先";
            case CASH -> "ATM";
            case HISTORY -> "利用明細";
            case CONFIRM -> operation(order.kind())+"確認";
            case RECEIPT -> operation(order.kind())+"完了";
            case ALBUM -> attach?"写真を選択":"写真";
            case VIEW -> "写真";
            case SHARE, CHECK_PHOTO -> "写真を送る";
            default -> APPS.get(app);
        },dark()?WHITE:INK);
        write(subtitle,"",GRAY);
        write(clock,"",WHITE);
        write(date,"",WHITE);
        for (int i=0;i<4;i++) {
            write(names[i],"",INK);
            write(details[i],"",GRAY);
        }
        time();
        switch (page) {
            case HOME -> {
                place(clock,45,60,1.65f);
                place(date,45,79,.84f);
                String balance=yen(phone.store.account(me).bank());
                place(widget,115,62,Math.min(1.28f,8.4f/balance.length()));
                write(widget,balance,0xffffff);
            }
            case PULSE_APP -> {
                var feed=phone.plugin.pulse;
                var all=feed==null?List.<PulseFeed.Post>of():feed.timeline(null);
                offset=Math.min(offset,Math.max(0,(all.size()-1)/4*4));
                posts=List.copyOf(all.subList(offset,Math.min(all.size(),offset+4)));
                more=all.size()>offset+4;
                write(subtitle,"みんなの投稿",GRAY);
                if (posts.isEmpty()) row(0,"投稿はありません","右上から新規投稿");
                for (int i=0;i<posts.size();i++) {
                    var post=posts.get(i);
                    row(i,"@"+post.name(),PulseFeed.preview(post.text(),10));
                }
                if (!paged()) write(date,"すべての投稿",BLUE);
                place(date,80,269,.94f);
            }
            case NOTES -> note();
            case CALC -> {
                String number=phone.calculator.display();
                place(clock,80,84,Math.min(3.18f,20f/number.length()));
                write(clock,number,WHITE);
            }
            case CONTACTS, SHARE -> {
                contacts=phone.contacts();
                write(subtitle,"オンライン  "+contacts.size()+"人",GRAY);
                if (contacts.isEmpty()) row(0,"ほかの接続者なし","右クリックで戻る");
                for (int i=0;i<contacts.size();i++) row(i,contacts.get(i).name(),page==Page.SHARE?"送信先に選ぶ":"会話を開く");
            }
            case INBOX -> {
                threads=phone.store.threads(me,offset);
                more=threads.size()>4;
                write(subtitle,"新着順",GRAY);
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
                write(subtitle,messages.isEmpty()?"最初のメッセージを送ろう":"＋ で写真を添付",GRAY);
                for (int i=0;i<Math.min(3,messages.size());i++) {
                    var m=messages.get(i);
                    boolean mine=me.equals(m.from());
                    hud.resize(bubbles[2-i],frame(X+80-272,144-Y-93-(2-i)*46,.4f,134,40,1));
                    texture(bubbles[2-i],mine?"phone_outgoing":"phone_incoming");
                    row(2-i,(mine?"自分":"相手")+"  "+stamp(m.time()),m.photo()==0?PulseFeed.preview(m.text(),10):"▣  写真を見る");
                }

            }
            case BANK, TARGET, CASH, CONFIRM, RECEIPT, HISTORY -> bank();
            case CAMERA -> {
                image=snapshot;
                write(subtitle,camera!=null?"読み込み中…":"右ドラッグで視点変更",GOLD);
            }
            case ALBUM, VIEW, CHECK_PHOTO -> {
                if (page==Page.ALBUM) {
                    photo=phone.store.album(me,offset);
                    more=photo!=null && phone.store.album(me,offset+1)!=null;
                }
                if (photo==null) {
                    row(0,"写真がありません","");
                    row(3,attach?"会話に戻る":"カメラへ",attach?recipient.name():"撮影する");
                } else {
                    write(subtitle,stamp(photo.time()),MINT);
                    image=photo.pixels();
                    if (page==Page.CHECK_PHOTO) {
                        row(2,recipient.name(),"この写真を送信");
                        row(3,"キャンセル",attach?"写真に戻る":"送信先に戻る");
                    } else if (page==Page.ALBUM) {
                        row(2,attach?"この写真を選択":"写真を送る",attach?recipient.name():"DMの宛先を選択");
                        row(3,attach?"会話に戻る":"カメラへ",attach?recipient.name():"撮影する");
                    } else row(3,"会話に戻る",recipient.name());
                }
            }
            case SEND -> {
                write(subtitle,recipient.name(),BLUE);
                for (int i=0;i<4;i++) row(i,Handset.QUICK.get(i),"タップで送信");
            }
            case RANGE -> {
                write(subtitle,"RANGE  01",BLUE);
                row(0,"武器  /  残弾",stats[0]);
                row(1,"命中  /  射撃",stats[1]);
                row(2,"命中率",stats[2]);
                row(3,"中心命中",stats[3]);
            }
            case CLOCK -> {
                place(clock,80,116,2.6f);
                write(subtitle,LocalDateTime.now().format(DATE),DIM);
                place(names[2],120,201,1.04f);
                place(names[3],40,201,1.04f);
                write(names[2],phone.running()?"停止":"開始",phone.running()?0xff624d:0x38e471);
                write(names[3],"リセット",WHITE);
            }
            case GUIDE -> {
                row(0,"スマホ","8   Shift + Q   /phone");
                row(1,"マウス・ホイール","選択して左で決定");
                row(2,"武器カスタム","Shift + F");
                row(3,"右ドラッグで視点","右で戻る  F で閉じる");
            }
            case SETTINGS -> {
                row(0,"壁紙",phone.enabled(BAY)?"オーシャン":"サンセット");
                row(1,"カーソル設定","感度  "+sensitivity(owner)+"%");
                row(2,"通知音・DM受信",phone.enabled(REJECT)?"受信オフ":"受信オン");
                row(3,"通知テスト","自分に送信");
            }
        }
        if (page!=Page.THREAD) for (int i=0;i<4;i++) {
            if (!personRow(i)) continue;
            hud.resize(bubbles[i],frame(X+28-272,144-Y-93-i*46,.4f,24,24,1));
            texture(bubbles[i],"phone_avatar");
        }
        showImage(image);
        controls();
        texture(pager,paged()?"phone_pager":null);
        drawPointer();
    }

    private void showImage(byte[] image) {
        int base=page==Page.CAMERA?160:151;
        if (image!=null && lastBase!=base) {
            lastBase=base;
            for (int i=0;i<strips.length;i++)
                place(strips[i],80,base-(strips.length-1-i)*PhonePhoto.ROWS*10*PhonePhoto.SCALE,PhonePhoto.SCALE);
        }
        if (Arrays.equals(displayed,image)) return;
        if (developing!=null) developing.cancel(false);
        for (var strip:strips) write(strip,"",WHITE);
        displayed=image;
        developing=image==null?null:CompletableFuture.supplyAsync(()->PhonePhoto.preview(image));
    }

    static String operation(Action kind) {
        return switch (kind) { case TRANSFER -> "振込"; case DEPOSIT -> "入金"; case WITHDRAW -> "出金"; };
    }

    private void bank() {
        var a=phone.store.account(me);
        String balance="預金  "+yen(a.bank()), cash="現金  "+yen(a.cash());
        write(subtitle,"口座番号  "+a.number(),GRAY);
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
            case PULSE_APP -> i<posts.size();
            case CONTACTS, SHARE -> i<contacts.size();
            case INBOX -> i<threads.size() || i==0 && threads.isEmpty();
            case THREAD -> i==3 || 2-i<messages.size();
            case HISTORY -> i<entries.size();
            case BANK, CASH -> i!=0;
            case TARGET -> i==0 || offset+i-1<contacts.size();
            case CONFIRM, CHECK_PHOTO, CLOCK -> i>=2;
            case ALBUM -> i==3 || i==2 && photo!=null;
            case VIEW, RECEIPT -> i==3;
            default -> false;
        };
    }

    private boolean paged() { return offset>0 || more; }
    private int step() {
        return switch(page) { case TARGET, THREAD -> 3; case ALBUM -> 1; default -> 4; };
    }

    private void button(int key,int x,int y,int w,int h,String focus) {
        buttons.add(new Button(key,x,y,w,h,focus));
    }

    // A single list drives hit testing, the highlight and scroll navigation.
    private void controls() {
        buttons.clear();
        switch (page) {
            case HOME -> {
                for (int i=0;i<GRID.length;i++)
                    button(GRID[i],29+i%4*34,i<4?125:i<8?174:263,33,i<8?42:34,"phone_focus");
                button(TIME_WIDGET,45,62,63,63,"phone_focus");
                button(BANK_WIDGET,115,62,63,63,"phone_focus");
                button(SEARCH,80,218,48,19,"phone_focus");
            }
            case CLOCK -> {
                button(2,120,201,50,50,"phone_back");
                button(3,40,201,50,50,"phone_back");
            }
            case CALC -> {
                for (int i=0;i<19;i++)
                    button(i,i==16?46:29+(i>=17?i+1:i)%4*34,127+i/4*34,i==16?66:33,33,i==16?"phone_row":"phone_back");
            }
            case CAMERA -> {
                if (camera==null && snapshot!=null) button(0,80,242,46,46,"phone_back");
                button(1,30,242,32,36,"phone_focus");
                if (camera==null) button(2,130,242,32,32,"phone_back");
            }
            case NOTES -> {
                button(0,80,172,136,204,"phone_focus");
                button(COMPOSE,132,43,23,23,"phone_back");
            }
            default -> {
                if (page==Page.INBOX || page==Page.PULSE_APP) button(COMPOSE,135,43,22,22,"phone_back");
                if (page==Page.THREAD) button(ATTACH,25,231,25,25,"phone_back");
                for (int i=0;i<4;i++) {
                    if (!active(i)) continue;
                    if (page==Page.THREAD && i==3) button(i,94,231,106,26,"phone_row");
                    else button(i,80,93+46*i,134,40,"phone_row");
                }
                if (page==Page.PULSE_APP && !paged()) button(ALL_POSTS,80,269,90,25,"phone_row");
            }
        }
        if (paged()) {
            if (offset>0) button(PREV,36,269,42,28,"phone_row");
            button(FOOT_BACK,80,269,42,28,"phone_row");
            if (more) button(NEXT,124,269,42,28,"phone_row");
        }
        if (page!=Page.HOME) button(BACK,24,43,23,23,"phone_back");
    }

    private Button target() {
        for (var b:buttons) if (pointer.over(b.x,b.y,b.w,b.h)) return b;
        return null;
    }

    private int hit() {
        if (pointer.over(80,293,62,13)) return HOME_BAR;
        var b=target();
        return b==null?-1:b.key;
    }

    private void drawPointer() {
        if (age<OPEN) return;
        hover=hit();
        texture(arrow,hover<0?"bench_pointer":"bench_pointer_hot");
        hud.pointer(arrow,X+pointer.x,Y+pointer.y);
        var b=target();
        texture(focus,b==null?null:b.focus);
        if (b!=null) hud.resize(focus,frame(X+b.x-272,144-Y-b.y,1,b.w,b.h,1));
    }

    void scroll(int delta) {
        if (age<OPEN || delta==0 || hud.phoneLook.looking()) return;
        int pos=delta>0?-1:0;
        for (int i=0;i<buttons.size();i++) if (buttons.get(i).key==hover) pos=i;
        var b=buttons.get(Math.floorMod(pos+Integer.signum(delta),buttons.size()));
        pointer.snap(b.x,b.y);
        drawPointer();
    }

    void launch(int index) {
        app=index;
        attach=fromCamera=false;
        open(Page.values()[index+1]);
    }

    private void open(Page next) { open(next,0); }
    private void open(Page next,int index) {
        camera=null;
        snapshot=null;
        page=next;
        offset=index;
        statusUntil=0;
        // A mouse stays under the same point of the glass across navigation.
        // Reset only for explicit confirmations, so a repeated click cannot accept one.
        boolean reset=!pointer.mouse || next==Page.CONFIRM || next==Page.CHECK_PHOTO;
        if (reset) pointer.snap(80,60);
        if (page==Page.CAMERA) {
            camera=new CityCamera(owner,hud.phoneEye());
        }
        render();
        if (reset && page==Page.HOME) {
            for (var b:buttons) if (b.key==app) pointer.snap(b.x,b.y);
            drawPointer();
        }
    }

    void status(String message) {
        write(subtitle,message,dark()?GOLD:BLUE);
        statusUntil=age+38;
    }

    void quick(Contact to) {
        recipient=to;
        open(Page.SEND);
    }

    void refreshPosts() {
        if (page==Page.PULSE_APP) render();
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
        if (developing!=null) developing.cancel(false);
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
            case ALBUM -> {
                if (attach) { attach=false; open(Page.THREAD,threadIndex); }
                else open(fromCamera?Page.CAMERA:Page.HOME);
            }
            case SHARE -> open(Page.ALBUM,albumIndex);
            case CHECK_PHOTO -> { if (attach) open(Page.ALBUM,albumIndex); else open(Page.SHARE); }
            case VIEW -> open(Page.THREAD,threadIndex);
            default -> open(Page.HOME);
        }
        return false;
    }

    Click confirm() {
        if (hud.phoneLook.looking() || age<OPEN || age<ignoreUntil || age-lastClick<5) return Click.NONE;
        lastClick=age;
        move();
        int i=hit();
        if (i<0) return Click.NONE;
        if (!phone.enabled(SILENT)) owner.playSound(owner.getLocation(),Sound.UI_BUTTON_CLICK,.17f,1.5f);
        if (i==HOME_BAR) {
            if (page==Page.HOME) return Click.CLOSE;
            open(Page.HOME);
        } else if (i==BACK || i==FOOT_BACK) back();
        else if (i==TIME_WIDGET) launch(3);
        else if (i==BANK_WIDGET) launch(6);
        else if (i==SEARCH) phone.dialogs.search("");
        else if (i==ALL_POSTS) phone.dialogs.timeline(false,0);
        else if (i==COMPOSE) {
            if (page==Page.NOTES) phone.dialogs.editNote();
            else if (page==Page.INBOX) launch(0);
            else phone.dialogs.newPost();
        } else if (i==ATTACH) {
            attach=true;
            threadIndex=offset;
            open(Page.ALBUM);
        }
        else if (i==PREV || i==NEXT) open(page,offset+(i==NEXT?step():-step()));
        else switch (page) {
            case HOME -> launch(i);
            case CALC -> { phone.calculator.press(i); render(); }
            case NOTES -> phone.dialogs.editNote();
            case PULSE_APP -> phone.dialogs.showPost(posts.get(i));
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
                if (i==1) { fromCamera=true; open(Page.ALBUM); }
                else if (i==2) {
                    snapshot=null;
                    camera=new CityCamera(owner,hud.phoneEye());
                    render();
                } else if (!phone.startCamera()) status("少し待ってください");
                else {
                    phone.store.capture(me,snapshot);
                    fromCamera=true;
                    open(Page.ALBUM);
                    status("写真を保存しました");
                }
            }
            case ALBUM -> {
                if (i==3) {
                    if (attach) { attach=false; open(Page.THREAD,threadIndex); }
                    else launch(8);
                } else {
                    albumIndex=offset;
                    open(attach?Page.CHECK_PHOTO:Page.SHARE);
                }
            }
            case SHARE -> {
                recipient=contacts.get(i);
                open(Page.CHECK_PHOTO);
            }
            case CHECK_PHOTO -> {
                if (i==3) { if (attach) open(Page.ALBUM,albumIndex); else open(Page.SHARE); }
                else {
                    String result=phone.send(recipient,"",photo.id());
                    if ("送信しました".equals(result)) { attach=false; app=1; origin=Page.INBOX; sent(); }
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

    boolean takeBack() {
        boolean pending=tapBack;
        tapBack=false;
        return pending;
    }

    private void move() {
        var input=hud.phoneLook.take();
        tapBack|=input.back();
        if (input.looking()) return;
        if (input.changed() && page==Page.CAMERA) {
            snapshot=null;
            camera=new CityCamera(owner,hud.phoneEye());
            render();
        }
        if (pointer.shift(input.dx(),input.dy(),WIDTH,HEIGHT)) drawPointer();
    }

    void tick() {
        age++;
        hud.walk();
        if (age%5==0) refreshHotbar();
        // Recover if vanilla interrupted item use (inventory, focus loss or replacement).
        if (!hud.phoneLook.looking() || owner.hasActiveItem()) inactive=0;
        else if (++inactive>=7) hud.phoneLook.release(System.nanoTime());
        if (age<=OPEN) {
            float t=1-age/(float)OPEN;
            hud.slideFromBottom(360*t*t*t);
            if (age==OPEN) drawPointer();
        }
        move();
        if (camera!=null) {
            byte[] pixels;
            try { pixels=camera.advance(); }
            catch (java.util.concurrent.CompletionException error) {
                camera=null;
                phone.plugin.getLogger().log(java.util.logging.Level.WARNING,"Photo render failed",error);
                render();
                status("撮影できませんでした");
                hud.tick();
                return;
            }
            if (pixels!=null) {
                camera=null;
                snapshot=pixels;
                render();
            }
        }
        if (developing!=null && developing.isDone()) {
            var done=developing;
            developing=null;
            var bands=done.isCompletedExceptionally()?null:done.getNow(null);
            if (bands==null) status("写真を開けません");
            else for (int i=0;i<strips.length;i++) strips[i].text(bands[i]);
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
