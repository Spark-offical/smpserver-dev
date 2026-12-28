"""Optional redraw of the checked-in phone textures with Pillow and Windows fonts."""
from pathlib import Path
from math import cos, sin, tau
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

def chassis(dark=True):
    ink="#ffffff" if dark else "#0d0d11"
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
    for i in range(4): box(113+i*2.45,17-i*1.45,1.65,1.7+i*1.45,.35,ink)
    box(127,12.5,13.7,6.5,2,None,ink,.6)
    box(128.2,13.7,10.2,4.1,1,ink)
    box(141.5,14,1,3,.5,ink)
    box(58,292,44,1.8,1,ink)

BLUE='#007aff'
INK='#15151a'
GRAY='#8e8e93'
PAPER='#f2f2f7'

def blend(a,b,t):
    return tuple(round(l+(r-l)*t) for l,r in zip(bytes.fromhex(a),bytes.fromhex(b)))

def tile(x,y,w,h,r,top,bottom):
    mask=Image.new('L',xy(w,h))
    ImageDraw.Draw(mask).rounded_rectangle((0,0,mask.width-1,mask.height-1),round(r*S),255)
    grad=Image.new('RGB',mask.size)
    g=ImageDraw.Draw(grad)
    for k in range(grad.height):
        g.line((0,k,grad.width,k),fill=blend(top,bottom,k/grad.height))
    image.paste(grad,xy(x,y),mask)

def wallpaper(bay):
    # Overlapping, rim-lit colour fields drawn in phone coordinates.
    gradient([(0,'10376f' if bay else '40236a'),(114,'2583cb' if bay else 'ea6079'),(H,'0b1835')])
    for cx,cy,r,a,b in ([
        (175,49,124,'177dbe','88ffef'),(-36,113,145,'111e68','679fff'),
        (172,284,212,'003f85','71f9ef'),(27,301,169,'0c1455','2c92fa'),(180,320,141,'192d66','8ceaff')
    ] if bay else [
        (-23,103,137,'d42f61','ffa55e'),(179,13,145,'7430ad','ff8a94'),
        (187,238,164,'401795','ffa4b7'),(-39,298,188,'1c115e','a985fc'),(164,333,152,'1a104c','737aff')
    ]):
        for i in range(r*S,0,-1):
            t=i/(r*S)
            circle(cx,cy,i/S,blend(a,b,t**3*.7+t**26*.3))
    from PIL import ImageFilter
    mask=Image.new('L',image.size)
    ImageDraw.Draw(mask).rounded_rectangle(xy(10,241,150,286),15*S,255)
    frost=image.filter(ImageFilter.GaussianBlur(radius=11*S))
    image.paste(Image.blend(frost,Image.new('RGBA',image.size,'#ebefff'),.34),(0,0),mask)
    box(10,241,140,45,15,None,'#b3bae4',.4)

def user(x,y,r,c):
    circle(x,y-r*.32,r*.37,c)
    draw.pieslice(xy(x-r*.76,y+r*.16,x+r*.76,y+r*1.45),180,360,c)

def petals(x,y):
    for j,color in enumerate(['#ffab00','#ffcc08','#8ed331','#19c29d','#47aaf9','#7454ce','#ee4089','#ff5139']):
        a=tau*j/8
        dx,dy=sin(a),-cos(a)
        layer=Image.new('RGBA',xy(26,26))
        g=ImageDraw.Draw(layer)
        for t in [v/4 for v in range(10,34)]:
            xx,yy=13+t*dx,13+t*dy
            g.ellipse(xy(xx-2.65,yy-2.65,xx+2.65,yy+2.65),color+'cd')
        image.alpha_composite(layer,xy(x-13,y-13))
    circle(x,y,2.1,'white')

