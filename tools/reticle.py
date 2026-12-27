"""Generate main-hand camera overlays in normalized screen coordinates."""
import math
import struct
import zlib
from hud_font import chunk

WIDTH,HEIGHT=960,540
INK=bytes.fromhex('061014df')
MINT=bytes.fromhex('79fff0ff')
GOLD=bytes.fromhex('ffe89eff')

def draw(kind):
    # The origin falls between the middle four texels. Mirror marks around
    # that point, not a particular pixel, to keep the aim point at UV (.5,.5).
    pixels=bytearray((1+WIDTH*4)*HEIGHT)
    def pixel(x,y,color):
        at=(y+HEIGHT//2)*(1+WIDTH*4)+1+4*(x+WIDTH//2)
        pixels[at:at+4]=color
    def stroke(x,y,w,h,color=MINT):
        for j in range(y-h-1,y+h+1):
            for i in range(x-w-1,x+w+1):
                pixel(i,j,color if x-w<=i<x+w and y-h<=j<y+h else INK)
    if kind=='SG':
        for y in range(-18,18):
            for x in range(-18,18):
                r=math.hypot(x+.5,y+.5)
                angle=math.atan2(y+.5,x+.5)
                if 14<=r<18 and math.cos(8*angle)>-.35:
                    pixel(x,y,MINT if 15<=r<17 and math.cos(8*angle)>.1 else INK)
    elif kind in ('ads','scope'):
        if kind=='scope':
            for i in range(12,42):
                for k in (i,-1-i):
                    for axis in (-1,0):
                        pixel(k,axis,INK)
                        pixel(axis,k,INK)
        for s in (-1,1):
            stroke(s*7,0,2,1)
    else:
        offset={'AR':10,'SMG':8,'SR':13,'LMG':12,'HG':7}[kind]
        for s in (-1,1):
            stroke(s*offset,0,2,1)
        if kind!='SR':
            stroke(0,offset,1,2)
        if kind not in ('SR','HG'):
            stroke(0,-offset,1,2)
    stroke(0,0,1,1,GOLD)
    header=struct.pack('>IIBBBBB',WIDTH,HEIGHT,8,6,0,0,0)
    return (b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',header)+
            chunk(b'IDAT',zlib.compress(pixels,9))+chunk(b'IEND',b''))

def generate(weapons,resource):
    for w in weapons:
        resource('textures/reticle/'+w.name.lower()+'.png',draw(w.tag))
    for kind in ('ads','scope'):
        resource('textures/reticle/'+kind+'.png',draw(kind))
