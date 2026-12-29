package jp.kestrel;

import java.nio.file.Files;
import java.time.LocalDate;
import java.util.UUID;
import jp.kestrel.CityStore.Order;
import static jp.kestrel.CityStore.Action.*;

public final class CityChecks {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }

    public static void main(String[] args) throws Exception {
        var id=UUID.randomUUID();
        var first=District.Address.of(new CityStore.Account(id,"a",100001,0,0),id);
        var next=District.Address.of(new CityStore.Account(id,"a",100033,0,0),id);
        check(first.cityZone(first.x(),80,first.z())==District.Zone.ROOM);
        check(next.cityZone(first.x(),80,first.z())==District.Zone.OUTSIDE);
        check(first.cityZone(District.X,80,-9)==District.Zone.STREET);
        check(first.cityZone(District.X,80,-10)==District.Zone.STATION);
        check(first.cityZone(District.X,80,-34)==District.Zone.STATION);
        check(first.cityZone(District.X,80,-35)==District.Zone.OUTSIDE);
        check(first.cityZone(District.X,80,14)==District.Zone.STREET);
        var homePhoto=new PhotoScene(first.x()+.5,81.62,first.z()+.5,0,0);
        check(homePhoto.minX==first.x()-15 && homePhoto.minZ==first.z()-30);

        var legacy=new byte[80*44*3];
        legacy[1]=(byte)230;
        check(PhonePhoto.decode(legacy)[0]==0x00e600 && PhonePhoto.decode(legacy)[4]==0);
        var scene=new PhotoScene(.5,81.62,.5,180,0);
        var sky=PhonePhoto.decode(scene.render());
        scene.person(.5,80,-2,0,1.8,13);
        var png=scene.render();
        var portrait=PhonePhoto.decode(png);
        check(png[0]==(byte)137 && portrait.length==320*176);
        check(!java.util.Arrays.equals(sky,portrait));
        check(PhonePhoto.decode(new byte[]{1,2,3})==null);
        check(PhonePhoto.preview(legacy).length==8 && PhonePhoto.preview(png).length==8);
        var file=Files.createTempFile("kestrel-city",".sqlite");
        var a=UUID.randomUUID();
        var b=UUID.randomUUID();
        var c=UUID.randomUUID();
        var today=LocalDate.now();
        var transfer=new Order(UUID.randomUUID(),TRANSFER,a,b,300);
        for (var invalid:new String[]{"-100","0","1e8","3.4","1,23","1000000000"})
            check(CityStore.parseAmount(invalid)==0);
        check(CityStore.parseAmount("１，０００")==1000);
        long image;
        try (var store=new CityStore(file,10000,1000)) {
            store.register(a,"Alpha");
            store.register(b,"Beta");
            store.register(c,"Charlie");
            check(store.byNumber(store.account(a).number()).id().equals(a));
            check(store.settle(new Order(UUID.randomUUID(),TRANSFER,a,a,1))!=null);
            check(store.settle(new Order(UUID.randomUUID(),TRANSFER,a,b,-1))!=null);
            check(store.settle(new Order(UUID.randomUUID(),TRANSFER,a,b,10001))!=null);
            check(store.settle(transfer)==null);
            check(store.settle(new Order(UUID.randomUUID(),DEPOSIT,a,null,1))!=null);
            check(store.settle(new Order(UUID.randomUUID(),WITHDRAW,a,null,200))==null);
            check(store.settle(new Order(UUID.randomUUID(),DEPOSIT,a,null,50))==null);
            for (int i=0;i<9;i++) check(!store.rangeHit(a,today));
            store.capture(a,legacy);
            store.capture(a,png);
            image=store.album(a,0).id();
            check(store.received(b,image)==null);
            for (int i=0;i<7;i++) store.send(a,b,"本文"+i,0);
            store.send(a,b,"写真",image);
        }
        try (var store=new CityStore(file,50000,1000)) {
            store.register(a,"Renamed");
            check(store.settle(transfer)!=null);
            check(store.account(a).bank()==9550 && store.account(b).bank()==10300);
            check(store.rangeHit(a,today) && !store.rangeHit(a,today));
            check(store.account(a).cash()==1150 && store.history(a,4).size()==1);
            check(store.threads(b,0).getFirst().other().name().equals("Renamed"));
            check(store.unread(b) && !store.unread(c));
            check(store.thread(b,a,0).getFirst().photo()==image && !store.unread(b));
            check(store.thread(b,a,7).getFirst().text().equals("本文0"));
            check(java.util.Arrays.equals(store.received(b,image).pixels(),png) && store.received(c,image)==null);
            check(PhonePhoto.decode(store.album(a,1).pixels())[0]==0x00e600);
            try { store.send(b,c,"写真",image); throw new AssertionError(); }
            catch (IllegalArgumentException expected) { check(store.threads(c,0).isEmpty()); }
        } finally { Files.deleteIfExists(file); }
        System.out.println("City store checks passed");
    }
}
