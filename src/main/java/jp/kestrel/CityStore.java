package jp.kestrel;

import java.nio.file.Path;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** Main-thread local player data. Amounts are integer game yen. */
final class CityStore implements AutoCloseable {
    static final long MAX=999_999_999L;
    record Account(UUID id,String name,long number,long bank,long cash) {}
    record Entry(long time,String title,long bank,long cash,long balance) {}
    record Chat(long id,UUID from,UUID to,String text,long time,long photo,boolean unread) {}
    record ThreadHead(Account other,Chat last) {}
    record Photo(long id,long time,byte[] pixels) {}
    private final Connection db;
    private final long welcome, prize;

    CityStore(Path path,long welcome,long prize) throws SQLException {
        this.welcome=welcome;
        this.prize=prize;
        db=DriverManager.getConnection("jdbc:sqlite:"+path.toAbsolutePath());
        try (var s=db.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("PRAGMA foreign_keys=ON");
            s.execute("PRAGMA busy_timeout=500");
            s.execute("""
                CREATE TABLE IF NOT EXISTS accounts(
                  number INTEGER PRIMARY KEY AUTOINCREMENT, id TEXT UNIQUE NOT NULL, name TEXT NOT NULL,
                  bank INTEGER NOT NULL DEFAULT 0 CHECK(bank BETWEEN 0 AND 999999999),
                  cash INTEGER NOT NULL DEFAULT 0 CHECK(cash BETWEEN 0 AND 999999999))""");
            s.execute("""
                CREATE TABLE IF NOT EXISTS ledger(
                  seq INTEGER PRIMARY KEY, owner TEXT REFERENCES accounts(id), ref TEXT NOT NULL,
                  at INTEGER NOT NULL, title TEXT NOT NULL, bank INTEGER NOT NULL, cash INTEGER NOT NULL,
                  balance INTEGER NOT NULL, UNIQUE(owner,ref))""");
            s.execute("CREATE INDEX IF NOT EXISTS transactions_by_owner ON ledger(owner,seq)");
            s.execute("CREATE TABLE IF NOT EXISTS photos(id INTEGER PRIMARY KEY, owner TEXT REFERENCES accounts(id), at INTEGER NOT NULL, pixels BLOB NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS range_progress(owner TEXT PRIMARY KEY,day TEXT,hits INTEGER)");
            s.execute("CREATE INDEX IF NOT EXISTS album ON photos(owner,id)");
            s.execute("""
                CREATE TABLE IF NOT EXISTS messages(
                  id INTEGER PRIMARY KEY, sender TEXT REFERENCES accounts(id), recipient TEXT REFERENCES accounts(id),
                  body TEXT NOT NULL, at INTEGER NOT NULL, photo INTEGER REFERENCES photos(id), seen INTEGER DEFAULT 0)""");
            s.execute("CREATE INDEX IF NOT EXISTS chat ON messages(sender,recipient,id)");
            s.execute("CREATE INDEX IF NOT EXISTS inbox ON messages(recipient,sender,id)");
        } catch (SQLException ex) { db.close(); throw ex; }
    }

    private PreparedStatement prepare(String sql,Object... args) throws SQLException {
        var s=db.prepareStatement(sql);
        for (int i=0;i<args.length;i++) {
            Object v=args[i];
            s.setObject(i+1,v instanceof UUID?v.toString():v);
        }
        return s;
    }

    private int update(String sql,Object... args) throws SQLException {
        try (var s=prepare(sql,args)) { return s.executeUpdate(); }
    }

    private interface Query<T> { T execute() throws SQLException; }
    private <T> T query(Query<T> task) {
        try { return task.execute(); }
        catch (SQLException e) { throw new StoreError(e); }
    }
    static final class StoreError extends RuntimeException {
        StoreError(SQLException e) { super(e); }
    }

    private <T> T transaction(Query<T> task) {
        return query(()->{
            db.setAutoCommit(false);
            try {
                T result=task.execute();
                db.commit();
                return result;
            } catch (SQLException | RuntimeException ex) {
                db.rollback();
                throw ex;
            } finally { db.setAutoCommit(true); }
        });
    }

