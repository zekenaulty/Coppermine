"""Read only the public receipts. Verify pricing, both ledgers, bonuses, promotion and fresh quotes."""
import json
import math
from pathlib import Path

HERE=Path(__file__).resolve().parent
ROOT=HERE/"receipts"
NAMES=("unpaid","iron","steel","prepaid","direct","both","legacy")
FE="minecraft:iron_ingot"
STEEL="coppermine:steel_ingot"
BRONZE="coppermine:bronze_ingot"
DIA="minecraft:diamond"
NETHER="minecraft:netherite_ingot"
CU="minecraft:copper_ingot"
TIN="coppermine:tin_ingot"
ZINC="create:zinc_ingot"
BRASS="create:brass_ingot"
CORES={FE:(1,4),STEEL:(1,4),BRONZE:(1,4),DIA:(2,3),NETHER:(3,1)}


def require(test,why):
    if not test:
        raise ValueError(why)


def cost(previous):
    return 1+(previous+1)//2


def ledger(name,rank):
    paid={TIN:10,ZINC:10,BRASS:9,FE:3}
    bonuses=paid.copy()
    if name=="legacy":
        bonuses[FE]=2
    if name in ("iron","both","legacy"):
        paid[FE]=4
    if name=="steel":
        paid[STEEL]=4
    if name in ("prepaid","both") or (name=="direct" and rank==4):
        paid[DIA]=3
    return paid,bonuses


def promoted(paid,rank):
    current,tier=CU,0
    for metal in sorted(CORES):
        level,needed=CORES[metal]
        if tier<level and paid.get(metal,0)>=needed and rank>=level*2:
            current,tier=metal,level
    return current,tier


def stats(name,rank):
    def weight(n):
        return (1-0.8**n)/0.2
    old=int(name=="legacy")
    iron=weight(3)-old
    durability=math.floor(32*weight(10)+16*weight(9)+30*iron+0.5)
    cap=320+40*old+12*rank+durability
    enchant=12+math.floor(4*weight(10)+0.5)
    armor=min(2.0,rank*0.05+old*0.18+iron*0.25)
    return old,durability,cap,enchant,armor


def next_quote(paid,rank,tier,metal):
    count=paid.get(metal,0)
    level,needed=CORES[metal]
    candidate=level>tier and not any(key!=metal and t==level and paid.get(key,0)>=n for key,(t,n) in CORES.items())
    price=cost(count)
    if not candidate or count>=needed:
        return count,price,candidate,14,32,0,0,0
    remaining=needed-count
    if remaining>1:
        status,detail=29,remaining-1
    elif rank<2*level:
        status,detail=30,level*2
    else:
        status,detail=3,price
    return count,price,candidate,status,detail,price,sum(map(cost,range(count,needed))),remaining


def check_rows(rows):
    stream=iter(rows)
    def exact(*fields):
        line=" ".join(str(v).lower() if isinstance(v,bool) else str(v) for v in fields)
        actual=next(stream,"")
        require(actual==line,f"expected {line!r}, saw {actual!r}")
    def expect_stage(which,rank):
        exact("bag",which,18,8)
        for name in NAMES:
            paid,_=ledger(name,rank)
            core,tier=promoted(paid,rank)
            old,extra,cap,enchant,armor=stats(name,rank)
            state=next(stream,"").split()
            require(len(state)==16 and state[:3]==["state",which,name],"missing state")
            require(state[3:12]==list(map(str,[16*rank**2,rank,core,tier,32,old,extra,cap,enchant])),"progress")
            require(abs(float(state[12])-armor)<1e-10 and abs(float(state[13])-tier*0.4)<1e-10,"stat total")
            require(state[14:]==["0","0"],"wear or fittings")
            for metal in CORES:
                exact("next",which,name,metal,*next_quote(paid,rank,tier,metal))

    seq=0
    def step(name,metal,prior,last,status,units,capacity,bulk=True,block=None):
        nonlocal seq
        seq+=1
        spend=sum(map(cost,range(prior,last)))
        exact("pay",seq,name,block or metal,1 if block else spend,bulk,metal,prior,last,status,
              spend,9-spend if block else 0,units,capacity)

    for name in NAMES:
        legacy=int(name=="legacy")
        for metal,steps,units,cap in ((TIN,10,10,409),(ZINC,10,20,463),(BRASS,9,29,532)):
            step(name,metal,0,steps,2,units+legacy,cap+legacy*40)
        cap=stats(name,0)[2]
        step(name,FE,legacy,3,29,32,cap)
        if name in ("iron","both","legacy"):
            step(name,FE,3,4,30,32,cap,False,"minecraft:iron_block")
        if name=="steel":
            step(name,STEEL,0,4,29,32,cap)
        if name in ("prepaid","both"):
            step(name,DIA,0,3,29,32,cap,True,"minecraft:diamond_block")
    expect_stage("zero",0)
    expect_stage("zero",0)
    expect_stage("two",2)
    seq=0
    for i in range(3):
        step("direct",DIA,i,i+1,3 if i==2 else 29,32,653,False)
    expect_stage("four",4)
    expect_stage("four",4)
    require(next(stream,None) is None,"unexpected trailing evidence")