def icon(name,x,y):
    colors={'写真':('ffffff','f8f9ff'),'銀行':('1571f7','14265b'),'時計':('19191d','020205'),
        '設定':('e5e6ec','828999'),'メモ':('ffffff','fffdf5'),'電卓':('5f6367','121213'),
        '射撃記録':('ff7662','e62d44'),'ガイド':('ffc638','ff7700'),'連絡先':('e3e4e6','b7bbc0'),
        'メッセージ':('67fa77','09c536'),'PULSE':('23364b','040711'),'カメラ':('ebecef','a1a4aa')}
    box(x-13,y-12.2,26,26,6.1,'#504665')
    tile(x-13,y-13,26,26,6.1,*colors[name])
    if name=='写真': petals(x,y)
    elif name=='銀行':
        draw.polygon(xy(x-10,y-4,x,y-9,x+10,y-4),'white')
        for dx in [-6,-2,2,6]: box(x+dx-1,y-3,2,8,.4,'white')
        box(x-9,y+6,18,2,.6,'white')
    elif name=='時計':
        circle(x,y,11.4,'white')
        for k in range(12):
            a=tau*k/12
            circle(x+9.6*sin(a),y+9.6*cos(a),.56,INK)
        line([x-5,y-3,x,y,x+6.5,y-4],INK,1.3)
        line([x+1,y-2,x-3,y+8],'#ff8b00',.65)
        circle(x,y,.94,'#ff8b00')
    elif name=='設定':
        for r,c in [(11,'#73757d'),(10.3,'#f7f8fa'),(9.5,'#383942')]: circle(x,y,r,c)
        for k in range(24):
            a=tau*k/24
            line([x+5*cos(a),y+5*sin(a),x+9*cos(a),y+9*sin(a)],'#c7c8cb',1)
        for r,c in [(7,'#5a606a'),(6.2,'#ececee'),(4.7,'#161922'),(3.5,'#909299')]: circle(x,y,r,c)
    elif name=='メモ':
        box(x-13,y-13,26,12,6,'#ffcd13')
        box(x-13,y-7,26,2,0,'#ffcd13')
        for d in [-2,2,6]: line([x-12,y+d,x+12,y+d],'#cacaca',.42)
    elif name=='電卓':
        box(x-9,y-10,18,5,1,'#d9dee2')
        for a in range(3):
            for b in range(3): circle(x-6+a*6,y-1+b*4.9,2.05,'#ff9f0a' if a==2 else '#cfd3dc')
    elif name=='射撃記録':
        for r,c in [(10,'white'),(8,'#f43d4b'),(6,'white'),(4,'#f43d4b'),(2,'white')]: circle(x,y,r,c)
        line([x,y,x+10,y-10],'#742131',1.4)
        line([x+5,y-9,x+10,y-10,x+9,y-5],'white',1.65)
    elif name=='ガイド':
        for d in (-1,1):
            box(x+(-10 if d<0 else .5),y-7,9.5,15,1.5,'white')
            for k in [-3,0,3]: line([x+3*d,y+k,x+8*d,y+k],'#ff9b16',.6)
    elif name=='連絡先':
        circle(x-1,y,9.5,'#a1a5ab')
        user(x-1,y,9,'white')
        for i,c in enumerate(['#ff5d53','#ffb015','#45c759',BLUE]): box(x+10,y-9+i*4.5,2.8,4.5,.5,c)
    elif name=='メッセージ':
        draw.ellipse(xy(x-10,y-8,x+10,y+7),'white')
        draw.polygon(xy(x-5,y+3,x-7,y+9,x+1,y+5),'white')
    elif name=='PULSE':
        line([x-10,y,x-6,y,x-3,y-6,x+1,y+6,x+4,y-2,x+6,y,x+10,y],'#6dffe4',1.9)
    elif name=='カメラ':
        box(x-10,y-6,20,14,3,'#131416')
        box(x-5,y-8.4,10,5,2,'#131416')
        for r,c in [(5.8,'#a8acb2'),(5,'#10131c'),(3.5,'#242e47'),(2,'#141923')]: circle(x,y+1,r,c)
        circle(x-1,y-.4,.95,'#4485db')
        circle(x+7,y-3.5,1,'#ffe188')

