"""Kestrel workbench surface and optional parts, in the same coordinates as shapes.py."""
import math
import struct
import zlib
from hud_font import chunk

# Indices shared with Loadout.Part and Kit.setParts.
SLOTS = ('grip','laser','quickmag')

def accessories(spec,box):
    name=spec.name
    if 'grip' in spec.slots:
        def grip(*args,**kw): box(*args,part='grip',**kw)
        grip('steel',0,-1.84,-9.1,2.46,.73,3.4)
        grip('carbon',0,-2.45,-9.1,1.95,.67,2.25)
        grip('rubber',0,-4.15,-8.85,1.7,3.92,1.8,rx=-8)
        for j in range(6):
            grip('blue',0,-3.1-.44*j,-9.02+j*.062,1.78,.16,1.91,rx=-8)
        grip('teal',0,-5.7,-8.63,1.81,.23,1.94,rx=-8)
    if 'laser' in spec.slots:
        x,y,z=(-2.36 if name=='M249' else -1.88,.5,-8.77) if name!='G17' else (0,-2.39,-3.68)
        def laser(col,dx,dy,dz,*size,**kw):
            box(col,x+dx,y+dy,z+dz,*size,part='laser',**kw)
        laser('carbon',0,0,0,1.13,1.18,3.43)
        laser('steel',0,0,.86,1.31,1.3,.46)
        laser('blue',0,0,-1.31,1.21,1.25,.51)
        laser('ember',0,0,-1.76,.72,.73,.25,lit=15)
        laser('ember',-.6,0,-.33,.09,.21,.42,lit=15)
    if 'mag' in spec.slots:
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

# UI dimensions are in the same 544 x 288 space as Workbench.java.
INK='0b1923'
WHITE='ecf7fc'
MINT='67f3cd'
GOLD='ffbf70'
SLATE='a1baca'

class Surface:
    def __init__(self,w,h,color):
        self.w,self.h=w*2,h*2
        self.rows=[bytearray(bytes.fromhex(color)*self.w) for _ in range(self.h)]

    def rect(self,x,y,w,h,color,r=0):
        left,top,width,height=(round(v*2) for v in (x,y,w,h))
        radius=round(r*2)
        rgb=bytes.fromhex(color)
        for j in range(height):
            a=max(0,radius-.5-min(j,height-1-j))
            pad=round(radius-math.sqrt(radius*radius-a*a))
            self.rows[top+j][3*(left+pad):3*(left+width-pad)]=rgb*(width-2*pad)

    def stroke(self,x,y,u,v,color,thick=1):
        n=round(2*max(abs(x-u),abs(y-v)))
        for i in range(n+1):
            self.rect(x+(u-x)*i/n,y+(v-y)*i/n,thick,thick,color)

    def mouse(self,x,y,button,ink,fill):
        self.rect(x,y,13,20,ink,5)
        self.rect(x+1,y+1,11,18,fill,4)
        self.rect(x+1,y+8,11,1,ink)
        self.rect(x+6,y+1,1,7,ink)
        if button=='wheel':
            self.rect(x+5,y+2,3,6,MINT,1)
            for sign in [-1,1]:
                mid=y+10+sign*13
                self.stroke(x+3,mid-sign*3,x+6,mid,MINT)
                self.stroke(x+6,mid,x+9,mid-sign*3,MINT)
        else:
            self.rect(x+(1 if button=='left' else 7),y+1,5,7,ink,2)

    def badge(self,x,y,status,fg,bg):
        if status=='on':
            self.rect(x,y,14,14,fg,7)
            self.stroke(x+2.5,y+6,x+5.5,y+9,bg,1.5)
            self.stroke(x+5.5,y+9,x+10.5,y+4,bg,1.5)
        elif status=='off':
            self.rect(x,y,14,14,fg,7)
            self.rect(x+1.5,y+1.5,11,11,bg,6)
            self.rect(x+4,y+6,6,1.5,fg)
        else:
            self.rect(x+3,y,8,10,fg,4)
            self.rect(x+4.5,y+1.5,5,8,bg,3)
            self.rect(x+1,y+6,12,9,fg,2)
            self.rect(x+6,y+9,2,3,bg)

    def save(self,name,resource,write):
        flat_item(name,self.w,self.rows,resource,write)

