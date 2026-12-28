"""Verify only the filtered synthetic receipts. No client, server or save access."""
from collections import Counter
from pathlib import Path
import json

HERE=Path(__file__).resolve().parent
LIVE=HERE/"receipts/live"
ROUTE=HERE.parent/"armor-order-740/receipts"
CHEST="coppermine:clockwork_chestplate"
STOCK=["minecraft:quartz","minecraft:quartz_block","coppermine:compressed_quartz_1","minecraft:netherite_ingot"]


def require(ok,label):
    if not ok:
        raise ValueError(label)


def history(phase):
    names=(ROUTE/"materials.txt").read_text().splitlines()
    turns=[s.split() for s in (ROUTE/"turns.rows").read_text().splitlines() if s.startswith("reverse-single ")]
    require(len(names)==14 and len(turns)==382,"route")
    paid=Counter()
    cost=0
    for row in turns[:117 if phase else 102]:
        k=names[int(row[2])]
        require(paid[k]==int(row[3]),"position")
        price=int(row[6])
        if price:
            require(price==1+(paid[k]+1)//2,"price")
            cost+=price
            paid[k]+=1
        require(int(row[7])==sum(paid.values()),"credits")
    require((cost,paid[STOCK[0]])==((366,6) if phase else (295,5)),"route cost")
    return paid


def stock(n):
    # Start with 16 loose, four blocks, four compressed and five netherite.
    # Spend loose first. Only the final two cases return loose change.
    return [16-4*min(2,n)+5*max(0,n-4),4-min(2,max(0,n-2)),4-max(0,n-4),5]


def verify_disk(phase,saved):
    paid=history(phase)
    require(saved.keys()=={"phase","health","inventory"} and saved["phase"]==phase and saved["health"]==20,"record")
    slots=set()
    ids=set()
    items=Counter()
    for stack in saved["inventory"]:
        slot=stack["Slot"]
        require(0<=slot<36 and slot not in slots,"slot")
        slots.add(slot)
        if stack["id"]==CHEST:
            ident=stack["components"]["minecraft:custom_data"]["CopperEquipment"]["Id"]
            i=ident[-1]
            require(i not in ids and 7601<=i<=7606,"duplicate or replacement")
            ids.add(i)
            gear=dict(Id=[0,740,0,i],Investments=paid,Protection=2304,CoreTier=3,Core=STOCK[3],
                      ArmorCredits={k:[0,v] for k,v in paid.items()})
            match=dict(Slot=slot,id=CHEST,count=1,components={"minecraft:custom_data":{"CopperEquipment":gear},
                       "minecraft:max_damage":2409 if phase else 2311})
            require(json.dumps(stack,sort_keys=True)==json.dumps(match,sort_keys=True),"gear")
        else:
            require(stack["id"] in STOCK and stack.keys()=={"id","count","Slot"} and 1<=stack["count"]<=64,"stock")
            items[stack["id"]]+=stack["count"]
    require(len(ids)==6 and [items[k] for k in STOCK]==stock(phase*6),"stopped counts")


def token(revision,shift):
    require(0<revision<(1<<29)-64,"revision")
    return ((1<<30)|(shift<<29)|(64+revision))


def verify(phase,rows,inputs,saved):
    verify_disk(phase,saved)
    records=iter(rows)

    def read(label,size):
        parts=next(records,"").split()
        require(len(parts)==size+1 and parts[0]==label,f"expected {label}, got {parts}")
        return parts[1:]

    def audit(label,i,where,tender,n,stage):
        fields=read(label,12)
        want=[i,where,tender,*stock(n),n,(102,115,116)[stage],5+int(stage==2),
              (89,93,94)[stage],2311 if not stage else 2409]
        require(fields==list(map(str,want)),f"{label} case {i} balances")
        loose,blocks,compressed,_=stock(n)
        require(loose+4*blocks+9*compressed==68-4*n,"conservation")

    audit("initial",0,"bag",0,0,0)
    audit("ready",0,"bag",0,0,phase)
    require(len(inputs)==6,"six clicks")
    menus=set()
    points=set()
    for i,click in enumerate(inputs):
        k=i//2
        shift=i%2
        expected=STOCK[k]
        count=8 if k==0 else 2
        bill=(4 if not k else 1)*phase
        extra=5 if k==2 and phase else 0
        audit("offer",i,"placed",count,i*phase,phase)
        number,menu,revision,button,mode,tender,*fields=read("quote",13)
        menu,revision,button=map(int,(menu,revision,button))
        require(0<menu<=100 and menu not in menus and number==str(i) and mode==str(bool(shift)).lower()
                and button==token(revision,shift) and tender==expected,"quoted action")
        menus.add(menu)
        require(list(map(int,fields))==[2 if phase else 11,bill,bill,extra,extra,0,94 if phase else 0],"terms")
        index,gesture,x,y,item,qty,before,after=click.split()
        require((index,gesture,item,qty,before,after)==(str(i),"shift" if shift else "normal",
                expected,str(count),CHEST if phase else "-","-"),"input")
        points.add((int(x),int(y)))
        if not phase:
            audit("refused",i,"placed",count,0,0)
        else:
            audit("paid",i,"bag" if shift else "cursor",count-bill,i+1,2)
            for label in ("seventh","repeat"):
                audit(label,i,"placed",count-bill,i+1,2)
            for label in ("replacement","stale"):
                audit(label,i,"placed",5,i+1,2)
            case,container,old,refused,live,stale,fresh=map(int,read("tokens",7))
            require((case,container,old,stale)==(i,menu,revision,button)
                    and old<refused<live and fresh==token(live,shift),"replay")
        audit("closed",i,"bag",0,(i+1)*phase,2*phase)
    audit("seal",6,"bag",0,6*phase,2*phase)
    require(len(points)==1 and not list(records),"unexpected input or extra action")


def dataset(phase):
    return ((LIVE/f"{phase}.rows").read_text().splitlines(),(LIVE/f"{phase}.inputs").read_text().splitlines(),
            json.loads((LIVE/f"{phase}.json").read_text()))


if __name__=="__main__":
    for phase in (0,1):
        verify(phase,*dataset(phase))
        print("checked",phase,"six clicks and stopped custody")
