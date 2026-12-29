package jp.kestrel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static java.lang.Math.*;

/** No Bukkit calls here. All distances are measured in blocks. */
final class PhotoScene {
    static final int Y=76,W=31,H=17,D=61;
    final int minX,minZ;
    final Surface[] blocks=new Surface[W*H*D];
    final byte[] light=new byte[blocks.length];
    private final List<Body> bodies=new ArrayList<>();
    private final List<Sign> signs=new ArrayList<>();
    private final double ex,ey,ez,sy,cy,sp,cp;
    private static final int STONE=0,TILE=1,COPPER=2,BASALT=3,GLASS=4,EMISSIVE=5,GRATE=6,CHAIN=7;
    record Surface(int color,int pattern,int shape) {}
    private static final Map<String,Surface> materials=new HashMap<>();

    PhotoScene(double x,double y,double z,float yaw,float pitch) {
        ex=x; ey=y; ez=z;
        if (x>=-15 && x<16 && z>=-54 && z<7) { minX=-15; minZ=-54; }
        else { minX=(int)floor(x)-W/2; minZ=(int)floor(z)-D/2; }
        sy=sin(toRadians(yaw)); cy=cos(toRadians(yaw));
        sp=sin(toRadians(pitch)); cp=cos(toRadians(pitch));
    }

    static Surface surface(String name,int shape,int fallback) {
        // Built only while collecting blocks on the main thread.
        var key=shape==0?name:name+shape;
        var cached=materials.get(key);
        if (cached!=null) return cached;
        int pattern=name.contains("GLASS")?GLASS:name.contains("GRATE")?GRATE:name.contains("CHAIN")?CHAIN:
                name.contains("BASALT")?BASALT:name.contains("COPPER")?COPPER:
                name.contains("LANTERN") || name.contains("FROGLIGHT")?EMISSIVE:
                name.contains("POLISHED") || name.contains("TILES") || name.equals("SMOOTH_STONE")?TILE:STONE;
        int color=switch (name.replace("_SLAB","")) {
            case "LIGHT_BLUE_STAINED_GLASS" -> 0x99dbee;
            case "CYAN_STAINED_GLASS" -> 0x4395ad;
            case "GLASS" -> 0xd7f7ff;
            case "POLISHED_DEEPSLATE" -> 0x55565e;
            case "POLISHED_BASALT" -> 0x656573;
            case "POLISHED_ANDESITE" -> 0x929498;
            case "POLISHED_BLACKSTONE" -> 0x36323f;
            case "DEEPSLATE_TILES" -> 0x3e3e46;
            case "SMOOTH_STONE" -> 0xb7b6b6;
            case "SEA_LANTERN" -> 0xdefff8;
            case "OCHRE_FROGLIGHT" -> 0xffe5ab;
            case "WAXED_CUT_COPPER" -> 0xcc754e;
            case "WAXED_EXPOSED_CUT_COPPER" -> 0xa27c67;
            case "WAXED_OXIDIZED_CUT_COPPER" -> 0x50a38a;
            case "WAXED_WEATHERED_COPPER_GRATE" -> 0x69a796;
            case "CYAN_CONCRETE" -> 0x117c91;
            case "GRAY_CONCRETE" -> 0x45484f;
            case "LIGHT_GRAY_CONCRETE" -> 0x92928c;
            case "WHITE_CONCRETE" -> 0xe3e7ec;
            case "BLACK_CONCRETE" -> 0x191b20;
            case "RED_CONCRETE" -> 0xc32b23;
            case "ORANGE_CONCRETE" -> 0xf2771e;
            default -> fallback==0?0x616370:fallback;
        };
        var result=new Surface(color,pattern,shape);
        materials.put(key,result);
        return result;
    }

    // Rotate each character into its local space, then trace head, limbs and clothing.
    private record Body(double x,double y,double z,double sin,double cos,double h,int shirt) {}
    void person(double x,double y,double z,float yaw,double h,int seed) {
        double a=toRadians(yaw);
        bodies.add(new Body(ex-x,ey-y,ez-z,sin(a),cos(a),h,0x345373|(seed&0x9f7f8c)));
    }

    // Use the range HUD's 5x7 letterforms on the actual south-facing signs.
    private static final String LETTERS="KESTRL/0123456789m";
    private static final long[] INK={
            0x11121418141211L,0x1f10101e10101fL,0x0f10100e01011eL,0x1f040404040404L,
            0x1e11111e141211L,0x1010101010101fL,0x01010204081010L,0x0e11131519110eL,
            0x040c140404041fL,0x1e01010e10101fL,0x1e01010e01011eL,0x02060a121f0202L,
            0x1f10101e01011eL,0x0e10101e11110eL,0x1f010204080808L,0x0e11110e11110eL,
            0x0e11110f01010eL,0x00001a15151515L};
    private record Sign(double x,double y,double z,double size,String text) {
        int paint(double px,double py,double pz) {
            if (abs(pz-z)>.05) return 0;
            int u=(int)floor((px-x)/size+text.length()*3-.5);
            int v=(int)floor((y-py)/size+3.5);
            if (u<0 || u>=text.length()*6 || v<0 || v>=7 || u%6==5) return 0;
            int k=LETTERS.indexOf(text.charAt(u/6));
            if (k<0 || (INK[k] & (1L<<((6-v)*8+4-u%6)))==0) return 0;
            return text.charAt(u/6)=='m' || text.indexOf('/')>=0 && u/6>=text.indexOf('/')?0xffae4a:0xeffbff;
        }
    }

