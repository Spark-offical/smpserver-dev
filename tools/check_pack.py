"""Check the built artifacts, item dispatch trees, poses, fonts and jar embedding."""
from pathlib import Path
import json,struct,zipfile,zlib
from catalog import load, SLOTS

content=load()
weapons=content["weapons"]

out=Path(__file__).resolve().parents[1]/'build/libs'
pack=out/'Kestrel-Pack.zip'
license_text=(Path(__file__).resolve().parents[1]/'LICENSE.md').read_bytes()
root='assets/kestrel/'
with zipfile.ZipFile(out/'Kestrel.jar') as jar:
    assert json.loads(jar.read("kestrel-catalog.json")) == content
    assert jar.read('LICENSE.md')==license_text
    assert jar.read(pack.name)==pack.read_bytes()
with zipfile.ZipFile(pack) as z:
    assert z.read('LICENSE.md')==license_text
    paths=set(z.namelist())
    assert len(paths)==len(z.namelist()) and z.testzip() is None
    assert root+'items/k9.json' not in paths
    phone={'dusk':(320,608),'bay':(320,608),'app':(320,608),'focus':(84,96),
           'row':(268,80),'back':(44,44),'dot':(24,24)}
    phone.update(bank=(320,608),chat=(320,608),gallery=(320,608),incoming=(268,80),outgoing=(268,80),pager=(268,60))
    phone.update({k:(320,608) for k in ('people','pulse','calc','settings','camera','clock','notes')})
    phone.update(avatar=(48,48),compose=(44,44),anchor=(16,16))
    post=json.loads(z.read('assets/minecraft/post_effect/entity_outline.json'))['passes']
    assert [p['output'] for p in post[:3]]==['swap','previous','minecraft:main']
    assert root+'shaders/post/remember.fsh' in paths
    assert root+'shaders/post/cover.fsh' in paths
    assert post[-1]['output']=='minecraft:entity_outline'
    for stage,ext in [('vertex_shader','vsh'),('fragment_shader','fsh')]:
        assert post[0][stage]=='kestrel:post/phone'
        assert root+'shaders/post/phone.'+ext in paths
        assert 'assets/minecraft/shaders/core/rendertype_outline.'+ext in paths
    anchor=z.read(root+'textures/item/phone_anchor.png')
    assert zlib.decompress(anchor[41:-16])==(b'\0'+bytes([19,239,183,255])*16)*16
    assert not any('phone_hotbar' in path or 'phone_selected' in path for path in paths)
    assert root+'textures/font/photo.png' in paths and root+'font/photo.json' in paths
    for suffix in [*phone,'hand']:
        name='phone_'+suffix
        item=json.loads(z.read(root+'items/'+name+'.json'))
        assert item['model']['model']=='kestrel:'+name
        obj=json.loads(z.read(root+'models/'+name+'.json'))
        tex=obj['textures']['screen']
        assert tex=='kestrel:item/'+('phone_dusk' if suffix=='hand' else name)
        if suffix=='hand':
            assert 'thirdperson_righthand' in obj['display']
            for side in ('left','right'):
                assert obj['display']['firstperson_'+side+'hand']['scale']==[0,0,0]
            continue
        png=z.read(root+'textures/item/'+name+'.png')
        assert struct.unpack('>IIBB',png[16:26])==(*phone[suffix],8,6),name
    # UI textures use one unfiltered RGB stream. Inspect its signature and rows as well as the ZIP.
    panels={'workbench':(1088,576),'workbench_single':(1088,576)}
    for style in ('row','cursor','field'):
        panels['bench_'+style]=(304,48)
    assert root+'items/bench_trial.json' not in paths
    for state in ('on','off','locked'):
        panels['bench_action_'+state]=(304,64)
        for suffix in ('','_focus'):
            panels['bench_'+state+suffix]=(288,64)
    for name,dimensions in panels.items():
        assert root+'items/'+name+'.json' in paths
        png=z.read(root+'textures/item/'+name+'.png')
        assert png.startswith(bytes.fromhex('89504e470d0a1a0a')),name
        w,h=dimensions
        assert struct.unpack('>IIBB',png[16:26])==(w,h,8,2),name
        pixels=zlib.decompress(png[41:])
        assert len(pixels)==(w*3+1)*h and pixels[::w*3+1]==bytes(h),name
    for name,color in [('bench_pointer','ecf7fc'),('bench_pointer_hot','67f3cd')]:
        assert root+'items/'+name+'.json' in paths
        png=z.read(root+'textures/item/'+name+'.png')
        w,h=112,144
        assert struct.unpack('>IIBB',png[16:26])==(w,h,8,6),name
        pixels=zlib.decompress(png[41:])
        stride=w*4+1
        assert len(pixels)==stride*h and pixels[::stride]==bytes(h),name
        def pointer_pixel(x,y):
            pos=1+8*(y*stride+x*4)
            return pixels[pos:pos+4]
        assert pointer_pixel(1,1)==bytes.fromhex('041019ff'),name
        assert pointer_pixel(4,7)==bytes.fromhex(color+'ff'),name
        assert pointer_pixel(12,1)==pointer_pixel(1,17)==bytes(4),name
    for suffix,w,h in [('',15,15),('_attack_indicator_background',16,4),
                       ('_attack_indicator_progress',16,4),('_attack_indicator_full',16,16)]:
        png=z.read('assets/minecraft/textures/gui/sprites/hud/crosshair'+suffix+'.png')
        assert struct.unpack('>IIBB',png[16:26])==(w,h,8,6)
        assert zlib.decompress(png[41:])==bytes((4*w+1)*h)
    def visit(value):
        if isinstance(value,list):
            for v in value: visit(v)
        if not isinstance(value,dict): return
        for k,v in value.items():
            if k in ('model','parent') and isinstance(v,str):
                path=root+'models/'+v.removeprefix('kestrel:')+'.json'
                assert path in paths,path
            else: visit(v)
    for path in paths:
        if path.endswith('.json'): visit(json.loads(z.read(path)))
    for name in ['ads','scope',*(weapon['id'] for weapon in weapons)]:
        png=z.read(root+'textures/reticle/'+name+'.png')
        width,height=struct.unpack('>II',png[16:24])
        pixels=zlib.decompress(png[41:])
        stride=1+width*4
        assert len(pixels)==stride*height
        # Every mark is mirrored about the viewport centre, even the keyline.
        assert width%2==height%2==0
        def pixel(x,y):
            start=(height//2+y)*stride+1+4*(width//2+x)
            return pixels[start:start+4]
        for y in range(54):
            for x in range(54):
                assert pixel(x,y)==pixel(-x-1,y)==pixel(x,-y-1)==pixel(-x-1,-y-1)
        if name in ('ads','scope'):
            assert pixel(0,0)[0]==pixel(0,0)[3]==255 and pixel(1,0)[1]<50
        else:
            assert pixel(0,0)[3]==0
            assert any(pixel(x,0)[3]>200 for x in range(3,18))
    for weapon in weapons:
        for suffix in ('','_held'):
            item=root+'items/'+weapon['id']+suffix+'.json'
            tree=json.loads(z.read(item))['model']
            assert not any(s in str(tree) for s in ('_dot','/dot','hip_reticle'))
            options=tree['fallback']['models']
            flags={n['index'] for n in options if n.get('property')=='minecraft:custom_model_data'}
            expected={SLOTS.index(slot) for slot in weapon['slots']}
            assert flags==expected,(weapon['id'],suffix,flags)
            if suffix: continue
            entries=tree['cases'][0]['model']['entries']
            assert entries[-1]==dict(threshold=120,model={'type':'minecraft:empty'})
            entries=entries[:-1]
            assert [i['threshold'] for i in entries]==[*range(8),*range(10,46),*range(50,96),*range(100,110)]
            assert 'flash' not in str(entries[4]['model']['on_true'])
            for entry in entries:
                view=entry['model']
                if 10<=entry['threshold']<96: continue
                assert view['keybind']=='key.use'
    for name in ('arsenal','hud'):
        providers=json.loads(z.read(root+'font/'+name+'.json'))['providers']
        for font in providers:
            assert root+'textures/'+font['file'].split(':')[1] in paths
        chars=''.join(row for font in providers for row in font['chars'])
        if name=='arsenal':
            assert [font['height'] for font in providers[:2]]==[32,40]
            assert list(map(ord,chars.replace(chr(0),'')))==list(range(0xe100,0xe100+47*len(weapons)))
            # Each animated run must have the same GUI width as the idle run.
            def advance(font):
                png=z.read(root+'textures/'+font['file'].split(':')[1])
                width=int.from_bytes(png[16:20],'big')//2
                return int(width*font['height']/72+0.5)+1
            idle,active,*phases=map(advance,providers)
            for i in range(15):
                left,right,focus=phases[i*3:i*3+3]
                assert left+right==idle
                assert focus+phases[(14-i)*3+2]==idle+active
        else: assert set(''.join(w['name'] for w in weapons)+'BOLTPUMPSEMIAUTORELOAD')<=set(chars)
    print(f'OK: {len(weapons)} weapons, observer models, {100*len(weapons)} poses, HUD, carousel and embedded ZIP')
