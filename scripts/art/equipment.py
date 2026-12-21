from PIL import Image,ImageDraw
from pathlib import Path
import json
r=Path('coppermine/src/main/resources/assets/coppermine');(r/'textures/item').mkdir(parents=True,exist_ok=True)
for name in ['spring_cell','spring_cell_matrix','spring_cell_core','spring_anklet','survey_lens','armor_laminate','flight_governor','spring_expander','rotor_harness']:
 im=Image.new('RGBA',(16,16));d=ImageDraw.Draw(im);edge='#292c2b';steel='#6c7e83';brass='#c69341';light='#f2d18b';copper='#bb744b'
 if name.startswith('spring_cell'):
  tier=['spring_cell','spring_cell_matrix','spring_cell_core'].index(name);c=[copper,brass,'#b7c5c9'][tier]
  d.rectangle((3,2,12,14),fill=edge);d.rectangle((4,3,11,13),fill=steel);d.rectangle((2,1,13,3),fill=c);d.rectangle((2,12,13,14),fill=c)
  d.rectangle((5,4,10,11),fill='#343d3d')
  for y in range(5,12,2):d.line((5,y,10,y-1),fill=light,width=1)
  d.rectangle((6,0,9,1),fill=brass);d.point((11,4),fill=light)
 elif name=='rotor_harness':
  d.rectangle((5,7,11,14),fill=edge);d.rectangle((6,8,10,13),fill=copper);d.rectangle((4,9,5,13),fill=brass);d.line((8,2,8,8),fill=steel,width=2);d.line((1,3,14,3),fill=edge,width=2);d.rectangle((2,2,6,3),fill=light);d.rectangle((10,2,14,3),fill=light);d.rectangle((7,1,9,4),fill=brass);d.rectangle((7,10,9,12),fill=steel)
 elif name=='spring_anklet':
  d.rounded_rectangle((2,3,13,13),radius=3,fill=edge);d.rounded_rectangle((3,4,12,12),radius=3,fill=brass);d.rectangle((5,5,10,10),fill=(0,0,0,0));d.rectangle((2,7,5,10),fill=steel);d.rectangle((3,8,4,9),fill=light)
 elif name=='survey_lens':
  d.polygon([(3,11),(5,13),(12,6),(10,4)],fill=brass);d.ellipse((7,1,15,9),fill=edge);d.ellipse((8,2,14,8),fill=light);d.ellipse((9,3,13,7),fill='#74cad0');d.point((10,4),fill='white')
 else:
  d.polygon([(7,1),(14,4),(13,12),(7,15),(1,11),(2,4)],fill=edge);d.polygon([(7,2),(13,5),(12,11),(7,13),(2,10),(3,5)],fill=copper if name=='armor_laminate' else brass);d.rectangle((5,5,10,10),fill=steel);d.rectangle((6,6,9,9),fill=light)
 im.save(r/'textures/item'/f'{name}.png');(r/'models/item'/f'{name}.json').write_text(json.dumps({'parent':'minecraft:item/generated','textures':{'layer0':f'coppermine:item/{name}'}},indent=2)+'\n')

# Fittings have their own editable silhouettes; keep a full equipment rebuild consistent.
import runpy
runpy.run_path('scripts/art/equipment_fittings.py', run_name='__main__')
