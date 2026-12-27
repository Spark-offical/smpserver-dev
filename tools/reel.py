"""Short in-engine-asset turntable and pose reel. Not a game capture."""
from studio import *
from model import ROOT
import wave
from collections import Counter
from math import sin,pi

def mix(seconds,cues):
    buf=np.zeros((int(seconds*48000),2))
    for k,(tick,id,gain) in enumerate(cues):
        src=ROOT/'sounds'/(id+'.ogg')
        sound=subprocess.check_output(['ffmpeg','-v','error','-i',str(src),'-ac','1','-ar','48000','-f','f32le','-'])
        wavelet=np.frombuffer(sound,dtype='f4')
        i=int(tick*2400)
        m=min(len(buf)-i,len(wavelet))
        pan=.23 if id=='brass' else -.04
        buf[i:i+m]+=wavelet[:m,None]*np.array([[1-pan,1+pan]])*gain
    samples=np.clip(.92*buf/np.max(np.abs(buf)),-1,1)
    with wave.open('.work/reel.wav','wb') as wav:
        wav.setparams((2,2,48000,0,'NONE','NONE'))
        wav.writeframes((samples*32767).astype('<i2').tobytes())

# 20 ticks/s to match the server. One held frame spans two 40 fps video frames.
order=[-1]*62+[0]*9+list(range(50,96))+[0]*8
hip=len(order)
order+=[4,6,0]*5+[0]*10
aim=len(order)
order+=[0,0,1,1]+[1]*12+[5,7,1]*6+[1]*9+[1,1,0,0]+[0]*5
reload=len(order)
order+=list(range(10,46))+[0]*12
finish=len(order)
order+=[-1]*45
cues=[(69,'out',.34),(reload+5,'out',.8),(reload+21,'in',.92),(reload+28,'bolt',.82)]
for t,id in enumerate(order):
    if id in [4,5]: cues.extend([(t,'shot',.96),(t+10,'brass',.24),(t+.8,'far',.15)])
mix(len(order)/20,cues)
def text(s,x,y,size,color,enable='1',face='consolab'):
    return "drawtext=fontfile='C\\:/Windows/Fonts/%s.ttf':text='%s':fontsize=%s:fontcolor=%s:x=%s:y=%s:enable='%s'"%(face,s,size,color,x,y,enable)
mint='62f3d2'
filters=['vflip','drawbox=x=68:y=58:w=9:h=50:c=0x61f6cd:t=fill',
    text('KESTREL',95,49,54,'ffffff',face='bahnschrift'),
    text('AKM    /    01',359,67,28,mint),
    text('MODEL PREVIEW    +    JAVA 1.21.11','w-tw-72',70,21,'c1d8df'),
    'drawbox=x=0:y=799:w=1600:h=101:c=0x061016@0.84:t=fill',
    'drawbox=x=68:y=799:w=1464:h=1:c=0xa4cec6@0.5:t=fill',
    text('30   /   AUTO','w-tw-72',828,24,'e8f5f2')]
for a,b,name in [(0,62,'01    /    PROFILE'),(62,hip,'02    /    INSPECT'),(hip,aim,'03    /    HIP FIRE'),(aim,reload,'04    /    AIM'),(reload,finish,'05    /    RELOAD'),(finish,len(order),'KESTREL    /    AKM')]:
    filters.append(text(name,68,828,24,mint,f'between(n,{2*a},{2*b-1})'))
filters+=['format=yuv420p']
cmd=['ffmpeg','-y','-v','error','-f','rawvideo','-pix_fmt','rgb24','-video_size',f'{w}x{h}','-framerate','40','-i','-','-i','.work/reel.wav','-vf',','.join(filters),'-c:v','libx264','-preset','veryfast','-crf','16','-pix_fmt','yuv420p','-c:a','aac','-b:a','192k','-movflags','+faststart','Kestrel-AKM.mp4']
proc=subprocess.Popen(cmd,stdin=subprocess.PIPE)
for t,id in enumerate(order):
    if id==-1:
        for j in (0,.5):
            u=(t+j)/62 if t<62 else (t+j-finish)/45
            angle=34+81*ease(u) if t<62 else 107-39*ease(u)
            proc.stdin.write(render(-1,angle,-6,18-16*sin(u*pi)))
    else:
        img=render(id)
        proc.stdin.write(img)
        proc.stdin.write(img)
proc.stdin.close()
sys.exit(proc.wait())