def home(bay):
    wallpaper(bay)
    tile(14,31,62,62,12,'ffffff','f7f7fa')
    tile(84,31,62,62,12,'185aba','0a1d49')
    text(45,43,'時計',7.2,'#f54138')
    text(115,45,'銀行',7.3,'#b9dcff')
    text(115,80,'普通預金',6.4,'#b9dcff')
    for i,name in enumerate(['写真','銀行','時計','設定','メモ','電卓','射撃記録','ガイド','連絡先','メッセージ','PULSE','カメラ']):
        x,y=29+(i%4)*34,[122,171,263][i//4]
        icon(name,x,y)
        if i<8:
            text(x,y+20.6,name,6.5,'#503258')
            text(x,y+20,name,6.5)
    box(59,211,42,15,7.5,'#4c4476')
    draw.ellipse(xy(66,215,71,220),outline='white',width=4)
    line([70.5,219.5,73,222],'white',.9)
    text(84,218.4,'検索',6.8)
    chassis()
def header(dark):
    c='white' if dark else BLUE
    line([27,37,21,43,27,49],c,1.85)

def screen(kind):
    dark=kind in ('camera','gallery','calc','clock')
    draw.rectangle(xy(0,0,W,H),fill='#060608' if dark else 'white' if kind in ('chat','people','pulse','notes') else PAPER)
    header(dark)
    if kind=='calc':
        for i,s in enumerate(['AC','±','%','÷','7','8','9','×','4','5','6','−','1','2','3','+','0','.', '=']):
            x,y=29+i%4*34,127+i//4*34
            if i>=17: x+=34
            if i==16: box(x-15,y-15,64,30,15,'#303033')
            else: circle(x,y,15,'#ff9f0a' if x==131 else '#818184' if i<3 else '#303033')
            text(x,y,s,10 if i==0 else 14,font='segoeui.ttf')
    elif kind=='clock':
        for x,c in [(40,'#343436'),(120,'#153c20')]: circle(x,201,25,c)
        text(80,269,'ストップウォッチ',8,'#ff9f0a')
    elif kind=='camera':
        box(7,82,146,88,1,'#161619')
        for x,y,dx,dy in [(10,85,1,1),(150,85,-1,1),(150,167,-1,-1),(10,167,1,-1)]:
            line([x+dx*7,y,x,y,x,y+dy*7],'#f4d352',.7)
        text(80,202,'写真',8,'#ffd60a')
        circle(80,242,21,'white')
        circle(80,242,19,'black')
        circle(80,242,17,'white')
        box(17,229,26,26,5,'white')
        petals(30,242)
        text(30,265,'写真を見る',6.5)
        circle(130,242,13,'#323234')
        text(130,241,'↻',16,font='seguisym.ttf')
        text(130,265,'更新',6.5)
    elif kind=='gallery':
        box(12,72,136,88,3,'#17171b')
    elif kind=='chat':
        line([5,70,155,70],'#d9d9da',.42)
        circle(25,231,12,'#eeeef0')
        for l in [[20,231,30,231],[25,226,25,236]]: line(l,'#55555a',1.5)
        box(41,219,105,24,12,None,'#ceced1',.65)
        text(82,231,'メッセージ',8,GRAY)
        circle(134,231,8.5,BLUE)
        line([134,236,134,226,130,230,134,226,138,230],'white',1.4)
    elif kind=='notes':
        line([5,69,155,69],'#dfdfdd',.45)
        box(123,34,17,16,3,None,'#d89b03',1.35)
        line([130,44,141,33],'#d89b03',2.2)
        for y in range(86,248,13): line([12,y+7,148,y+7],'#ebe9e1',.4)
        text(80,270,'タップして編集',7,'#bf8800')
    elif kind in ('people','pulse'):
        for i in range(4): line([14,116+i*46,154,116+i*46],'#d8d8da',.48)
    else:
        first=0
        if kind=='bank':
            first=1
            tile(12,70,136,49,10,'1968d4','0a2457')
            card=image.copy()
            for i in range(7):
                draw.arc(xy(102+i*3,75+i*2,180+i*3,145+i*2),200,279,'#5ea0df',width=3)
            card.paste(image.crop(xy(102,75,147,116)),xy(102,75))
            image.paste(card)
        box(12,74+first*46,136,40+(3-first)*46,10,'white')
        for i in range(first,3):
            line([19,116+i*46,147,116+i*46],'#d9d9df',.5)
        if kind in ('bank','settings'):
            for i in range(first,4):
                y=93+i*46
                line([137,y-3,140,y,137,y+3],'#c6c6ca',1.3)
                if kind=='bank':
                    circle(29,y,10,'#e9f3ff')
                    text(29,y-1,['','↗','≡','¥'][i],12,BLUE,'seguisym.ttf')
                else:
                    box(19,y-10,20,20,4,['#00a4f7','#91929a','#fc3c48','#2ac75c'][i])
                    text(29,y-1,['▧','↖','♪','✓'][i],12,'white','seguisym.ttf')
    chassis(dark)

def generate():
    for n,name in enumerate(['dusk','bay']):
        canvas()
        home(n)
        save(name)
    for kind in ['app','bank','chat','gallery','people','pulse','calc','settings','camera','clock','notes']:
        canvas()
        screen(kind)
        save(kind)
    for mine in [False,True]:
        canvas(134,40)
        c=BLUE if mine else '#e9e9eb'
        box(21 if mine else 3,1,110,38,12,c)
        draw.polygon(xy(*([116,33,133,39,129,27] if mine else [18,33,1,39,5,27])),c)
        save('outgoing' if mine else 'incoming')
    canvas(134,30)
    box(0,0,134,30,15,'#eeeeF2')
    for x,title in [(23,'‹ 前へ'),(66,'戻る'),(111,'次へ ›')]: text(x,15,title,7.4,BLUE)
    save('pager')
    canvas(22,22)
    circle(11,11,10.6,BLUE)
    box(5,6,10,11,2,None,'white',1)
    line([9,12,16,5],'white',1.6)
    save('compose')
    canvas(24,24)
    circle(12,12,12,'#a1acc1')
    user(12,12,12,'white')
    save('avatar')
    for name,w,h,r in [('focus',42,48,10),('row',134,40,9),('back',22,22,11)]:
        canvas(w,h)
        box(1,1,w-2,h-2,r,None,'#ffffff' if name=='focus' else '#3890ff',1.5)
        save(name)
    canvas(12,12)
    circle(6,6,5.8,'#ff3b30')
    save('dot')

if __name__=='__main__':
    generate()
