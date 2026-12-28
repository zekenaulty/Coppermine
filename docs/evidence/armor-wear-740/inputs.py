"""Stage anonymized inputs only in a newly prepared private profile, before launch."""
from check_saved import HERE, route, require
from pathlib import Path
import sys

build=sys.argv[1]
require(build in ("baseline","candidate"),"build")
server=Path.cwd()/"runs/qa-server-wear"
require(server.resolve()==server and (server/".mcbotty-disposable").is_file()
        and not (server/"world").exists() and not Path(".git").exists(),"disposable archive")
pair=(HERE.parent/f"armor-pairs-740/{build}.tsv").read_text().splitlines()[425].split("\t")
require(pair[0]=="r12-netherite-fit-ready-clockwork_chestplate" and "[I;0,740,0,426]" in pair[-1],"pair")
first=[key for key,n in route.MIXED32.items() for _ in range(n)]
ids=route.calculate(Path(route.MATERIALS))["credits"]
target=server/"wear740"
target.mkdir()
(target/"pair").write_text(pair[-1])
(target/"route").write_text(" ".join(first)+"\n"+" ".join(ids)+"\n")
(target/"build").write_text(build)
