import xml.etree.ElementTree as ET, json, math, random, gzip
from PIL import Image, ImageDraw
SRC='/home/hatch/workspace/tuxunworld-project/earth-templates/shuizhai/raw/osm_map.xml'
OUT='/home/hatch/workspace/tuxunworld-project/repo/app/src/main/assets/earth/'
# bbox 23.894-23.948, 115.747-115.807 ; 1 cell=1m approx: lat 0.054*111320=6011, lon 0.06*111320*cos23.92=6105
W,H=6105,6011
LAT0,LAT1,LON0,LON1=23.894,23.948,115.747,115.807
def xy(lat,lon):
    return ((lon-LON0)/(LON1-LON0)*W, (LAT1-lat)/(LAT1-LAT0)*H)
root=ET.parse(SRC).getroot()
nodes={}
for n in root.iter('node'):
    tags={t.get('k'):t.get('v') for t in n.iter('tag')}
    nodes[n.get('id')]=(float(n.get('lat')),float(n.get('lon')),tags)
ways=[]
for w in root.iter('way'):
    tags={t.get('k'):t.get('v') for t in w.iter('tag')}
    refs=[nd.get('ref') for nd in w.iter('nd')]
    pts=[xy(nodes[r][0],nodes[r][1]) for r in refs if r in nodes]
    if len(pts)>=2: ways.append((tags,pts,refs))
# surface codes: 0 grass,1 water,2 road,3 building-home,4 shop,5 school,6 hospital,7 bank/gov,8 farmland,9 plaza/park,10 bridge,11 industrial
surf=Image.new('L',(W,H),0); d=ImageDraw.Draw(surf)
height=Image.new('L',(W,H),0); hd=ImageDraw.Draw(height)
labels=[]
# landuse
for tags,pts,_ in ways:
    lu=tags.get('landuse'); nat=tags.get('natural'); lei=tags.get('leisure')
    if pts[0]!=pts[-1]: continue
    if lu=='farmland': d.polygon(pts,fill=8)
    elif lu=='industrial': d.polygon(pts,fill=11)
    elif nat=='water': d.polygon(pts,fill=1)
    elif lei in ('park','pitch','garden'): d.polygon(pts,fill=9)
# residential polygons -> procedural parcels
rng=random.Random(20261216)
res=[pts for tags,pts,_ in ways if tags.get('landuse')=='residential' and pts[0]==pts[-1]]
mask=Image.new('L',(W,H),0); md=ImageDraw.Draw(mask)
for pts in res: md.polygon(pts,fill=1)
mp=mask.load()
for gy in range(0,H-14,16):
    for gx in range(0,W-12,14):
        cx,cy=gx+6,gy+7
        if mp[cx,cy]==0: continue
        if rng.random()<0.18: continue
        bw,bh=rng.randint(8,11),rng.randint(9,13)
        x0,y0=gx+rng.randint(0,2),gy+rng.randint(0,2)
        floors=rng.choice([2,3,3,4,4,5,5,6,7])
        d.rectangle([x0,y0,x0+bw,y0+bh],fill=3)
        hd.rectangle([x0,y0,x0+bw,y0+bh],fill=floors*3)
# waterways
for tags,pts,_ in ways:
    if 'waterway' in tags:
        wdt=55 if tags.get('name') in ('琴江','五华河') or tags['waterway']=='river' else 8
        d.line(pts,fill=1,width=wdt,joint='curve')
        if tags.get('name'): labels.append((tags['name'],pts[len(pts)//2],'river'))
# POI buildings first (footprint by type)
poi_code={'school':5,'hospital':6,'bank':7,'government':7,'townhall':7,'police':7,'courthouse':7,'hotel':4,'supermarket':4,'mall':4,'restaurant':4,'cafe':4,'pharmacy':4,'marketplace':4}
for nid,(lat,lon,tags) in nodes.items():
    x,y=xy(lat,lon)
    name=tags.get('name')
    amen=tags.get('amenity'); shop=tags.get('shop'); tour=tags.get('tourism'); place=tags.get('place')
    if place and name:
        labels.append((name,(x,y),'place')); continue
    code=None; floors=4
    if amen in poi_code: code=poi_code[amen]; floors={'school':5,'hospital':8,'bank':6}.get(amen,5)
    elif shop: code=4; floors=3
    elif tour=='hotel': code=4; floors=7
    if code:
        bw,bh=(46,30) if code==5 else (30,22) if code in (6,7) else (18,14)
        d.rectangle([x-bw/2,y-bh/2,x+bw/2,y+bh/2],fill=code)
        hd.rectangle([x-bw/2,y-bh/2,x+bw/2,y+bh/2],fill=floors*3)
    if name and (amen or shop or tour):
        labels.append((name,(x,y),'poi'))
# real buildings 25
for tags,pts,_ in ways:
    if 'building' in tags and pts[0]==pts[-1]:
        hgt=tags.get('height')
        floors=int(float(hgt)/3) if hgt and hgt.replace('.','').isdigit() else 5
        code=7 if tags.get('name') else 3
        d.polygon(pts,fill=code); hd.polygon(pts,fill=max(6,min(60,floors*3)))
        if tags.get('name'):
            cx=sum(p[0] for p in pts)/len(pts); cy=sum(p[1] for p in pts)/len(pts)
            labels.append((tags['name'],(cx,cy),'poi'))
# roads last (cut through parcels), bridges over water
road_w={'motorway':26,'trunk':20,'primary':18,'secondary':15,'tertiary':12,'residential':7,'unclassified':8,'service':6,'footway':3,'pedestrian':5,'track':4,'construction':8}
sp=surf.load()
for tags,pts,_ in ways:
    hw=tags.get('highway')
    if not hw: continue
    wdt=road_w.get(hw,6)
    bridge=tags.get('bridge') not in (None,'no')
    code=10 if bridge else 12 if hw=='motorway' else 13 if hw in ('trunk','primary','secondary') else 2
    d.line(pts,fill=code,width=wdt,joint='curve')
    if bridge: hd.line(pts,fill=6,width=wdt,joint='curve')
    if tags.get('name'):
        labels.append((tags['name'],pts[len(pts)//2],'road'))
# dedupe labels keep first, convert to world coords (centre origin)
seen={}; out=[]
for name,(x,y),kind in labels:
    if name in seen: continue
    seen[name]=1
    out.append({'name':name,'x':int(x-W/2),'z':int(y-H/2),'kind':kind})
import os; os.makedirs(OUT,exist_ok=True)
with gzip.open(OUT+'shuizhai_surface.gz','wb') as f: f.write(surf.tobytes())
with gzip.open(OUT+'shuizhai_height.gz','wb') as f: f.write(height.tobytes())
open(OUT+'shuizhai_labels.json','w',encoding='utf-8').write(json.dumps(out,ensure_ascii=False))
# preview
pal={0:(120,170,90),1:(60,120,200),2:(70,70,75),3:(210,180,150),4:(230,140,90),5:(120,200,140),6:(240,240,240),7:(150,160,220),8:(190,205,120),9:(90,190,110),10:(100,100,110),11:(170,150,170),12:(50,50,60),13:(60,60,65)}
prev=Image.new('RGB',(W,H))
pp=prev.load(); sp2=surf.load()
for yy in range(H):
    for xx in range(W): pp[xx,yy]=pal.get(sp2[xx,yy],(0,0,0))
prev.resize((1221,1202)).save(OUT+'shuizhai_preview.png')
from collections import Counter
print('labels',len(out),'surface',Counter(surf.tobytes()).most_common())
for f in os.listdir(OUT):
    if 'shuizhai' in f: print(f,os.path.getsize(OUT+f))