    void sign(double x,double y,double z,float scale,String text) {
        if (scale>0 && text.length()<=20)
            signs.add(new Sign(x,y+scale*.125,z,scale*.026,text.replace("  "," ")));
    }

    byte[] render() {
        int w=PhonePhoto.W,h=PhonePhoto.H;
        int[] rgb=new int[w*h];
        for (int j=0;j<h;j++) for (int i=0;i<w;i++) {
            int r=0,g=0,b=0;
            for (int sample=0;sample<4;sample++) {
                double u=(i+.25+(.5*(sample&1))-w*.5)/(w*.6);
                double v=(h*.5-j-.25-(.5*(sample>>1)))/(w*.6);
                double k=1/sqrt(1+u*u+v*v);
                int color=trace((-sy*(cp+sp*v)-cy*u)*k,(-sp+cp*v)*k,(cy*(cp+sp*v)-sy*u)*k);
                r+=color>>16;
                g+=(color>>8)&255;
                b+=color&255;
            }
            rgb[j*w+i]=(r/4)<<16|(g/4)<<8|b/4;
        }
        return PhonePhoto.encode(rgb);
    }

    private static double frac(double a) { return a-floor(a); }
    private static int clamp8(double v) { return (int)max(0,min(255,v+.5)); }
    private static int scale(int rgb,double f) {
        return clamp8((rgb>>16)*f)<<16|clamp8(((rgb>>8)&255)*f)<<8|clamp8((rgb&255)*f);
    }
    private static int mix(int a,int b,double t) {
        return clamp8((a>>16)*(1-t)+(b>>16)*t)<<16|
            clamp8(((a>>8)&255)*(1-t)+((b>>8)&255)*t)<<8|clamp8((a&255)*(1-t)+(b&255)*t);
    }

    private int at(int x,int y,int z) {
        return x<minX || x>=minX+W || y<Y || y>=Y+H || z<minZ || z>=minZ+D ? -1 : (x-minX)+W*(y-Y+H*(z-minZ));
    }

    private boolean opaque(int x,int y,int z) {
        int i=at(x,y,z);
        return i>=0 && blocks[i]!=null && blocks[i].pattern!=GLASS;
    }