def expected_item(name,rank,identifier):
    paid,bonuses=ledger(name,rank)
    core,tier=promoted(paid,rank)
    tag=dict(Id=identifier,Investments=paid,MetalBonuses=bonuses,Units=32)
    if name=="legacy":
        tag["MetalOffsets"]={FE:1}
    if rank:
        tag.update(Travel=16*rank**2,TravelRemainder=0)
    if tier:
        tag.update(Core=core,CoreTier=tier)
    return dict(id="coppermine:clockwork_chestplate",count=1,components={
        "minecraft:custom_data":{"CopperEquipment":tag},"minecraft:max_damage":stats(name,rank)[2]})


def encode(value,field=""):
    """Only the compounds, names, integers, UUID and Travel long used in these typed fixtures."""
    if isinstance(value,dict):
        pairs=[]
        for k,v in sorted(value.items()):
            pairs.append((json.dumps(k) if ":" in k else k)+":"+encode(v,k))
        return "{"+",".join(pairs)+"}"
    if field=="Id":
        return "[I;"+",".join(map(str,value))+"]"
    return json.dumps(value)+("L" if field=="Travel" else "")


def check(root):
    rows={p:(root/(p+".rows")).read_text().splitlines() for p in "ABC"}
    require([len(rows[p]) for p in "ABC"]==[77,132,43],"incomplete stages")
    require(rows["A"][-43:]==rows["B"][:43] and rows["B"][-43:]==rows["C"],"changed across restart")
    check_rows(rows["A"]+rows["B"]+rows["C"])
    seen={}
    for phase,rank in (("A",0),("B",4),("C",4)):
        saved=(root/(phase+".json")).read_bytes()
        actual=json.loads(saved)
        gear={}
        for name in NAMES:
            ident=actual["gear"][name]["components"]["minecraft:custom_data"]["CopperEquipment"]["Id"]
            require(isinstance(ident,list) and len(ident)==4 and all(type(i)==int and -2**31<=i<2**31 for i in ident),"item id")
            require(seen.setdefault(name,ident)==ident,"identity drift")
            gear[name]=expected_item(name,rank,ident)
            if phase=="A":
                raw=(root/"items"/(name+".snbt")).read_text()
                require(raw==encode(gear[name])+"\n","typed fixture "+name)
        require(len({tuple(s) for s in seen.values()})==7,"duplicate identity")
        expected=dict(players=1,tickets=0,change={FE:18,DIA:8},gear=gear)
        canonical=(json.dumps(expected,sort_keys=True,indent=2)+"\n").encode("utf-8")
        require(saved==canonical,"saved state "+phase)


if __name__=="__main__":
    check(ROOT)
    print("37 settlements, 7 distinct items, 3 stopped saves, 2 matched reloads, 175 single/bulk quote pairs")
