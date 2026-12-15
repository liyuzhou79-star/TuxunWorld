#!/usr/bin/env python3
"""Original procedural tiles for template model blocks 328..357 (tiles 156..185)."""
from PIL import Image, ImageDraw
import random
# (base, accent, kind) kind: facade/shop/school/hosp/gov/roof/slope/sign/balcony/eave/ac/roller/glass/asphalt/yellow/white/zebra/curb/sidewalk/rail/median/bridge/inter/parapet/lamp/tree/bank/field/plaza/park
SPECS=[
((232,220,200),(90,110,140),'facade'),((240,225,205),(200,60,50),'shop'),
((235,230,215),(70,140,90),'school'),((245,245,245),(220,60,60),'hosp'),
((220,225,235),(60,80,160),'gov'),((150,150,155),(120,120,125),'roof'),
((170,80,60),(140,60,45),'slope'),((220,50,45),(255,235,180),'sign'),
((200,200,205),(90,90,95),'balcony'),((180,90,70),(150,70,55),'eave'),
((210,212,215),(120,125,130),'ac'),((175,180,185),(130,135,140),'roller'),
((120,180,215),(200,230,250),'glass'),((52,52,56),(70,70,75),'asphalt'),
((52,52,56),(245,200,40),'yellow'),((52,52,56),(245,245,245),'white'),
((52,52,56),(250,250,250),'zebra'),((165,165,170),(140,140,145),'curb'),
((190,175,160),(160,145,130),'sidewalk'),((170,175,180),(220,60,50),'rail'),
((110,160,90),(90,140,75),'median'),((95,98,105),(245,200,40),'bridge'),
((52,52,56),(250,250,250),'inter'),((205,200,190),(175,170,160),'parapet'),
((90,95,100),(255,230,150),'lamp'),((70,150,70),(110,75,45),'tree'),
((150,145,135),(110,105,95),'bank'),((150,185,90),(190,205,110),'field'),
((205,195,180),(175,165,150),'plaza'),((60,60,65),(250,250,250),'park')]
def paint(kind,base,acc,rng):
    im=Image.new('RGBA',(128,128),base+(255,)); d=ImageDraw.Draw(im)
    for _ in range(500):
        x,y=rng.randrange(128),rng.randrange(128)
        c=tuple(max(0,min(255,v+rng.randint(-14,14))) for v in base)
        d.point((x,y),fill=c+(255,))
    if kind in ('facade','shop','school','hosp','gov'):
        for fy in (18,58,98):
            for fx in (14,52,90):
                d.rectangle([fx,fy,fx+24,fy+26],fill=(55,75,95,255))
                d.rectangle([fx,fy,fx+24,fy+4],fill=(240,240,240,255))
                d.line([fx+12,fy,fx+12,fy+26],fill=(240,240,240,255),width=2)
        if kind=='shop':
            d.rectangle([0,104,128,128],fill=acc+(255,))
            d.rectangle([8,108,56,124],fill=(255,240,200,255))
        if kind in ('hosp','gov','school'):
            d.rectangle([0,0,128,12],fill=acc+(255,))
    elif kind=='sign':
        d.rectangle([6,34,122,94],fill=base+(255,)); d.rectangle([6,34,122,94],outline=(255,255,255,255),width=4)
        for i,x in enumerate(range(20,110,22)): d.rectangle([x,50,x+14,78],fill=acc+(255,))
    elif kind=='balcony':
        for x in range(4,128,16): d.rectangle([x,20,x+5,108],fill=acc+(255,))
        d.rectangle([0,14,128,22],fill=acc+(255,)); d.rectangle([0,104,128,114],fill=acc+(255,))
    elif kind in ('roof','slope','eave','parapet','curb','bank'):
        for y in range(0,128,16): d.line([0,y,128,y],fill=acc+(255,),width=3)
    elif kind=='ac':
        d.ellipse([24,24,104,104],outline=acc+(255,),width=6); d.ellipse([54,54,74,74],fill=acc+(255,))
    elif kind=='roller':
        for y in range(0,128,12): d.line([0,y,128,y],fill=acc+(255,),width=4)
    elif kind=='glass':
        for x in range(0,129,32): d.line([x,0,x,128],fill=acc+(255,),width=4)
        d.line([0,64,128,64],fill=acc+(255,),width=4)
        d.polygon([(10,120),(60,10),(85,10),(35,120)],fill=(255,255,255,90))
    elif kind in ('asphalt','bridge'):
        if kind=='bridge': d.rectangle([58,0,70,128],fill=acc+(255,))
    elif kind=='yellow': d.rectangle([54,0,74,128],fill=acc+(255,))
    elif kind=='white': d.rectangle([58,8,70,56],fill=acc+(255,)); d.rectangle([58,72,70,120],fill=acc+(255,))
    elif kind=='zebra':
        for y in range(4,128,32): d.rectangle([6,y,122,y+18],fill=acc+(255,))
    elif kind=='inter':
        d.rectangle([54,0,74,128],fill=acc+(255,)); d.rectangle([0,54,128,74],fill=acc+(255,))
    elif kind=='sidewalk':
        for x in range(0,129,32): d.line([x,0,x,128],fill=acc+(255,),width=3)
        for y in range(0,129,32): d.line([0,y,128,y],fill=acc+(255,),width=3)
    elif kind=='rail':
        d.rectangle([0,30,128,48],fill=base+(255,)); d.rectangle([0,78,128,96],fill=base+(255,))
        d.rectangle([0,54,128,66],fill=acc+(255,))
    elif kind=='median':
        for _ in range(80):
            x,y=rng.randrange(128),rng.randrange(128); d.ellipse([x,y,x+8,y+8],fill=acc+(255,))
    elif kind=='lamp':
        d.rectangle([58,20,70,128],fill=base+(255,)); d.ellipse([38,4,90,44],fill=acc+(255,))
    elif kind=='tree':
        d.rectangle([56,70,72,128],fill=acc+(255,))
        for cx,cy,r in [(64,42,38),(36,58,26),(92,58,26)]: d.ellipse([cx-r,cy-r,cx+r,cy+r],fill=base+(255,))
    elif kind=='field':
        for x in range(8,128,20): d.line([x,0,x,128],fill=acc+(255,),width=6)
    elif kind=='plaza':
        for x in range(0,129,64): d.line([x,0,x,128],fill=acc+(255,),width=3)
        for y in range(0,129,64): d.line([0,y,128,y],fill=acc+(255,),width=3)
    elif kind=='park':
        d.rectangle([10,10,118,118],outline=acc+(255,),width=6)
        d.rectangle([52,34,76,94],fill=acc+(255,))
    return im
for path in ('app/src/main/assets/textures/atlas.png','app/src/main/assets/textures/atlas_pixel.png'):
    im=Image.open(path).convert('RGBA')
    new=Image.new('RGBA',(1024,3072),(0,0,0,0)); new.paste(im,(0,0))
    rng=random.Random(610)
    for i,(base,acc,kind) in enumerate(SPECS):
        tile=156+i; x=(tile%8)*128; y=(tile//8)*128
        new.paste(paint(kind,base,acc,rng),(x,y))
    new.save(path,optimize=True); print(path,new.size)
