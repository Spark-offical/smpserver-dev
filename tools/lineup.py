"""Render the actual item models as a contact sheet. No Minecraft client needed."""
from PIL import Image, ImageFont, ImageDraw
import studio
from catalog import load

def render():
    weapons=load()['weapons']
    out=Image.new('RGB',(1496,131+411*((len(weapons)+1)//2)),'#081117')
    draw=ImageDraw.Draw(out)
    def text(x,y,value,size,color='#e9f5f2',mono=False):
        face='consolab.ttf' if mono else 'bahnschrift.ttf'
        draw.text((x,y),value,font=ImageFont.truetype('C:/Windows/Fonts/'+face,size),fill=color)
    mint='#59eed1'
    draw.rectangle((32,37,39,82),fill=mint)
    text(60,30,'KESTREL',50)
    text(330,48,'RANGE 01     /     ARSENAL',23,mint,True)
    text(1005,49,'MODEL PREVIEW    +    JAVA 1.21.11',21,'#94acb6',True)
    for i,w in enumerate(weapons):
        studio.select(w['id'])
        frame=studio.render(-1,angle=78,roll=-7,tilt=9)
        x,y=32+(i%2)*724,117+(i//2)*411
        model=Image.frombytes('RGB',(studio.w,studio.h),frame).transpose(Image.Transpose.FLIP_TOP_BOTTOM)
        out.paste(model.resize((708,398),Image.Resampling.LANCZOS),(x,y))
        text(x+22,y+18,w['name'],32)
        text(x+24,y+59,w['category'],18,mint,True)
        text(x+609,y+24,f'0{i+1} / {len(weapons):02}',17,'#90aab3',True)
    out.save('Arsenal.png')

if __name__=='__main__': render()