    private static Account readAccount(ResultSet r) throws SQLException {
        return new Account(UUID.fromString(r.getString("id")),r.getString("name"),
                100000+r.getLong("number"),r.getLong("bank"),r.getLong("cash"));
    }

    void register(UUID player,String name) {
        transaction(()->{
            if (account(player)==null) {
                update("INSERT INTO accounts(id,name) VALUES(?,?)",player,name);
                change(player,"open","口座開設",welcome,0);
            } else update("UPDATE accounts SET name=? WHERE id=? AND name<>?",name,player,name);
            return null;
        });
    }

    Account account(UUID id) { return find("id",id); }
    Account byNumber(long number) { return find("number",number-100000); }
    private Account find(String column,Object value) {
        return query(()->{
            try (var s=prepare("SELECT * FROM accounts WHERE "+column+"=?",value);var r=s.executeQuery()) {
                return r.next()?readAccount(r):null;
            }
        });
    }

    static long parseAmount(String raw) {
        if (raw==null) return 0;
        String digits=java.text.Normalizer.normalize(raw.strip(),java.text.Normalizer.Form.NFKC);
        if (!digits.matches("[0-9]{1,9}|[0-9]{1,3}(,[0-9]{3}){1,2}")) return 0;
        return Long.parseLong(digits.replace(",",""));
    }

    private void change(UUID id,String ref,String title,long bank,long cash) throws SQLException {
        if (update("UPDATE accounts SET bank=bank+?, cash=cash+? WHERE id=?",bank,cash,id)!=1)
            throw new SQLException("Account not found");
        update("INSERT INTO ledger(owner,ref,at,title,bank,cash,balance) SELECT id,?,?,?,?,?,bank FROM accounts WHERE id=?",
                ref,System.currentTimeMillis(),title,bank,cash,id);
    }

    private boolean recorded(UUID id,String ref) throws SQLException {
        try (var s=prepare("SELECT 1 FROM ledger WHERE owner=? AND ref=?",id,ref);var r=s.executeQuery()) {
            return r.next();
        }
    }

    enum Action { TRANSFER, DEPOSIT, WITHDRAW }
    record Order(UUID ref,Action kind,UUID from,UUID to,long amount) {}
    // Recheck both balances at final confirmation, not when rendering the quote.
    String settle(Order order) {
        return transaction(()->{
            long yen=order.amount;
            if (yen<=0 || yen>MAX) return "金額を確認してください";
            var from=account(order.from);
            String ref=order.ref.toString();
            if (from==null || recorded(order.from,ref)) return "無効な取引です";
            if (order.kind==Action.DEPOSIT) {
                if (from.cash<yen) return "現金が不足しています";
                if (from.bank+yen>MAX) return "預金上限を超えます";
                change(from.id,ref,"ATM 入金",yen,-yen);
            } else {
                if (from.bank<yen) return "残高が不足しています";
                if (order.kind==Action.WITHDRAW) {
                    if (from.cash+yen>MAX) return "現金上限を超えます";
                    change(from.id,ref,"ATM 出金",-yen,yen);
                } else {
                    var to=account(order.to);
                    if (to==null || to.id.equals(from.id)) return "振込先が無効です";
                    if (to.bank+yen>MAX) return "相手の預金上限です";
                    change(from.id,ref,"振込先  "+to.name,-yen,0);
                    change(to.id,ref,"入金元  "+from.name,yen,0);
                }
            }
            return null;
        });
    }

    boolean rangeHit(UUID id,LocalDate day) {
        return transaction(()->{
            String ref="range/"+day;
            if (prize<=0 || recorded(id,ref) || account(id).cash+prize>MAX) return false;
            update("""
                INSERT INTO range_progress(owner,day,hits) VALUES(?,?,1)
                ON CONFLICT(owner) DO UPDATE SET hits=CASE WHEN day=excluded.day THEN hits+1 ELSE 1 END, day=excluded.day
                """,id,day.toString());
            try (var s=prepare("SELECT hits FROM range_progress WHERE owner=?",id); var r=s.executeQuery()) {
                if (!r.next() || r.getInt(1)<10) return false;
            }
            change(id,ref,"射撃報酬",0,prize);
            return true;
        });
    }

