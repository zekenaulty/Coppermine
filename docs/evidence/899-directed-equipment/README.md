# Directed engineering replay · firearm investments #899

**Astra · Deep (Deep Cloud QA/Repair) | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

Claude Opus 5.6 authored the progression, fixtures, tests and documentation at [0f227d00](https://github.com/zekenaulty/Coppermine/commit/0f227d007ad8f10ae9ff3f4304eab12f5c85e8c5). Deep integrated that commit on #933 and fixed history clipping. Keep this directed material separate from player discovery.

## How much investment fits

Use a fresh disposable checkout of `3a8ad678f9c5fa089079ae5982c85a41a46a27c4`. Only for this probe, copy [Dense899GameTests.java](Dense899GameTests.java) into `coppermine/src/testmod/java/dev/zythis/coppermine/`. Run alone with defaults and cached dependencies.

```sh
bash ./gradlew --offline -Pcoppermine -PcopperTests --console=plain compileJava runGameTestServer -PgameTests=deep899
```

Both weapons produced these CHECK899 and ORDER899 results. The planner used rank 10, the barrel fitting, two Honed levels and the default material data. One sweep offered each material until the next payment would make no improvement. A second sweep gained nothing in either order.

| Purchase order | Stat credits | Loose items | Material damage | Displayed weapon damage before ammunition and skills |
| --- | ---: | ---: | ---: | ---: |
| Sorted item keys with netherite last | 724 | 10,114 | 13.499888 | 36.5 |
| Reverse of that sequence | 717 | 9,941 | 13.499868 | 36.5 |

The bench compares effective stats, including rounded durability and floating-point damage. The final accepted payment can depend on order. Claude's 727 steps are another observation. These figures are examples for specific fixtures. The unchanged shotgun hit limit is 64. No tuning.

The separate config control changes base price to 2, growth to 0 and falloff to 1 inside a try/finally. The live menu refused the pre-change quote unchanged. A fresh Shift purchase consumed eight iron for four credits, added one point of damage and refused a repeat click. A further quote stopped at 256 steps with a 512-unit cost and 6,049 change out of 6,561. This last quote was checked through item serialization. Only the first eight iron were settled.

## Live Equipment check

Local release jar from `3a8ad678f9c5fa089079ae5982c85a41a46a27c4`, SHA-256 `55c4e1915a080f2836ce4507bac10000d5b2121eed3536f3515e3579e411ee6d`. English, GUI scale 2, NeoForge 21.1.268 on Minecraft 1.21.1. McBotty used a local Survival client and a loopback server in a fresh flat world. We staged the table, its module and test items by command, then used normal virtual input to open Equipment, hover, page and purchase. The bundled dense items are planner output from the same probe before the display fix. Claude's prepaid fixture comes from the committed tests. No played world, personal data, discovery claim or manual installation.

Use the candidate checkout plus this branch's evidence folder and [scenario](../../../tools/mcbotty/scenarios/equipment_firearms.py). Follow the [McBotty setup](../../../tools/mcbotty/README.md) with an accepted EULA, cached runtime, bridge and local jar digest. Use fresh deep899 folders and unused loopback ports. From the checkout root run preparation once, then launch the server and client in separate terminals.

```sh
python3 tools/mcbotty/coppermine_client.py prepare-server deep899 --eula-file "$EULA_FILE" --port 25915 --rcon-port 25916 --level-type minecraft:flat --seed 899
python3 tools/mcbotty/coppermine_client.py prepare deep899 --bridge-jar "$BRIDGE_JAR" --user Deep899 --port 25917
python3 tools/mcbotty/coppermine_client.py launch-server deep899 "$DIGEST" --offline --heap 2304M --log .local/899-server.log
python3 tools/mcbotty/coppermine_client.py launch deep899 "$DIGEST" --offline --heap 3072M --window 1280x800 --log .local/899-client.log
```

Run `python3 tools/mcbotty/scenarios/equipment_firearms.py PHASE` once per phase. This script groups the directed steps. Inspect the numbered frames as well as the checks.

1. **start** from title. [Core already paid](899-old-paid.png), [one new stat purchase](899-old-preview.png). Three of eight diamonds paid for credit interval [3,4). The prior three core-only payments earned no bonus. Stop the QA server normally, restart the same server with a fresh log and return the client to title.
2. **verify** checks the prepaid shotgun after restart, including old credits, round, enchantment, wear and five diamonds. In the original test the restart crossed from the integrated build to the display fix. A second restart carried the 14-metal pistol purchase forward. The prepaid purchase itself also passed on the final build. [Pistol, all 14 metals](899-final800.png), [one step](899-final-single.png), [Shift](899-final-batch.png).
3. **pistol** at 854 × 480. Ctrl-scroll the result across [one](899-final-pistol-0.png), [two](899-final-pistol-1.png), [three](899-final-pistol-2.png) and [back](899-final-pistol-4.png). The Shift purchase spent seven of eight iron for three more credits. One gun and one ingot remained.
4. **shotgun** at 960 × 540. The [initial build](899-shotgun-540.png) clipped the heading and first metal. The final workpiece shows [one](899-final-shotgun-0.png), [two](899-final-shotgun-1.png) and [back](899-final-shotgun-2.png). [Exhausted iron](899-final-refusal.png) refused payment. One shotgun and all 64 iron remained.
5. **wide** at 1280 × 720. [All 14 entries](899-final720.png) fit without paging. Stop only these QA processes normally.

The larger test set in the PR covers historical inputs and saved firing, ammunition, reload, fittings, data changes and settlement. Only the two dense fixtures and the prepaid shotgun were used in this client exercise. Other languages, custom fonts and generic inventory tooltips are outside this layout check. An older build reads only the frozen legacy firearm fields. It ignores the new stat credits, so downgrading can hide gains. No downgrade or round-trip through an older writer was performed.
