"""Original low-poly range props in Minecraft item units. Not scale drawings."""
from typing import NamedTuple
import math

class Style(NamedTuple):
    name:str
    tag:str
    muzzle:float
    tail:float
    sight:float
    scale:float
    external:float
    kick:float

WEAPONS=[
    Style('AKM','AR',18,16,3.5,.83,.66,1.05),
    Style('MP5','SMG',13,14,3.4,.9,.68,.65),
    Style('M870','SG',19,16,2.95,.81,.68,1.3),
    Style('AWP','SR',20,17,4.0,.77,.68,1.2),
    Style('M249','LMG',18,16,4.25,.78,.7,1.12),
    Style('G17','HG',5.4,6.4,2.25,.82,.58,1.45),
]

def hip_reticle(p,b):
    # Narrow luminous strokes over a dark keyline, projected by the item itself.
    def mark(x,y,w,h,angle=0,color='ice'):
        b('void',x,y,0,w+.026,h+.026,.008,rz=angle,part='hip_reticle')
        b(color,x,y,.012,w,h,.008,rz=angle,part='hip_reticle',lit=15)
    mark(0,0,.045,.045,color='glow')
    if p.tag=='SG':
        for angle in range(0,360,45):
            a=math.radians(angle)
            mark(.42*math.cos(a),.42*math.sin(a),.026,.19,angle)
    else:
        gap={'AR':.16,'SMG':.12,'SR':.24,'LMG':.20,'HG':.105}[p.tag]
        for s in (-1,1):
            mark(s*(gap+.06),0,.12,.025)
        if p.tag!='SR':
            mark(0,-gap-.06,.025,.12)
        if p.tag in ('AR','SMG','LMG'):
            mark(0,gap+.06,.025,.12)

