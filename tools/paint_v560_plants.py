#!/usr/bin/env python3
"""Paint v5.6.0 ecology plant tiles 139-141 into both atlases.

Glow bloom, glow mushroom and tree sapling on a transparent
background with thin silhouettes (alpha-cutout tiles).
Realistic atlas drawn supersampled, pixel atlas on a 32px
grid scaled nearest, matching paint_v430_plants.py.
"""
import math, random
from PIL import Image, ImageDraw
TILE=128; COLS=8

def leaf(d,cx,cy,length,angle,w,color):
    tip=(cx+math.cos(angle)*length,cy+math.sin(angle)*length)
    px,py=-math.sin(angle)*w,math.cos(angle)*w
    mid=(cx+math.cos(angle)*length*0.45,cy+math.sin(angle)*length*0.45)
    d.polygon([(cx,cy),(mid[0]+px,mid[1]+py),tip,(mid[0]-px,mid[1]-py)],fill=color)

def glow_bloom(d,r,s):
    d.line([(64*s,128*s),(60*s,84*s),(64*s,54*s)],fill=(36,104,62,255),width=int(5*s))
    leaf(d,62*s,104*s,34*s,-2.75,8*s,(44,124,58,255))
    leaf(d,62*s,92*s,30*s,-0.35,7*s,(56,142,66,255))
    for i in range(6):
        leaf(d,64*s,44*s,28*s,i*math.pi/3+0.3,11*s,(96,224,208,255))
    d.ellipse([52*s,32*s,76*s,56*s],fill=(226,255,248,255))
    for _ in range(14):
        x,y=r.uniform(24,104)*s,r.uniform(8,72)*s; rad=r.uniform(1.5,3)*s
        d.ellipse([x-rad,y-rad,x+rad,y+rad],fill=(190,255,244,255))

def glow_mushroom(d,r,s):
    d.polygon([(54*s,128*s),(58*s,66*s),(70*s,66*s),(74*s,128*s)],fill=(196,226,234,255))
    d.pieslice([18*s,10*s,110*s,86*s],180,360,fill=(76,190,228,255))
    d.rectangle([18*s,47*s,110*s,54*s],fill=(76,190,228,255))
    for _ in range(18):
        x,y=r.uniform(28,100)*s,r.uniform(18,48)*s; rad=r.uniform(2.5,5)*s
        d.ellipse([x-rad,y-rad,x+rad,y+rad],fill=(224,250,255,255))
    leaf(d,58*s,116*s,24*s,-2.9,6*s,(52,128,74,255))

def sapling(d,r,s):
    d.line([(64*s,128*s),(64*s,66*s)],fill=(110,78,44,255),width=int(7*s))
    d.line([(64*s,92*s),(44*s,72*s)],fill=(110,78,44,255),width=int(4*s))
    d.line([(64*s,84*s),(84*s,64*s)],fill=(110,78,44,255),width=int(4*s))
    greens=[(62,150,54,255),(84,176,66,255),(104,198,82,255),(46,128,48,255)]
    for i in range(26):
        cx,cy=r.uniform(28,100)*s,r.uniform(12,70)*s
        leaf(d,cx,cy,r.uniform(16,28)*s,r.uniform(0,6.28),7*s,greens[i%4])

PAINTERS={139:glow_bloom,140:glow_mushroom,141:sapling}
for path,pixel in [("app/src/main/assets/textures/atlas.png",False),
                   ("app/src/main/assets/textures/atlas_pixel.png",True)]:
    img=Image.open(path).convert("RGBA")
    for tile,fn in PAINTERS.items():
        ox,oy=(tile%COLS)*TILE,(tile//COLS)*TILE
        if pixel:
            small=Image.new("RGBA",(32,32),(0,0,0,0))
            fn(ImageDraw.Draw(small),random.Random(tile),0.25)
            patch=small.resize((TILE,TILE),Image.NEAREST)
        else:
            big=Image.new("RGBA",(TILE*2,TILE*2),(0,0,0,0))
            fn(ImageDraw.Draw(big),random.Random(tile),2.0)
            patch=big.resize((TILE,TILE),Image.LANCZOS)
        img.paste(patch,(ox,oy))
    img.save(path)
    print(path,"painted",sorted(PAINTERS))
