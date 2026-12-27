"""Check the built artifacts, six item dispatch trees, poses, fonts and jar embedding."""
from pathlib import Path
import json,struct,zipfile,zlib
from shapes import WEAPONS

out=Path(__file__).resolve().parents[1]/'build/libs'
pack=out/'Kestrel-Pack.zip'
license_text=(Path(__file__).resolve().parents[1]/'LICENSE.md').read_bytes()
root='assets/kestrel/'
with zipfile.ZipFile(out/'Kestrel.jar') as jar:
    assert jar.read('LICENSE.md')==license_text
    assert jar.read(pack.name)==pack.read_bytes()
with zipfile.ZipFile(pack) as z:
    assert z.read('LICENSE.md')==license_text
    paths=set(z.namelist())
    assert len(paths)==len(z.namelist()) and z.testzip() is None
    assert not any('/k9' in name for name in paths)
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
    for weapon in WEAPONS:
        for suffix in ('','_held'):
            item=root+'items/'+weapon.name.lower()+suffix+'.json'
            tree=json.loads(z.read(item))['model']
            outside=tree if suffix else tree['fallback']
            assert not any(s in str(outside) for s in ('_dot','/dot','hip_reticle'))
            if suffix: continue
            entries=tree['cases'][0]['model']['entries']
            assert [i['threshold'] for i in entries]==[*range(8),*range(10,46),*range(50,96),*range(100,110)]
            assert 'flash' not in str(entries[4]['model']['on_true'])
            for entry in entries:
                view=entry['model']
                if 10<=entry['threshold']<96:
                    assert 'hip_reticle' not in str(view) and '_dot' not in str(view)
                    continue
                assert view['keybind']=='key.use'
                for state,kind in [('on_true','dot'),('on_false','hip_reticle')]:
                    models=[m['model'] for m in view[state]['models']
                            if m['model'].endswith(('_dot','_hip_reticle'))]
                    assert len(models)==1 and models[0].endswith('_'+kind)
                    sprite=json.loads(z.read(root+'models/'+models[0].split(':')[1]+'.json'))
                    for hand in ('firstperson_righthand','firstperson_lefthand'):
                        tr=sprite['display'][hand]
                        x,y,_=tr['translation']
                        sight=weapon.sight if kind=='dot' else 0
                        assert tr['rotation']==[0,0,0] and x==-8.96
                        assert abs(y+sight*tr['scale'][1]-8.32)<.0001
    for name in ('arsenal','hud'):
        providers=json.loads(z.read(root+'font/'+name+'.json'))['providers']
        for font in providers:
            assert root+'textures/'+font['file'].split(':')[1] in paths
        chars=''.join(row for font in providers for row in font['chars'])
        if name=='arsenal':
            assert [font['height'] for font in providers[:2]]==[32,40]
            assert list(map(ord,chars))==[*range(0xe100,0xe10c),*range(0xe110,0xe110+15*18)]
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
        else: assert set(''.join(w.name for w in WEAPONS)+'BOLTPUMPSEMIAUTORELOAD')<=set(chars)
    print('OK: six weapons, observer models, 600 poses, HUD, carousel and embedded ZIP')