def design(p,b,tube):
    hip_reticle(p,b)
    n=p.name
    def sides(col,x,y,z,w,h,d,**kw):
        for sign in (-1,1): b(col,x*sign,y,z,w,h,d,**kw)
    def ring(z,r,thick,depth,color='carbon',segs=12):
        for j in range(segs):
            a=j*2*math.pi/segs
            b(color,r*math.cos(a),p.sight+r*math.sin(a),z,thick,
              2*(r+thick/2)*math.tan(math.pi/segs),depth,rz=360*j/segs)
    def wood(y,z,w,h,d,part='frame',rx=0):
        b('walnut',0,y,z,w,h,d,rx=rx,part=part)
        for i in range(4):
            sides('honey' if i%2 else 'grain',w/2,y-h*.32+i*h*.17,z,
                  .05,.09+.04*(i%3),d*(.69+.08*(i%3)),rx=rx+(-1)**i,part=part)
    def vent(x,y,z,count,space):
        for i in range(count):
            sides('void',x,y,z+i*space,.10,.54,space*.62)
            sides('blue',x+.01,y-.28,z+i*space,.055,.07,space*.64)
    def pad(color,w,h):
        b(color,0,-1.28,p.tail-1.25,w,h,1.6,part='stock')
        b('rubber',0,-1.34,p.tail-.30,w+.12,h+.25,.60,part='stock')
        for i in range(5):
            b('steel',0,-1.34+(i-2)*h*.17,p.tail,.8*w,.12,.09,part='stock')
    def mag(z,rows,tint='steel',curve=.03):
        for i in range(rows):
            y=-1.78-i*.72
            depth=z-curve*i*i
            b(tint,0,y,depth,2.04,.91,2.75,rx=i*curve*100,part='mag')
            for offset in (-.76,0,.76):
                sides('carbon',1.03,y,depth+offset,.11,.81,.19,rx=i*curve*100,part='mag')
        b('rubber',0,y-.52,depth-.14,2.3,.53,3.07,rx=i*curve*100,part='mag')
    def blade(z):
        b('carbon',0,p.sight-.62,z,.27,1.1,.37)
        b('ice',0,p.sight-.14,z,.17,.20,.38,lit=10)
    def rail(y,z,num):
        for j in range(num):
            b('blue',0,y,z+j*.65,2.46,.24,.40)
            b('steel',0,y+.14,z+j*.65,2.14,.09,.36)

    # The sight line and grip pivot are shared with the animation system.
    b('glow',0,p.sight,2.55,.079,.079,.05,part='dot',lit=15)
    for s in (-1,1): b('ice',s*.30,p.sight,2.55,.20,.038,.04,part='dot',lit=15)
    grip='grain' if n=='AKM' else 'rubber'
    b(grip,0,-4.0,4.13,2.24,5.96,2.82,rx=-14)
    for j in range(6):
        sides('carbon',1.13,-2.65-j*.63,3.84+j*.16,.09,.24,2.40,rx=-12)
    b('steel',0,-3.52,1.56,.56,.26,3.5)
    b('carbon',0,-2.59,.04,.61,1.96,.38,rx=-19)
    b('light',0,-2.62,2.04,.28,1.38,.36,rx=18)
    if n!='G17':
        tube('steel',-(p.muzzle+6)*.5,p.muzzle-6,.65)
        tube('carbon',-p.muzzle+1,1.98,.87)
        tube('void',-p.muzzle,.06,.48)
        for i in range(3): tube('blue',-p.muzzle+.34+i*.5,.14,.90)
    if n=='AKM':
        b('steel',0,-.18,.43,2.85,2.91,11.7)
        tube('carbon',.55,11.4,1.46,.52)
        tube('blue',.48,10.95,1.16,.87)
        wood(-.60,-8.15,3.04,2.02,5.76)
        wood(1.13,-8.56,2.26,1.13,5.1)
        vent(1.16,1.2,-10.1,4,1.04)
        tube('carbon',-12.3,3.7,.51,1.32)
        b('steel',0,1.04,-14.1,1.25,1.97,1.02,rx=24)
        b('steel',0,1.65,-15.94,1.12,2.54,.72)
        ring(-15.95,.74,.14,.48)
        blade(-15.95)
        b('carbon',0,2.32,-3.99,1.42,.62,3.02)
        sides('steel',.52,2.97,-2.52,.54,.72,.43)
        b('light',1.47,.92,1.23,.40,.65,4.8,part='bolt')
        b('steel',2.01,.95,1.88,1.19,.45,.51,part='bolt')
        b('carbon',1.5,-.36,.04,.15,.47,6.34,rx=9)
        mag(-2.4,11,'blue',.038)
        wood(-.38,10.36,2.70,3.36,8.54,'stock',9)
        wood(-1.24,13.53,2.78,4.65,2.79,'stock')
        pad('grain',2.74,5.3)
    elif n=='MP5':
        tube('blue',-.2,12.76,1.46,.5)
        b('carbon',0,-.62,.55,2.75,2.35,10.6)
        sides('steel',1.39,.19,.2,.33,.61,10.94)
        b('rubber',0,-.34,-8.25,2.93,2.99,5.7)
        for i in range(8):
            sides('carbon',1.47,-.43,-10.68+.66*i,.13,2.43,.32,rx=14)
        tube('steel',-8.28,6.3,.51,1.52)
        b('carbon',-1.39,1.33,-8.6,1.94,.57,.62,part='bolt')
        b('light',1.55,.39,-.3,.24,.89,3.1,part='bolt')
        ring(-11.3,1.10,.21,.57,'steel')
        b('steel',0,1.5,-11.29,1.3,2.04,.8)
        blade(-11.3)
        b('carbon',0,2.21,3.02,2.24,.72,2.42)
        ring(3.1,.88,.29,.75,'carbon')
        mag(-2.57,10,'steel',.016)
        sides('blue',1.18,.21,9.98,.46,.52,8.86,part='stock')
        pad('carbon',2.23,5.36)
    elif n=='M870':
        b('blue',0,.02,.45,2.93,3.16,11.82)
        tube('steel',.4,11.86,1.35,.48)
        tube('blue',-12.11,13.20,.87,.18)
        tube('carbon',-11.2,11.62,.79,-1.52)
        tube('light',-16.99,.47,.83,-1.52)
        b('steel',0,-.51,-15.8,1.51,2,.7)
        wood(-1.10,-9.11,3.27,2.31,6.8,'bolt')
        for j in range(10):
            sides('grain',1.65,-1.10,-12.07+j*.65,.09,2.05,.23,part='bolt')
        b('void',1.49,.31,.08,.14,1.44,4.5)
        b('alloy',1.55,.31,.45,.13,1.14,3.22,part='bolt')
        tube('ember',-1.61,2.04,.54,-1.53,part='mag')
        tube('brass',-.61,.42,.57,-1.53,part='mag')
        wood(-.78,10.25,2.91,3.93,9.38,'stock',11)
        pad('walnut',2.94,5.1)
        # Saddle with contrasting shell tips.
        for j in range(5):
            z=-3.13+j*1.32
            b('ember',-1.79,.07,z,.68,2.54,.92)
            b('brass',-1.8,1.31,z,.76,.55,1.02)
        b('carbon',-1.97,-.17,-.48,.73,1.05,7.3)
        b('steel',0,1.83,-17.04,.56,1.47,.65)
        b('orange',0,2.68,-17.04,.28,.32,.48,lit=8)
        sides('carbon',.67,2.05,2.33,.42,.96,.83)
    elif n=='AWP':
        b('olive',0,-.74,-3.44,3.12,2.65,15.98)
        b('moss',0,-1.96,-3.33,2.96,.47,15.82)
        tube('carbon',-1.83,15.88,1.08,.83)
        tube('blue',-14.89,8.57,.78)
        tube('carbon',-18.85,2.22,1.01)
        for i in range(3): sides('void',1.04,.21,-19.65+.65*i,.11,.64,.32)
        vent(1.56,-.63,-10.3,5,1.04)
        b('olive',0,.21,9.16,3.02,2.37,11.34,part='stock')
        b('olive',0,-2.36,10.56,2.62,4.69,6.76,rx=9,part='stock')
        b('carbon',0,1.54,11.52,2.84,.76,6.25,part='stock')
        pad('moss',3,5.73)
        mag(-1.93,5,'steel',0)
        b('light',1.23,.93,1.42,.56,1.11,5.54,part='bolt')
        b('steel',2.13,.42,3.87,2.32,.32,.42,rz=-31,part='bolt')
        b('void',3.1,-.22,3.87,1.16,1.12,1.21,part='bolt')
        for z in (-4.41,2.45):
            b('steel',0,2.03,z,1.50,1.49,1.27)
        ring(-1.95,1.64,.28,10.4)
        for z in (-7.3,-6.75,-5.99,2.7,3.24,3.83,4.35):
            ring(z,1.85,.52,.55,'steel' if z in (-6.75,3.83) else 'carbon')
        b('steel',0,6.06,-1.84,1.83,1.27,1.95)
        b('steel',2.08,4,-1.84,1.21,1.74,1.74)
        for i in range(6): b('light',-.71+i*.28,6.33,-.84,.09,.27,.04)
        for s in (-1,1):
            b('void',s*.94,4,2.91,1.12,.028,.04,part='dot')
            b('void',0,4+s*.94,2.91,.028,1.12,.04,part='dot')
    elif n=='M249':
        b('steel',0,0,0,4.2,3.84,13.5)
        b('olive',0,1.92,-.12,4.06,.76,12.36)
        rail(2.47,-5.83,18)
        b('moss',0,-.51,-9.21,3.95,3.31,5.4)
        vent(2,0,-11.11,5,.96)
        b('steel',0,1.53,-9.21,3.21,.94,5.61)
        tube('steel',-13.85,3.98,.73,-1.4)
        b('carbon',1.41,2.88,-7.58,.55,2.92,.62)
        b('rubber',1.42,4.26,-9.48,.89,.84,4.53)
        b('moss',0,-4.46,-2.63,5.4,5.44,6.57,part='mag')
        b('olive',0,-6.78,-2.63,5.53,.57,6.84,part='mag')
        sides('olive',2.72,-4.42,-2.6,.15,3.59,5.36,part='mag')
        for j in range(8):
            a=j*.26
            x=-2.27-1.31*math.sin(a)
            y=1.37-1.75*(1-math.cos(a))
            b('brass',x,y,-3.17,.47,.44,2.64,part='mag')
            b('bronze',x,y,-4.76,.29,.31,.61,part='mag')
            b('void',x,y,-2.74,.53,.53,.38,part='mag')
        b('void',2.12,.35,1.12,.19,.69,7.95)
        b('light',2.39,.41,1.76,.85,.5,.95,part='bolt')
        b('olive',0,-.59,10.92,3.42,3.22,8.6,rx=8,part='stock')
        pad('moss',3.05,5.8)
        ring(1.71,1.42,.31,1.51,'carbon')
        sides('sage',1.48,3.37,1.71,.42,1.58,1.32)
        b('steel',0,3.02,1.71,3.41,.73,2.86)
    else:
        b('carbon',0,-1.24,.49,2.66,1.24,11.5)
        b('steel',0,.29,.46,2.79,2.09,11.67,part='bolt')
        b('blue',0,1.24,.46,2.25,.31,11.55,part='bolt')
        sides('light',1.28,1.16,.44,.31,.23,11.58,rz=45,part='bolt')
        tube('void',-5.38,.33,.68,.23)
        tube('carbon',-5.34,.36,.34,-.96)
        b('void',.35,1.42,.1,1.84,.12,2.74,part='bolt')
        b('light',.35,1.49,.1,1.56,.09,2.44,part='bolt')
        for i in range(6): sides('void',1.42,.28,3.38+i*.47,.09,1.61,.22,rx=-15,part='bolt')
        for i in range(4): b('steel',0,-1.9,-4.41+i*.75,2.25,.21,.41)
        b('carbon',0,-7.32,4.94,2.66,.69,3.28,rx=-14,part='mag')
        b('blue',0,-5.6,4.4,1.94,3.27,2.52,rx=-14,part='mag')
        sides('carbon',.81,1.82,5.48,.66,.94,.88,part='bolt')
        sides('ice',.81,1.94,5.94,.25,.22,.05,part='bolt',lit=9)
        b('carbon',0,1.84,-4.53,.44,.91,.56)
        b('amber',0,2.06,-4.23,.25,.26,.07,lit=10)
    if n in ('M249','AWP'):
        sides('carbon',1.72,-2.34,-10.2,.56,.68,7.88,rx=-7)
        sides('steel',1.72,-2.66,-13.82,.79,.85,1.04)
    for y,z in [(-.82,.5),(-.93,2.36),(-1.07,4.41)]:
        x=2.16 if n=='M249' else 1.49 if n!='G17' else 1.35
        sides('light',x,y,z,.14,.32,.32,rz=45)
        sides('void',x+.08,y,z,.06,.17,.17)