    List<Entry> history(UUID id,int offset) {
        return query(()->{
            List<Entry> result=new ArrayList<>();
            try (var s=prepare("SELECT * FROM ledger WHERE owner=? ORDER BY seq DESC LIMIT 5 OFFSET ?",id,offset);
                    var r=s.executeQuery()) {
                while (r.next()) result.add(new Entry(r.getLong("at"),r.getString("title"),
                        r.getLong("bank"),r.getLong("cash"),r.getLong("balance")));
            }
            return result;
        });
    }

    static String yen(long amount) { return String.format(Locale.ROOT,"¥%,d",amount); }

    void send(UUID from,UUID to,String body,long photo) {
        query(()->{
            if (photo!=0 && !owns(from,photo)) throw new IllegalArgumentException("Unknown photo");
            return update("INSERT INTO messages(sender,recipient,body,at,photo) VALUES(?,?,?,?,?)",
                    from,to,body,System.currentTimeMillis(),photo==0?null:photo);
        });
    }

    private static Chat readChat(ResultSet r) throws SQLException {
        return new Chat(r.getLong("msg"),UUID.fromString(r.getString("sender")),UUID.fromString(r.getString("recipient")),
                r.getString("body"),r.getLong("at"),r.getLong("photo"),!r.getBoolean("seen"));
    }

    List<ThreadHead> threads(UUID me,int offset) {
        return query(()->{
            var result=new ArrayList<ThreadHead>();
            try (var s=prepare("""
                SELECT a.*,m.id AS msg,m.sender,m.recipient,m.body,m.at,m.photo,m.seen FROM messages m JOIN accounts a ON a.id=CASE WHEN m.sender=? THEN m.recipient ELSE m.sender END
                WHERE m.id IN (SELECT max(id) FROM messages WHERE sender=? OR recipient=?
                GROUP BY CASE WHEN sender=? THEN recipient ELSE sender END) ORDER BY m.id DESC LIMIT 5 OFFSET ?
                """,me,me,me,me,offset);var r=s.executeQuery()) {
                while (r.next()) result.add(new ThreadHead(readAccount(r),readChat(r)));
            }
            return result;
        });
    }

    boolean unread(UUID me) {
        return query(()->{
            try (var s=prepare("SELECT 1 FROM messages WHERE recipient=? AND seen=0 LIMIT 1",me);var r=s.executeQuery()) {
                return r.next();
            }
        });
    }

    List<Chat> thread(UUID me,UUID other,int offset) {
        return query(()->{
            if (offset==0) update("UPDATE messages SET seen=1 WHERE recipient=? AND sender=? AND seen=0",me,other);
            var list=new ArrayList<Chat>();
            try (var s=prepare("""
                SELECT id AS msg,* FROM messages WHERE (sender=? AND recipient=?) OR (sender=? AND recipient=?)
                ORDER BY id DESC LIMIT 4 OFFSET ?
                """,me,other,other,me,offset);var r=s.executeQuery()) {
                while (r.next()) list.add(readChat(r));
            }
            return list;
        });
    }

    private boolean owns(UUID me,long photo) throws SQLException {
        try (var s=prepare("SELECT 1 FROM photos WHERE owner=? AND id=?",me,photo);var r=s.executeQuery()) {
            return r.next();
        }
    }

    void capture(UUID me,byte[] pixels) {
        query(()->update("INSERT INTO photos(owner,at,pixels) VALUES(?,?,?)",me,System.currentTimeMillis(),pixels));
    }

    Photo album(UUID me,int offset) {
        return query(()->{
            try (var s=prepare("SELECT * FROM photos WHERE owner=? ORDER BY id DESC LIMIT 1 OFFSET ?",me,offset);var r=s.executeQuery()) {
                return r.next()?new Photo(r.getLong(1),r.getLong("at"),r.getBytes("pixels")):null;
            }
        });
    }

    Photo received(UUID me,long id) {
        return query(()->{
            try (var s=prepare("""
                SELECT * FROM photos WHERE id=? AND (owner=? OR EXISTS
                (SELECT 1 FROM messages WHERE recipient=? AND photo=photos.id))
                """,id,me,me);var r=s.executeQuery()) {
                return r.next()?new Photo(r.getLong(1),r.getLong("at"),r.getBytes("pixels")):null;
            }
        });
    }

    @Override public void close() throws SQLException { db.close(); }
}
