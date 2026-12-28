package jp.kestrel;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;
import jp.kestrel.Handset.Contact;
import jp.kestrel.PulseFeed.Post;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import static jp.kestrel.Handset.Preference.*;

/** Native text inputs submit to this player's current dialog, never to chat or a command. */
final class PhoneDialogs {
    private static final int WHITE=0xf6fbff, MINT=0x65f3d3, DIM=0xb2c4df, RED=0xff8195, BLUE=0x72baff;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("MM/dd HH:mm").withZone(ZoneId.systemDefault());
    private final Player owner;
    private final Handset phone;
    private final PulseFeed feed;
    private final Map<Key,Consumer<DialogResponseView>> actions=new HashMap<>();
    private PhonePanel panel;
    private long nextPost;

    PhoneDialogs(Player owner,Handset phone,PulseFeed feed) {
        this.owner=owner;
        this.phone=phone;
        this.feed=feed;
    }

    void attach(PhonePanel panel) { this.panel=panel; }

    void close() {
        panel=null;
        if (!actions.isEmpty() && owner.isOnline()) owner.closeDialog();
        actions.clear();
    }

    void respond(Key key,DialogResponseView view) {
        var handler=actions.get(key);
        if (handler==null || panel==null || !owner.isOnline()) return;
        actions.clear();
        panel.dialogClosed();
        handler.accept(view);
        if (panel!=null) panel.refreshPosts();
    }

    private static Component text(String label,int color) {
        return Component.text(label,TextColor.color(color));
    }

    private static DialogBody line(String value,int color) {
        return DialogBody.plainMessage(text(value,color),290);
    }

    private final class Form {
        final List<DialogBody> body=new ArrayList<>();
        final List<DialogInput> inputs=new ArrayList<>();
        final List<ActionButton> buttons=new ArrayList<>();
        final String prefix="phone/"+UUID.randomUUID()+"/";
        final int columns;
        Form(int columns) { this.columns=columns; actions.clear(); }

        DialogAction action(Consumer<DialogResponseView> handler) {
            var key=Key.key("kestrel",prefix+actions.size());
            actions.put(key,handler);
            return DialogAction.customClick(key,null);
        }

        void add(String label,int color,Consumer<DialogResponseView> handler) {
            buttons.add(ActionButton.builder(text(label,color)).width(columns==1?292:144)
                    .action(action(handler)).build());
        }

        void postButton(Component label,Post post,Consumer<DialogResponseView> handler) {
            buttons.add(ActionButton.builder(label).tooltip(text(heading(post)+"\n"+post.text(),WHITE)).width(292)
                    .action(action(handler)).build());
        }

        void input(String label,int limit,String initial) {
            inputs.add(DialogInput.text("message",text(label,DIM)).width(290).maxLength(limit)
                    .initial(initial).multiline(TextDialogInput.MultilineOptions.create(6,68)).build());
        }

        void show(String title) {
            var base=DialogBase.builder(text(title,WHITE)).pause(false).canCloseWithEscape(true)
                    .afterAction(DialogBase.DialogAfterAction.CLOSE).body(body).inputs(inputs).build();
            var exit=ActionButton.builder(text("スマホに戻る",DIM)).action(action(v->{})).build();
            owner.showDialog(Dialog.create(factory->factory.empty().base(base)
                    .type(DialogType.multiAction(buttons,exit,columns))));
        }
    }

    private static String message(DialogResponseView view,int limit) {
        return PulseFeed.clean(view==null?null:view.getText("message"),limit);
    }

    void direct(Contact to) { direct(to,"",""); }

    private void direct(Contact to,String draft,String note) {
        var form=new Form(2);
        form.body.add(line("非公開  ·  "+to.name()+" へのメッセージ",MINT));
        if (!note.isEmpty()) form.body.add(line(note,RED));
        form.input("本文  ·  200文字まで",Handset.DM_LIMIT,draft);
        form.add("DMを送信",MINT,v->{
            String value=message(v,Handset.DM_LIMIT);
            String result=phone.send(to,value);
            if ("送信しました".equals(result)) panel.sent();
            else direct(to,value,result);
        });
        form.add("定型文を選ぶ",BLUE,v->panel.quick(to));
        form.show("メッセージ   /   "+to.name());
    }

    void read(String name,CityStore.Chat chat) {
        var form=new Form(1);
        form.body.add(line(DATE.format(Instant.ofEpochMilli(chat.time())),DIM));
        form.body.add(line(chat.text(),WHITE));
        form.add("会話に戻る",MINT,v->{});
        form.show(name);
    }

    void statement(CityStore.Entry entry) {
        var form=new Form(1);
        form.body.add(line(DATE.format(Instant.ofEpochMilli(entry.time())),DIM));
        if (entry.bank()!=0) form.body.add(line("預金   "+change(entry.bank()),entry.bank()>0?MINT:WHITE));
        if (entry.cash()!=0) form.body.add(line("現金   "+change(entry.cash()),entry.cash()>0?MINT:WHITE));
        form.body.add(line("取引後の預金残高   "+CityStore.yen(entry.balance()),BLUE));
        form.add("明細に戻る",MINT,v->{});
        form.show(entry.title());
    }