    private int shade(Surface s,int x,int y,int z,int face,int side,double u,double v,int brightness) {
        if (face==2 && side>0 && s.color==0x191b20) {
            for (var sign:signs) {
                int c=sign.paint(x+u,y+v,z+1);
                if (c!=0) return c;
            }
        }
        double edge=min(min(u,1-u),min(v,1-v));
        int hash=(x*314159+y*78233+z*1723+(int)(u*16)*9029+(int)(v*16)*3527)*0x45d9f3b;
        double noise=((hash>>>24)-128)/128.;
        if (s.pattern==EMISSIVE) return edge<.094?0x91cfc0:scale(s.color,1.08+.05*noise);
        if (s.pattern==GLASS) {
            double reflection=frac(u-v);
            return scale(s.color,edge<.052?.68:reflection<.09 || reflection>.84 && reflection<.88?1.16:1);
        }
        double gain=(.52+.53*brightness/15.)*(face==1?(side>0?1.12:.69):face==0?.82:.97);
        if (s.pattern==TILE || s.pattern==COPPER) {
            double a=frac(u*(s.pattern==COPPER?2:1)),b=frac(v*(s.pattern==COPPER?2:1));
            if (min(a,b)<.042) gain*=.67;
            else if (max(a,b)>.951) gain*=1.14;
            gain*=1+.08*noise;
        } else if (s.pattern==BASALT) {
            gain*=.94+.12*sin(floor(u*16)*4)+.065*noise;
        } else gain*=1+.043*noise;
        // Adjacent walls darken the edges of the face, including inside corners.
        if (face==1 && side>0) for (var body:bodies) {
            if (abs(ey-body.y-y-1)>.3) continue;
            double dx=x+u-ex+body.x,dz=z+v-ez+body.z;
            gain*=1-.42*max(0,1-1.7*dx*dx-2.7*dz*dz);
        }
        if (edge<.34) {
            int a=x+(face==0?side:0),b=y+(face==1?side:0),c=z+(face==2?side:0);
            int du=u<.5?-1:1,dv=v<.5?-1:1;
            if (opaque(a+(face==0?0:du),b,c+(face==0?du:0)))
                gain*=.72+.28*min(1,min(u,1-u)/.34);
            if (opaque(a,b+(face==1?0:dv),c+(face==1?dv:0)))
                gain*=.72+.28*min(1,min(v,1-v)/.34);
        }
        return scale(s.color,gain);
    }
    // Grid traversal. A partial slab may also be hit on its horizontal cut plane.
    private int trace(double dx,double dy,double dz) {
        int x=(int)floor(ex),y=(int)floor(ey),z=(int)floor(ez);
        int sx=dx<0?-1:1,sy=dy<0?-1:1,sz=dz<0?-1:1;
        double ix=1/max(1e-10,abs(dx)),iy=1/max(1e-10,abs(dy)),iz=1/max(1e-10,abs(dz));
        double tx=(sx<0?ex-x:x+1-ex)*ix,ty=(sy<0?ey-y:y+1-ey)*iy,tz=(sz<0?ez-z:z+1-ez)*iz;
        int face=1,side=1,lightLevel=12;
        int color=mix(0xe2f1ff,0x60a5ee,max(0,dy)),glass=0;
        double t=0,limit=64,window=64;
        while (t<64) {
            int index=at(x,y,z);
            if (index<0) break;
            Surface surface=blocks[index];
            if (surface==null) lightLevel=light[index];
            else {
                double hit=t;
                int f=face,n=side;
                double localY=ey+t*dy-y;
                if (surface.shape==1 && localY<.5 || surface.shape==2 && localY>.5) {
                    hit=abs(dy)<1e-9?Double.POSITIVE_INFINITY:(y+.5-ey)/dy;
                    if (hit<t) hit=Double.POSITIVE_INFINITY;
                    f=1;
                    n=-sy;
                }
                if (hit<=min(tx,min(ty,tz))) {
                    double u=frac(f==0?ez+hit*dz:ex+hit*dx);
                    double v=frac(f==1?ez+hit*dz:ey+hit*dy);
                    boolean hole=surface.pattern==GRATE && frac(u*4)>.32 && frac(v*4)>.32 ||
                            surface.pattern==CHAIN && abs(u-.5)>.105;
                    if (!hole) {
                        int paint=shade(surface,x,y,z,f,n,u,v,lightLevel);
                        if (surface.pattern==GLASS) {
                            if (window==64) { window=hit; glass=paint; }
                        } else { color=paint; limit=hit; break; }
                    }
                }
            }
            if (tx<=ty && tx<=tz) { x+=sx; t=tx; tx+=ix; face=0; side=-sx; }
            else if (ty<=tz) { y+=sy; t=ty; ty+=iy; face=1; side=-sy; }
            else { z+=sz; t=tz; tz+=iz; face=2; side=-sz; }
        }
        for (var body:bodies) {
            double px=body.x*body.cos+body.z*body.sin,pz=-body.x*body.sin+body.z*body.cos;
            double vx=dx*body.cos+dz*body.sin,vz=-dx*body.sin+dz*body.cos;
            double h=body.h;
            double near=box(px,body.y,pz,vx,dy,vz,0,h*.5,0,.53,h*.5,.26);
            if (near>=limit) continue;
            for (int i=0;i<6;i++) {
                boolean head=i==0,torso=i==1,arm=i==2 || i==3;
                double mx=head || torso?0:(i%2==0?-1:1)*(arm?.375:.13);
                double my=head?h-.25:torso || arm?(h+.20)*.5:.35;
                double bh=head?.25:torso || arm?(h-1.20)*.5:.35;
                double bz=head?.25:.125;
                double d=box(px,body.y,pz,vx,dy,vz,mx,my,0,head || torso?.25:.124,bh,bz);
                if (d>=limit) continue;
                double xx=px+d*vx-mx,yy=body.y+d*dy-my,zz=pz+d*vz;
                int fabric=body.shirt;
                if (head) {
                    int a=(int)floor((xx+.25)*16),b=(int)floor((.25-yy)*16);
                    fabric=zz<.249 || b<2 || b==2 && (a==0 || a==7)?0x422f28:0xe7ad81;
                    if (zz>.249 && b==4 && a>=1 && a<=6 && a!=3 && a!=4)
                        fabric=a==2 || a==5?0x29314d:0xfff5ed;
                    if (zz>.249 && b==6 && (a==3 || a==4)) fabric=0xa26150;
                } else if (arm && yy<bh*.22) fabric=0xe7ad81;
                else if (i>3) fabric=yy<-.22?0x232231:0x39496a;
                else if (torso && abs(xx)<.026) fabric=0x314254;
                color=scale(fabric,yy>=bh-.001?1.08:abs(zz)>bz-.001?.98:.73);
                limit=d;
            }
        }
        if (window<limit) color=mix(color,glass,.62);
        return mix(color,0x96c2dd,.14*min(1,limit/56));
    }

    private static double box(double x,double y,double z,double dx,double dy,double dz,
                              double a,double b,double c,double w,double h,double l) {
        double ix=1/(dx==0?1e-12:dx),iy=1/(dy==0?1e-12:dy),iz=1/(dz==0?1e-12:dz);
        double tx=(a-x)*ix,ty=(b-y)*iy,tz=(c-z)*iz;
        double wx=w*abs(ix),wy=h*abs(iy),wz=l*abs(iz);
        double near=max(0,max(tx-wx,max(ty-wy,tz-wz))),far=min(tx+wx,min(ty+wy,tz+wz));
        return near<=far?near:Double.POSITIVE_INFINITY;
    }
}
