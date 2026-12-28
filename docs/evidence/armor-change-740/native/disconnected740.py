"""Read the marked, empty, dedicated server after client loss. Never modify or move stock."""
from join740 import Path,owner,require,rcon

server=Path('runs/qa-server-quote').resolve()
require((server/'.mcbotty-disposable').is_file() and (server/'native-740/permission').is_file(),'profile')
owner(server,rcon.server_process(server))
r=rcon.Rcon.for_server(server,timeout=180)
cmd=r.command
require('740750' in cmd('seed') and cmd('list').startswith('There are 0 of a max of '),'world')
import re
base="type=item,x=800,y=99,z=320,dx=15,dy=7,dz=15"
rows=[]
for item in ["minecraft:copper_block","coppermine:clockwork_chestplate"]:
    clause=base+',nbt={Item:{id:"'+item+'"}}'
    require("count: 1" in cmd("execute if entity @e["+clause+"]"),"one "+item)
    row=[item]
    for field in ("Item.count","Age","PickupDelay","Pos"):
        a=cmd("data get entity @e["+clause+",limit=1] "+field).split("following entity data: ")[-1].strip()
        require(re.fullmatch(r"[-0-9dsb., \[\]]+",a),"nonnumeric")
        row.append(field+"="+a)
    rows.append(" ".join(row))
    print(rows[-1])
require("count: 2" in cmd("execute if entity @e["+base+"]"),"unexpected count")
with Path("receipts/dropped.rows").open("x") as out:
    print(*rows,sep="\n",file=out)
import uuid
def field(item,name):
    clause=base+',nbt={Item:{id:"'+item+'"}},limit=1'
    return cmd("data get entity @e["+clause+"] "+name).split("following entity data: ")[-1].strip()
def uuid_of(array):
    require(array.startswith("[I;"),"identity")
    return str(uuid.UUID(bytes=b''.join(int(v).to_bytes(4,"big",signed=True) for v in re.findall(r"-?\d+",array))))
plate="coppermine:clockwork_chestplate"
itemid=uuid_of(field(plate,'Item.components."minecraft:custom_data".CopperEquipment.Id'))
require(itemid==(server/"native-740/remove.id").read_text(),"piece")
actor=(server/"native-740/actor").read_text()
facts=[]
for item in ("minecraft:copper_block",plate):
    owner_tag=field(item,"Owner")
    thrower=field(item,"Thrower")
    def relation(tag):
        if not tag.startswith("[I;"): return "absent" if "Found no elements" in tag else "unknown"
        return "self" if uuid_of(tag)==actor else "other"
    facts.append(item+" owner="+relation(owner_tag)+" thrower="+relation(thrower)+(" original_id=matched" if item==plate else ""))
with Path("receipts/identity.rows").open("x") as out:
    print(*facts,sep="\n",file=out)
print(*facts,sep="\n")
