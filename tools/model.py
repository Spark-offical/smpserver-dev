"""Kestrel K-9. Compile the authored cuboids, surface swatches and poses to vanilla item models.
Run with Python 3.11+ (standard library). Local axes are +Y up, -Z muzzle, optic at Y=4.55.
"""
from pathlib import Path
import math, struct, random, json, zlib

ROOT = Path(__file__).resolve().parents[1] / 'pack' / 'assets' / 'kestrel'
def write(path, data):
    file=ROOT / path
    file.parent.mkdir(exist_ok=True,parents=True)
    file.write_text(json.dumps(data,separators=(',',':')),encoding='utf8')

# A material swatch includes an exposed lip, subtle milling and long-use scratches.
colors = dict(
    void='10151a', carbon='20282c', steel='39444b', blue='536570', light='85979b', edge='a9bebf',
    alloy='cad0c3', ceramic='eeeade', sage='90a697', amber='ff8635', brass='ebad50', bronze='9a6436',
    teal='17b7ad', ice='66ffe1', tape='385c5b', fabric='252f35', palm='303e42', rubber='131b22',
    nylon='46615f', glow='ffe69e', white='fff7d0', orange='ff581a', ember='ff3020', stamp='283339')
tiles=list(colors)
def atlas():
    rng=random.Random(919)
    lines=[]
    for y in range(256):
        line=bytearray([0])
        for x in range(256):
            i=(y//32)*8+x//32
            name=tiles[i] if i<len(tiles) else 'void'
            a,b=x%32,y%32
            d=min(a,b,31-a,31-b)
            v=rng.randint(-4,4) + (15-b)*.3
            if name in ('fabric','nylon','tape','palm','rubber'):
                v+=6 if (a+2*b)%4==0 else -2
            elif name not in ('ice','glow','white','ember'):
                v+=3*math.sin(b*4)
                if d<=2: v+=(14 if b<=2 or a<=2 else -9)
                if rng.random()<.016: v+=rng.randint(8,24)
            line.extend(max(0,min(255,int(c+v))) for c in bytes.fromhex(colors[name]))
        lines.append(line)
    def block(tag,data):
        return struct.pack('!I',len(data))+tag+data+struct.pack('!I',zlib.crc32(tag+data))
    data=b'\x89PNG\r\n\x1a\n'+block(b'IHDR',struct.pack('!IIBBBBB',256,256,8,2,0,0,0))+block(b'IDAT',zlib.compress(b''.join(lines),9))+block(b'IEND',b'')
    folder=ROOT/'textures/item'
    folder.mkdir(exist_ok=True,parents=True)
    (folder/'metal.png').write_bytes(data)

def vec(values): return [round(v,4) for v in values]
def uv(name):
    i=tiles.index(name)
    u,v=i%8*2,i//8*2
    return [u+.09,v+.09,u+1.91,v+1.91]

parts={}
def box(col,x,y,z,w,h,d,rx=0,ry=0,rz=0,*,lit=0,part='frame'):
    origin=(8+x,8+y,8+z)
    lo,hi=[vec(o+k*r/2 for o,r in zip(origin,(w,h,d))) for k in (-1,1)]
    assert min(lo)>=-16 and max(hi)<=32 and min(w,h,d)>0,(col,lo,hi)
    faces={s:{'uv':uv(col),'texture':'#plate'} for s in ['north','south','up','down','west','east']}
    obj={'from':lo,'to':hi,'faces':faces}
    if lit: obj.update(light_emission=lit,shade=False)
    if rx or ry or rz: obj['rotation']={'origin':vec(origin),'x':rx,'y':ry,'z':rz}
    parts.setdefault(part,[]).append(obj)

def tube(col,z,length,r,y=.18,part='frame',lit=0):
    # Two square sections yield an octagonal shroud with broken highlights.
    for roll in (0,45):
        box(col,0,y,z,r*1.84,r*1.84,length,rz=roll,part=part,lit=lit)

def design():
    # Upper receiver, sand ceramic exoskeleton, exposed dark core and rear hinge.
    box('carbon',0,.08,0,3.25,3.32,12.4)
    box('steel',0,1.5,-.15,3.05,.86,12.2)
    box('void',0,1.99,-.48,2.68,.25,13.8)
    box('carbon',0,-1.62,.8,2.85,.8,9)
    box('rubber',0,.06,6.3,3.12,3.1,.68)
    box('blue',0,.04,6.75,2.82,2.82,.3)
    box('carbon',0,0,6.99,2.64,2.65,.28)
    # Back plate with flush bolt heads, safety indicator and a chamfered latch.
    box('steel',0,.10,7.14,2.27,2.24,.15)
    box('rubber',0,.15,7.23,1.93,1.38,.10)
    for i in range(4): box('blue',0,-.33+.30*i,7.30,1.55,.11,.08)
    for s in (-1,1):
        for y in (-.82,1.05):
            box('light',s*.89,y,7.23,.18,.18,.1,rz=45)
    box('ice',0,-.9,7.25,1.01,.085,.07,lit=15)
    for s in (-1,1):
        box('alloy',s*1.53,.53,-.17,.48,2.18,10.64)
        box('ceramic',s*1.45,1.64,-.18,.43,.29,10.7,rz=s*33)
        box('light',s*1.63,-.56,-.17,.29,.22,10.6,rz=-s*30)
        box('teal',s*1.58,.53,5.38,.46,2.3,.56)
        box('amber',s*1.58,.53,5.85,.39,2.3,.15)
        box('carbon',s*1.78,.53,-2.95,.07,1.45,4.64)
        box('void',s*1.825,.58,-3,.065,.84,4.35)
        box('steel',s*1.875,.52,-3.2,.10,.62,3.84,part='bolt')
        box('light',s*1.93,.77,-3.35,.035,.10,3.28,part='bolt')
        box('amber',s*1.96,.5,-1.72,.075,.61,.27,part='bolt')
        box('carbon',s*1.92,.34,-1.20,.33,.47,.53,part='bolt')
        for k in range(3):
            box('void',s*1.81,.51,3.40+.42*k,.09,1.29,.19,rx=-25)
        for z in (-5.18,-.16,4.9):
            for y in (-.24,1.32):
                box('steel',s*1.793,y,z,.10,.26,.26,rx=45)
                box('void',s*1.855,y,z,.05,.09,.13,rx=-25)
        # Engraved K-9 logotype, with the numeral cut out of a dark plate.
        box('stamp',s*1.791,.51,1.51,.065,1.29,2.48)
        for row,bits in enumerate(['10010001110','10100001010','11001101110','10100000010','10010001110']):
            for j,bit in enumerate(bits):
                if bit=='1':
                    box('ceramic' if j<4 else 'amber',s*1.842,.92-row*.20,1.51-s*(j-5)*.185,.04,.198,.18)
        box('carbon',s*1.48,-1.36,3.9,.29,.78,2.65)
        box('light',s*1.67,-1.3,3.93,.15,.24,1.22,rx=14)
        box('orange',s*1.67,-1.12,2.98,.1,.19,.18)
        for j in range(4): box('steel',s*1.67,-1.1,-1.6+j*.42,.14,.58,.24,rx=-20)
    # Recessed rail, serrations and a hollow illuminated reflex sight.
    for k in range(19):
        z=-8.65+k*.82
        box('steel',0,2.22,z,2.43,.32,.49)
        box('blue',0,2.40,z,2.04,.07,.45)
    box('void',0,2.53,1.17,2.80,.51,4.68)
    box('steel',0,2.93,1.15,2.62,.48,3.63)
    box('rubber',0,3.12,1.05,2.59,.20,3.06)
    for s in (-1,1):
        box('carbon',s*1.31,4.28,1.3,.27,2.68,.97)
        box('blue',s*1.29,4.27,1.81,.25,2.42,.07)
        box('steel',s*1.1,5.60,1.3,.29,.80,.97,rz=s*43)
        box('teal',s*1.32,3.72,1.84,.13,.32,.07,lit=12)
        box('steel',s*1.55,3.43,1.40,.43,.65,.64,rx=45)
    box('steel',0,5.86,1.3,1.86,.27,.97)
    box('light',0,5.99,1.3,1.72,.07,.83)
    box('carbon',0,3.25,2.18,1.62,.39,1.74)
    box('ice',0,3.29,3.067,.58,.06,.04,lit=15)
    box('glow',0,4.55,1.51,.066,.066,.045,part='dot',lit=15)
    for s in (-1,1): box('ice',s*.31,4.55,1.51,.20,.035,.05,part='dot',lit=15)
    # Front jacket, ported brake, slanted hand stop, witness mark.
    box('carbon',0,.21,-8.01,3.0,3.37,4.20)
    box('steel',0,1.76,-8.08,2.48,.46,3.78)
    for s in (-1,1):
        box('blue',s*1.54,.33,-8,.21,2.45,4.24)
        for k in range(4):
            box('void',s*1.665,.78,-9.57+k*.89,.09,1.09,.53,rx=-24)
            box('light',s*1.67,-.39,-9.57+k*.89,.09,.13,.50)
    box('amber',0,.24,-10.13,2.99,2.98,.32)
    tube('void',-11.64,2.96,.89)
    tube('steel',-12.46,1.77,1.08)
    for z in (-11.90,-12.44,-12.98): tube('carbon',z,.19,1.13)
    tube('void',-13.37,.14,.77)
    box('carbon',0,-2.09,-9.43,1.64,2.57,1.04,rx=-10)
    # Magwell, tapered magazine, inspection slots and floor plate.
    box('steel',0,-2.04,-3.62,3.16,1.28,3.43)
    box('rubber',0,-2.72,-3.62,3.38,.44,3.7)
    box('carbon',0,-5.59,-4.18,2.41,6.12,2.92,rx=10,part='mag')
    for s in (-1,1):
        for j in range(3):
            box('steel',s*1.21,-5.59,-4.88+.67*j,.15,5.19,.32,rx=10,part='mag')
        for k in range(5):
            box('brass',s*1.317,-3.56-.63*k,-2.84-.11*k,.08,.30,.19,rx=10,part='mag')
    box('teal',0,-7.71,-4.56,2.71,.67,3.12,rx=10,part='mag')
    box('rubber',0,-8.49,-4.70,2.77,.75,3.25,rx=10,part='mag')
    box('steel',0,-8.88,-4.78,2.62,.23,3.13,rx=10,part='mag')
    # Guard, curved grip, folding stock.
    box('void',0,-2.97,1.6,.47,1.71,.43,rx=16)
    box('steel',0,-4.11,.9,.65,.30,4.16)
    box('steel',0,-3,-1.36,.65,2.46,.32,rx=-15)
    box('rubber',0,-4.56,4.2,2.23,5.47,2.83,rx=-17)
    for j in range(7): box('carbon',0,-3-j*.58,3.76+j*.176,2.34,.21,2.97,rx=-17)
    box('steel',0,-7.24,5,2.42,.41,3.18,rx=-17)
    for s in (-1,1):
        box('blue',s*.84,.69,10.44,.51,.78,6.94,part='stock')
        box('carbon',s*.84,-.59,10.44,.58,.55,6.94,part='stock')
    box('fabric',0,1.17,10.1,2.51,.65,5.34,part='stock')
    box('carbon',0,-.5,13.61,2.39,3.51,2.18,part='stock')
    box('steel',0,-2.56,13.92,2.05,3.68,1.75,rx=-12,part='stock')
    box('rubber',0,-1.85,14.97,2.57,6.11,.82,part='stock')
    box('teal',0,-3.88,14.14,2.1,.47,1.56,part='stock')
    # Left glove and gauntlet. Independent parent pivots allow it to follow a mag.
    box('palm',-1.31,-1.60,-7.36,2.34,2.58,3.44,rz=-22,part='hand')
    box('rubber',-.18,-2.47,-7.34,3.49,1.07,3.85,part='hand')
    for i in range(4):
        z=-8.71+i*.86
        box('palm',1.33,-1.54,z,1.15,2.15,.78,rz=-16,part='hand')
        box('fabric',1.73,-1.44,z,.64,1.16,.66,rz=-14,part='hand')
        box('steel',-2.35,-1.12,z,.54,.95,.62,rz=20,part='hand')
    box('fabric',-1.97,.01,-6.79,1.17,1.14,2.79,rx=-19,part='hand')
    box('nylon',-2.56,-2.28,-6.61,1.08,1.46,2.73,rz=-30,part='hand')
    box('rubber',-3.27,-3.25,-5.74,3.33,2.37,3.57,rx=-28,rz=-41,part='hand')
    box('teal',-3.65,-3.63,-5.41,3.45,.36,3.77,rx=-28,rz=-41,part='hand')
    for name in ('sleeve','arm'):
        box('fabric',0,-9.1,0,3.85,17.6,4.00,part=name)
        box('nylon',0,-2.0,0,3.99,1.34,4.09,part=name)
        box('rubber',0,-.71,0,3.99,.91,4.08,part=name)
        box('tape',0,-2.98,0,3.96,.27,4.11,part=name)
        box('carbon',0,-6.14,0,4.08,3.77,4.12,part=name)
        box('nylon',0,-5.86,2.08,3.34,2.26,.18,part=name)
    box('palm',1.1,-4.28,4.21,2.25,2.71,3.81,rx=-19,part='right')
    box('nylon',1.66,-3.20,4.07,1.34,1.5,2.48,rx=-19,part='right')
    box('rubber',1.78,-5.23,5.34,3.76,2.12,3.94,rx=-32,rz=34,part='right')
    for j in range(3): box('palm',-.21,-4.27-j*.78,3.21+.21*j,2.81,.72,1.82,rx=-16,part='right')
    box('rubber',1.31,-2.78,2,.96,.81,3.83,rx=2,part='right')
    for z,w,h,c in [(-13.69,1.62,.72,'orange'),(-14.49,1.09,1.21,'glow'),(-15.88,.46,1.72,'white')]:
        box(c,0,.18,z,w,w,h,rz=45,part='flash',lit=15)
    for r in (0,63,122):
        box('glow',0,.18,-14.04,.18,4.65,.23,rz=r,part='flash',lit=15)
    box('brass',0,0,0,.34,.34,1.07,part='case')
    box('bronze',0,0,.46,.39,.39,.16,part='case')
    box('void',0,0,-.547,.25,.25,.025,part='case')

def matrix(rot):
    x,y,z=map(math.radians,rot)
    a,b,c=map(math.cos,(x,y,z))
    d,e,f=map(math.sin,(x,y,z))
    return ((b*c,-b*f,e),(a*f+d*e*c,a*c-d*e*f,-d*b),(d*f-a*e*c,d*c+a*e*f,a*b))

def transform(offset, rot, scale, local=(0,0,0)):
    translation=vec(v + scale*sum(i*j for i,j in zip(row,local)) for v,row in zip(offset,matrix(rot)))
    return dict(rotation=vec(rot),translation=translation,scale=[scale]*3)

def model(name):
    return {'type':'minecraft:model','model':'kestrel:item/'+name}

def composite(models): return dict(type='minecraft:composite',models=models)

def ease(t):
    t=min(1,max(0,t))
    return t*t*(3-2*t)

# Hip / ADS pairs. Backstroke, delayed muzzle rise, return, small rebound, settle.
# Fields: pitch, yaw, roll, X, Y, Z, slide travel, support-hand lag.
SHOT={
    4:   (3.8,-.6,-1.8, .06,.48,1.52,1.42,.28),
    6:   (7.4,-1.1,-3.1,.17,.68,1.13, .84,.23),
    100: (5.1,-.7,-2.4, .12,.38, .49, .12,.10),
    102: (2.0,-.2,-1.0, .05,.10, .09,   0,.02),
    104: (-.65,.2, .48,-.03,-.05,-.14,  0,-.06),
    106: (-.32,.1, .22,-.02,-.02,-.04,  0,-.02),
    108: (.16,  0,-.10,   0,.01, .03,   0,0)
}

def pose(frame):
    # Space is relative to the vanilla hand pivot at (+.56, -.52, -.72).
    rotation=(8,13,-5)
    offset=(-4.61,3.26,-1.65)
    scale=.86
    local={}
    include=['frame','bolt','mag','hand','sleeve','right','arm']
    step=frame-frame%2
    if frame==1 or (step in SHOT and frame%2) or 96<=frame<=99:
        f=ease((frame-95)/5) if frame>=96 else 1
        rotation=tuple((1-f)*r for r in rotation)
        offset=tuple(a*(1-f)+b*f for a,b in zip(offset,(-8.96,8.32-4.55*scale,-3.30)))
        include.append('dot')
    if step in SHOT:
        pitch,yaw,roll,x,y,z,bolt,lag=SHOT[step]
        weight=.36 if frame%2 else 1
        rotation=tuple(a+b*weight for a,b in zip(rotation,(pitch,yaw,roll)))
        offset=tuple(a+b*weight for a,b in zip(offset,(x,y,z)))
        local['bolt']=(0,0,bolt)
        local['hand']=(0,-lag*weight,-lag*weight)
        # Keep the optic clear. The observer's flash is a separate model.
        if frame==4: include.append('flash')
    if frame==2:
        rotation=(-13,32,14)
        offset=(-4.6,1.32,-1.4)
    if frame==3: local['bolt']=(0,0,1.05)
    if 10<=frame<46:
        t=frame-10
        tilt=ease(t/6)-ease((t-28)/7)
        yank=ease((t-5)/6)-ease((t-15)/6)
        reach=ease(t/5)-ease((t-22)/9)
        rack=ease((t-23)/5)-ease((t-28)/2)
        slap=math.exp(-((t-21)/1.4)**2)
        rotation=(8+7*tilt+4*slap,13+26*tilt,-5-38*tilt-6*rack)
        offset=(-4.61-.85*tilt,3.26+2.7*tilt+.44*slap,-1.65-2.32*tilt+.55*rack)
        local['mag']=(-.53*yank,-11*yank,-1.9*yank)
        local['hand']=(-.53*yank,-11*yank-3*reach+4*rack,3.27*reach-1.9*yank+1.3*rack)
        local['bolt']=(0,0,1.32*rack)
    if 50<=frame<96:
        t=frame-50
        tilt=ease(t/10)-ease((t-34)/11)
        twist=ease((t-12)/10)-ease((t-25)/10)
        rotation=(8-2*tilt,13+54*tilt,-5+22*tilt-48*twist)
        offset=(-4.61-4.35*tilt,3.26+3.84*tilt,-1.65-4.37*tilt)
        scale=round(.86-.21*tilt,3)
        include.append('stock')
    local['sleeve']=tuple(a+b for a,b in zip((-3.48,-3.46,-5.55),local.get('hand',(0,0,0))))
    local['arm']=(2,-5.57,5.51)
    group=[]
    for piece in include:
        label='anim/%02d_%s'%(frame,piece)
        tr=transform(offset,rotation,scale,local.get(piece,(0,0,0)))
        if piece=='sleeve': tr['rotation']=[-34,0,-32]
        if piece=='arm': tr['rotation']=[-27,0,27]
        data={'parent':'kestrel:item/'+piece,'display':{'firstperson_righthand':tr,'firstperson_lefthand':tr}}
        write('models/item/'+label+'.json',data)
        group.append(model(label))
    return composite(group)

def generate():
    atlas()
    design()
    normal={
        'gui':transform((0,-.1,0),(12,70,-13),.54),
        'ground':transform((0,2,0),(0,90,90),.47),
        'thirdperson_righthand':transform((0,0,0),(56,0,0),.68,(0,4.3,-4.2)),
        'thirdperson_lefthand':transform((0,0,0),(56,0,0),.68,(0,4.3,-4.2)),
        'fixed':transform((0,0,0),(0,90,0),.65)
    }
    for name,boxes in parts.items():
        obj=dict(textures={'plate':'kestrel:item/metal','particle':'#plate'},elements=boxes)
        if name!='case': obj['display']=normal
        write('models/item/'+name+'.json',obj)
    frames=[*range(8),*range(10,46),*range(50,110)]
    poses={f:pose(f) for f in frames}
    # The client can read key.use even between server ticks. Select both recoil
    # stages locally as well so letting go mid-shot immediately lowers the sight.
    def local_view(i):
        if i-i%2 in SHOT: hip,ads=i-i%2,i-i%2+1
        elif i>=8: return poses[i]
        else: hip,ads={2:(2,1),3:(3,1)}.get(i,(0,1))
        return {'type':'minecraft:condition','property':'minecraft:keybind_down','keybind':'key.use',
                'on_true':poses[ads],'on_false':poses[hip]}
    motion={'type':'minecraft:range_dispatch','property':'minecraft:custom_model_data',
        'fallback':local_view(0),'entries':[dict(threshold=i,model=local_view(i)) for i in frames]}
    selector={'type':'minecraft:select','property':'minecraft:display_context',
        'cases':[{'when':['firstperson_righthand','firstperson_lefthand'],'model':motion}],
        'fallback':composite([model(n) for n in ['frame','bolt','mag','stock']])}
    write('items/k9.json',{'hand_animation_on_swap':False,'model':selector})
    # Observer-only two-hand hold. Rotate around the grip, not the receiver.
    def held(step):
        pitch,yaw,roll,x,y,z,bolt,_=SHOT.get(step,(0,)*8)
        group=[]
        for piece in ['frame','bolt','mag','stock']+(['flash'] if step==4 else []):
            tr=transform((x*.45,y*.35,z*.40),(5.8+pitch*.58,-17+yaw*.5,roll*.5),
                         .69,(0,4.3,-4.2+(bolt if piece=='bolt' else 0)))
            label='held/%02d_%s'%(step,piece)
            write('models/item/'+label+'.json',{'parent':'kestrel:item/'+piece,
                'display':{'thirdperson_righthand':tr,'thirdperson_lefthand':tr}})
            group.append(model(label))
        return composite(group)
    idle=held(0)
    entries=[dict(threshold=n,model=held(n) if n in SHOT else idle) for n in sorted([0,8,*SHOT])]
    write('items/k9_held.json',{'hand_animation_on_swap':False,'model':{
        'type':'minecraft:range_dispatch','property':'minecraft:custom_model_data',
        'fallback':idle,'entries':entries}})
    write('items/brass.json',{'model':model('case')})
    print(sum(map(len,parts.values())),'cuboids;',len(frames),'poses')
if __name__=='__main__': generate()
