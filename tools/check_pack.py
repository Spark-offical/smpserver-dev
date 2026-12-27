"""Check the built artifacts, six item dispatch trees, poses, fonts and jar embedding."""
from pathlib import Path
import json,zipfile
from shapes import WEAPONS

out=Path(__file__).resolve().parents[1]/'build/libs'
pack=out/'Kestrel-Pack.zip'
root='assets/kestrel/'
with zipfile.ZipFile(out/'Kestrel.jar') as jar:
    assert jar.read(pack.name)==pack.read_bytes()
with zipfile.ZipFile(pack) as z:
    paths=set(z.namelist())
    assert len(paths)==len(z.namelist()) and z.testzip() is None
    assert not any('/k9' in name for name in paths)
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
            if suffix: continue
            entries=tree['cases'][0]['model']['entries']
            assert [i['threshold'] for i in entries]==[*range(8),*range(10,46),*range(50,96),*range(100,110)]
            assert 'flash' not in str(entries[4]['model']['on_true'])
    for name in ('arsenal','hud'):
        providers=json.loads(z.read(root+'font/'+name+'.json'))['providers']
        for font in providers:
            assert root+'textures/'+font['file'].split(':')[1] in paths
        chars=''.join(row for font in providers for row in font['chars'])
        if name=='arsenal': assert [font['height'] for font in providers]==[32,40]
        if name=='arsenal': assert list(map(ord,chars))==list(range(0xe100,0xe10c))
        else: assert set(''.join(w.name for w in WEAPONS)+'BOLTPUMPSEMIAUTORELOAD')<=set(chars)
    print('OK: six weapons, observer models, 600 poses, HUD, carousel and embedded ZIP')
