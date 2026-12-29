"""Compare non-square Minecraft providers against normalized render faces and packed alpha.
Run python3 uv.py REPO CLIENT_JAR DIRECTORY_OF_0033_ZIPS [OVERLAYS], with the pinned Pillow and numpy.
"""
from io import BytesIO
import json
from pathlib import Path
import sys
from zipfile import ZipFile
import numpy as np
from PIL import Image

root,client,folder=map(Path,sys.argv[1:4])
overlays = Path(sys.argv[4]) if len(sys.argv) > 4 else None
sys.path.insert(0,str(root/'scripts'))
from art import entity_uv
rigs=entity_uv.load()


def rgba(z,path):
    return Image.open(BytesIO(z.read(path))).convert('RGBA')


def bounds(face,rig,im):
    w,h=rig["size"]
    return tuple(round(q*im.size[i%2]/(w,h)[i%2]) for i,q in enumerate(face))


def count(im):
    return int(np.count_nonzero(np.asarray(im.getchannel("A"))>=128))


def inspect(name,src,dst):
    tex='minecraft:'+name.split('textures/')[1][:-4]
    ref=src.getchannel('A').resize(dst.size,Image.Resampling.NEAREST)
    expected=np.asarray(ref)>=128
    actual=np.asarray(dst.getchannel('A'))>=128
    names,_,_,kind=entity_uv.match(tex,src,rigs)
    record=dict(rigs=names,match=kind,source=list(src.size),packed=list(dst.size),
                lost_texels=int((expected&~actual).sum()),extra_texels=int((actual&~expected).sum()),
                faces=0,lost_faces=[],added_faces=[],excluded=[])
    for key in names:
        rig=rigs[key]
        if rig["assumed"]:
            record["excluded"].append(key)
            continue
        for part,cube,face,rect in rig['faces']:
            s=bounds(rect,rig,src)
            d=bounds(rect,rig,dst)
            if s[2]<=s[0] or s[3]<=s[1] or d[2]<=d[0] or d[3]<=d[1]:
                continue
            record['faces']+=1
            a,b=count(src.crop(s)),count(dst.crop(d))
            if bool(a)!=bool(b):
                record["lost_faces" if a else "added_faces"].append([key,part,cube,face])
    return tex,record


out={}
with ZipFile(client) as src:
    source=set(src.namelist())
    for n in (16,32,64):
        result={}
        with ZipFile(folder/f'Copper-and-Canvas-{n}x-0033.zip') as z:
            for path in sorted(z.namelist()):
                if not (path.startswith('assets/minecraft/textures/entity/') and path.endswith('.png') and path in source):
                    continue
                if path+'.mcmeta' in z.namelist() or path+'.mcmeta' in source:
                    continue
                a,b=rgba(src,path),rgba(z,path)
                if a.width*b.height==b.width*a.height:
                    continue
                key,report=inspect(path,a,b)
                result[key]=report
        if not overlays:
            out[n]=result
            continue
        changed={}
        with ZipFile(overlays/f'CC-Tall-UV-{n}x.zip') as patch:
            for name in patch.namelist():
                if name == 'pack.mcmeta':
                    continue
                a, b = rgba(src,name), rgba(patch,name)
                key, after = inspect(name,a,b)
                before = result[key]
                if not before['lost_faces'] or before['faces'] > after['faces']:
                    raise ValueError((key,after['faces'],after['lost_texels'],after['extra_texels'],after['lost_faces'][:3],after['added_faces'][:3]))
                if any(after[k] for k in ('lost_texels','extra_texels','lost_faces','added_faces')):
                    raise ValueError((key,after['faces'],after['lost_texels'],after['extra_texels'],after['lost_faces'][:3],after['added_faces'][:3]))
                changed[key] = {
                    'faces': [before['faces'], after['faces']], 'size': after['packed'],
                    'before': [len(before['lost_faces']),len(before['added_faces'])],
                    'after': [len(after['lost_faces']),len(after['added_faces'])],
                }
        different = {k for k,r in result.items() if r['lost_texels'] or r['extra_texels']}
        if different != set(changed) or len(changed) != 4:
            raise ValueError('Check other static aspect mismatches')
        out[n] = dict(aspect_flags=len(result), measured=sum(bool(r['faces']) for r in result.values()),
                      different_alpha=len(different), changes=changed)
print(json.dumps(out,indent=1))
