"""Kestrel workbench surface and optional parts, in the same coordinates as shapes.py."""
import math
import struct
import zlib
from hud_font import chunk

# Indices shared with Loadout.Part and Kit.setParts.
SLOTS = ('grip','laser','quickmag')

def accessories(spec,box):
    name=spec.name
    if name in ('AKM','MP5','M249'):
        def grip(*args,**kw): box(*args,part='grip',**kw)
        grip('steel',0,-1.84,-9.1,2.46,.73,3.4)
        grip('carbon',0,-2.45,-9.1,1.95,.67,2.25)
        grip('rubber',0,-4.15,-8.85,1.7,3.92,1.8,rx=-8)
        for j in range(6):
            grip('blue',0,-3.1-.44*j,-9.02+j*.062,1.78,.16,1.91,rx=-8)
        grip('teal',0,-5.7,-8.63,1.81,.23,1.94,rx=-8)
    if name!='AWP':
        x,y,z=(-2.36 if name=='M249' else -1.88,.5,-8.77) if name!='G17' else (0,-2.39,-3.68)
        def laser(col,dx,dy,dz,*size,**kw):
            box(col,x+dx,y+dy,z+dz,*size,part='laser',**kw)
        laser('carbon',0,0,0,1.13,1.18,3.43)
        laser('steel',0,0,.86,1.31,1.3,.46)
        laser('blue',0,0,-1.31,1.21,1.25,.51)
        laser('ember',0,0,-1.76,.72,.73,.25,lit=15)
        laser('ember',-.6,0,-.33,.09,.21,.42,lit=15)
    if name!='M870':
        y,z,w,d,angle={
            'AKM':(-9.35,-6.29,2.45,3.48,38),'MP5':(-8.74,-4,2.31,3.15,14.4),
            'G17':(-7.35,4.97,2.69,3.27,-14),'AWP':(-5,-1.93,2.4,3.12,0),
            'M249':(-7.05,-2.63,5.61,6.96,0)}[name]
        def mag(col,x,dy,dz,*size):
            a=math.radians(angle)
            box(col,x,y+dy*math.cos(a)-dz*math.sin(a),z+dy*math.sin(a)+dz*math.cos(a),
                *size,rx=angle,part='quickmag')
        mag('tape',0,0,0,w+.25,1.25,d+.27)
        mag('ice',-w/2-.14,0,0,.05,.14,d*.55)
        for side in (-1,1):
            mag('rubber',side*(w/2-.35),-.98,0,.57,1.27,1)
        mag('rubber',0,-1.6,0,w-.12,.4,1)

def panel(resource,write):
    width,height=1088,576
    image=bytearray()
    for y in range(height):
        image.append(0)
        for x in range(width):
            i,j=x//2,y//2
            c=(13,26,37)
            if 8<=i<358 and 40<=j<248:
                v=max(0,1-math.hypot((i-183)/200,(j-144)/130))
                g=8 if i%20==3 or j%20==4 else 0
                c=tuple(int(a+v*b+g) for a,b in zip((23,42,55),(18,26,30)))
            if 366<=i<536 and 40<=j<248: c=(24,43,56)
            if 373<=i<529 and j in (112,202): c=(63,90,105)
            if j in (32,255) or i in (0,543) or j in (0,287): c=(68,98,112)
            if (11<=i<15 and 10<=j<24) or (8<=i<45 and j==40): c=(97,244,204)
            image.extend(c)
    header=struct.pack('>IIBBBBB',width,height,8,2,0,0,0)
    resource('textures/item/workbench.png',b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',header)+
             chunk(b'IDAT',zlib.compress(image,9))+chunk(b'IEND',b''))
    key='kestrel:item/workbench'
    face=dict(uv=[0,0,16,16],texture='#board')
    write('models/workbench.json',dict(textures=dict(board=key,particle='#board'),
          elements=[{'from':[0,0,7.99],'to':[16,16,8.01],'shade':False,'light_emission':15,
                     'faces':dict(north=face,south=face)}]))
    write('items/workbench.json',dict(model=dict(type='minecraft:model',model='kestrel:workbench')))
