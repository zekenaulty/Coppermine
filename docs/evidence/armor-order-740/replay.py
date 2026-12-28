"""Independent check of every ordinary, batch and refused offer on the ten recorded paths."""
from collections import Counter
from dataclasses import dataclass
from pathlib import Path
import csv
import hashlib
import json
import math
import struct
import subprocess
import sys
import io

HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parent/"armor-candidate-740"))
import route

PIN="a607e38341687f962033e92a75f461be3734326a"
IRON="minecraft:iron_ingot"
DIA="minecraft:diamond"
NETHER="minecraft:netherite_ingot"
OLD={"coppermine:tin_ingot":10,"create:brass_ingot":9,"create:zinc_ingot":10,IRON:3}
ORIGINS=("forward","reverse","fullreverse","prepaid","both")


def require(ok,why):
    if not ok:
        raise ValueError(why)


def single(v):
    return struct.unpack("f",struct.pack("f",v))[0]


def charge(n):
    return n+n*n//4


def cost(paid):
    return sum(map(charge,paid.values()))


def falloff(n):
    return (1-.8**n)/(1-.8)


def rounded(v):
    return int(v)+(v%1>=.5)


@dataclass(frozen=True)
class Stats:
    raw_d:float
    raw_e:float
    raw_a:float
    raw_t:float
    capacity:int
    enchant:int
    armor:float
    toughness:float


# Recompute both integer outputs with exact 4/5 geometric sums. A binary
# rounding error near a half boundary must not decide a measured benefit.
SCALE=5**128
WEIGHT=[5*(SCALE-4**i*5**(128-i)) for i in range(129)]


