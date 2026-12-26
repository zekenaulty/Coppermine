# One Survival control trial on Linux

For the evaluator. Keep these instructions and all qualification evidence separate from the player's context.

Use a fresh disposable **control** world, the [patched bridge and QA launcher](README.md#Set-up-the-bridge-once), an explicit `--user`, default keys and an unprivileged Survival login. Disable playtest grants and privileged play areas, restrict WorldEdit, and use a private local server. Check no debug overlay, command feedback, unrelated messages or diagnostic overlays appear. Record build and bridge digests, configuration, player, seed, key bindings, GUI scale, window and server settings privately. Reserve that worker and bridge until the session ends. Use fresh short folder names.

```sh
python3 tools/mcbotty/player_host.py --game-dir runs/qa-client-control \
  --evidence /tmp/control-private --session /tmp/control-view --limit 80
```

Wait for `Ready`. In another terminal use only the copied CLI. Every numbered call returns a frame to inspect at its original pixel size. Use the receipt's next number, including after a rejected input. A successful input receipt says nothing about acceptance by the game.

If a reply is lost, use `python3 /tmp/control-view/play.py receipt 4` with the missing step number. This checks completed steps on this live host without submitting an input. Wait on a busy host. A recovered receipt describes an earlier observation. Resume from the latest confirmed step and use a new numbered `see` after a long delay. For an unknown step, a stopped host or a lost final reply, stop and check the private journal, frame and release evidence. Repeating the original command could dispatch it for the first time.

```sh
python3 /tmp/control-view/play.py 1 see
python3 /tmp/control-view/play.py 2 look 12 0
python3 /tmp/control-view/play.py 3 look -12 0
python3 /tmp/control-view/play.py 4 hold forward 5
python3 /tmp/control-view/play.py 5 hold sneak 80 &
sleep 1
python3 /tmp/control-view/play.py cancel
wait
python3 /tmp/control-view/play.py 6 key inventory
```

## Qualify before admitting a player

1. Use safe level ground with a landmark and neutral materials such as dirt and planks. Record any synthetic setup. Verify relative aim, travel and interrupted sneak from the frames and the operator's release checks. Repeat step 4 verbatim and verify its old receipt returns with no second movement or dispatch.
2. Use `hover X Y` on a visible stack, `click left X Y` to pick it up and `drag right X Y X Y` across two adjacent empty slots. Include a second point two pixels inside the first cell before moving into the second, as in the [neutral rehearsal](../../docs/evidence/player-controls-401/README.md). Return any cursor stack to a slot. Test `click shift-left X Y`. Close and reopen inventory to verify actual counts and an empty cursor.
3. Hover an ingredient with recipes and uses. Try `key r`, `key page-down`, `key shift+page-down`, and visible JEI arrows where another page or category exists. Return with `key escape`, hover again and use `key u`. Compare the rendered headings, ingredients and results. Click JEI search in inventory and try `text stick`. Check the field and list. The bridge can miss the field. Classify a failed search separately and only qualify browsing if its actual controls worked.
4. Back in the world, use `key quests`. Open a visible chapter or card by clicking, then return with `key escape` as needed. Select a dirt stack with `key 1` if it occupies the first hotbar position. Aim at a nearby face with relative `look`, place with `key use`, break with `hold attack 15` and walk over the drop. Confirm recovery in inventory. Keep a frame for each successful or failed check, and end with `finish`.
5. For a failed required control stop and record the gap. Never replace a missing input with a hidden lookup or a grant. Retire the control fixture. Start the scored trial with a separate world, identity, client, private evidence and session directory. Record any unsupported controls before scoring.

Give the fresh actor only its brief, `python3 /path/to/session/play.py --help`, the numbered input tool and its returned PNGs. Restrict tools or relay calls. A separate process and a private local socket keep bridge access out of the interface. They cannot sandbox an unrestricted shell running as the same user.

## Limits and recovery

The evaluator pins the prepared QA client, process, player, dimension and virtual input, rechecks the screen on dispatch and verifies release after each request. It observes no server acceptance. The operator must independently check the build and target server, budgets and progress. Use a wall-clock cutoff as well as the action limit (default 240). Allow space for two PNG copies per step. The server keeps ticking during deliberation.

Only one numbered request may run at a time. Cancellation is cooperative. The host uses a fresh directory as the session boundary. It never resumes a crashed session or automatically retries a failed effect. If it stops, a request times out, or an unqualified screen appears, keep the private journal and verify the owned target and released inputs independently. If necessary release through the trusted bridge or stop the owned disposable client. Reconcile unknown effects before a new session. A process kill or a stuck bridge can prevent cleanup.
