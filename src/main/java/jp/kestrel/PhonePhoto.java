package jp.kestrel;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

/** Full-colour PNG in SQLite, downsampled display strips on the wire. */
final class PhonePhoto {
    static final int W=320,H=176,STRIPS=8;
    static final int COLS=W/2,ROWS=H/2/STRIPS;
    static final float SCALE=.0785f;

    static byte[] encode(int[] rgb) {
        var image=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);
        image.setRGB(0,0,W,H,rgb,0,W);
        var out=new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(image,"PNG",out)) throw new IOException("PNG encoder unavailable");
            return out.toByteArray();
        } catch (IOException error) { throw new java.io.UncheckedIOException(error); }
    }

    static int[] decode(byte[] bytes) {
        // First release stored exactly 80x44 RGB triples. Also check the signature
        // and dimensions in case a compressed PNG happens to be the same length.
        boolean png=bytes.length>24 && bytes[0]==(byte)137 && bytes[1]==80 && bytes[2]==78 && bytes[3]==71
                && bytes[12]==73 && bytes[13]==72 && bytes[14]==68 && bytes[15]==82;
        if (!png && bytes.length==80*44*3) {
            int[] rgb=new int[W*H];
            for (int y=0;y<H;y++) for (int x=0;x<W;x++) {
                int i=(y/4*80+x/4)*3;
                rgb[y*W+x]=(bytes[i]&255)<<16|(bytes[i+1]&255)<<8|(bytes[i+2]&255);
            }
            return rgb;
        }
        if (!png) return null;
        var header=java.nio.ByteBuffer.wrap(bytes);
        if (header.getInt(16)!=W || header.getInt(20)!=H) return null;
        try {
            var image=ImageIO.read(new ByteArrayInputStream(bytes));
            return image==null?null:image.getRGB(0,0,W,H,null,0,W);
        } catch (IOException error) { return null; }
    }

    static Component[] preview(byte[] bytes) {
        int[] pixels=decode(bytes);
        if (pixels==null) return null;
        Component[] strips=new Component[STRIPS];
        for (int strip=0;strip<STRIPS;strip++) {
            var text=Component.text().font(Key.key("kestrel:photo"));
            for (int y=0;y<ROWS;y++) {
                if (y!=0) text.append(Component.newline());
                int prev=-1,run=0;
                for (int x=0;x<=COLS;x++) {
                    int i=((strip*ROWS+y)*W+x)*2;
                    int rgb=x==COLS?-1:average(pixels,i);
                    if (rgb!=prev && run>0) {
                        text.append(Component.text("\ue000\ue001".repeat(run),TextColor.color(prev)));
                        run=0;
                    }
                    prev=rgb;
                    run++;
                }
            }
            strips[strip]=text.build();
        }
        return strips;
    }

    private static int average(int[] p,int i) {
        int rgb=0;
        for (int shift=0;shift<=16;shift+=8) {
            int sum=(p[i]>>shift&255)+(p[i+1]>>shift&255)+(p[i+W]>>shift&255)+(p[i+W+1]>>shift&255);
            rgb|=Math.min(255,(sum+16)/32*8)<<shift;
        }
        return rgb;
    }
}
