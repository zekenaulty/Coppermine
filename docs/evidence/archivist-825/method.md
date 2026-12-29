# Replay the paid departure

Run only in an empty disposable QA export. [PaidDeparture825.java.txt](PaidDeparture825.java.txt) follows [Deep’s dedicated restart fixture](../deep-818/CustodyRestart818.java.txt). The Gradle init script adds the driver to the temporary copperTests build only. No GameTest suite, client, shared installation or played save is involved. The point of running locally is to fork one clean shutdown into independent server processes before the first resumed level tick.

Use Linux, JDK 21, a populated offline Gradle cache, the matching [offline dependency cache](../../handoff/engineering.md), a private directory with room for four worlds and an unused loopback port 28251. Set `ACCEPTED_EULA` to an existing accepted disposable QA eula.txt and `QA_CACHE` to the disposable mod cache directory named `coppermine`. From the evidence checkout run

```bash
set -euo pipefail
umask 077
export ACCEPTED_EULA
D="$PWD/docs/evidence/archivist-825"
Q=$(mktemp -d)
git archive 5cbced9c33c7b1edd8f4f269467157dc17c08fb7 -- . ':!docs' ':!art' ':!qa' ':!packs' ':!assets' ':!tools' ':!.agents' | tar -x -C "$Q"
mkdir -p "$Q/.local/mod-cache"
cp -a "${QA_CACHE:?}" "$Q/.local/mod-cache/coppermine"
cd "$Q"
bash "$D/replay.sh"
```

The script checks the completion marker, PASS, dimension saves and Gradle success. A failure can halt the server cleanly too. Inspect `.local/k3/{seed,early,late,locked}.log` for the first divergence. Use another fresh directory on retry. Never start a branch from its predecessor’s settled world.

## What the driver does

- Stages a flat Peaceful street at spawn, high above terrain. Home is (4,244,3). The north face of the empty receiver is nine blocks south of home. The powered west builder and east producer face inward, each with a 256 RPM creative motor. The south dock has a 24,000 DU cell and ordinary Deliver stays off. Builder unbraked throughout. The personal WALK sheet, fitter blocks, tools, module, reserve and Keep order are staged. The four gaps are X 11, 10, 9, 8 at Y 244 and Z 9 in mask order. These offsets keep the entire installation in one chunk. This is an equivalent street, separate from the uncoached trial.
- Uses an embedded ServerPlayer in the level, outside PlayerList. Sends the real Coordinator menu edit at 64 protected, then deposits eight stone together through the drawer helper. Reads the server Trip snapshot through a fresh menu at each observation. The presence of a nonzero Choice button token is represented by 1. The random token itself cannot be compared between menus.
- Ends the first process at the first server Post with the four in the courier. Saves the embedded player’s normal tag privately and removes that player from the level. The world saves through ordinary shutdown. An independent text witness carries the wall timestamp, game tick, worker IDs, order ID, trip, body, owner, both endpoint identities and charge. Nothing restores inventory or the route from that witness.
- Starts each branch from a separate copy of the same closed world. Reads the resident workshop in ServerTickEvent.Pre before reattaching the owner. Requires unchanged witness, phase, cargo, reserve, empty receiver and four holes. Then compares immediate rejoin with rejoin after 240 level ticks absent. On the locked branch only, applies a temporary LockCode to the original receiver’s current tag just after the cold reading. Verifies denied worker access without changing the installation. Removes the lock from a fresh live tag after redocking and verifies access again. No simulated insert, forced return or retry by the fixture.
- Records changes at Post and samples moving cargo every 20 server ticks. Every observed Post checks stock conservation, the reserve floor, matching cargo, actual receiver stock, each paver, local loose stone and bricks, worker identity while the body is visible, one trip ID only, ordinary Deliver off and no outstanding grant after pickup. The paid producer output and the Coordinator pending column describe the same units. Count them once. Returned is cumulative and already back in stock. The balance after supply is stone + home + producer pending + cargo + receiver + placed = 72. It must settle with two deposited crafts, no paid work or cargo and four pavers, then hold for 100 more ticks.
