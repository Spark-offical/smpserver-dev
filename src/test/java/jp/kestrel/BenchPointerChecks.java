package jp.kestrel;

public final class BenchPointerChecks {
    private static void check(boolean valid) {
        if (!valid) throw new AssertionError("Workbench pointer check failed");
    }

    public static void main(String[] args) {
        var p=new BenchPointer(178,0);
        p.snap(140,229);
        check(!p.mouse && !p.move(178,0));
        check(p.move(-179,-28) && p.mouse && p.x==158 && p.y==61);
        check(p.over(93,61,144,32));
        check(!p.move(Float.NaN,0));
        check(p.move(178,-28) && p.x==140);
        p.snap(451,124);
        check(!p.mouse && p.field() && p.row(0,1)==1 && p.row(4,8)==5);
        p.snap(451,155);
        check(p.row(0,1)==-1 && p.row(0,2)==2);
        p.snap(451,108);
        check(p.row(0,3)==-1);
        p.snap(272,144);
        check(!p.exit() && !p.action() && !p.back() && !p.field() && p.row(0,5)==-1);
        check(p.move(88,90) && p.x==0 && p.y==287);
        check(p.move(178,-90) && p.x==540 && p.y==0);
        p=new BenchPointer(35,-87);
        p.snap(140,229);
        check(!p.move(35,0) && p.y==229);
        check(p.move(35,-1) && p.y==223);
        var phone=new BenchPointer(176,0);
        phone.snap(80,103);
        check(phone.move(-175,7,160,304) && phone.over(126,147,42,48));
        check(phone.move(-130,55,160,304) && phone.x==159 && phone.y==303);
        check(phone.move(176,-30,160,304) && phone.x==0 && phone.y==0);
        System.out.println("Workbench and phone pointer checks passed");
    }
}
