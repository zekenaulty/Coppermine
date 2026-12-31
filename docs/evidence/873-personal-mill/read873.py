"""Record only selected measurements in the synthetic deepprint fixture."""
from q873 import *
prefix="data get entity DeepPrint NeoForgeData.PlayerPersisted.CoppermineCopperline.VillageCommissions."
def observe(tag):
    result={}
    for x in (31,43):
        b=f"data get block {x} -59 34 "
        result[str(x)]={key:r.command(b+key) for key in ("Speed","InputInventory.Items","OutputInventory.Items","NeoForgeData.VillageProduction")}
        result[str(x)].update(hub=r.command(f"data get block {x} -58 37 MillOutputRpm"),
            cover=r.command(f"data get block {x-1} -60 33 Facade"),
            copper=r.command(f"execute if block {x-2} -60 33 copper_block"),
            side=r.command(f"execute if block {x-3} -58 33 red_terracotta"))
    if tag in ("up","end","extra","final","last"):
        result["barrel"]=r.command("data get block 41 -59 34 Items")
    result["shelf"]=r.command(prefix+"PersonalMills.Willow.Title")
    result["active"]=r.command(prefix+"PersonalPlot.Blueprint.Title")
    for item in ("ink_sac","paper","oak_planks"):
        result[item]=r.command("clear DeepPrint "+item+" 0")
    (q/f"observe-{tag}.json").write_text(json.dumps(result,indent=2)+"\n")
    print(json.dumps(result))