def flat_item(name,width,rows,resource,write,alpha=False):
    assert all(len(row)==width*(4 if alpha else 3) for row in rows)
    header=struct.pack('>IIBBBBB',width,len(rows),8,6 if alpha else 2,0,0,0)
    raw=b''.join(b'\0'+row for row in rows)
    resource('textures/item/'+name+'.png',b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',header)+
             chunk(b'IDAT',zlib.compress(raw,9))+chunk(b'IEND',b''))
    face=dict(uv=[0,0,16,16],texture='#board')
    write('models/'+name+'.json',dict(textures=dict(board='kestrel:item/'+name,particle='#board'),
          elements=[{'from':[0,0,7.99],'to':[16,16,8.01],'shade':False,'light_emission':15,
                     'faces':dict(north=face,south=face)}]))
    write('items/'+name+'.json',dict(model=dict(type='minecraft:model',model='kestrel:'+name)))

def pointer(resource,write,hot):
    # A 14 x 18 arrow with its hotspot at (1,1). Keep both dimensions mip-aligned.
    scale=8
    rows=[bytearray(14*scale*4) for _ in range(18*scale)]
    def polygon(color,vertices):
        rgba=bytes.fromhex(color+'ff')
        for i,row in enumerate(rows):
            y=(i+.5)/scale
            edges=sorted(round((x+(y-v)*(u-x)/(w-v))*scale)
                         for (x,v),(u,w) in zip(vertices,vertices[1:]+vertices[:1])
                         if min(v,w)<=y<max(v,w))
            for left,right in zip(edges[::2],edges[1::2]):
                row[left*4:right*4]=rgba*(right-left)

    polygon('041019',[(.5,.5),(13.75,11),(8.5,11),(11,16),(6.75,17.875),(4.25,12.5),(.5,16)])
    polygon(MINT if hot else WHITE,[(1.5,2.5),(10.875,10),(6.875,10),(9.625,15.5),
                                    (7.25,16.5),(4.625,10.875),(1.5,13.75)])
    polygon(WHITE if hot else MINT,[(6.375,14.625),(8.75,13.75),(9.625,15.5),(7.25,16.5)])
    flat_item('bench_pointer_hot' if hot else 'bench_pointer',14*scale,rows,resource,write,alpha=True)

def inventory(resource,write):
    # Shared 544 x 288 coordinates with the in-game hit areas. Text, loot,
    # weapons and the fill level are drawn by the server over this surface.
    board=Surface(544,288,INK)
    panel='122633'
    red='ff8b87'
    board.rect(0,32,544,1,'355161')
    board.rect(0,247,544,1,'355161')
    board.rect(152,9,1,15,'375265')
    board.rect(452,5,86,22,'476676',4)
    board.rect(453,6,84,20,'162c3b',3)

    # Backpack silhouette with a grab handle, two straps and a front pocket.
    board.rect(15,5,8,6,MINT,2)
    board.rect(16.5,6.5,5,4,INK,1)
    board.rect(9,14,20,10,'369687',2)
    board.rect(11,8,16,18,MINT,4)
    board.rect(12.5,9.5,13,15,'12333a',3)
    board.rect(14,16,10,7,MINT,1)
    board.rect(15,18,8,1,'12333a')
    for x in (15,21): board.rect(x,10,2,4,MINT,1)

    # Recessed column wells. Sparse dots in the gutters suggest a measured
    # grid but keep the live labels and item silhouettes on plain backgrounds.
    for x in (176,353):
        for y in range(43,243,8):
            board.rect(x,y,1,1,'355161')
    for cx in (90,262,444):
        board.rect(cx-83,37,166,206,panel,4)
        board.rect(cx-79,43,2,12,MINT if cx==262 else SLATE,1)
        board.rect(cx-78,62,156,1,'304a59')
        if cx!=444:
            for i in range(6):
                board.rect(cx-79,66+29*i,158,26,'0e202d',3)
    board.rect(184,63,156,2,'3b5766')
    for cy in (120,207):
        board.rect(365,cy-24,158,48,'0b1d29',3)
        for y in (cy-8,cy+8):
            board.rect(370,y,148,.5,'2c4250')

    # A dedicated discard target in the footer, separate from equipment.
    board.rect(365,254,158,26,'b95c62',4)
    board.rect(366,255,156,24,'341f2a',3)
    board.rect(378,264,10,10,red,2)
    board.rect(379.5,264,7,8.5,'341f2a',1)
    board.rect(376.5,262,13,1.5,red,.5)
    board.rect(381,260,4,2,red,1)
    for x in (381,384): board.rect(x,266,1,5,red)
    board.save('bag_board',resource,write)
    # A uniform texture remains mip-safe when stretched to a thin meter.
    Surface(8,8,MINT).save('bag_meter',resource,write)

    # 158 x 26 item tiles. Stronger outlines for actionable states; no fixed
    # rarity accents here since the same tile can hold any item.
    for name,edge,fill,accent in [
            ('row',     '314c5b','182f3e',None),
            ('slot',    '496274','192f40',None),
            ('current', 'b6dcf5','1c3e55','b6dcf5'),
            ('hover',   MINT,    '174546',MINT),
            ('selected',GOLD,    '47362a',GOLD),
            ('target',  '439e86','123a38',MINT),
            ('denied',  'b95c62','3b252f',red)]:
        tile=Surface(158,26,panel)
        tile.rect(0,0,158,26,edge,3)
        b=1.5 if name in ('hover','selected') else 1
        tile.rect(b,b,158-2*b,26-2*b,fill,2)
        if accent:
            tile.rect(2,4,2,18,accent,1)
        if name in ('target','denied'):
            for y in (3,17): tile.rect(154,y,2,6,accent,1)
        tile.save('bag_'+name,resource,write)