    private static String change(long value) {
        return (value>0?"+":"-")+CityStore.yen(Math.abs(value));
    }

    void amount(CityStore.Action kind,Contact to) {
        var form=new Form(1);
        boolean manual=kind==CityStore.Action.TRANSFER && to==null;
        var me=phone.store.account(owner.getUniqueId());
        form.body.add(line("預金  "+CityStore.yen(me.bank())+"     現金  "+CityStore.yen(me.cash()),MINT));
        if (manual) form.inputs.add(DialogInput.text("number",text("振込先の口座番号",WHITE)).width(280).maxLength(9).build());
        if (to!=null) form.body.add(line("振込先   "+to.name(),WHITE));
        form.inputs.add(DialogInput.text("amount",text("金額（円）",WHITE)).width(280).maxLength(11).build());
        form.add("確認へ",MINT,v->{
            if (v==null) return;
            long amount=CityStore.parseAmount(v.getText("amount"));
            if (amount<=0) { panel.status("金額を確認してください"); return; }
            var target=manual?phone.store.byNumber(CityStore.parseAmount(v.getText("number"))):
                    to==null?null:phone.store.account(to.id());
            if (kind==CityStore.Action.TRANSFER && (target==null || me.id().equals(target.id()))) {
                panel.status("振込先が無効です"); return;
            }
            panel.confirmOrder(new CityStore.Order(UUID.randomUUID(),kind,me.id(),target==null?null:target.id(),amount));
        });
        form.show("銀行   /   "+PhonePanel.operation(kind));
    }

    private static final org.bukkit.NamespacedKey NOTE=new org.bukkit.NamespacedKey("kestrel","notepad");

    String note() {
        return owner.getPersistentDataContainer().getOrDefault(NOTE,PersistentDataType.STRING,"");
    }

    void editNote() {
        var form=new Form(1);
        form.input("自分だけのメモ  ·  240文字まで",240,note());
        form.add("完了",MINT,v->{
            if (v==null) return;
            String input=v.getText("message");
            if (input==null || input.length()>240) return;
            var text=input.replace("§","").replace("\r","").strip();
            owner.getPersistentDataContainer().set(NOTE,PersistentDataType.STRING,text);
            panel.dialogClosed();
            panel.status("保存しました");
        });
        form.show("メモ");
    }

    void search(String term) {
        var form=new Form(1);
        form.inputs.add(DialogInput.text("query",text("アプリを検索",WHITE)).initial(term).width(280).maxLength(24).build());
        form.add("検索",MINT,v->{
            if (v!=null) search(PulseFeed.clean(v.getText("query"),24));
        });
        if (!term.isEmpty()) {
            int count=0;
            for (int i=0;i<PhonePanel.APPS.size();i++) {
                final int index=i;
                String name=PhonePanel.APPS.get(i);
                if (!name.toLowerCase(Locale.ROOT).contains(term.toLowerCase(Locale.ROOT))) continue;
                form.add(name,WHITE,v->panel.launch(index));
                count++;
            }
            if (count==0) form.body.add(line("一致するアプリがありません",DIM));
        }
        form.show("検索");
    }

    void newPost() {
        if (feed!=null) compose(null,"","");
        else panel.status("現在利用できません");
    }

    void showPost(Post post) {
        if (feed!=null) thread(post,post,false,0);
    }

    void cursor() {
        var form=new Form(2);
        form.body.add(line("スマホと武器カスタムの両方に適用",MINT));
        form.body.add(line("DPIを2倍にしたら感度を半分にするのが目安です。細かい操作をオンにすると、小さな動きだけゆっくりになります。",DIM));
        form.inputs.add(DialogInput.numberRange("speed",Component.text("感度（%）"),40,200).width(290)
                .step(5f).initial((float)ScreenPanel.sensitivity(owner)).build());
        form.inputs.add(DialogInput.bool("fine",Component.text("細かい操作をしやすくする")).initial(!phone.enabled(LINEAR)).build());
        form.inputs.add(DialogInput.bool("smooth",Component.text("動きを滑らかにする")).initial(!phone.enabled(RAW)).build());
        form.add("適用",MINT,v->{
            if (v==null) return;
            Float speed=v.getFloat("speed");
            Boolean fine=v.getBoolean("fine"), smooth=v.getBoolean("smooth");
            if (speed==null || !Float.isFinite(speed) || fine==null || smooth==null) return;
            applyCursor(Math.clamp(Math.round(speed/5)*5,40,200),fine,smooth);
        });
        form.add("初期値に戻す",DIM,v->applyCursor(100,true,true));
        form.show("カーソル設定");
    }

    private void applyCursor(int speed,boolean fine,boolean smooth) {
        owner.getPersistentDataContainer().set(ScreenPanel.SENSITIVITY,PersistentDataType.INTEGER,speed);
        if (phone.enabled(LINEAR)==fine) phone.toggle(LINEAR);
        if (phone.enabled(RAW)==smooth) phone.toggle(RAW);
        panel.configurePointer();
        panel.dialogClosed();
        panel.status("感度  "+speed+"%");
    }