class Model:
    def __init__(self,materials,origin):
        self.materials=materials
        self.old=OLD if origin in ("prepaid","both") else {}
        self.past={**OLD,IRON:4 if origin=="both" else 3,DIA:3} if self.old else {}
        self.paid=Counter(self.past)
        self.tier=2 if self.old else 0
        self.gains=Counter()
        self.revivals=[]
        self.refused={}
        self.projects=0
        self.shadow=0

    def stats(self,paid,tier):
        d=e=a=t=0.
        exact_d=exact_e=0
        for k in self.materials:
            m=self.materials[k]
            w=falloff(self.old.get(k,0))+(falloff(paid[k])-falloff(self.past.get(k,0)))
            exact=WEIGHT[self.old.get(k,0)]+WEIGHT[paid[k]]-WEIGHT[self.past.get(k,0)]
            exact_d+=exact*2*m.get("durability",0)
            exact_e+=exact*m.get("enchantability",0)
            d+=2*m.get("durability",0)*w
            e+=m.get("enchantability",0)*w
            a+=single(m.get("armor",0))*w
            t+=single(m.get("toughness",0))*w
        for raw,fixed in ((d,exact_d),(e,exact_e)):
            require(rounded(raw)==(2*fixed+SCALE)//(2*SCALE),"rounding boundary")
        return Stats(d,e,a,t,464+rounded(d),12+rounded(e),min(2,.6+a),min(2,.4*tier+t))

    def trial(self,k,paid,tier):
        # Compare at the same earned core. A core-only payment is eligible but
        # cannot mint stat credit. On these paths we expect no such new gap.
        spec=self.materials[k].get("core",{})
        raised=spec.get("tier",0)
        progress=tier<raised<=6 and paid[k]<spec.get("units",0) and not any(
            other!=k and m.get("core",{}).get("tier")==raised and paid[other]>=m["core"]["units"]
            for other,m in self.materials.items())
        if progress and paid[k]+1==spec["units"]:
            tier=raised
        without=self.stats(paid,tier)
        more=paid.copy()
        more[k]+=1
        with_stats=self.stats(more,tier)
        gains=[name for name in ("capacity","enchant","armor","toughness")
               if getattr(with_stats,name)>getattr(without,name)]
        require(gains or not progress,"unexpected core-only step, inspect separately")
        return more,tier,with_stats,gains,progress

    def offer(self,k,pass_no,shift):
        paid=self.paid
        tier=self.tier
        price=1+(paid[k]+1)//2
        require(price<=64,"ordinary step cannot be funded")
        left=64
        orders=[]
        while left>=1+(paid[k]+1)//2:
            charge_one=1+(paid[k]+1)//2
            more,raised,now,gains,core=self.trial(k,paid,tier)
            if not gains:
                break
            require("capacity" in gains or "enchant" in gains,"inspect defense-only purchase")
            orders.append((more,raised,now,gains,core))
            paid,tier=more,raised
            left-=charge_one
        self.shadow+=len(orders)
        before=self.paid[k]
        if orders:
            if k in self.refused:
                n,first=self.refused.pop(k)
                require(n==before,"position drift")
                self.revivals.append((k,n+1,first,pass_no,price))
            for hist,tier,now,gains,core in orders if shift else orders[:1]:
                require(gains,"unearned stat charge")
                self.projects+=1
                self.gains["core_progress"]+=int(core)
                if "capacity" not in gains and "enchant" not in gains:
                    self.gains["defense_only"]+=1
                self.gains["+".join(gains)]+=1
                self.paid,self.tier=hist,tier
        elif pass_no>0:
            self.refused.setdefault(k,(before,pass_no))
        spent=(64-left if shift else price) if orders else 0
        count=sum(self.paid.values())-sum(self.past.values())+sum(self.old.values())
        stats=self.stats(self.paid,self.tier)
        return (before,len(orders),64-left,spent,count,stats)


def run(folder,materials):
    all_ids=list(materials)
    require(len(all_ids)==14 and (folder/"materials.txt").read_text().splitlines()==all_ids,"materials")
    turns=iter((folder/"turns.rows").read_text().splitlines())
    states=iter((folder/"states.tsv").read_text().splitlines())
    totals=[]
    history=[]
    revived=[]
    for origin in ORIGINS:
        for shift in (False,True):
            name=origin+("-shift" if shift else "-single")
            model=Model(materials,origin)
            check_count=multiple=refusals=net=0
            before_cost=cost(model.past)

            def take(label):
                r,l,raw=next(states).split("\t")
                require((r,l)==(name,label),name+" "+label)
                return json.loads(raw)

            def play(k,j):
                nonlocal check_count,multiple,refusals,net
                row=next(turns).split()
                require(len(row)==15 and row[:3]==[name,str(j),str(all_ids.index(k))],name+" order")
                n,batch,amount,spent,credits,s=model.offer(k,j,shift and j!=0)
                expected=[n,batch,amount,spent,credits,s.capacity,s.enchant]
                require(list(map(int,row[3:10]))==expected and int(row[14])==model.tier,
                        f"{name} pass {j} {k} expected {expected}, got {row}")
                for v,w in zip(row[10:14],(s.raw_a,s.raw_t,s.armor,s.toughness)):
                    require(math.isclose(float(v),w,abs_tol=1e-12,rel_tol=0),name+" bonus")
                check_count+=1
                multiple+=int(batch>1)
                refusals+=int(batch==0)
                net+=spent
                return spent

            if model.old:
                historic=take("historic")
                base=historic["components"]["minecraft:custom_data"]["CopperEquipment"]
                require(base["Investments"]==model.past and base["MetalBonuses"]==OLD and base["Units"]==32,"history")
                identity=base["Id"]
                require(identity==([-257608997,592334668,-1475900169,932749856] if origin=="prepaid"
                                   else [-2063523627,133057110,-1518964422,1356002156]),"historic ID")
                require(historic=={"id":"coppermine:clockwork_chestplate","count":1,
                    "components":{"minecraft:max_damage":605,"minecraft:custom_data":{"CopperEquipment":{
                        "Id":identity,"Investments":model.past,"MetalBonuses":OLD,"Units":32}}}},"historic item")
                for rank in (2,4,12):
                    trained=take("rank"+str(rank))
                    expected=json.loads(json.dumps(historic))
                    comp=expected["components"]
                    comp["minecraft:max_damage"]=605+12*rank
                    d=comp["minecraft:custom_data"]["CopperEquipment"]
                    d["Protection"]=16*rank**2
                    if rank>=4:
                        d.update(Core=DIA,CoreTier=2)
                    elif origin=="both":
                        d.update(Core=IRON,CoreTier=1)
                    require(trained==expected,"promotion "+str(rank))
            else:
                identity=[0,740,0,7401]
                mixed=list(Counter(route.MIXED32).elements())
                if origin=="fullreverse":
                    mixed.reverse()
                for k in mixed:
                    require(play(k,0)>0,"prefix")
                require(model.paid==route.MIXED32 and net==60,"prefix cost")
            initial=cost(model.paid)
            prefix=sum(model.paid.values())
            original=model.paid.copy()

            def snapshot(label):
                current=take(label)
                s=model.stats(model.paid,model.tier)
                data=dict(Protection=2304,Id=identity,Core=NETHER if model.tier==3 else DIA,
                          CoreTier=model.tier,Investments=dict(model.paid))
                if model.old:
                    data.update(Units=32,MetalBonuses=OLD)
                intervals={k:[model.past.get(k,0),n] for k,n in model.paid.items() if n>model.past.get(k,0)}
                if intervals:
                    data.update(ArmorCredits=intervals)
                expected={"count":1,"id":"coppermine:clockwork_chestplate","components":{
                    "minecraft:custom_data":{"CopperEquipment":data},"minecraft:max_damage":s.capacity}}
                require(current==expected,name+" "+label+" credit intervals or identity")
                return s

            snapshot("start")
            order=all_ids[::-1] if "reverse" in origin else all_ids
            for j in range(1,65):
                if not sum(play(k,j) for k in order):
                    break
            else:
                raise ValueError("did not terminate")
            s=snapshot("end")
            for rep,ids in [(-1,order[::-1]),(-2,order)]:
                require(sum(play(k,rep) for k in ids)==0,"terminal refusal")
            snapshot("rechecked")
            require(cost(model.paid)==before_cost+net,name+" price")
            count=sum(model.paid.values())
            credits=count-sum(model.past.values())+sum(model.old.values())
            totals.append([name,prefix,initial,count,credits,cost(model.paid)-initial,cost(model.paid),j,
                           len(model.revivals),check_count,multiple,refusals,model.gains["core_progress"],
                           s.raw_d,s.raw_e,s.raw_a,s.raw_t,s.capacity,s.enchant,s.armor,s.toughness,model.projects,model.shadow,model.gains["defense_only"]])
            for k in all_ids:
                history.append([name,k,original[k],model.old.get(k,0),model.past.get(k,0),model.paid[k],
                                charge(model.paid[k]),charge(model.paid[k])-charge(original[k])])
            revived.extend([name,*r] for r in model.revivals)
    require(not list(turns) and not list(states),"trailing data")
    return totals,history,revived


def load_map():
    local=HERE.parents[2]/route.MATERIALS
    raw=(local.read_bytes() if local.is_file() else
         subprocess.check_output(["git","show",f"{PIN}:{route.MATERIALS}"],cwd=HERE))
    require(hashlib.sha256(raw).hexdigest()==route.SHA256,"material digest")
    return dict(sorted(json.loads(raw)["values"].items()))


def reports(folder):
    totals,history,revived=run(folder,load_map())
    for n in (0,1):
        # Reversing the seed changes intermediate promotion and speculative
        # stack quotes. Compare endpoints and costs, not those earlier offers.
        require(totals[2+n][1:9]==totals[4+n][1:9] and totals[2+n][13:22]==totals[4+n][13:22],"prefix")
    files=[
        ("totals","path start_paid start_loose paid credits new_loose loose sweeps renewed offers multi refused core_eligible raw_durability raw_enchant raw_armor raw_toughness max_damage enchantability armor_bonus toughness_bonus steps shadow_steps defense_only",totals),
        ("history","path item start_paid old_credits historic_paid end_paid loose new_loose",history),
        ("renewed","path item position first_refused_sweep accepted_sweep price",revived)]
    for name,header,rows in files:
        buf=io.StringIO()
        out=csv.writer(buf,lineterminator="\n")
        out.writerow(header.split())
        out.writerows(rows)
        yield name+".csv",buf.getvalue()


if __name__=="__main__":
    for filename,content in reports(HERE/"receipts"):
        if len(sys.argv)==2:
            with (Path(sys.argv[1])/filename).open("x") as stream:
                stream.write(content)
        else:
            require((HERE/filename).read_text()==content,filename)
        print(filename,len(content.splitlines())-1,"rows")
