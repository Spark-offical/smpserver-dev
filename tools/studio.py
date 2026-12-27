"""Optional studio preview of the resource pack geometry (not Minecraft gameplay).
Requires moderngl, numpy, Pillow for PNG texture input, and ffmpeg for video export.
"""
import math, sys, subprocess, json, functools
from pathlib import Path
import moderngl as gl
import numpy as np
from PIL import Image
from model import OUTPUT, matrix, ease
import io,zipfile
resources=zipfile.ZipFile(io.BytesIO(OUTPUT.read_bytes()))
def asset(path):
    return resources.read('assets/kestrel/'+path)

ctx=gl.create_standalone_context()
w,h=1600,900
screen=ctx.simple_framebuffer((w,h),components=3)
ms=ctx.simple_framebuffer((w,h),components=3,samples=4)
ms.use()
shader=ctx.program(vertex_shader="""#version 330
uniform mat4 proj, model;
in vec3 pos, normal;
in vec2 uv;
in float emit;
out vec2 st;
out vec3 norm;
out vec3 local;
out float lit;
void main() {
 vec4 p=model*vec4(pos,1.);
 gl_Position=proj*p;
 norm=normalize(mat3(model)*normal); st=uv; local=p.xyz; lit=emit;
}
""",fragment_shader="""#version 330
uniform sampler2D atlas;
in vec3 norm,local; in vec2 st;
in float lit;
out vec4 color;
void main(){
 vec3 n=normalize(norm), v=normalize(-local);
 vec3 albedo=texture(atlas,st).rgb;
 vec3 l=normalize(vec3(-.65,1.,.60));
 float key=max(0.,dot(n,l));
 float rim=max(0.,dot(n,normalize(vec3(1.,.8,-.4))));
 float shine=pow(max(dot(n,normalize(l+v)),0.),15.);
 vec3 c=albedo*(.61+.58*key+.17*max(n.y,0.)) + vec3(.03,.19,.21)*rim + .09*shine;
 color=vec4(mix(c,albedo*1.18,lit),1.);
}
""")
background=ctx.program(vertex_shader="""#version 330
out vec2 uv; void main(){
 vec2 p=vec2( (gl_VertexID<<1)&2, gl_VertexID&2 );
 uv=p; gl_Position=vec4(p*2.-1.,.998,1.);
}
""",fragment_shader="""#version 330
in vec2 uv; out vec4 color;
uniform float first;
void main(){
 vec2 p=uv-.5;
 float g=max(0.,1.-length(p*vec2(1.48,1.25)));
 vec3 c=mix(vec3(.042,.064,.083),vec3(.20,.31,.36),g*g);
 vec2 grid=abs(fract(p*vec2(32.,18.)+.5)-.5);
 float line=1.-smoothstep(.0,.016,min(grid.x,grid.y));
 c+=.023*line;
 vec2 dp=abs(p*vec2(1600,900));
 if(first>0.5) {
  float r=length(dp);
  if(r<116.) c*=.65;
  if(r<112.) c=vec3(.7,.74,.72)*(.62+.38*g);
  if(r<108.) c=vec3(.11,.16,.18);
  if(r<76.) c=vec3(.75,.76,.68);
  if(r<50.) c=vec3(.16,.19,.20);
  if(r<26.) c=vec3(.98,.36,.13);
  if((dp.x<1.||dp.y<1.)&&r>30.&&r<135.) c+=.16;
  if(abs(r-141.)<1.) c+=vec3(.10,.22,.24);
 }
 if (dp.x>745.&&dp.x<747.&&mod(dp.y,18.)<1.) c+=.19;
 color=vec4(c,1.);
}
""")
bg=ctx.vertex_array(background,[])
texpng=Image.open(io.BytesIO(asset('textures/item/metal.png')))
tex=ctx.texture(texpng.size,3,texpng.tobytes())
tex.filter=(gl.NEAREST,gl.NEAREST);tex.use()
def ident(): return np.eye(4)
def translate(offset):
    m=ident();m[:3,3]=offset;return m
