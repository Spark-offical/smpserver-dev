package jp.kestrel;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;

/** Single glyph run for the fixed HUD. Layout uses the pack's 184 x 68 panel coordinates. */
final class PanelText {
    private static final Key FONT=Key.key("kestrel","hud");
    private final TextComponent.Builder line=Component.text().font(FONT);
    private final int anchor;

    private PanelText(boolean left) { anchor=left?128:0; }

    private void glyph(int style,int x,int y,char value) {
        line.append(Component.text(String.valueOf(value),TextColor.color(221+style,x,anchor+y)));
    }

    private void label(int style,int x,int y,String value) {
        for (int i=0;i<value.length();i++) glyph(style,x+i*6,y,value.charAt(i));
    }

    private void value(int style,int y,String value) {
        label(style,175-value.length()*6,y,value);
    }

    private static String count(int n) { return n>999?"999+":Integer.toString(n); }

    static Component draw(boolean left,Weapon weapon,int ammo,int capacity,double progress,int shots,int hits,int criticals,boolean ads) {
        PanelText p=new PanelText(left);
        boolean reload=progress>=0, low=ammo*4<=capacity;
        p.glyph(0,0,0,'#');
        p.glyph(1,0,0,'#');
        p.glyph(2,81,10,'#');
        String name=weapon.toString();
        String mode=reload?"RELOAD":ads?"ADS":weapon.mode;
        if (name.length()+mode.length()<=10) {
            p.label(7,10,9,name);
            p.label(reload?8:6,Math.max(39,16+name.length()*6),9,mode);
        } else if (reload || ads) p.label(reload?8:6,10,9,mode);
        else p.label(7,10,9,name);
        int digit=low||reload?11:10;
        p.glyph(digit,11,22,(char)('0'+ammo/10));
        p.glyph(digit,33,22,(char)('0'+ammo%10));
        p.label(6,55,39,"/"+capacity);
        double ratio=reload?progress:ammo/(double)capacity;
        for (int i=0;i<12;i++)
            p.glyph(i>=Math.ceil(12*ratio)?3:low||reload?5:4,11+i*5,54,'#');
        p.label(6,91,12,"ACC");
        p.label(6,91,30,"HITS");
        p.label(6,91,48,"CENTER");
        p.value(7,12,shots==0?"--":Math.round(100.0*hits/shots)+"%");
        p.value(9,30,count(hits)+"/"+count(shots));
        p.value(8,48,count(criticals));
        return p.line.build();
    }
}
