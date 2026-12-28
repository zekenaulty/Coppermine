"""Cross-check the small receipt set, including the observed overflow. This is not a fixed-game oracle."""
import json
import math
import re
from pathlib import Path
import sys


def require(value,reason):
    if not value:
        raise ValueError(reason)


def read(root,phase):
    rows=(root/(phase+".rows")).read_text().splitlines()
    saved=json.loads((root/(phase+".saved")).read_text())
    ticks=[int(row.split()[2]) for row in rows]
    require(ticks==sorted(ticks) and ticks[-1]==saved["last"]<=saved["world"]
            and saved["chunk"]<=saved["world"],"ticks")
    require(saved["phase"]==phase and saved["matched_prior"]==(phase=="B") and saved["teams"]==1
            and saved["forced"]==0 and saved["unique"]==7 and saved["loose"]==1
            and saved["gear_slot"]==8 and saved["spent"]==33 and saved["retained"]==30,"disk")
    require(all(row.split()[0]=="C740" for row in rows),"source")
    return rows,saved


def check(root):
    rows,a=read(root,"A")
    again,b=read(root,"B")
    require(b["last"]>a["world"] and a["starter"]==b["starter"],"continuity")
    require(len(again)==1 and again[0].split()[1]=="reload" and again[0].split()[3:]==
            ["unique=7","starter="+str(a["starter"]),"where=slot8","dirt=35","ingots=0","loose=1","block=0"],"rejoin")
    cases=[
        # Name, initial free, late fill, headroom stock, quote change, units, maximum, final address, loose.
        ("zero",0,0,0,0,0,320,"tool",0),
        ("two",2,0,0,1,4,391,"slot8",0),
        ("merge",1,0,56,1,4,391,"slot8",0),
        ("late",1,1,0,1,0,320,"tool",0),
        ("cursor",1,0,0,8,1,344,"cursor",0),
        ("worn",1,0,0,1,4,391,"slot38",0),
        ("one",1,0,0,1,4,391,"slot8",1)]
    require(rows[0].split()[1]=="setup" and len(rows)==1+len(cases),"order")
    iron = re.findall(r"iron(\d+)=(\d+)/(\d+) raw=([\d.]+)/([\d.]+) totals=(\S+) (Armor\S+) max=(\d+)",rows[0])
    require(len(iron)==2 and rows[0].endswith(" next=refused"),"marginal samples")
    for (i,price,paid,old,new,shown,delta,d),n in zip(iron,(31,32),strict=True):
        require((int(i),int(price),int(paid),int(d))==(n,1+n//2,sum(1+k//2 for k in range(1,n+1)),614),"price")
        for x,k in ((old,n-1),(new,n)):
            require(math.isclose(float(x),0.6+1.25*(1-.8**k),abs_tol=1e-13,rel_tol=0),"marginal")
        if n==32:
            require(shown=="+1.849/+1.849" and delta=="Armor+0.00025","below-display")
    for row,(step,free,late,stock,change,n,cap,where,loose) in zip(rows[1:],cases,strict=True):
        require(row.split()[1]==step,"step")
        record=dict(token.split("=") for token in row.split()[3:])
        wanted=dict(free=free,quote=str(int(free>0))+"/"+str(change),took=str(n>0).lower(),replay="false",
                    units=n,max=cap,where=where,dirt=36-free+late-bool(stock),ingots=stock+change*(n>0)-loose,
                    loose=loose,block=int(n==0))
        require(all(record[k]==str(v) for k,v in wanted.items()),"wrong disposition "+step)
        first,last=map(int,record["rev"].split("/"))
        require(first>0 and (not n or first!=last),"revision")
        require(record["status"].split("/")[0]==("43" if step=="zero" else "2"),"quote")
        spent=sum(1+i//2 for i in range(1,n+1))
        require(spent+int(record["ingots"])-stock+9*int(record["block"])+loose==9,"unbalanced")
    print("Seven distinct pieces, 63 supplied units = 33 spent + 30 retained (including one loose).")
    print("Observed defect reproduced in receipts: placed Shift used the final slot and dropped its change.")


if __name__=="__main__":
    check(Path(sys.argv[1]) if len(sys.argv)>1 else Path(__file__).with_name("receipts"))
