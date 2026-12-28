"""Optional redraw of the checked-in phone textures with Pillow and Windows fonts."""
from pathlib import Path
from math import cos, sin, tau
from random import Random
from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).resolve().parents[1]/'pack/assets/kestrel/textures/item'
S = 6
W, H = 160, 304

def canvas(w=W,h=H):
    global image, draw
    image=Image.new('RGBA',(w*S,h*S))
    draw=ImageDraw.Draw(image)

def save(name):
    OUT.mkdir(parents=True,exist_ok=True)
    image.resize((image.width//3,image.height//3),Image.Resampling.LANCZOS).save(OUT/f'phone_{name}.png',optimize=True)

def xy(*v):
    return tuple(round(n*S) for n in v)

def box(x,y,w,h,r,fill,stroke=None,pen=.6):
    draw.rounded_rectangle(xy(x,y,x+w,y+h),round(r*S),fill,stroke,round(pen*S))

def line(points,c,w=1):
    draw.line(xy(*points),fill=c,width=round(w*S),joint='curve')

def circle(x,y,r,c):
    draw.ellipse(xy(x-r,y-r,x+r,y+r),c)

def text(x,y,s,size,c='white',font='meiryob.ttc'):
    f=ImageFont.truetype('C:/Windows/Fonts/'+font,round(size*S))
    a,b,u,v=draw.textbbox((0,0),s,font=f)
    draw.text((x*S-(a+u)/2,y*S-(v+b)/2),s,font=f,fill=c)

def gradient(colors):
    for (a,c),(b,d) in zip(colors,colors[1:]):
        for i in range(a*S,b*S):
            v=(i-a*S)/((b-a)*S)
            rgb=tuple(round(l+(r-l)*v) for l,r in zip(bytes.fromhex(c),bytes.fromhex(d)))
            draw.line((0,i,W*S,i),fill=rgb)

def city(teal):
    rng=Random(72)
    if teal:
        gradient([(0,'061c39'),(80,'0c6b76'),(125,'67dcbf'),(158,'ffc684'),(230,'0b3446'),(H,'05182a')])
    else:
        gradient([(0,'11123d'),(72,'5948ac'),(111,'e377ab'),(143,'ffb179'),(210,'513477'),(H,'15122f')])
    for _ in range(76):
        circle(rng.uniform(2,158),rng.uniform(4,94),rng.choice([.12,.2,.33]),'#e9e3ff')
    circle(112,119,14,'#fff2ce')
    for i in range(19):
        x=rng.randint(0,139)
        box(x,rng.randint(100,134),rng.randint(6,34),.44,0,'#ffdfb0')
    for layer,color in enumerate(['#47888e','#255675','#143553','#092339'] if teal else
                                 ['#b46c91','#724880','#392c62','#151638']):
        x=-2
        while x<W:
            w=rng.randint(6,16)+layer*2
            y=143+layer*23+rng.randint(-18,22)
            if layer==1 and x<28: y-=26
            box(x,y,w,H-y,0,color)
            if rng.random()<.6:
                box(x+2,y-4,w-4,5,0,color)
                line([x+4,y-11,x+4,y],color,.8)
                circle(x+4,y-11,.75,'#ff6161')
            for a in range(x+2,x+w-1,3):
                for b in range(y+3,277,4):
                    if rng.random()<.18:
                        box(a,b,1.2,.56,0,rng.choice(['#ffa580','#fdd28a','#74aad0']))
            x+=w-1
    # Fade the foreground windows into the dark glass behind the controls.
    for y in range(143*S,H*S,S):
        alpha=min(.88,(y/S-143)/107)
        band=image.crop((0,y,W*S,y+S))
        image.paste(Image.blend(band,Image.new('RGBA',band.size,'#080e25'),alpha),(0,y))

def chassis():
    screen=image.copy()
    draw.rectangle(xy(0,0,W,H),fill=(0,0,0,0))
    for y,h in [(65,12),(85,24),(116,24)]:
        box(.1,y,3,h,1,'#616980','#c3d4e0')
    box(157,90,2.6,38,1,'#677892','#dae3f8')
    box(1.5,.3,157,303.4,23,'#4d556a','#a9b7cf',.6)
    box(2.8,1.6,154.4,300.8,22,'#07070d','#222735')
    mask=Image.new('L',image.size)
    ImageDraw.Draw(mask).rounded_rectangle(xy(5,4,155,300),19*S,255)
    image.paste(screen,(0,0),mask)
    box(59,9,42,11,6,'#05060a')
    circle(95.5,14.5,2.4,'#15172b')
    circle(95.6,14.4,1.25,'#223a5c')
    circle(96,14,.5,'#8eadd0')
    text(33,15,'KESTREL',6.3,font='segoeuib.ttf')
    for i in range(4): box(113+i*2.45,17-i*1.45,1.65,1.7+i*1.45,.35,'white')
    box(127,12.5,13.7,6.5,2,None,'white',.6)
    box(128.2,13.7,10.2,4.1,1,'white')
    box(141.5,14,1,3,.5,'white')
    box(58,292,44,1.8,1,'white')

def icon(i,x,y):
    color=['#127bff','#18be70','#ff513f','#162137','#9863f0','#64758c'][i]
    box(x-16,y-15,32,32,8,'#141932')
    box(x-16,y-16,32,32,8,color,'#a5bbd3')
    if i==0:
        circle(x,y-5,5,'white')
        box(x-9,y+2,18,8,4,'white')
    elif i==1:
        box(x-10,y-8,20,15,7.5,'white')
        draw.polygon(xy(x-6,y+4,x-8,y+10,x,y+6),'white')
        for d in [-5,0,5]: circle(x+d,y,1.25,color)
    elif i==2:
        for r,c in [(10,'white'),(8,color),(6,'white'),(4,color),(2,'white')]: circle(x,y,r,c)
        line([x,y,x+10,y-10],'#692f37',1.4)
        line([x+5,y-9,x+11,y-11,x+9,y-5],'white',1.65)
    elif i==3:
        circle(x,y,10,'white')
        line([x,y-7,x,y,x+5,y+2],color,1.8)
        line([x,y,x-4,y+6],'#ff682d',.9)
        circle(x,y,1.25,'#ff682d')
    elif i==4:
        for j in [-1,1]:
            box(x+(-10 if j<0 else 1),y-8,9,16,1.5,'white')
            for k in [-4,-1,2]: line([x+3*j,y+k,x+8*j,y+k],color,.75)
    else:
        for j in range(8):
            a=j*tau/8
            line([x+7*cos(a),y+7*sin(a),x+11*cos(a),y+11*sin(a)],'white',3.5)
        circle(x,y,9,'white')
        circle(x,y,5,color)
        circle(x,y,3,'white')

def footer():
    box(13,255,134,29,11,'#202a46','#48536a')
    for x,key,action in [(35,'左','決定'),(80,'右','戻る'),(125,'F','閉じる')]:
        text(x,263,key,7.2,'#73f1df')
        text(x,275,action,7.4)

def generate():
    for n in range(2):
        canvas()
        city(n)
        for i,name in enumerate(['連絡先','メッセージ','射撃記録','時計','ガイド','設定']):
            x,y=34+46*(i%3),143+53*(i//3)
            icon(i,x,y)
            text(x,y+23.75,name,7.35,'#111733')
            text(x,y+23,name,7.35)
        box(13,225.5,134,23,9,'#091725','#53ceb9')
        line([24,237,29,237,32,232,36,242,39,235,41,237,46,237],'#68ffcf',1.6)
        text(72,237,'PULSE',10.6,'#efffff','segoeuib.ttf')
        text(109,237,'SNS',7.8,'#86efdb','segoeuib.ttf')
        line([131,234,134,237,131,240],'#a6f2e2',1.2)
        footer()
        chassis()
        save('dusk' if n==0 else 'bay')
    canvas()
    gradient([(0,'1d3451'),(82,'101d34'),(H,'070e20')])
    box(13,32,22,22,11,'#304967')
    line([26,38,21,43,26,48],'#88fce3',1.75)
    for i in range(4):
        box(13,73+46*i,134,40,9,'#20304a','#32445e')
    footer()
    chassis()
    save('app')
    for name,w,h,r in [('focus',42,48,10),('row',134,40,9),('back',22,22,11)]:
        canvas(w,h)
        box(.9,.9,w-1.8,h-1.8,r,None,'#89ffdd',1.6)
        save(name)
    canvas(12,12)
    circle(6,6,5.7,'white')
    circle(6,6,4.8,'#ff3356')
    save('dot')

if __name__=='__main__':
    generate()
