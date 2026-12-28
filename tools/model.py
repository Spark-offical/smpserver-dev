"""Build the range weapons and UI from authored game geometry. Axes: +Y up, -Z muzzle."""
from pathlib import Path
import math, struct, random, json, zlib, zipfile
import workbench

ROOT = Path(__file__).resolve().parents[1] / 'pack' / 'assets' / 'kestrel'
OUTPUT=ROOT.parents[2]/'build/generated/arsenal.zip'
files={}
active=''
def resource(path,raw):
    files['assets/kestrel/'+path]=raw

def hide_vanilla_crosshair():
    # Original transparent sprites at the client atlas dimensions. Leave the
    # optional hotbar attack meter and all other HUD elements untouched.
    from hud_font import chunk
    for name,w,h in [('crosshair',15,15),('crosshair_attack_indicator_full',16,16),
                     ('crosshair_attack_indicator_background',16,4),('crosshair_attack_indicator_progress',16,4)]:
        header=struct.pack('>IIBBBBB',w,h,8,6,0,0,0)
        transparent=zlib.compress(bytes(h*(1+4*w)))
        files['assets/minecraft/textures/gui/sprites/hud/'+name+'.png']=(
            b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',header)+chunk(b'IDAT',transparent)+chunk(b'IEND',b''))

def write(path,data):
    if path.startswith('models/item/') and not path.endswith('/case.json'):
        path=path.replace('models/item/','models/item/'+active+'/')
    resource(path,json.dumps(data,separators=(',',':')).encode())

# A material swatch includes an exposed lip, subtle milling and long-use scratches.
colors = dict(
    void='10151a', carbon='20282c', steel='39444b', blue='536570', light='85979b', edge='a9bebf',
    alloy='cad0c3', ceramic='eeeade', sage='90a697', amber='ff8635', brass='ebad50', bronze='9a6436',
    teal='17b7ad', ice='66ffe1', tape='385c5b', fabric='252f35', palm='303e42', rubber='131b22',
    nylon='46615f', glow='ffe69e', white='fff7d0', orange='ff581a', ember='ff3020', stamp='283339',
    walnut='884426',honey='bf7746',grain='5f3125',olive='61724b',moss='3a4734',sand='b7a27a')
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
            if name in ('walnut','honey','grain'):
                v+=9*math.sin(.8*b+math.sin(a*.3))+3*math.cos(b*3+a*.25)
            elif name in ('fabric','nylon','tape','palm','rubber'):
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
    resource('textures/item/metal.png',data)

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

def rig(muzzle):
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
        box(c,0,.18,z+13.1-muzzle,w,w,h,rz=45,part='flash',lit=15)
    for r in (0,63,122):
        box('glow',0,.18,-muzzle-.94,.18,4.65,.23,rz=r,part='flash',lit=15)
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
    return {'type':'minecraft:model','model':'kestrel:item/'+('' if name=='case' else active+'/')+name}

def composite(models): return dict(type='minecraft:composite',models=models)

def optional(piece,label):
    if piece not in workbench.SLOTS: return model(label)
    return dict(type='minecraft:condition',property='minecraft:custom_model_data',
                index=workbench.SLOTS.index(piece),on_true=model(label),on_false={'type':'minecraft:empty'})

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
    scale=profile.scale
    local={}
    include=['frame','bolt','mag','hand','sleeve','right','arm']
    step=frame-frame%2
    if frame==1 or (step in SHOT and frame%2):
        rotation=(0,0,0)
        offset=(-8.96,8.32-profile.sight*scale,-3.30)
    if step in SHOT:
        pitch,yaw,roll,x,y,z,bolt,lag=SHOT[step]
        weight=(.30 if frame%2 else 1)*profile.kick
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
        local['mag']=(-.53*yank,-11*yank,-1.9*yank) if profile.name!='M870' else (0,-4*yank,3*yank)
        local['hand']=(-.53*yank,-11*yank-3*reach+4*rack,3.27*reach-1.9*yank+1.3*rack)
        local['bolt']=(0,0,1.32*rack)
    if 50<=frame<96:
        t=frame-50
        tilt=ease(t/10)-ease((t-34)/11)
        twist=ease((t-12)/10)-ease((t-25)/10)
        rotation=(8-2*tilt,13+54*tilt,-5+22*tilt-48*twist)
        offset=(-4.61-4.35*tilt,3.26+3.84*tilt,-1.65-4.37*tilt)
        scale=round(profile.scale*(1-.28*tilt),3)
        if 'stock' in parts: include.append('stock')
    if profile.name=='G17':
        include.remove('hand')
        include.remove('sleeve')
    if profile.name=='M870' and step in SHOT:
        local['hand']=local['bolt']
    local['sleeve']=tuple(a+b for a,b in zip((-3.48,-3.46,-5.55),local.get('hand',(0,0,0))))
    local['arm']=(2,-5.57,5.51)
    group=[]
    for piece in include+[p for p in workbench.SLOTS if p in parts]:
        label='anim/%02d_%s'%(frame,piece)
        tr=transform(offset,rotation,scale,local.get('mag' if piece=='quickmag' else piece,(0,0,0)))
        if piece=='sleeve': tr['rotation']=[-34,0,-32]
        if piece=='arm': tr['rotation']=[-27,0,27]
        data={'parent':'kestrel:item/'+active+'/'+piece,'display':{'firstperson_righthand':tr,'firstperson_lefthand':tr}}
        write('models/item/'+label+'.json',data)
        group.append(optional(piece,label))
    return composite(group)

def generate_weapon(spec, key=None):
    global active,profile
    active=key or spec.name.lower()
    profile=spec
    parts.clear()
    rig(spec.muzzle)
    from shapes import design
    design(spec,box,tube)
    workbench.accessories(spec,box)
    normal={
        'gui':transform((0,-.1,0),(12,70,-13),min(.84,25/(spec.muzzle+spec.tail))),
        'ground':transform((0,2,0),(0,90,90),.47),
        'thirdperson_righthand':transform((0,0,0),(56,0,0),.68,(0,4.3,-4.2)),
        'thirdperson_lefthand':transform((0,0,0),(56,0,0),.68,(0,4.3,-4.2)),
        'fixed':transform((0,0,0),(0,90,0),.65)
    }
    for name,boxes in parts.items():
        obj=dict(textures={'plate':'kestrel:item/metal','particle':'#plate'},elements=boxes)
        if name!='case': obj['display']=normal
        write('models/item/'+name+'.json',obj)
    frames=[*range(8),*range(10,46),*range(50,96),*range(100,110)]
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
    # Hide only the owner's first-person hand while editing.
    motion['entries'].append(dict(threshold=120,model={'type':'minecraft:empty'}))
    selector={'type':'minecraft:select','property':'minecraft:display_context',
        'cases':[{'when':['firstperson_righthand','firstperson_lefthand'],'model':motion}],
        'fallback':composite([optional(n,n) for n in ['frame','bolt','mag','stock',*workbench.SLOTS] if n in parts])}
    write('items/'+active+'.json',{'hand_animation_on_swap':False,'model':selector})
    # Observer-only two-hand hold. Rotate around the grip, not the receiver.
    def held(step):
        pitch,yaw,roll,x,y,z,bolt,_=SHOT.get(step,(0,)*8)
        group=[]
        for piece in ['frame','bolt','mag','stock',*workbench.SLOTS]+(['flash'] if step==4 else []):
            if piece not in parts: continue
            tr=transform((x*.45,y*.35,z*.40),(5.8+pitch*.58,-17+yaw*.5,roll*.5),
                         spec.external,(0,4.3,-4.2+(bolt if piece=='bolt' else 0)))
            label='held/%02d_%s'%(step,piece)
            write('models/item/'+label+'.json',{'parent':'kestrel:item/'+active+'/'+piece,
                'display':{'thirdperson_righthand':tr,'thirdperson_lefthand':tr}})
            group.append(optional(piece,label))
        return composite(group)
    idle=held(0)
    entries=[dict(threshold=n,model=held(n) if n in SHOT else idle) for n in sorted([0,8,*SHOT])]
    write('items/'+active+'_held.json',{'hand_animation_on_swap':False,'model':{
        'type':'minecraft:range_dispatch','property':'minecraft:custom_model_data',
        'fallback':idle,'entries':entries}})
    write('items/brass.json',{'model':model('case')})
    print(active,sum(map(len,parts.values())),'cuboids;',len(frames),'poses')
def phone_hotbar():
    from hud_font import chunk

    def sprite(name,w,h,pixel):
        head=struct.pack('>IIBBBBB',w,h,8,6,0,0,0)
        rows=b''.join(b'\0'+b''.join(bytes(pixel(x,y)) for x in range(w)) for y in range(h))
        resource('textures/item/phone_'+name+'.png',
                 b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',head)+chunk(b'IDAT',zlib.compress(rows))+chunk(b'IEND',b''))

    def slot(x,y):
        if x in (0,181) or y in (0,21): return 22,25,30,255
        u=(x-1)%20
        if u==0 or y==1: return 139,148,156,255
        if u==19 or y==20: return 81,87,96,255
        if u==1 or y==2: return 27,31,38,255
        return 56,61,69,230

    def selection(x,y):
        edge=min(x,y,23-x,23-y)
        if edge==0: return 30,34,38,255
        if edge==1: return 255,255,255,255
        if edge==2: return 191,202,212,255
        return 0,0,0,0

    sprite('hotbar',182,22,slot)
    sprite('selected',24,24,selection)

def phone_models():
    phone_hotbar()
    # PNGs are checked in so a normal pack build doesn't need Pillow or system fonts.
    for suffix in ('dusk','bay','app','focus','row','back','dot','hand','bank','chat','gallery','incoming','outgoing','pager',
                   'people','pulse','calc','settings','camera','clock','notes','avatar','compose','hotbar','selected'):
        name='phone_'+suffix
        hand=suffix=='hand'
        texture='kestrel:item/'+('phone_dusk' if hand else name)
        face=dict(uv=[0,0,16,16],texture='#screen')
        faces=dict(north=face,south=face)
        if hand:
            for side in ('up','down','east','west'):
                faces[side]=dict(uv=[5,0.16,6,0.22],texture='#screen')
        bounds=([4,0,7.4],[12,16,8.6]) if hand else ([0,0,7.99],[16,16,8.01])
        obj=dict(textures=dict(screen=texture,particle=texture),
                 elements=[{'from':bounds[0],'to':bounds[1],'shade':False,'light_emission':12,'faces':faces}])
        if hand:
            obj['display']={'thirdperson_'+side+'hand':dict(rotation=[-28,0,0],translation=[0,2,-1],scale=[.48]*3)
                            for side in ('right','left')}
        write('models/'+name+'.json',obj)
        write('items/'+name+'.json',dict(model=dict(type='minecraft:model',model='kestrel:'+name)))

def generate(snapshot=None):
    from catalog import load, MODELS
    weapons=(json.loads(snapshot.read_text(encoding="utf-8")) if snapshot else load())["weapons"]
    from cards import draw_cards
    from hud_font import generate as font
    from reticle import generate as reticles
    atlas()
    workbench.panel(resource,write)
    phone_models()
    from hud_font import chunk
    head=struct.pack('>IIBBBBB',16,16,8,6,0,0,0)
    pixels=(bytes([0])+bytes([255])*64)*16
    resource('textures/font/photo.png',bytes.fromhex('89504e470d0a1a0a')+chunk(b'IHDR',head)+
             chunk(b'IDAT',zlib.compress(pixels))+chunk(b'IEND',b''))
    write('font/photo.json',dict(providers=[
        dict(type='bitmap',file='kestrel:font/photo.png',height=10,ascent=8,chars=[chr(0xe000)]),
        dict(type='space',advances={chr(0xe001):-1})]))
    hide_vanilla_crosshair()
    reticles(weapons,resource)
    silhouettes=[]
    for gun in weapons:
        generate_weapon(MODELS[gun["model"]],gun["id"])
        silhouettes.append((gun, {k:v for k,v in parts.items() if k in ('frame','bolt','mag','stock')}))
    draw_cards(silhouettes,tiles,colors,resource,write)
    font(resource)
    OUTPUT.parent.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(OUTPUT,'w') as z:
        for path,data in sorted(files.items()):
            z.writestr(zipfile.ZipInfo(path),data,compress_type=zipfile.ZIP_DEFLATED)
    print(len(files),'generated assets')
if __name__=='__main__':
    import argparse
    parser=argparse.ArgumentParser()
    parser.add_argument('--catalog',type=Path)
    generate(parser.parse_args().catalog)
