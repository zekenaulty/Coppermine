"""Attempt one loopback connection between the two marked, incompatible exports. Never retry or enter a world."""
from join740 import *
import mcbotty


def attempt(older_client):
    cname,actor,port,sname,game,seed,folder = (
        ("compat","QA_Old",38752,"quote",25750,"740750","compatold") if older_client else
        ("quote","QA_Quote",38750,"compat",25752,"740751","compatold"))
    root=Path.cwd()
    older=root.parent/folder
    server=(root if older_client else older)/"runs"/("qa-server-"+sname)
    client=(older if older_client else root)/"runs"/("qa-client-"+cname)
    for path in (server,client):
        require((path/".mcbotty-disposable").is_file(),"profile")
    cfg=rcon.properties(server)
    require((server/"native-740/permission").is_file() and (client/"arrival740/permission").is_file()
        and cfg["level-seed"]==seed and cfg["server-ip"]=="127.0.0.1" and cfg["server-port"]==str(game)
        and cfg["rcon.port"]==str(game+1),"config")
    owner(server,wait(lambda:rcon.server_process(server)))
    r=rcon.Rcon.for_server(server,timeout=120)
    r.wait_ready()
    def roster():
        row=r.command("list").strip()
        require(row.endswith(": QA_Quote") if older_client else row.startswith("There are 0 of a max of "),"roster")
        return row
    before=roster()
    owner(client,wait(lambda:rcon.listener(port)))
    s=ui.Session(client,root/"receipts"/("mismatch-"+cname),actor)
    with contextlib.redirect_stdout(io.StringIO()):
        s.wait_for("ready",lambda v: (v.get("screen") or {}).get("class","").endswith(("TitleScreen","JoinMultiplayerScreen","DisconnectedScreen")),timeout=480,retry_transport=True)
        require(not s.status().get("in_world"),"already connected")
        if s.screen_class().endswith("TitleScreen"): s.click("join","Multiplayer")
        if s.screen_class().endswith("DisconnectedScreen"): s.click("join","Back to Server List")
        require(s.screen_class().endswith("JoinMultiplayerScreen"),"server list")
        s.click("join","Direct Connection")
        require(s.screen_class().endswith("DirectJoinServerScreen"),"direct join")
        s.act("join","raw-key","key.keyboard.left.control","down")
        try: s.act("join","raw-key","key.keyboard.a","click")
        finally: s.act("join","raw-key","key.keyboard.left.control","up")
        s.act("join","raw-key","key.keyboard.backspace","click")
        s.act("join","text","127.0.0.1:"+str(game))
        marker=root/"receipts"/("attempt-"+cname)
        marker.touch(exist_ok=False)
        s.click("join","Join Server")
        time.sleep(6)
    print(s.screen_class(),s.status()["in_world"],flush=True)
    require(not s.status()["in_world"] and roster()==before,"peer entered")
    print([mcbotty.label_of(w)[:60] for _,w in mcbotty.walk(s.screen()) if w.get("visible",True) and mcbotty.label_of(w)][:10])


if __name__=="__main__":
    require(sys.argv[1] in ("older","newer"),"version")
    attempt(sys.argv[1]=="older")
