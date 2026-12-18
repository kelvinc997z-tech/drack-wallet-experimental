# Procedural (numpy) fish-scale + belly-plate texture maps for Drako's body.
import numpy as np, sys
from PIL import Image
W=H=1024; COLS=14; ROWS=26
cw=W/COLS; rh=H/ROWS; R=0.62*cw
y,x=np.mgrid[0:H,0:W].astype(np.float32)+0.5
best=np.full((H,W),1e9,np.float32); dist=np.ones((H,W),np.float32); dyb=np.zeros((H,W),np.float32); sid=np.zeros((H,W),np.float32)
rng=np.random.default_rng(3)
jit=rng.random((ROWS,COLS)).astype(np.float32)
# candidates: rows/cols near pixel; choose covering scale with smallest (wrapped) center y relative => most anterior
row0=np.floor(y/rh).astype(int)
for dr in range(-3,2):
    j=row0+dr
    cy=j*rh
    off=(np.mod(j,2))*0.5*cw
    col0=np.floor((x-off)/cw).astype(int)
    for dc in range(-1,3):
        i=col0+dc
        cx=i*cw+off+0.5*cw
        dx=x-cx; dy=y-cy
        d=np.sqrt(dx*dx+dy*dy)/R
        inside=(d<1.0)&(dy>-0.15*R)
        better=inside&(cy<best)
        best=np.where(better,cy,best); dist=np.where(better,d,dist); dyb=np.where(better,dy/R,dyb)
        sid=np.where(better,jit[np.mod(j,ROWS),np.mod(i,COLS)],sid)
# scale shading
rim=np.clip((dist-0.78)/0.22,0,1)            # 0 inside ->1 at free edge
h_scale=np.clip(1-dist**2,0,1)**0.6
h_scale=h_scale*0.85+0.15*np.clip(dyb,0,1)
red=np.array([0.79,0.22,0.17]); dark=np.array([0.50,0.09,0.07]); light=np.array([0.88,0.33,0.24])
t=np.clip(dyb,0,1)[...,None]
col=red*(1-t*0.0)+ (light-red)*(t*0.55)
col=col*(0.94+0.12*sid[...,None])
col=col*(1-rim[...,None]**1.5)+dark*(rim[...,None]**1.5)
# under-shadow just past the overlapping edge (top of each visible scale)
sh=np.clip(1-(dyb+0.15)/0.35,0,1)[...,None]
col=col*(1-0.25*sh)
# belly
v=x/W
bw=0.165
bd=np.abs(v-0.5)
bm=np.clip((bw-bd)/0.012,0,1)
plate_h=2*rh
py=np.mod(y,plate_h)/plate_h
groove=np.exp(-((py-0.0)/0.06)**2)+np.exp(-((py-1.0)/0.06)**2)
cream=np.array([0.92,0.80,0.55]); cream_d=np.array([0.80,0.62,0.38])
bcol=cream*(1-0.12*(bd/bw)[...,None]**2)
bcol=bcol*(1-groove[...,None])+cream_d*groove[...,None]
bh=0.55+0.45*np.sin(np.pi*py)**0.5 - 0.5*groove
edge=np.exp(-((bd-bw)/0.01)**2)[...,None]
col=col*(1-bm[...,None])+bcol*bm[...,None]
col=col*(1-0.35*edge)
hgt=h_scale*(1-bm)+bh*bm
img=(np.clip(col,0,1)**1.0*255).astype(np.uint8)
Image.fromarray(img[::-1]).save(sys.argv[1]+'/body_col.png')   # flip: image row0 = top (v=1)
Image.fromarray((np.clip(hgt,0,1)*255).astype(np.uint8)[::-1]).save(sys.argv[1]+'/body_h.png')
