"""Rasterize the model silhouettes and five-card selection art without a game client."""
import math, struct, zlib
from hud_font import glyphs, chunk

W,H=112,72
def rgba(rgb,a=255): return (*bytes.fromhex(rgb),a)

def silhouette(parts,tiles,colors):
    # Collect the broadside faces, including the tilt of stocks and magazines.
    faces=[]
    for group in parts.values():
        for block in group:
            lo,hi=block['from'],block['to']
            u,v=block['faces']['east']['uv'][:2]
            rgb=bytes.fromhex(colors[tiles[int(v/2)*8+int(u/2)]])
            tint=tuple(min(255,int(c*1.19+27)) for c in rgb)+(255,)
            a=math.radians(block.get('rotation',{}).get('x',0))
            y,z=[(lo[k]+hi[k])/2-8 for k in (1,2)]
            polygon=[]
            for yy,zz in [(lo,lo),(hi,lo),(hi,hi),(lo,hi)]:
                dy,dz=yy[1]-8-y,zz[2]-8-z
                polygon.append((z+dz*math.cos(a)+dy*math.sin(a),-y-dy*math.cos(a)+dz*math.sin(a)))
            faces.append((hi[0],polygon,tint))
    xs,ys=zip(*(p for _,poly,_ in faces for p in poly))
    cx,cy=(min(xs)+max(xs))/2,(min(ys)+max(ys))/2
    scale=min(95/(max(xs)-min(xs)),34/(max(ys)-min(ys)),3.65)
    pixels={}
    for _,poly,color in sorted(faces,key=lambda f:f[0]):
        poly=[(56+(x-cx)*scale,33+(y-cy)*scale) for x,y in poly]
        for iy in range(15,52):
            cut=[]
            for (x,y),(xx,yy) in zip(poly,poly[1:]+poly[:1]):
                if (y<=iy+.5)!=(yy<=iy+.5): cut.append(x+(xx-x)*(iy+.5-y)/(yy-y))
            if cut:
                for ix in range(int(min(cut)),math.ceil(max(cut))): pixels[ix,iy]=color
    return pixels

def draw_cards(models,tiles,colors,resource,write):
    idle,selected=[],[]
    for i,(spec,parts) in enumerate(models):
        pixels=silhouette(parts,tiles,colors)
        for active in [False,True]:
            img=[[(0,0,0,0)]*W for _ in range(H)]
            def box(x,y,w,h,color):
                for row in img[y:y+h]: row[x:x+w]=[color]*w
            def text(x,y,value,color):
                for n,c in enumerate(value):
                    for j,bits in enumerate(bytes.fromhex(glyphs[c])):
                        for k in range(5):
                            if bits&(16>>k): img[y+j][x+6*n+k]=color
            accent=rgba('55f6cf') if active else rgba('91aab6')
            white=rgba('effffc' if active else 'd3dfea')
            edge=accent if active else rgba('536c77',218)
            box(3,5,106,62,edge)
            box(0,8,112,56,edge)
            box(1,9,110,54,rgba('0f292e' if active else '0c1720',245))
            box(4,6,104,60,rgba('10252d' if active else '0c1720',245))
            if active:
                for j in range(4):
                    for y in (j,71-j): box(49+j*2,y,14-j*4,1,accent)
                box(0,14,2,44,accent)
                box(110,14,2,44,accent)
            for (x,y),col in pixels.items():
                if (x,y+1) not in pixels: box(x,y+1,1,1,rgba('040b10'))
                if (x,y-1) not in pixels: col=tuple(min(255,c+72) for c in col)
                box(x,y,1,1,col)
            box(7,52,98,1,rgba('32535b'))
            text(8,9,spec['category'],accent)
            text(93,9,'0'+str(i+1),accent)
            text(56-3*len(spec['name']),56,spec['name'],white)
            (selected if active else idle).append([bytes(k for px in row for k in px) for row in img])

    providers=[]
    n=len(idle)
    def atlas(name,role,height,cards):
        # Each role uses n glyphs. A trailing null cell pads odd weapon counts.
        code=0xe100+role*n
        width=len(cards[0][0])//4
        if len(cards)%2: cards=cards+[[bytes(width*4)]*H]
        pairs=range(0,len(cards),2)
        header=struct.pack('>IIBBBBB',width*2,H*len(pairs),8,6,0,0,0)
        raster=b''.join(b'\0'+a+b for i in pairs for a,b in zip(cards[i],cards[i+1]))
        png=bytes.fromhex('89504e470d0a1a0a')+chunk(b'IHDR',header)+chunk(b'IDAT',zlib.compress(raster))+chunk(b'IEND',b'')
        resource('textures/font/'+name+'.png',png)
        providers.append(dict(type='bitmap',file='kestrel:font/'+name+'.png',
            height=height,ascent=height//2+8,chars=[chr(code+i)+(chr(code+i+1) if i+1<n else chr(0)) for i in pairs]))

    atlas('arsenal',0,32,idle)
    atlas('selected',1,40,selected)
    # Each phase has three roles. Crop the outer cards to a combined
    # advance of 51 (including the one-pixel spacing added by each glyph).
    for p in range(1,16):
        role=2+(p-1)*3
        right=round(51*p/16)
        for k,advance in enumerate((51-right,right)):
            width=round((advance-1)*H/32)
            crop=slice(0,4*width) if k else slice(-4*width,None)
            atlas(f'edge_{p}_{k}',role+k,32,[[row[crop] for row in img] for img in idle])
        # Complementary heights keep the centre pair at a constant total width.
        blend=[[bytes((x*(16-p)+y*p+8)//16 for x,y in zip(a,b))
                for a,b in zip(off,on)] for off,on in zip(idle,selected)]
        atlas(f'focus_{p}',role+2,32+2*round(p/4),blend)
    write('font/arsenal.json',dict(providers=providers))