def panel(resource,write):
    inventory(resource,write)
    for hot in (False,True): pointer(resource,write,hot)
    board=Surface(544,288,INK)
    for y in range(40,244):
        for x in range(8,358):
            v=max(0,1-math.hypot((x-183)/207,(y-144)/126))
            grid=6 if x%20==3 or y%20==4 else 0
            color=bytes(int(a+v*b+grid) for a,b in zip((20,39,52),(17,26,32)))
            for line in (2*y,2*y+1): board.rows[line][6*x:6*x+6]=color*2
    board.rect(366,40,170,204,'162b3a',4)
    board.rect(376,73,150,1,'355161')
    board.rect(0,32,544,1,'304959')
    board.rect(0,251,544,1,'304959')
    board.rect(12,9,3,15,MINT)
    board.rect(193,9,1,15,'405e70')
    board.rect(363,9,1,15,'405e70')
    # Footer is an input map. The raised key is paired with its immediate action.
    board.mouse(25,260,'wheel',WHITE,INK)
    board.rect(176,259,23,22,SLATE,4)
    board.rect(177,260,21,19,'233a4c',3)
    board.mouse(390,260,'right',WHITE,INK)
    board.rect(153,262,1,16,'355161')
    board.rect(364,262,1,16,'355161')
    board.save('workbench',resource,write)
    board.rect(20,253,22,34,INK)
    board.save('workbench_single',resource,write)
    for status,fg,bg in [('on',MINT,'113d3a'),('off',SLATE,'162735'),('locked',SLATE,'172431')]:
        for active in (False,True):
            tile=Surface(144,32,bg)
            tile.rect(0,0,144,32,WHITE if active else ('38826e' if status=='on' else '415d70'),3)
            edge=2 if active else 1
            tile.rect(edge,edge,144-edge*2,32-edge*2,bg,2)
            if active:
                tile.rect(2,2,3,28,WHITE)
                for i in range(5): tile.rect(5+i,11+i,1,10-i*2,WHITE)
            tile.badge(14,9,status,fg,bg)
            tile.save('bench_'+status+('_focus' if active else ''),resource,write)
        fill=GOLD if status=='on' else MINT if status=='off' else '334c5d'
        control=Surface(152,32,'162b3a')
        control.rect(0,0,152,32,fill,4)
        if status=='locked': control.badge(10,9,status,WHITE,fill)
        else: control.mouse(10,6,'left',INK,fill)
        control.save('bench_action_'+status,resource,write)
    for style in ('row','cursor','field'):
        row=Surface(152,24,'162b3a')
        row.rect(0,0,152,24,WHITE if style=='cursor' else '476676',3)
        row.rect(1,1,150,22,'224756' if style=='cursor' else '0d202d',2)
        if style=='cursor':
            row.rect(1,1,3,22,WHITE)
            for i in range(5): row.rect(4+i,7+i,1,10-i*2,WHITE)
        if style=='field':
            row.stroke(134,10,138,14,MINT,1.5)
            row.stroke(138,14,142,10,MINT,1.5)
        row.save('bench_'+style,resource,write)
