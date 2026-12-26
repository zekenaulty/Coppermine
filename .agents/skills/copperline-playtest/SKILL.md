---
name: copperline-playtest
description: Plans and records Copperline client and in-world checks. Covers which instance and save to use, who may launch McBotty's disposable clients and QA servers, how to rehearse without touching played worlds, the Proving Ground, McBotty's scripting pitfalls, what only a real client can show, and how to write up evidence or a bug report. Use when a change needs a look-and-feel check, when reproducing a player's report, or when a headless test can't settle the question.
---

# Playtest Copperline

Headless GameTests ([copperline-verify](../copperline-verify/SKILL.md)) can't see screens, models, held poses, particles, sounds, controls, JEI pages or feel. Those need a real client. Since #447, agents own the objective client checks: script them with McBotty first. Then ask the owner only for the judgment a script can't make, in specific terms.

## Safety first

- **Client launches.** Never start the owner's played client, the shared instance or a server built from it without asking. McBotty's disposable clients and QA servers are different:
  - **Claude** has the owner's standing authorization to launch them in `runs/qa-client-<name>` and `runs/qa-server-<name>`. The owner granted it on December 23, 2026 ("use your McBotty you have full permission"), as [recorded on #262](https://github.com/zekenaulty/Coppermine/issues/262#issuecomment-7992319820). It doesn't cover played saves, the shared instance or downloads.
  - **Astra** has the owner's December 25, 2026 approval to use disposable cloud clients and loopback QA servers for #239, #232 and #148 and the [subsequent stabilization assignment](https://github.com/zekenaulty/Coppermine/issues/262#issuecomment-8081723194), including #484. The owner accepted the Minecraft EULA for this setup. Reuse the operator's acceptance when preparing a server. This does not grant desktop, shared install, played save or paid service access.
  - **Other agents** ask the owner first, until the owner extends this to them.
  - Check whether a client is already running first, and stop only the processes you started.
- **Played worlds are never test fixtures.** Copy a closed world to a new folder before any diagnosis, migration or command.
- **The source snapshot holds no played worlds.** `git clean` or a reset can't recover a player's table inventory.
- **Ask before paying.** Paid image or model requests (OpenAI Images, Responses) cost money. Ask first; [copperline-retexture](../copperline-retexture/SKILL.md) covers art, including Claude's limited standing art authorization.

## Know which build the player has

| Instance | What it is |
| --- | --- |
| `D:\Copperline` (owner's shared test instance) | A loopback dedicated server (`server/`) and a development client (`client/`), built from an independent clone in `source/`. Its `README.txt` documents the helpers. **Update Copperline.cmd** fast-forwards that clone to GitHub `main` and rebuilds. For 0.41.0 keep that install separate. Check the external helper for old JAR patterns and start in a new instance. |
| `Play Coppermine.cmd` in a checkout | Runs `scripts/play_client.py`. It builds the release jar, copies it immutably to `.local/play-runtime/<sha256>/` and starts `runClient` with it. The saves are in `runs/coppermine-client/saves/`, which is separate from pre-0.41 worlds under `runs/demo-client/saves/`. Use fresh worlds only. |
| `-Pcoppermine -PcopperTests runServer` | Disposable QA server in `runs/coppermine-qa-server`, loopback, with RCON. Good for world presets, Hub homes and command smoke tests that GameTests can't load. Send `stop` when done. |

When the owner reports something, find out which instance it came from. Read the version and the first exception from that instance's `logs/latest.log`.

## Where to rehearse

- **Proving Ground** (`docs/proving-ground.md`): a flat Creative dimension holding a size-2 village, a showcase of every village building, the Drafting Hall guides and six Underworks courts. Enter with `/coppermine qa go` or a Proving Gate. Inventories are swapped, but Curios and Work Belt slots are not.
  - Exports land in `qa/exports/` of the game folder; on the shared instance that's `D:\Copperline\qa\exports`.
  - Follow "Picking up exports (for agents)" in that doc before changing templates.
- **Fresh island.** The Last Siding trial map plus `scripts/skyblock_trial.py test` checks the starter cargo, generators and portals in a disposable server. The [engineering runbook](../../../docs/handoff/engineering.md) has the command.
- **Reproducible Hub tour.** Use seed `672941`. Site coordinates are in [docs/exploration-sites.md](../../../docs/exploration-sites.md).

## Look for yourself with McBotty

Within the launch rules above, [McBotty](../../../tools/mcbotty/README.md) runs a client for you, or two clients on a loopback QA server for multiplayer checks. It has three safeguards:
- Each client runs in a disposable `runs/qa-client-<name>` folder.
- Virtual input stays inside the game, so the owner keeps their keyboard and mouse.
- Every frame is tied to the action and game tick that produced it.

Script the check under `tools/mcbotty/scenarios/`. For before/after claims, judge blind, and put cited frames in `docs/evidence/`. McBotty shows what is on screen; the owner still judges feel.

- Read [references/mcbotty-pitfalls.md](references/mcbotty-pitfalls.md) before writing a scenario. It lists the input, JEI, world-setup and clean-up quirks that have already cost a run.
- Choose views that can show the defect, as [the art review methods](../copperline-retexture/references/art-review.md#pick-views-that-can-show-the-defect) describe. A frame from the wrong side proves nothing about the reported problem.
- Post the results on the source issue as [copperline-issue-flow](../copperline-issue-flow/SKILL.md) describes: build, scenario, result and captures.

## Asking for a client check

Give the owner a short list they can tick off in one session. Include:

- the build: PR number or commit, and whether **Update Copperline.cmd** must run first;
- where to stand and what to hold, in which hand;
- the exact action, and what success looks like;
- what you already proved headlessly, so they don't repeat it;
- the open design questions, phrased as choices.

Record the answer on the issue. Start that comment, and the checklist itself, with your [identity line](../../../docs/agents/identity.md). Owner feedback such as "looks good in game" is client acceptance for what they checked, and nothing more.

## Record evidence

For any claim about feel, balance or elapsed playtime, record:

- the starting state: world, items and quest progress;
- the actions taken, in order;
- what you saw, with a screenshot path if you have one;
- the build.

A scripted fixture that calls one item method misses a client's second interaction, offhand fallback and cooldown. Keep implemented, tested headlessly, seen in a client, merged, and installed on the owner's instance as separate states.

## Bug reports

Start the report with your [identity line](../../../docs/agents/identity.md). Give the instance and build, the exact reproduction (block face, both hands, machine order, what was already in the output), the expected and actual result, and the log excerpt with the first exception. If you changed a world, say which copy.