def rotate(rot):
    m=ident();m[:3,:3]=matrix(rot);return m
def scale(s):
    m=ident();m[:3,:3]*=s;return m
def uniform(name,m):
    shader[name].write(np.array(m.T,dtype='f4').tobytes())

@functools.cache
def data(id):
    return json.loads(asset('models/'+id.split(':')[1]+'.json'))

@functools.cache
def mesh(id):
    rows=[]
    for el in data(id)['elements']:
        lo,hi=(np.array(el[k])-8 for k in ['from','to'])
        mid=(lo+hi)*.5
        rot=el.get('rotation',{})
        R=np.array(matrix([rot.get(k,0) for k in 'xyz']))
        for k,face in el['faces'].items():
            side=['east','up','south','west','down','north'].index(k)
            ax=side%3
            n=np.eye(3)[ax]*(1 if side<3 else -1)
            u0,v0,u1,v1=np.array(face['uv'])/16
            for i,j in ((0,0),(0,1),(1,1),(1,1),(1,0),(0,0)):
                a=mid.copy()
                a[ax]=(hi if side<3 else lo)[ax]
                a[(ax+1)%3]=(lo if i else hi)[(ax+1)%3]
                a[(ax+2)%3]=(lo if j else hi)[(ax+2)%3]
                p=R@(a-mid)+mid
                rows.append([*p,*(R@n),u1 if j else u0,v1 if i else v0,el.get('light_emission',0)/15])
    buf=ctx.buffer(np.array(rows,dtype='f4').tobytes())
    return ctx.vertex_array(shader,[(buf,'3f 3f 2f 1f','pos','normal','uv','emit')])

def view(entry):
    model=entry['model']
    if model['type']=='minecraft:condition':
        i=entry['threshold']
        model=model['on_true' if i in (1,5,7) or (i>=100 and i%2) else 'on_false']
    return [p for p in model.get('models',[]) if 'model' in p]
def select(weapon):
    global frames,selector
    selector=json.loads(asset('items/'+weapon+'.json'))['model']
    frames={f['threshold']:view(f) for f in selector['cases'][0]['model']['entries']}
select('akm')
def render(frame,angle=67,roll=-8,tilt=10):
    ms.use();ms.clear()
    ctx.disable(gl.DEPTH_TEST)
    background['first'].value=float(frame>=0)
    bg.render(vertices=3)
    ctx.enable(gl.DEPTH_TEST)
    if frame<0:
        size=12.3
        P=np.diag([h/w/size,1/size,-1/150.,1.])
        M=translate([0,.95,-48])@rotate([tilt,angle,roll])
        uniform('proj',P)
        for part in selector['fallback']['models']:
            if 'model' not in part: continue
            uniform('model',M)
            mesh(part['model']).render()
    else:
        f=1/math.tan(math.radians(35))
        P=np.array([[f*h/w,0,0,0],[0,f,0,0],[0,0,-1.001,-.1],[0,0,-1,0]])
        uniform('proj',P)
        for part in frames[frame]:
            model=data(part['model']); disp=model['display']['firstperson_righthand']
            M=translate([.56,-.52,-.72])@scale(1/16)@translate(disp['translation'])@rotate(disp['rotation'])@scale(disp['scale'])
            uniform('model',M)
            mesh(model['parent']).render()
    ctx.copy_framebuffer(screen,ms)
    return screen.read(components=3,alignment=1)

def png(id):
    name='Studio' if id==-1 else 'Pose'+str(id)
    path='.work/'+name+'.png'
    subprocess.run(['ffmpeg','-loglevel','error','-y','-f','rawvideo','-pix_fmt','rgb24','-s',f'{w}x{h}','-i','-','-vf','vflip','-frames:v','1',path],input=render(id),check=True)
if __name__=='__main__':
    for num in sys.argv[1:]: png(int(num))
