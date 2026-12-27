"""Build the ARSENAL HUD bitmap font. Every glyph occupies five by seven pixels."""
import json, struct, zlib
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]/'pack/assets/kestrel'
glyphs={
    'J':'0702020212120c','Q':'0e11111115120d','V':'11111111110a04',
    'X':'11110a040a1111','Y':'11110a04040404','Z':'1f01020408101f',
    '#':'1f1f1f1f1f1f1f','-':'0000001f000000','/':'01010204081010',
    '%':'19190204081313','+':'0004041f040400',
    '0':'0e11131519110e','1':'040c140404041f','2':'1e01010e10101f',
    '3':'1e01010e01011e','4':'02060a121f0202','5':'1f10101e01011e',
    '6':'0e10101e11110e','7':'1f010204080808','8':'0e11110e11110e',
    '9':'0e11110f01010e','A':'0e11111f111111','C':'0f10101010100f',
    'D':'1e11111111111e','E':'1f10101e10101f','H':'1111111f111111',
    'I':'1f04040404041f','K':'11121418141211','L':'1010101010101f',
    'N':'11191513111111','O':'0e11111111110e','R':'1e11111e141211',
    'S':'0f10100e01011e','T':'1f040404040404','U':'1111111111110e',
    'B':'1e11111e11111e','F':'1f10101e101010','G':'0f10101711110f',
    'M':'111b1515111111','P':'1e11111e101010','W':'11111115151b11',
}

def chunk(name,data):
    return struct.pack('>I',len(data))+name+data+struct.pack('>I',zlib.crc32(name+data))

def generate(resource):
    rows=bytearray()
    for y in range(7):
        rows.append(0)
        for pattern in glyphs.values():
            bits=bytes.fromhex(pattern)[y]
            for x in range(4,-1,-1):
                rows.extend((255,255,255,255 if bits & (1<<x) else 0))
    header=struct.pack('>IIBBBBB',len(glyphs)*5,7,8,6,0,0,0)
    png=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',header)+chunk(b'IDAT',zlib.compress(rows))+chunk(b'IEND',b'')
    resource('textures/font/hud.png',png)
    provider=dict(type='bitmap',file='kestrel:font/hud.png',height=7,ascent=7,chars=[''.join(glyphs)])
    resource('font/hud.json',json.dumps(dict(providers=[provider])).encode())
