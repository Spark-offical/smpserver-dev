"""Screen-centred sights, generated independently from hand animation."""
import math
import struct
import zlib
from hud_font import chunk

# A 2-texel stroke must survive nearest sampling down to a 640x360 window.
WIDTH,HEIGHT=1248,702
# Central gap radius and stroke length in overlay texels.
HIP={'AR':(3,4),'SMG':(2,4),'SG':(9,5),'SR':(4,3),'LMG':(3,5),'HG':(2,3)}

def sight(kind,x,y):
    # Compute all four quadrants from the same pixel-centre distances.
    u,v=max(x,y),min(x,y)
    if kind in ('ads','scope'):
        r=math.hypot(x,y)*900/HEIGHT
        u*=900/HEIGHT
        # A bright core stays visible against the orange centre of the targets.
        if r<1: return (255,169,137,255)
        if r<2.1: return (255,27,23,255)
        if r<3: return (119,7,11,178)
        if r<6: return (255,31,24,round(72*(6-r)/3))
        if kind=='scope' and 7<u<53:
            # Keep the optic open, with heavier posts at the edge.
            half=2 if u>42 else 1
            if 17<u<19 or 37<u<39: half=3
            if 27<u<29: half=4
            if v<half: return (10,13,15,218 if half>1 else 185)
            if v<half+1: return (245,247,246,45)
        return None
    gap,length=HIP[kind]
    if gap<u<gap+length and v<1:
        return (252,253,255,226)
    if gap-1<u<gap+length+1 and v<2:
        return (5,9,12,90 if gap<u<gap+length or v<1 else 35)
    return None

def draw(kind):
    pixels=bytearray((1+WIDTH*4)*HEIGHT)
    radius=54 if kind=='scope' else 20
    for y in range(-radius,radius):
        for x in range(-radius,radius):
            color=sight(kind,abs(x+.5),abs(y+.5))
            if color is not None:
                i=(y+HEIGHT//2)*(1+WIDTH*4)+1+4*(x+WIDTH//2)
                pixels[i:i+4]=bytes(color)
    header=struct.pack('>IIBBBBB',WIDTH,HEIGHT,8,6,0,0,0)
    return (bytes.fromhex('89504e470d0a1a0a')+chunk(b'IHDR',header)+
            chunk(b'IDAT',zlib.compress(pixels,9))+chunk(b'IEND',b''))

def generate(weapons,resource):
    for w in weapons:
        resource('textures/reticle/'+w['id']+'.png',draw(w['category']))
    for kind in ('ads','scope'):
        resource('textures/reticle/'+kind+'.png',draw(kind))
