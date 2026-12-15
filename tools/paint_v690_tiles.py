#!/usr/bin/env python3
"""v6.9.0 trunk tiles 151..155, atlas 8x19 -> 8x20.
Original procedural bark: vertical streaks per family."""
import random
from PIL import Image
TILE=128; COLS=8; ROWS=20
TRUNKS={151:(74,52,33),152:(90,58,58),153:(110,59,46),154:(154,123,82),155:(154,149,140)}
def box(t): return (t%COLS)*TILE,(t//COLS)*TILE,(t%COLS+1)*TILE,(t//COLS+1)*TILE
for path in ["app/src/main/assets/textures/atlas.png","app/src/main/assets/textures/atlas_pixel.png"]:
    im=Image.open(path).convert("RGBA")
    if im.height<ROWS*TILE:
        g=Image.new("RGBA",(COLS*TILE,ROWS*TILE),(0,0,0,255)); g.paste(im,(0,0)); im=g
    px=im.load()
    for t,(r0,g0,b0) in TRUNKS.items():
        rnd=random.Random(t*7919)
        x0,y0,x1,y1=box(t)
        for x in range(x0,x1):
            streak=rnd.uniform(0.72,1.18)
            for y in range(y0,y1):
                n=rnd.uniform(0.88,1.10)
                if t==154 and (y-y0)%32<3: n*=0.7   # palm fibre rings
                if t==152 and (y-y0)%24<2: n*=1.25  # cherry lenticels
                px[x,y]=(min(255,int(r0*streak*n)),min(255,int(g0*streak*n)),min(255,int(b0*streak*n)),255)
    im.save(path); print(path, im.size)
