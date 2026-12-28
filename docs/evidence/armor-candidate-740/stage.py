import argparse
from pathlib import Path
import route

# Generate only a private harness in a fresh copy of the candidate. No art or source edits in the checkout.
here = Path(__file__).resolve().parent
original = here.parent / "armor-arena-740"
parser = argparse.ArgumentParser()
parser.add_argument("export", type=Path)
target = parser.parse_args().export.resolve(strict=True)
if (target / ".git").exists() or (target / "runs").exists():
    raise ValueError("use a clean archive")
totals = route.calculate(target / route.MATERIALS)
if (totals["steps"], totals["cost"], totals["extra"], totals["enchantability"]) != (227,1233,2454,105):
    raise ValueError("unexpected independently predicted saturation")
source = target / "coppermine/src/main/java/dev/zythis/coppermine"
if not (source / "ArmorInvestments.java").is_file():
    raise ValueError("wrong build")
ids = ",".join('"'+key+'"' for key in totals["credits"])
passes = ",".join(map(str,totals["passes"]))


def put(name, text):
    with (target / name).open("x") as out:
        out.write(text)


def replace(text, old, new):
    if text.count(old) != 1:
        raise ValueError(old)
    return text.replace(old,new)


observer = (original / "Arena740.java").read_text()
observer = replace(observer, "Set.of(0,4,10,32)", "Set.of(0,4,32,227)")
observer = replace(observer, "if(n==32){", "if(n>=32){")
observer = replace(observer, "case 32->979;", "case 32->979;case 227->2454;")
observer = replace(observer, "        int extra=switch(n)", """
        if(n==227){
            require(units(stack)==32&&spend==60&&armorBonus(stack)==2&&toughnessBonus(stack)==2,"prefix");
            var order=List.of(MATERIAL_IDS);
            for(int expected:new int[]{EXPECTED_PASSES}){
                int bought=0;
                for(String key:order){
                    var item=BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(key)).orElseThrow();
                    int before=Metalwork.paid(stack,item);
                    int price=1+(before+1)/2;
                    require(price<=64&&before==payments.getOrDefault(key,0),"price or history");
                    var offered=new ItemStack(item,64);
                    var step=ToolmakingMenu.planAtTable(stack,offered,actor,true,true);
                    if(step.result().isEmpty()){
                        require(step.status()==ToolmakingMenu.NOTHING_TO_DO&&step.materialUse()==0
                            &&!step.givesChange()&&offered.getCount()==64,"inconclusive refusal "+key);
                        continue;
                    }
                    var out=step.result();
                    require(step.materialUse()==price&&!step.givesChange()&&id.equals(data(out).getUUID("Id"))
                        &&Metalwork.paid(out,item)==before+1&&units(out)==units(stack)+1
                        &&Metalwork.improved(stack,out),"extra."+key+"."+before);
                    payments.put(key,before+1);
                    stack=out;
                    spend+=price;
                    bought++;
                }
                require(bought==expected,"pass "+bought+"/"+expected);
            }
            require(spend==1233&&stack.getEnchantmentValue()==105&&armorBonus(stack)==2&&toughnessBonus(stack)==2,
                "saturated equipment");
        }
        int extra=switch(n)""".replace("MATERIAL_IDS",ids).replace("EXPECTED_PASSES",passes))
put(source / "Arena740.java", observer)
join = (original / "arena_join.py").read_text()
join = replace(join, "[a-z][0-9]{1,2}", "[uvw](?:0|4|32|227)")
join = replace(join, "units in (0,4,10,32)", "units==int(name[1:])")
put("arena_join.py", join)
put("arena_fight.py", (original / "arena_fight.py").read_text())
close = (original / "arena_close.py").read_text()
close = replace(close, 'd.get("Units",0)==units==count', 'd.get("Units",0)==0 and units==count')
close = replace(close, 'd.get("Investments",{})==d.get("MetalBonuses",{}) and sum(d.get("Investments",{}).values())==units',
                '''not d.get("MetalBonuses") and not d.get("MetalOffsets")
                    and d.get("ArmorCredits",{})=={k:[0,v] for k,v in d.get("Investments",{}).items()}
                    and sum(d.get("Investments",{}).values())==units''')
put("arena_close.py",close)
put("costs.py",replace((original/"costs.py").read_text(),"from verify_arena import ORDER, check",
    '''ORDER = "u0 u32 u227 u4 v227 v4 v0 v32 w4 w227 w32 w0".split()
def check(condition, message):
    if not condition:
        raise ValueError(message)'''))
(target / "receipts").mkdir()
