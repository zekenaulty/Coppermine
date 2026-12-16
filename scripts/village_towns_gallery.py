from pathlib import Path
import argparse
import json
import shutil
cli=argparse.ArgumentParser(description="Write a local fort-town planning grid with optional Minecraft captures.")
cli.add_argument("out",type=Path)
cli.add_argument("--photos",type=Path)
args=cli.parse_args()
out=args.out
styles=json.loads((Path(__file__).resolve().parents[1]/"docs/village-studio/towns.json").read_text())
rows=[]
for style in ("highland","river","crown"):
    for step in range(1,5):
        data=json.loads((out/f"{style}_{step}.json").read_text())
        data.update(style=style,spec=styles[style],photo=[])
        for key in ("fort","annex"):
            if not args.photos:
                continue
            pic=args.photos/f"{key}{len(rows)}.png"
            if pic.exists():
                if pic.resolve()!=(out/pic.name).resolve():
                    shutil.copyfile(pic,out/pic.name)
                data["photo"].append(pic.name)
        rows.append(data)
html="""<!doctype html><html lang=en><meta charset=utf-8><meta name=viewport content="width=device-width, initial-scale=1"><title>Fort towns · Copperline</title>
<style>
*{box-sizing:border-box}body{background:#122322;color:#f1ebdc;max-width:1400px;margin:auto;padding:3vw;font:16px/1.45 system-ui}h1,h2{font:normal 42px Georgia;margin:.25em 0}h2{font-size:28px}a,small{color:#e8c493}small{letter-spacing:.14em}
button{font:inherit;color:inherit;background:none;border:1px solid #557570;border-radius:6px;padding:9px 17px;cursor:pointer}button.on,button:hover{background:#e8c493;color:#122322}nav,header{display:flex;gap:8px;flex-wrap:wrap;align-items:center;margin:12px 0}header{justify-content:space-between}section{display:grid;grid-template-columns:1.1fr 1fr;gap:3vw;margin-top:24px}#map{width:100%;aspect-ratio:1;position:relative;background:#223f38;border-radius:6px;padding:0;align-self:start}
#map button{position:absolute;border-radius:3px;padding:0;line-height:1.05;font-size:clamp(10px,1.1vw,17px);border:2px solid #223f38;background:#536b5e}
#map button.revised{background:#8a5e42}#map button.added{background:#317978}#map button:hover,#map button:focus{background:#ecc48d;color:#142422}#map button.tower{border-radius:50%;box-shadow:inset 0 0 0 2px #e8c493}
img{width:100%;border-radius:5px}#info{background:#203732;padding:14px 20px;margin:18px 0;border-left:3px solid #e8c493}p{color:#cad7ce}strong{color:white}#shots{display:grid;gap:12px}footer{padding:25px 0;color:#a1b8ae}@media(max-width:760px){section{grid-template-columns:1fr}}
</style>
<header><div><small>COPPERLINE &nbsp; · &nbsp; ASTRA 6.3</small><h1>Fort towns</h1></div><a href="towns.zip">Structure pack ↓</a></header>
<nav id=names></nav><nav id=steps></nav>
<section><div><div id=map></div><p>Teal · new &nbsp; Copper · revised &nbsp; Sage · retained &nbsp; Ring · service tower</p></div>
<div><small id=label></small><h2 id=age></h2><div id=detail></div><div id=info></div><div id=shots></div></div></section>
<footer>Planning grid, north up. Select a plot or wall tile to inspect it. Minecraft captures show the disposable island studies. Ocean terrain is shown without a surrounding sea.</footer>
<script>
const plans=DATA, el=id=>document.getElementById(id);
let s=2,a=3
function buttons(id,labels,chosen,select){
 el(id).replaceChildren()
 labels.forEach((name,i)=>{let b=document.createElement('button');b.textContent=name;b.className=i===chosen?'on':'';b.onclick=()=>{select(i);draw()};el(id).append(b)})
}
function draw(){
 buttons('names',[0,4,8].map(i=>plans[i].name),s,i=>s=i)
 buttons('steps',['I · Homestead','II · First court','III · Outer wall','IV · Double circuit'],a,i=>a=i)
 const id=s*4+a,row=plans[id],count=Object.keys(row.layout).filter(k=>k.startsWith('wall_')).length
 el('label').textContent='VIEW '+id+'   /   '+row.style.toUpperCase()
 el('age').textContent=row.age
 el('detail').innerHTML='<p>'+count+' wall tiles · '+(Object.keys(row.layout).length-count)+' buildings · '+row.preserved.toLocaleString()+' retained blocks</p><a href="'+row.style+'_'+(a+1)+'.json">Stage manifest ↗</a>'
 el('shots').innerHTML=row.photo.map(pic=>'<a href="'+pic+'"><img src="'+pic+'" alt="'+row.name+' Minecraft review"></a>').join('')
 el('map').replaceChildren()
 for(const [key,lot] of Object.entries(row.layout)){
  const wall=key.startsWith('wall_'),b=document.createElement('button'),t=lot.template,role=row.spec.towers[t.replace('_tower','')],x=lot.origin[0],z=lot.origin[2],state=row.added.includes(key)?'added':row.revised.includes(key)?'revised':'retained'
  b.style.cssText='left:'+x/1.95+'%;top:'+z/1.95+'%;width:'+(wall?13:45)/1.95+'%;height:'+(wall?13:39)/1.95+'%'
  b.className=state+(role?' tower':'')
  b.title=t.replaceAll('_',' ')+' · '+(role?role.role:state)
  b.textContent=wall?(role?role.role[0].toUpperCase():t==='watermill'?'⚙':t.endsWith('gate')?'∩':''):( {stars:'Observatory',mayor:'Residence',townhall:'Town hall'}[key]||key[0].toUpperCase()+key.slice(1))
  b.onclick=()=>el('info').textContent=b.title+'  ·  '+[state,'x '+x+' · z '+z,lot.turns*90+'°',role?role.shape+' · '+role.cap:key==='barracks'?row.spec.commons:''].filter(Boolean).join(' / ')
  el('map').append(b)
  if(key==='barracks')b.click()
 }
}
draw()
</script></html>"""
(out/'index.html').write_text(html.replace("DATA",json.dumps(rows).replace("<",r"\u003c")),encoding='utf8')
