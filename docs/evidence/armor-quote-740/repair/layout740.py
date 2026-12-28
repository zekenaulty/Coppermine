"""Repeat the pinned #740 script with extra UI observations. All inputs stay in McBotty."""
import contextlib
import io
import json
import time

import quote740 as q

base_frame=q.frame
base_finish=q.finish
base_send=q.send


def extra(*args):
    with contextlib.redirect_stdout(io.StringIO()):
        q.s.act("extra",*args)


def frames(name,xy,mod=None):
    base_frame(name,xy,mod)
    q.send=extra
    try:
        if name=="small-threshold":
            base_frame("threshold-ctrl",q.slot(2),"control")
        elif name=="cap-refused":
            base_frame("cap-disabled",q.offset(129,116))
            base_frame("cap-disabled-shift",q.offset(129,116),"shift")
        elif name=="core-small":
            base_frame("core-apply",q.offset(129,116))
        elif name=="core-mid-apply":
            base_frame("core-mid-result",q.slot(2),"shift")
        elif name=="bronze-wide":
            q.resize(640,480)
            base_frame("bronze-ctrl",q.offset(43,83),"control")
            base_frame("bronze-empty",q.slot(2))
            q.resize(1100,684)
    finally:
        q.send=base_send


def placed():
    """Bring the capped, gold-improved piece back as a placed item. Restore both slots."""
    q.check()
    q.send=extra
    try:
        original=q.cmd("data get entity QA_Quote Inventory")
        q.tool()
        q.require(q.bag()[7]==["coppermine:clockwork_chestplate",1] and
                  q.bag()[38]==["minecraft:iron_block",2] and 39 not in q.bag(),"placed setup")
        q.resize(640,480)
        def move(src,dst):
            before=q.bag()
            q.require(src in before and dst not in before,"occupied")
            q.pointer(*q.slot(src),True)
            q.pointer(*q.slot(dst),True)
            q.require(src not in q.bag() and q.bag()[dst]==before[src],"placement")
        move(7,0)
        move(38,1)
        before=q.bag()
        q.require(2 not in before,"expected refusal")
        base_frame("placed-line",q.offset(58,99))
        base_frame("placed-refusal",q.slot(2))
        base_frame("placed-history",q.slot(0),"control")
        for key in [None,"shift"]:
            with q.modifier(key):
                q.pointer(*q.slot(2),True)
            q.require(q.bag()==before,"refused slots")
        move(1,38)
        move(0,7)
        q.resize(1100,684)
        q.hotkey("escape")
        time.sleep(1)
        q.require(not q.s.screen_class() and original==q.cmd("data get entity QA_Quote Inventory"),"return")
        q.require("Test failed" in q.cmd("execute positioned 807 102 328 if entity @e[type=item,distance=..20]"),"drop")
        with (q.proof/"placed.json").open("x") as output:
            print(json.dumps(dict(unchanged=True,refusal=before),sort_keys=True),file=output)
    finally:
        q.send=base_send
    base_finish()


if __name__=="__main__":
    q.require(q.sys.argv[1:]==["--fresh-quote2"],"disposable fixture only")
    q.connect()
    q.frame=frames
    q.finish=placed
    q.measure()
