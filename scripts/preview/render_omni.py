#!/usr/bin/env python3
"""Inspect the authored Omni-Tool GUI layers at slot size and enlarged.

This plate is a deterministic asset inspection, not an in-game screenshot.
Requires Pillow; the actual asset generator only needs stock Python.
"""
from pathlib import Path
import argparse
from PIL import Image, ImageDraw, ImageFont

ROOT=Path(__file__).resolve().parents[2]
TEX=ROOT/"coppermine/src/main/resources/assets/coppermine/textures/item/omni"
CORES={"Copper":"e07a4a","Bronze":"c8873e","Iron":"d8d8d8",
       "Steel":"8d99a6","Diamond":"4ee2d6","Netherite":"4d4246"}


def icon(parts, color="e07a4a", frame=0):
    out=Image.new("RGBA",(32,32))
    tint=tuple(bytes.fromhex(color))
    for part in parts:
        fixed=Image.open(TEX/f"{part}_fixed.png").convert("RGBA")
        if fixed.height>32: fixed=fixed.crop((0,frame*32,32,(frame+1)*32))
        out.alpha_composite(fixed)
        metal=Image.open(TEX/f"{part}_metal.png").convert("RGBA")
        pixels=metal.load()
        metal.putdata([(r*tint[0]//255,g*tint[1]//255,b*tint[2]//255,a)
                       for y in range(32) for x in range(32) for r,g,b,a in [pixels[x,y]]])
        out.alpha_composite(metal)
    return out


def font(size,bold=False):
    name="DejaVuSans"+("-Bold" if bold else "")+".ttf"
    for path in (name,"/usr/share/fonts/truetype/dejavu/"+name,
                 "C:/Windows/Fonts/"+("arialbd.ttf" if bold else "arial.ttf")):
        try:return ImageFont.truetype(path,size)
        except OSError:pass
    return ImageFont.load_default(size=size)


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output",type=Path)
    args=parser.parse_args()
    sheet=Image.new("RGB",(1480,940),"#182a2d")
    draw=ImageDraw.Draw(sheet)
    draw.text((42,30),"COPPERLINE  /  THE PERSISTENT OMNI-TOOL",fill="#efdbb4",font=font(30,True))
    draw.text((42,74),"Authored 32px GUI layers · enlarged + normal GUI scales · diagnostic asset plate",fill="#a6c0bd",font=font(17))
    labels=("COMMON","UNCOMMON","RARE","VERY RARE","LEGENDARY")
    for i,label in enumerate(labels):
        x=42+i*285
        draw.rounded_rectangle((x,125,x+260,422),8,fill="#24393c")
        draw.text((x+17,140),label,fill="#efdbb4",font=font(17,True))
        pic=icon([f"base_{i}"])
        sheet.paste(pic.resize((192,192),Image.Resampling.NEAREST),(x+35,168),pic.resize((192,192),Image.Resampling.NEAREST))
        for j,size in enumerate((16,32,48)):
            draw.rectangle((x+36+j*66,371,x+36+j*66+size+4,371+size+4),fill="#c6c6c6")
            p=pic.resize((size,size),Image.Resampling.NEAREST)
            sheet.paste(p,(x+38+j*66,373),p)
    variants=(("ENGINEERING",["base_2","engineering"]),
              ("GEARED DRIVE",["base_3","engineering","drive"]),
              ("HONED EDGE",["base_4","engineering","drive","honed_2"]),
              ("IMPACT + BALANCE",["base_4","engineering","drive","honed_2","impact_2","counterweight"]),
              ("ALL FITTINGS",["base_4","engineering","drive","honed_2","impact_2","counterweight","saw","tilling","shearing"]))
    for i,(label,parts) in enumerate(variants):
        x=42+i*285
        draw.rounded_rectangle((x,452,x+260,726),8,fill="#24393c")
        draw.text((x+17,467),label,fill="#efdbb4",font=font(17,True))
        pic=icon(parts)
        large=pic.resize((160,160),Image.Resampling.NEAREST)
        sheet.paste(large,(x+50,500),large)
        for j,size in enumerate((16,32,48)):
            p=pic.resize((size,size),Image.Resampling.NEAREST)
            sheet.paste(p,(x+38+j*66,669),p)
    draw.text((42,755),"SAME FITTINGS · EXISTING CORE TINT",fill="#efdbb4",font=font(17,True))
    for i,(name,color) in enumerate(CORES.items()):
        x=42+i*230
        p=icon(variants[3][1],color).resize((80,80),Image.Resampling.NEAREST)
        sheet.paste(p,(x,793),p)
        draw.text((x+87,823),name,fill="#c6d7d1",font=font(16))
    draw.text((42,900),"Presentation only: one item, existing grade and fitted capabilities. No new tool parts to craft or search.",fill="#a6c0bd",font=font(16))
    args.output.parent.mkdir(parents=True,exist_ok=True)
    sheet.save(args.output)
    print(args.output)


if __name__=="__main__":main()
