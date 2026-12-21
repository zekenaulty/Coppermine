"""Offline inspection sheet for an Underworks proposal. No network or game access."""
import json
from html import escape


def render(plan, template, schematic, checks):
    """Render a cutaway from the compiled block states, with the author's encounter overlay."""
    materials, blocks, seal = {}, [], None
    for (x, y, z), (state, _) in sorted(template.blocks.items()):
        name = str(state["Name"])
        if name in {"minecraft:air", "minecraft:cave_air", "minecraft:void_air", "minecraft:structure_void"}:
            continue
        if name == "coppermine:survey_vault":
            seal = (x, z)
        blocks.append((x, y, z, materials.setdefault(name, len(materials))))
    payload = json.dumps(dict(plan=plan, size=template.size, blocks=blocks, materials=list(materials),
                              seal=seal, signal=schematic, checks=checks), ensure_ascii=True, separators=(",", ":"))
    # A closing script tag in any authored string must stay data. DOM labels use textContent.
    prefix, suffix = _PAGE.split("@@DATA@@")
    return prefix.replace("@@TITLE@@", escape(plan["title"])) + payload.replace("<", r"\u003c") + suffix


_PAGE = r"""<!doctype html>
<html lang="en">
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; base-uri 'none'; form-action 'none'">
<title>@@TITLE@@ · Underworks</title>
<style>
:root{color-scheme:dark;--paper:#f5e9d3;--dim:#b7c4bf;--mint:#86d7c4;--rust:#ffba76;--red:#ff8876;
--line:#304345;--well:#101d21;--mono:ui-monospace,Consolas,monospace}
*{box-sizing:border-box}body{margin:0;background:#0b1519;color:var(--paper);font:15px/1.5 "Segoe UI",system-ui,sans-serif;overflow-wrap:anywhere}
main{max-width:1580px;margin:auto;padding:22px clamp(16px,3.5vw,65px) 42px}
header,.tools,.row,.key,footer,.tabs,.brand,.meta{display:flex;align-items:center;gap:12px;flex-wrap:wrap}
header,.tools,.row,footer{justify-content:space-between}
header{border-bottom:1px solid var(--line);padding:0 0 17px}
.brand,.caption,.tag,h2,.meta,footer{font:600 12px/1.5 var(--mono);letter-spacing:.11em;text-transform:uppercase}
.brand{color:var(--rust);letter-spacing:.16em}.brand span{color:var(--dim);font-weight:400}
.tag{border:1px solid #786043;padding:4px 10px;color:var(--rust);border-radius:3px}
h1{font:normal clamp(32px,3.3vw,54px)/1.14 Georgia,serif;letter-spacing:-.025em;margin:25px 0 8px}
p{margin:0;color:var(--dim)}#hook{max-width:86ch;font-size:16px;text-wrap:pretty}
.layout{display:grid;grid-template-columns:minmax(0,1fr) minmax(308px,28%);align-items:start;gap:20px;margin-top:24px}
section,aside{border:1px solid var(--line);border-radius:8px;overflow:hidden;background:var(--well)}
.tools{padding:12px 16px;gap:8px}.tabs{gap:3px;padding:3px;border-radius:6px;background:#0a1418}
button,select{font:600 14px/1.35 "Segoe UI",system-ui,sans-serif;color:var(--dim);cursor:pointer;
border:1px solid transparent;background:transparent;border-radius:4px;min-height:34px;padding:6px 12px}
button[aria-pressed=true]{color:#101d21;background:var(--mint)}button:hover,select:hover{border-color:#6aa89b;color:white;background:#22433f}
button:focus-visible,select:focus-visible,input:focus-visible{outline:2px solid var(--rust);outline-offset:2px}
#rotate,select{border-color:#3b5050;background:#132528}select{max-width:100%;padding-right:6px}
.plate{position:relative;background:radial-gradient(ellipse,#23393a88,transparent 74%),linear-gradient(#50767b13 1px,transparent 1px),
linear-gradient(90deg,#50767b13 1px,transparent 1px),#0c191e;background-size:auto,24px 24px,24px 24px,auto;
border-block:1px solid var(--line);isolation:isolate}
canvas{width:100%;display:block;aspect-ratio:1.59;cursor:crosshair;touch-action:manipulation}
.caption{color:var(--dim);letter-spacing:.055em;font-weight:400}
.plate .caption{position:absolute;left:15px;top:12px;pointer-events:none}
#north{position:absolute;right:16px;top:12px;color:var(--mint);font:600 15px var(--mono)}
.key{padding:13px 17px;gap:8px 18px;font-size:13px;color:var(--dim)}
#slice{margin-left:auto;display:flex;gap:8px;align-items:center}#height{width:100px;accent-color:var(--mint)}
.dot{display:inline-block;width:10px;height:10px;background:currentColor;border-radius:50%;margin-right:6px}
i{color:var(--mint)}.orange{color:var(--rust)}.red{color:var(--red)}.white{color:#fff8e0}
.readout{padding:14px 17px;border-top:1px solid var(--line)}#bayinfo{font-size:14px;margin-top:6px}
.meta{margin-top:16px;letter-spacing:.02em;font-weight:400;gap:8px 20px;color:var(--dim)}
h2{margin:0;color:var(--mint)}.card{padding:17px 18px}.card+.card{border-top:1px solid var(--line)}
.card p{font-size:14px;margin-top:6px}.list{display:grid;gap:5px;margin-top:13px}
.item{display:flex;width:100%;align-items:center;text-align:left;gap:10px;padding:7px 8px;
background:#192a2e;border:1px solid #24383b;font-weight:500;color:var(--paper)}
.item.active{border-color:var(--rust);background:#332c25}.item .badge{border:1px solid currentColor;border-radius:50%;
width:23px;flex:none;text-align:center;font:600 13px/21px var(--mono)}
.item .ref{margin-left:auto;font:13px var(--mono);color:var(--dim)}.item span{overflow-wrap:anywhere}
.item small{display:block;font-size:12px;color:var(--dim);line-height:1.45}
#plaque{font:italic 16px/1.45 Georgia,serif;color:var(--rust);margin:13px 0 0;padding-left:12px;border-left:2px solid #8a6446;overflow-wrap:anywhere}
#path{margin-top:10px}#waves button{padding-inline:10px;min-height:29px}
footer{margin-top:22px;color:var(--dim);text-transform:none;letter-spacing:0;font-weight:400;line-height:1.6}
@media(max-width:950px){.layout{grid-template-columns:1fr}aside{display:grid;grid-template-columns:1fr 1fr}
.card+.card{border:0;border-left:1px solid var(--line)}.card:last-child{grid-column:1/-1;border-top:1px solid var(--line)}}
@media(max-width:600px){.brand{font-size:11px;gap:7px}.brand span{display:none}.tools{padding:8px}
button,select{font-size:13px;padding:5px 8px}canvas{aspect-ratio:1.16}aside{display:block}.card+.card{border-top:1px solid var(--line)}
.caption{font-size:10px}.tools .tabs{flex:auto}.tools .tabs button{flex:1}.key{gap:6px 12px}#hook{font-size:15px}}
</style>
<main>
<header><div class="brand"><svg width="29" height="29" viewBox="0 0 30 30" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
<path d="M2 27V11l8-8h10l8 8v16H2Zm6 0V13l5-5h4l5 5v14M2 17h6m14 0h6M15 3v5M6 7l5 4m13-4-5 4"/>
<path d="M12 22l3-4 3 4" stroke="#86d7c4"/></svg>Copperline <span>/ &nbsp; Underworks</span></div>
<div class="tag">Candidate · Room review</div></header>
<h1>@@TITLE@@</h1><p id="hook"></p>
<div class="layout"><div>
<section aria-label="Structure inspector">
<div class="tools"><div class="tabs" id="views"><button>Cutaway</button><button>Floor plan</button><button>Roof</button></div>
<button id="rotate" title="Rotate a quarter turn clockwise">↻ &nbsp; Rotate</button></div>
<div class="plate"><canvas id="map" aria-label="Compiled room. Select a bay here or in the list below."></canvas>
<span class="caption" id="level"></span><span id="north"></span></div>
<div class="key"><span><i class="dot"></i>Entry</span><span><i class="dot orange"></i>Relay</span><span><i class="dot red"></i>Guard</span>
<span><i class="dot white"></i>Seal</span><span id="routeKey"></span>
<label id="slice" class="caption" for="height">Cut height <input type="range" id="height" min="0" max="12" value="2"></label></div>
<div class="readout"><div class="row"><label class="caption" for="bays">Inspect bay</label><select id="bays"></select></div>
<p id="bayinfo"></p></div>
</section><div class="meta" id="metrics"></div>
</div>
<aside><div class="card"><h2>Relay puzzle</h2><p id="rule"></p><div class="list" id="levers"></div>
<div id="plaque"></div></div>
<div class="card"><div class="row"><h2>Guard waves</h2><div class="tabs" id="waves"></div></div><p id="warning"></p>
<div class="list" id="roster"></div></div>
<div class="card"><h2>Strongroom</h2><p id="lock"></p>
<div class="list"><button class="item" id="gate"></button><button class="item" id="treasury"></button></div>
<p id="path" aria-live="polite"></p></div>
</aside></div>
<footer>Compiled block preview · Full cubes stand in for shaped blocks. Verify clearance, lighting and combat in the Proving Ground.</footer>
</main>
<script type="application/json" id="source">@@DATA@@</script>
<script>
"use strict";
const $=id=>document.getElementById(id), {plan,size,blocks,materials,seal,signal,checks}=JSON.parse($("source").textContent);
const [W,H,D]=size, canvas=$("map"), ctx=canvas.getContext("2d"), controls=plan.puzzle.controls;
const node=(tag,label,cls="")=>{const n=document.createElement(tag);n.className=cls;n.textContent=label;return n};
const center=id=>[4+8*(id.charCodeAt(0)-65),5+10*(Number(id[1])-1)];
const absolute=(offset,fallback)=>offset&&seal?[seal[0]+offset[0],seal[1]+offset[2]]:fallback;
const treasure=Symbol("treasury"), start=checks.treasury_route?.[0]||center("A2");
const gateMin=absolute(signal.gate?.min,[32,14]),gateMax=absolute(signal.gate?.max,[32,16]);
const bays=[...plan.bays,{cell:"E2",name:"Strongroom",feature:"survey seal",roof:"locked"}].sort((a,b)=>a.cell.localeCompare(b.cell));
const rules={sequence:"Raise each lever in the order shown.",all:"Raise every lever, in any order.",
    quiet_last:"Raise all but the last lever. Leave the final one off."};
$("hook").textContent=plan.hook;$("rule").textContent=rules[plan.puzzle.rule];
$("plaque").textContent="“"+plan.puzzle.inscription.join(" / ")+"”";
$("lock").textContent=checks.locked_before_win?"Clear the puzzle and all waves to open the bars. On Peaceful, show the compass through the slit beside the gate.":"Check the gate before rehearsal.";
for(const label of [size.join(" × ")+" blocks", plan.bays.length+" bays",plan.links.length+" openings",plan.palette+" palette"])
    $("metrics").append(node("span",label));
let view=0, turn=0, wave=0, route="", selected="", scale, px, py, hits=[];
const paints=[
 [/froglight|shroomlight|glowstone|lantern|redstone_lamp|torch/,"#ffd594"],[/lava|magma/,"#ff8c43"],
 [/water/,"#3888ac"],[/oxidized|prismarine/,"#408f86"],[/weathered/,"#6ca58a"],[/exposed/,"#b17c5b"],
 [/copper/,"#d38958"],[/chiseled_tuff|andesite/,"#9ca69c"],[/tuff/,"#6c8581"],[/blackstone/,"#494353"],
 [/deepslate_tiles/,"#404d57"],[/deepslate/,"#5b6975"],[/nether_brick/,"#8d4643"],[/calcite|quartz|bone/,"#e6d8bf"],
 [/basalt/,"#59606c"],[/sandstone/,"#cea574"],[/gold|bell/,"#e9b451"],[/glass/,"#89c5c6"],
 [/bricks/,"#83868b"],[/wood|log|oak|spruce|barrel|planks|sign/,"#9c6e4b"],[/chain|iron_bars/,"#657584"],
 [/iron/,"#c7ccd0"],[/vault/,"#ffe5af"],[/stone/,"#8f9498"]
];
const colors=materials.map(name=>parseInt((paints.find(([re])=>re.test(name))?.[1]||"#898181").slice(1),16));
const shade=(n,f)=>"rgb("+[16,8,0].map(k=>Math.round(((n>>k)&255)*f)).join(",")+")";
function axis(x,z){return [[x,z],[-z,x],[-x,-z],[z,-x]][turn]}
function project(x,z,y=0){
    const [a,b]=axis(x-W/2,z-D/2);
    return view===1?[px+a*scale,py+b*scale]:[px+(a-b)*scale,py+((a+b)*.50-y*1.12)*scale];
}
function face(points,fill,stroke,width=1){
    ctx.beginPath();for(const p of points)ctx.lineTo(...p);ctx.closePath();
    if(fill){ctx.fillStyle=fill;ctx.fill()}if(stroke){ctx.lineWidth=width;ctx.strokeStyle=stroke;ctx.stroke()}
}
const plane=(x,z,w,d,y)=>[[x,z],[x+w,z],[x+w,z+d],[x,z+d]].map(p=>project(...p,y));
function draw(){
    const box=canvas.getBoundingClientRect(),w=box.width,h=box.height,ratio=Math.min(2,window.devicePixelRatio||1);
    canvas.width=w*ratio;canvas.height=h*ratio;ctx.scale(ratio,ratio);
    const top=Number($("height").value), ext=W+D, flat=view===1;
    scale=flat?Math.min((w-36)/(turn%2?D:W),(h-68)/(turn%2?W:D)):Math.min((w-28)/ext,(h-54)/(ext*.50+1.12*(top+1)));
    px=w/2;py=h/2+8+(flat?0:scale*top*.56);
    $("level").textContent=(flat?"Plan":view===2?"Full height":"Section")+" · Y 0–"+top;
    $("north").textContent=["↗","↘","↙","↖"][turn]+" N";
    if(flat)$("north").textContent=["↑","→","↓","←"][turn]+" N";
    const visible=new Map(), voxels=[];
    for(const [x,y,z,m] of blocks){
        if(y>top)continue;
        if(route===treasure&&materials[m]==="minecraft:iron_bars"&&x>=gateMin[0]&&x<=gateMax[0]&&z>=gateMin[1]&&z<=gateMax[1])continue;
        const [a,b]=axis(x+.5,z+.5);
        const key=a+","+b, voxel={x,y,z,m,a,b};
        if(!visible.has(key))visible.set(key,[]);
        visible.get(key)[y]=voxel;
        voxels.push(voxel);
    }
    // Draw individual exposed faces so the slit, clerestory, arches and headroom stay visible.
    voxels.sort((a,b)=>a.a+a.b+a.y-b.a-b.b-b.y);
    for(const {x,y,z,m,a,b} of voxels){
        const light=(flat && y>0 ? .6 : 1)*(.96+((x*17+z*31+y*5)%13)*.006);
        if(!flat){
            const origin=project(x+.5,z+.5,y+1);
            const l=[origin[0]-scale,origin[1]],r=[origin[0]+scale,origin[1]],c=[origin[0],origin[1]+scale*.5];
            for(const [u,v,p,brightness] of [[a+1,b,r,.64],[a,b+1,l,.8]]){
                const delta=1.12*scale;
                if(!visible.get(u+","+v)?.[y])face([p,c,[c[0],c[1]+delta],[p[0],p[1]+delta]],shade(colors[m],light*brightness),"#07111444",.58);
            }
        }
        if(!visible.get(a+","+b)[y+1])face(plane(x,z,1,1,y+1),shade(colors[m],light),"#0b191e55",.6);
    }
    hits=[];
    for(const bay of bays){
        const [x,z]=center(bay.cell), [a,b]=axis(x+.5,z+.5);
        const elevation=top>2?(visible.get(a+","+b)?.length||1):1;
        const poly=plane(x-3.5,z-4.5,8,10,elevation+.08);
        hits.push([poly,bay.cell]);if(selected===bay.cell)face(poly,"#ffd58122","#ffd581",2);
    }
    const path=route===treasure?checks.treasury_route:Array.isArray(checks.routes?.[route])?checks.routes[route]:null;
    const title=route===treasure?"Treasury":route==="Seal"?"Peaceful compass":route;
    $("routeKey").textContent=path&&view!==2?"━  "+title+" path":"";
    $("path").textContent=path?title+" · "+(path.length-1)+" steps from the foyer. "+(view===2?"Switch to Cutaway to see the route.":"Select again to hide."):"Select a relay or a strongroom route to trace the checked path.";
    if(path&&view!==2){
        ctx.beginPath();for(const [x,z] of path)ctx.lineTo(...project(x+.5,z+.5,1.2));
        ctx.lineJoin="round";ctx.lineCap="round";ctx.strokeStyle="#172526";ctx.lineWidth=5;ctx.stroke();
        ctx.strokeStyle="#fff6d1";ctx.lineWidth=2.6;ctx.stroke();
        const [x,z]=path.at(-1),[u,v]=project(x+.5,z+.5,1.2);
        ctx.beginPath();ctx.arc(u,v,4,0,Math.PI*2);ctx.fillStyle="#fff6d1";ctx.fill();
        ctx.strokeStyle="#172526";ctx.lineWidth=1.5;ctx.stroke();
    }
    if(view===2)return;
    function marker([x,z],label,color){
        const [u,v]=project(x+.5,z+.5,1.45), r=Math.min(13,Math.max(7,scale*.95));
        ctx.fillStyle="#0c171a";ctx.beginPath();ctx.arc(u,v,r+2,0,2*Math.PI);ctx.fill();
        ctx.fillStyle=color;ctx.beginPath();ctx.arc(u,v,r,0,2*Math.PI);ctx.fill();
        ctx.fillStyle="#10191e";ctx.font="bold "+Math.round(r*1.18)+"px Consolas,monospace";
        ctx.textAlign="center";ctx.textBaseline="middle";ctx.fillText(label,u,v+.6);
    }
    marker(start,"↳","#86d7c4");if(seal)marker(seal,"◆","#fff8e0");
    controls.forEach(({cell},i)=>{const [x,z]=center(cell);marker(absolute(signal.inputs?.[i]?.offset,[x-2,z+2]),i+1,"#ffba76")});
    plan.waves[wave].cast.forEach(({post},i)=>marker(absolute(signal.waves?.[wave]?.guards?.[i]?.offset,center(post)),String.fromCharCode(65+i),"#ff8876"));
}
function select(id,keepRoute=false){
    if(!keepRoute){
        document.querySelectorAll(".item").forEach(b=>b.classList.remove("active"));route="";
    }
    selected=id;$("bays").value=id;
    const bay=bays.find(b=>b.cell===id);
    $("bayinfo").textContent=bay?(id==="E2"?"Survey seal · Beyond the D2 gate":bay.roof+" roof · "+bay.feature+" · "+
        (plan.links.filter(link=>link.split("-").includes(id)).map(link=>link.split("-").find(c=>c!==id)).join(", ")||"no links")+
        (id==="D2"?" · gate to E2":"")):"Select a bay on the drawing or choose one above.";
    draw();
}
function item(button,badge,color,title,sub,cell,key){
    const label=node("span",title);if(sub)label.append(node("small",sub));
    button.append(node("span",badge,"badge "+color),label,node("span",cell,"ref"));
    button.onclick=()=>{
        const was=button.classList.contains("active");
        document.querySelectorAll(".item").forEach(b=>b.classList.remove("active"));
        button.classList.toggle("active",!was);route=was?"":key;
        if(view===2)setView(0);select(was?"":cell,true);
    };
}
function setView(i,resetHeight=true){
    if(resetHeight)$("height").value=i===2?H-1:2;
    view=i;[...$("views").children].forEach((b,j)=>b.setAttribute("aria-pressed",i===j));draw();
}
function setWave(i){
    wave=i;[...$("waves").children].forEach((b,j)=>b.setAttribute("aria-pressed",i===j));
    const w=plan.waves[wave];
    $("warning").textContent="Wave "+(wave+1)+" · "+(w.warning/20)+" s warning · "+w.cast.length+(w.cast.length===1?" guard":" guards");
    $("roster").replaceChildren();
    w.cast.forEach(({name,role,post},j)=>{
        const b=node("button","","item");item(b,String.fromCharCode(65+j),"red",name,role,post,"");$("roster").append(b);
    });
    draw();
}
for(const [i,c] of controls.entries()){
    const b=node("button","","item");item(b,i+1,"orange",c.label,plan.puzzle.rule==="quiet_last"&&i===controls.length-1?"Leave off":"",c.cell,c.label);
    $("levers").append(b);
}
item($("gate"),"◆","white","Peaceful compass","Through the slit · gate closed","D2","Seal");
item($("treasury"),"↗","white","Treasury","After victory · gate open","E2",treasure);
$("bays").append(new Option("All bays",""));
for(const b of bays)$("bays").append(new Option(b.cell+"  ·  "+b.name,b.cell));
$("bays").onchange=e=>select(e.target.value);
$("height").max=H-1;
$("height").oninput=()=>setView(view===1?1:Number($("height").value)===H-1?2:0,false);
[...$("views").children].forEach((b,i)=>b.onclick=()=>setView(i));
plan.waves.forEach((_,i)=>{const b=node("button",i+1);b.onclick=()=>setWave(i);$("waves").append(b)});
$("rotate").onclick=()=>{turn=(turn+1)%4;draw()};
canvas.onclick=e=>{
    const box=canvas.getBoundingClientRect(),x=e.clientX-box.left,y=e.clientY-box.top;
    for(const [poly,id] of hits){
        const region=new Path2D();for(const p of poly)region.lineTo(...p);region.closePath();
        if(ctx.isPointInPath(region,x*canvas.width/box.width,y*canvas.height/box.height)){select(selected===id?"":id);return}
    }
    select("");
};
new ResizeObserver(draw).observe(canvas);setView(0);setWave(0);select("");
</script>
</html>
"""
