import json, collections, gzip, math
# Input: world-atlas countries-50m.json (Natural Earth 50m,
# public domain) downloaded to /tmp/ne50.json
# Output: assets/earth/earth_borders (gzip lonE4,latE4 lines)
d=json.load(open('/tmp/ne50.json')); arcs=d['arcs']; tr=d['transform']
sx,sy=tr['scale']; tx,ty=tr['translate']
def decode(a):
    x=y=0; out=[]
    for dx,dy in a:
        x+=dx; y+=dy; out.append((x*sx+tx, y*sy+ty))
    return out
cnt=collections.Counter()
def walk(g):
    polys=g['arcs'] if g['type']=='MultiPolygon' else [g['arcs']]
    for poly in polys:
        for ring in poly:
            for a in ring: cnt[a if a>=0 else ~a]+=1
for g in d['objects']['countries']['geometries']: walk(g)
shared=[i for i,c in cnt.items() if c>1]
def dp(pts,tol):
    if len(pts)<=2: return pts
    keep=[False]*len(pts); keep[0]=keep[-1]=True; stack=[(0,len(pts)-1)]
    while stack:
        i,j=stack.pop(); ax,ay=pts[i]; bx,by=pts[j]
        dx,dy=bx-ax,by-ay; L=math.hypot(dx,dy) or 1e-9; best=tol; bi=-1
        for k in range(i+1,j):
            px,py=pts[k]; dist=abs(dy*px-dx*py+bx*ay-by*ax)/L
            if dist>best: best=dist; bi=k
        if bi>0: keep[bi]=True; stack.append((i,bi)); stack.append((bi,j))
    return [p for p,k in zip(pts,keep) if k]
lines=[]
for i in shared:
    pts=dp(decode(arcs[i]),0.008)
    cur=[pts[0]]
    for p in pts[1:]:
        if abs(p[0]-cur[-1][0])>180:
            if len(cur)>1: lines.append(cur)
            cur=[p]
        else: cur.append(p)
    if len(cur)>1: lines.append(cur)
raw="\n".join(" ".join(f"{round(lon*1e4)},{round(lat*1e4)}" for lon,lat in l) for l in lines)
out=gzip.compress(raw.encode(),9)
open('/home/hatch/workspace/tuxunworld-project/repo/app/src/main/assets/earth/earth_borders','wb').write(out)
print('lines',len(lines),'pts',sum(len(l) for l in lines),'raw',len(raw),'gz',len(out))
# sanity: China-India / China-Mongolia region points exist
pts=[p for l in lines for p in l]
print('near meizhou border pts', sum(1 for lon,lat in pts if 100<lon<125 and 20<lat<30))
print('lon range',min(p[0] for p in pts),max(p[0] for p in pts))
