"""Check the live transition, every stopped piece and the first hit after repair."""
from check_saved import check, fixtures, require, saturation
from pathlib import Path
import json
import math
import struct

HERE=Path(__file__).resolve().parent


def single(n):
    return struct.unpack("f",struct.pack("f",float(n)))[0]


def close(actual,want,why,tolerance=2e-6):
    require(abs(float(actual)-want)<=tolerance, f"{why}: {actual} vs {want}")


def dataset(folder):
    return ([json.loads((folder/f"{n}.json").read_text()) for n in range(4)],
            [(folder/f"{n}.rows").read_text().splitlines() for n in range(4)])


def verify(build,saves,streams):
    check(build,saves)
    require(len(streams)==4,"length")
    marks=0
    remainder=0.
    training=[2304,2304,15]
    hp=20.
    results=[]
    last_tick=-1
    caps=[f[2] for f in fixtures(build)]

    for phase,lines in enumerate(streams):
        source=iter(lines)

        def read(tag,size):
            parts=next(source,"").split()
            require(len(parts)==size+1 and parts[0]==tag,f"{phase} expected {tag}, got {parts}")
            return parts[1:]

        def exact(*values):
            want=list(map(str,values))
            require(next(source,"").split()==want,f"{phase} missing {want}")

        def state(label,i,stage,active,invulnerable=0):
            nonlocal last_tick
            slot,tick,health,cooldown,armor,applied,toughness,damper,points,balance,damage,maximum,carry,used,rank,xp,units,bonus,metal,lining,pending=read(label,21)
            why=f"{build} {phase} {label} {i}"
            require(int(slot)==i and int(tick)>=last_tick and int(cooldown)==invulnerable,why+" timing")
            last_tick=int(tick)
            close(health,hp,why+" hp")
            close(balance,remainder,why+" fraction",1e-10)
            require(int(points)==marks and int(xp)==training[i],why+" XP")
            saved=saves[stage]["pieces"][i]["components"]
            data=saved["minecraft:custom_data"]["CopperEquipment"]
            cap=saved.get("minecraft:max_damage",320)
            require((int(damage),int(maximum),int(carry),int(xp))==
                    (saved["minecraft:damage"],cap,data.get("WearRemainder",0),data["Protection"]),why+" disk")
            require(used==str(int(damage)==cap-1).lower() and pending=="0",why+" worn/recovery")
            level=(12,12,int(stage>0))[i]
            count=((32 if build=="baseline" else 227),(1 if build=="baseline" else 2),0)[i]
            require(int(rank)==level and int(units)==count,why+" rank/history")
            a=(2.,1.1,level*.05)[i]
            t=(2.,1.45,0.)[i]
            close(bonus,a,why+" armor bonus")
            close(metal,t,why+" toughness bonus")
            close(lining,.1 if i!=2 else 0,why+" lining")
            # The stack can rank up in Post. Live attributes remain those from
            # the start of the hit until equipment reconciliation on the next tick.
            if label=="return" and phase==1 and i==2:
                a=0
            raw=(5+a if active else 0)
            close(armor,raw,why+" armor")
            close(toughness,t if active else 0,why+" toughness")
            close(damper,.04 if active and i==1 else 0,why+" damper")
            require(int(applied)==math.floor(raw),why+" applied")
            return last_tick

        exact("trial",phase,build,740801,"NORMAL",2.0,1.0,.5,.8)
        if not phase:
            exact("pass",0,32,60)
            if build=="baseline":
                exact("pass",1,0,60)
            else:
                model=saturation()
                paid=60
                for j,n in enumerate(model["passes"],1):
                    number,bought,cost=map(int,read("pass",3))
                    require((number,bought)==(j,n) and paid+n<=cost<=min(1233,paid+64*n),"round")
                    paid=cost
                require(cost==1233,"spend")
            exact("aged",0,caps[0],caps[0]-2,8000,32 if build=="baseline" else 227,42 if build=="baseline" else 105)
            exact("aged",1,584,582,8000,1 if build=="baseline" else 2,12 if build=="baseline" else 16)
            exact("aged",2,320,318,0,0,12)
        else:
            usable=phase!=2
            state("loaded",0,phase-1,usable)
            hp=20.
            for i in range(3):
                before=state("before",i,phase-1,usable)
                exact("incoming","mob","3.0","3.0","false")
                pre,health=map(single,read("pre",2))
                post,left,reduction,absorption,immunity=map(single,read("post",5))
                require(pre==post and health==hp and absorption==immunity==0,"health control")
                armor=(7,6,5)[i] if usable else 0
                t=(2,1.45,0)[i] if usable else 0
                effective=min(20,max(armor/5,armor-3/(2+t/4)))
                close(post,3*(1-effective/25),"loss",5e-7)
                close(reduction,3-post,"reduction",5e-7)
                require(single(hp-post)==left,"health debit")
                practice=remainder+2*min(post,hp-left)
                gain=int(practice)
                remainder=practice-gain
                marks+=gain
                if usable:
                    training[i]+=gain
                hp=left
                results.append((phase,i,post,gain,training[i]))
                stage=1 if phase==2 else phase
                require(state("return",i,stage,usable,20)==before,"immediate")
                require(state("tick1",i,stage,phase==3,19)==before+1,"tick one")
                require(state("tick2",i,stage,phase==3,18)==before+2,"tick two")
                require(state("settled",i,stage,phase==3)>=before+20,"cooldown")
                if phase==2:
                    metal="minecraft:"+("netherite" if i!=2 else "copper")+"_ingot"
                    exact("quote",i,metal,1,1,0,0,(332 if i==2 else caps[i])-81)
                    state("repaired",i,phase,False)
                    state("fixed",i,phase,True)
        state("seal",0,phase,phase!=1)
        require(hp==saves[phase]["health"] and not list(source),"final health or extra observations")
    return results


if __name__=="__main__":
    outcomes=[]
    for build in ("baseline","candidate"):
        proof=verify(build,*dataset(HERE/"receipts"/build))
        outcomes.append(proof)
        print(build,"9 controlled hits, 3 repairs, 4 stopped saves")
    require(outcomes[0]==outcomes[1],"protection or practice drift")
    for phase,i,damage,xp,item in outcomes[0]:
        print(phase,i,f"{damage:.6f}",xp,item)
