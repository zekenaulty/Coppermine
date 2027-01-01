# From an owner decision to an assignment

Use this when an owner decision is wider than the first piece of work. It is a worked example, not a form. Most assignments need two sentences.

## What happened on #873

Zeke decided that a player or eligible Builder Golem "can build directly at an unlocked tier, including Tier V", for fresh builds "including standard learned designs". Players could also save a personal design from "a recognized workshop". [The comment recording this](https://github.com/zekenaulty/Coppermine/issues/873#issuecomment-8263736597) also assigned the first piece: "Start on fresh main with the learned Milling House." It said custom capture would come next. It did not say that five other workshop families were still owed.

Foundry built the mill and reported that [#873 stayed open "for personal variants"](https://github.com/zekenaulty/Coppermine/issues/873#issuecomment-8264946383). The five families were already missing from the list of remaining work. The next brief kept personal designs to the mill as well. Echo caught the gap.

Starting with one mill was sensible. Only the record of the rest was missing.

## The same assignment with every case listed

> **Zeke's decision.** Players and eligible Builder Golems can build a learned workshop directly at any tier they have unlocked. Players can also save their own version of a workshop and build it again.
>
> **It covers** Milling, Pressing, Mixing, Sawmill, Wash and Blast Houses, Tiers I to V and both mill branches.
>
> **Foundry, take the first slice.** Direct building for the Milling House, by hand and with a Builder.
>
> **Still owed after this.** Direct building for the other five. Personal designs for all six.
>
> **Done when** a player who has completed a Tier III mill can see the full bill, build another at Tier III on a new lot and run a real batch. A locked tier is refused. Canceling or restarting loses nothing.
>
> **Keep** the same prerequisites and total cost as upgrading in stages. No free unlocks, double charges or repeat rewards.

This is shorter than the original comment. The slice is just as narrow, and Foundry gains no permission to build a press.

## A missing step inside the work

[#781](https://github.com/zekenaulty/Coppermine/issues/781) asked a station to request missing materials and resolve intermediate recipes. Stone bricks were the example. The [first release](https://github.com/zekenaulty/Coppermine/issues/781#issuecomment-8179510452) showed real brick production and a repeat with finished stock. [The correction](https://github.com/zekenaulty/Coppermine/issues/781#issuecomment-8288538274) identified the missing step for other craftable parts.

For an [authorized workshop](https://github.com/zekenaulty/Coppermine/issues/873#issuecomment-8288541751), start with inputs for a missing non-masonry part. Can the assigned job order it, pay once and install it without manual orders or placements? Repeat with the part already in stock. No production should be needed. On a protected lot without access, neither materials nor blocks should change.

If one agent owns placement and another owns supply, a finished kit can verify the first agent's work. Keep the [combined run](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8288527217) outstanding until the assignment itself does both. The player still chooses the design and commissions the workshop.

## A bug fix

[#943](https://github.com/zekenaulty/Coppermine/pull/943) let a player find an upgraded mill from a distant Noticeboard, so they could recover it. The code gave upgraded mills an exception to the 48-block limit. One added line would have been enough:

> **Also applies to, not built.** The distance exception applies only to upgraded mills. Tier I mills and the other five families still disappear from the directory beyond 48 blocks. Undecided.

The recovery itself needs no such line. Only the mill has two layouts to reconcile.

## Where the rest is written

Put it in the issue. Update the issue body when the list changes and link the comment that changed it. A separate requirements document would be a second copy to keep current.

A table of cases is useful when several people deliver different cells, as #873 now has. Otherwise a sentence is enough.
