# Personal workshops from a distant board

Directed engineering for #950. Keep separate from independent play.

I used the local 0.41.0 jar built from `d32d0501a91018f8177a04f620f40bddfc871ff0` on #949. Its SHA-256 is `6fd56e68cd3588222b1d5b96e14f2b61198526789eb33717bf0ff0caa2856346`.

## Setup

In a fresh disposable McBotty single-player world I staged a Noticeboard at 2, 80, −1, an ordinary Survival builder at 2.5, 80, −3.5 and six saved personal Tier I Pressing House records. All six belonged to the builder in the Overworld. I wrote these test records with the world closed. All were called West Forge, facing south with layout 1 and manual drive. Their ground corners were at X 103, 139, 175, 211, 247 and 1025, Y 79, Z 4. No physical presses, stock or upgrades were needed. This checks saved directory access. It does not establish machine condition or repeat construction.

## What I observed

I used the physical board, then **Buildings**. [Page one](page-one.png) lists five sites. The first [View](first-overview.png) opens 27195001 at 102, 82, 6. I returned to Buildings and chose Next. [Page two](page-two.png) lists the sixth site. [View](sixth-overview.png) opens 27195006 at 1024, 82, 6. Both show Unknown. Rename and Fit plaque were disabled.

[Upgrades](sixth-upgrades.png) lets the builder choose a tier. Start upgrade was disabled. [Plan and bill](water-bill.png) opened the full Tier II Water pressing house preview for 27195006. No comparison to installed parts was offered.

I saved, quit to the title and rejoined. The same rows appeared on [page one](reload-one.png) and [page two](reload-two.png). I selected the [first](reload-first.png) and [sixth](reload-sixth-overview.png) again. Both short IDs and coordinates matched.

[Checks](checks.json) records the active buttons and responses from the integrated server before viewing, after preview and after reopening. The board was loaded and the sixth machine position was unloaded at all three readings. The focused server tests checked requests directly, including denied changes, session replay and a change of owner.
