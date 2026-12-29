package jp.kestrel;

public final class BenchPointerChecks {
    private static void check(boolean valid) {
        if (!valid) throw new AssertionError("Workbench pointer check failed");
    }

    public static void main(String[] args) {
        var handheld=new BenchPointer(90,55,false);
        handheld.snap(80,100);
        check(handheld.move(90,52,160,304) && handheld.y==82);
        var look=new PhoneLook(179,10);
        var original=new PhoneLook.Facing(179,10);
        check(original.equals(look.stabilization()));
        for (int i=-720;i<=720;i++) {
            var f=new PhoneLook.Facing(i,i/8f);
            check((f.yawTag()>>16)==0xd6 && (f.pitchTag()>>16)==0xd7);
            check(Math.abs(Math.IEEEremainder((f.yawTag()&65535)*360.0/65536-i,360))<.003);
            check(Math.abs((f.pitchTag()&65535)*180.0/65535-90-f.pitch())<.002);
        }
        var first=look.rotate(-179,15,1);
        check(first.correct() && first.facing().equals(original));
        check(!look.rotate(-178,16,2).correct()); // one reply in flight
        var movement=look.take();
        check(movement.dx()==3 && movement.dy()==6);
        var echo=look.rotate(179,10,3);
        check(echo.echo() && !echo.correct());
        check(look.take().dx()==0 && look.take().dy()==0);
        for (int i=0;i<40;i++) {
            check(look.rotate(-179,12,4+i*2).correct());
            check(look.rotate(179,10,5+i*2).echo());
        }
        movement=look.take();
        check(movement.dx()==80 && movement.dy()==80);
        look.press(100,179,10);
        check(look.stabilization()==null);
        check(look.take().looking());
        var pan=look.rotate(-168,29,101);
        check(!pan.correct() && pan.facing().equals(new PhoneLook.Facing(-168,29)));
        look.press(102,-168,29);
        look.release(103);
        check(pan.facing().equals(look.stabilization()));
        var drag=look.take();
        check(drag.changed() && !drag.back() && drag.dx()==0 && drag.dy()==0);
        var after=look.rotate(-167,30,104);
        check(after.correct() && after.facing().equals(pan.facing()));
        check(look.rotate(-168,29,105).echo());
        movement=look.take();
        check(movement.dx()==1 && movement.dy()==1);

        var tap=new PhoneLook(35,5);
        tap.press(0,179.9f,30);
        tap.rotate(-179.9f,30.1f,1);
        tap.release(100_000_000L);
        var sample=tap.take();
        check(sample.back() && !sample.changed() && sample.dx()==0 && sample.dy()==0);
        tap.press(400_000_000L,0,0);
        tap.release(800_000_000L);
        var idle=tap.take();
        check(!idle.back() && !idle.changed() && idle.dx()==0 && idle.dy()==0);
        // A correction arriving during button-down is not a drag.
        check(tap.rotate(5,7,900_000_000L).correct());
        tap.press(910_000_000L,5,7);
        check(tap.rotate(0,0,920_000_000L).echo());
        tap.release(930_000_000L);
        check(tap.take().back());
        check(tap.rotate(2,3,940_000_000L).correct());
        check(tap.rotate(4,5,1_540_000_000L).correct()); // missing echo
        var calc=new PhoneCalculator();
        for (int key:new int[]{12,15,13,18}) calc.press(key);
        check(calc.display().equals("3"));
        for (int key:new int[]{3,16,18}) calc.press(key);
        check(calc.display().equals("エラー"));
        for (int key:new int[]{0,12,16,16,15,13,16,2,18}) calc.press(key);
        check(calc.display().equals("120"));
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
        var precise=new BenchPointer(0,0);
        precise.configure(50,true);
        precise.snap(50,50);
        check(precise.move(1,0) && precise.x>51 && precise.x<53);
        float adjusted=precise.x;
        check(precise.move(11,0) && Math.abs(precise.x-adjusted-30)<.001);
        precise.configure(200,false);
        check(precise.move(11,1) && precise.y==62);
        precise.configure(40,true);
        check(precise.move(11,70) && precise.recenterPitch());
        float before=precise.y;
        check(!precise.move(11,74) && !precise.recenterPitch());
        check(!precise.move(11,0) && precise.y==before);
        check(precise.move(11,10) && Math.abs(precise.y-before-24)<.001);
        System.out.println("Workbench and phone pointer checks passed");
    }
}