    void notifications() {
        var form=new Form(2);
        form.add("通知音  "+(phone.enabled(SILENT)?"OFF":"ON"),MINT,v->{phone.toggle(SILENT); notifications();});
        form.add("DM受信  "+(phone.enabled(REJECT)?"OFF":"ON"),BLUE,v->{phone.toggle(REJECT); notifications();});
        form.show("通知とメッセージ");
    }

    private static String heading(Post post) {
        return "@"+post.name()+"   ·   "+DATE.format(Instant.ofEpochMilli(post.time()));
    }

    void timeline(boolean mine,int page) {
        if (feed==null) { panel.status("現在利用できません"); return; }
        var list=feed.timeline(mine?owner.getUniqueId():null);
        int last=Math.max(0,list.size()-1)/5, current=Math.clamp(page,0,last);
        var form=new Form(1);
        form.body.add(line("サーバー内公開   /   "+(current+1)+"  ·  "+(last+1),DIM));
        form.add("＋  新しい投稿",MINT,v->compose(null,"",""));
        for (var post:list.subList(current*5,Math.min(list.size(),current*5+5))) {
            var label=text("@"+post.name()+"   ",BLUE).append(text(PulseFeed.preview(post.text(),15),WHITE))
                    .append(text("   ♥ "+post.likes().size()+"   ↩ "+post.replies().size(),MINT));
            form.postButton(label,post,v->thread(post,post,mine,current));
        }
        if (list.isEmpty()) form.body.add(line("まだ投稿がありません",WHITE));
        if (current>0) form.add("↑ 新しい投稿へ",DIM,v->timeline(mine,current-1));
        if (current<last) form.add("↓ 以前の投稿へ",DIM,v->timeline(mine,current+1));
        form.add(mine?"みんなの投稿":"自分の投稿",BLUE,v->timeline(!mine,0));
        form.add("更新",DIM,v->timeline(mine,0));
        form.show("PULSE    /    "+(mine?"自分の投稿":"タイムライン"));
    }

    private void compose(Post root,String draft,String error) {
        if (root!=null && !feed.contains(root,root)) { timeline(false,0); return; }
        var form=new Form(1);
        form.body.add(line("サーバー内の全員に公開されます",MINT));
        if (root!=null) {
            form.body.add(line(heading(root),BLUE));
            form.body.add(line(root.text(),WHITE));
        }
        if (!error.isEmpty()) form.body.add(line(error,RED));
        form.input("本文  ·  140文字まで",PulseFeed.LIMIT,draft);
        form.add(root==null?"投稿する":"返信する",MINT,v->{
            String value=message(v,PulseFeed.LIMIT);
            if (value.isBlank()) { compose(root,"","本文を入力してください"); return; }
            long now=System.currentTimeMillis();
            if (now<nextPost) { compose(root,value,"少し待ってから投稿してください"); return; }
            Post post=feed.publish(owner.getUniqueId(),owner.getName(),value,root);
            if (post==null) { timeline(false,0); return; }
            nextPost=now+3000;
            var parent=root==null?post:root;
            thread(parent,parent,false,0);
        });
        form.add("タイムラインへ",DIM,v->timeline(false,0));
        form.show(root==null?"PULSE   /   新しい投稿":"PULSE   /   返信");
    }

    private void thread(Post root,Post post,boolean mine,int page) {
        if (!feed.contains(root,post)) { timeline(mine,page); return; }
        var form=new Form(1);
        var me=owner.getUniqueId();
        form.body.add(line(heading(post),BLUE));
        form.body.add(line(post.text(),WHITE));
        boolean liked=post.likes().contains(me);
        form.add((liked?"♥  いいね済み  ":"♡  いいね  ")+post.likes().size(),liked?RED:MINT,v->{
            feed.like(me,root,post);
            thread(root,post,mine,page);
        });
        if (post==root) {
            form.add("返信を書く   ·   "+root.replies().size(),BLUE,v->compose(root,"",""));
        } else form.add("元の投稿へ",BLUE,v->thread(root,root,mine,page));
        form.add("タイムラインへ",DIM,v->timeline(mine,page));
        if (me.equals(post.author())) form.add("削除する…",RED,v->{
            var confirm=new Form(2);
            confirm.body.add(line(post.text(),WHITE));
            if (root==post) confirm.body.add(line("この投稿への返信も削除されます",RED));
            confirm.add("削除する",RED,yes->{
                feed.delete(me,root,post);
                if (root==post) timeline(mine,page); else thread(root,root,mine,page);
            });
            confirm.add("キャンセル",DIM,no->thread(root,post,mine,page));
            confirm.show("削除しますか？");
        });
        if (post==root) for (var reply:root.replies()) {
            form.add("@"+reply.name()+"   "+PulseFeed.preview(reply.text(),18),WHITE,
                    v->thread(root,reply,mine,page));
        }
        form.show(post==root?"PULSE   /   投稿":"PULSE   /   返信");
    }
}
