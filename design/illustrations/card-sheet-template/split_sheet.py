#!/usr/bin/env python3
"""Split a generated 2x2 sheet at detected scene edges, never at assumed halves.

Requires ImageMagick 7 only. Ambiguous edges fail closed; a hash-bound, visually
confirmed regions file can supply explicit rectangles. No generation or inpaint.
"""
import argparse
import hashlib
import json
from pathlib import Path
import statistics
import subprocess

VERSION = '2.0-scene-edges'
GUARD = 2
MAX_TRIM = 0.02


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def read_pixels(path):
    result = subprocess.check_output(['magick','identify','-ping','-format','%w %h\n',str(path)],text=True).splitlines()
    if len(result)!=1:
        raise ValueError('Expected one still source image')
    width,height=map(int,result[0].split())
    if min(width,height)<64:
        raise ValueError('Source is too small to split safely')
    pixels=subprocess.check_output(['magick',str(path),'-colorspace','sRGB','-alpha','off','-depth','8','rgb:-'])
    if len(pixels)!=width*height*3:
        raise ValueError('Unexpected source pixel count')
    return width,height,pixels


def find_edge(pixels,width,height,axis,span_start,span_end):
    """Find a coherent abrupt boundary in the central 38-62% search band."""
    length=height if axis=='y' else width
    low,high=max(2,round(length*.38)),min(length-2,round(length*.62))
    step=max(1,(span_end-span_start)//192)
    points=list(range(span_start,span_end,step))
    scores={};coverage={}
    for pos in range(low-1,high+2):
        jumps=[]
        for point in points:
            offset=((pos*width+point) if axis=='y' else (point*width+pos))*3
            previous=offset-(width*3 if axis=='y' else 3)
            jumps.append(sum(abs(pixels[offset+k]-pixels[previous+k]) for k in range(3))/3)
        scores[pos]=statistics.fmean(jumps)
        coverage[pos]=sum(j>10 for j in jumps)/len(jumps)
    # Antialiasing may spread a boundary across adjacent source pixels.
    smooth={p:(scores[p-1]+2*scores[p]+scores[p+1])/4 for p in range(low,high+1)}
    best=max(smooth,key=smooth.get)
    baseline=statistics.median(smooth.values())
    competing=max((s for p,s in smooth.items() if abs(p-best)>8),default=0)
    coherent=max(coverage[p] for p in range(best-1,best+2))
    if smooth[best]<8 or smooth[best]<baseline*2.2 or coherent<.35 or smooth[best]<competing*1.08:
        raise ValueError(f'Ambiguous {axis} scene edge; supply visually confirmed geometry instead of guessing (peak={smooth[best]:.2f}, baseline={baseline:.2f})')
    return best,{'position':best,'score':round(smooth[best],3),'baseline':round(baseline,3),
                 'competing_score':round(competing,3),'coverage':round(coherent,3)}


def detect_regions(pixels,width,height):
    yl,left=find_edge(pixels,width,height,'y',round(width*.08),round(width*.40))
    yr,right=find_edge(pixels,width,height,'y',round(width*.60),round(width*.92))
    xt,top=find_edge(pixels,width,height,'x',round(height*.08),min(yl,yr)-round(height*.08))
    xb,bottom=find_edge(pixels,width,height,'x',max(yl,yr)+round(height*.08),round(height*.92))
    # Horizontal boundaries may be staggered. Around the junction retain only
    # rectangles lying entirely inside the relevant scene on BOTH row layouts.
    # This can sacrifice a small central strip, never import another scene.
    left_end=min(xt,xb) if yl!=yr else xt
    right_start=max(xt,xb) if yl!=yr else xt
    bottom_left_end=min(xt,xb) if yl!=yr else xb
    bottom_right_start=max(xt,xb) if yl!=yr else xb
    cells=[(0,0,left_end-GUARD,yl-GUARD),
           (right_start+GUARD,0,width-right_start-GUARD,yr-GUARD),
           (0,yl+GUARD,bottom_left_end-GUARD,height-yl-GUARD),
           (bottom_right_start+GUARD,yr+GUARD,width-bottom_right_start-GUARD,height-yr-GUARD)]
    return cells,{'mode':'detected','guard_px':GUARD,'horizontal_left':left,'horizontal_right':right,
                  'vertical_top':top,'vertical_bottom':bottom}


def fit_region(rect,max_trim=MAX_TRIM):
    x,y,width,height=rect
    unit=min(width//4,height//3)
    cw,ch=4*unit,3*unit
    if unit<1 or max((width-cw)/width,(height-ch)/height)>max_trim:
        raise ValueError(f'Scene region {rect} needs more than {max_trim:.0%} trim to reach 4:3; preserve source and inspect geometry')
    return (x+(width-cw)//2,y+(height-ch)//2,cw,ch)


def plan(path,explicit=None):
    width,height,pixels=read_pixels(path)
    if explicit is not None:
        if explicit.get('source_sha256')!=sha256(path) or explicit.get('confirmed_by_visual_review') is not True:
            raise ValueError('Explicit geometry requires matching source_sha256 and confirmed_by_visual_review=true')
        cells=explicit.get('regions')
        if not isinstance(cells,list) or len(cells)!=4:
            raise ValueError('Explicit geometry requires four rectangles in reading order')
        diagnostics={'mode':'explicit_hash_bound','guard_px':0}
    else:
        cells,diagnostics=detect_regions(pixels,width,height)
    crops=[]
    for rect in cells:
        if not isinstance(rect,(list,tuple)) or len(rect)!=4 or any(type(v) is not int for v in rect):
            raise ValueError('Every region must contain four integer pixel coordinates')
        x,y,w,h=rect
        if min(x,y)<0 or min(w,h)<=0 or x+w>width or y+h>height:
            raise ValueError('Region lies outside source')
        crops.append(fit_region(rect))
    for i,a in enumerate(crops):
        for b in crops[i+1:]:
            if min(a[0]+a[2],b[0]+b[2])>max(a[0],b[0]) and min(a[1]+a[3],b[1]+b[3])>max(a[1],b[1]):
                raise ValueError('Scene crops overlap')
    return {'splitter_version':VERSION,'source_sha256':sha256(path),'raw_dimensions':[width,height],
            'diagnostics':diagnostics,'scene_regions':[list(x) for x in cells],
            'crops':[list(x) for x in crops],
            'status':'GEOMETRY_REQUIRES_VISUAL_CHECK'}


def render_overlay(source,geometry,target):
    commands=[]
    for x,y,w,h in geometry['crops']:
        commands.extend(['-draw',f'rectangle {x},{y} {x+w-1},{y+h-1}'])
    subprocess.run(['magick',str(source),'-fill','none','-stroke','#ff2d55','-strokewidth','2',*commands,str(target)],check=True)


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source',type=Path)
    parser.add_argument('output',type=Path)
    parser.add_argument('--geometry',type=Path,help='JSON: source_sha256, confirmed_by_visual_review, regions')
    args=parser.parse_args()
    try:
        explicit=json.loads(args.geometry.read_text()) if args.geometry else None
        geometry=plan(args.source,explicit)
        # Plan first, then write; never overwrite prior crops or plans.
        if args.output.exists():
            raise ValueError('Output already exists; preserve it and choose a new directory')
        args.output.mkdir(parents=True)
        for index,(x,y,w,h) in enumerate(geometry['crops'],1):
            subprocess.run(['magick',str(args.source),'-crop',f'{w}x{h}+{x}+{y}','+repage',str(args.output/f'panel-{index}.png')],check=True)
        render_overlay(args.source,geometry,args.output/'crop-overlay.png')
        (args.output/'geometry.json').write_text(json.dumps(geometry,indent=2)+'\n')
        print(f'Split 4 scenes; geometry pending visual check: {args.output}')
    except (OSError,ValueError,subprocess.CalledProcessError) as exc:
        parser.exit(1,f'Error: {exc}\n')


if __name__=='__main__':
    main()
