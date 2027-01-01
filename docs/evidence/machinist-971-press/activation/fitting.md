# Which workshop can fit the next pair?

[PR #977 review](https://github.com/zekenaulty/Coppermine/pull/977#discussion_r5115654767) · [fix 2c904893c9c2](https://github.com/zekenaulty/Coppermine/commit/2c904893c9c22c56905031f622fc926fd8eae4c8) · tree `24fd2c35739d95aa67ceb9ebb85da668e84ca2b6` · base #976. Informed check, separate from discovery.

The installed Pressing House has conduits where a pair of Precision Funnels used to sit. A player can still press Brass Sheets and carry them to a shop with that pair. The press itself offered a job it could never perform.

1. On the [earlier implementation](README.md), apply only the new assertions in DirectMillGameTests. Run the direct press III, IV and V cases. Each sees the invalid offer when the build reaches III.
2. On the full fix, use the same [Java 21 selector](checks.txt) with no extra patch. All 72 passed. The checks require a Bench offer and omit both the Fitting token and Parts text at III through V. They exercise an attempted fit with the ordinary upgrade token at III and IV. The paid sawmill case still works.
3. Start a fresh client on the disposable [activation](README.md) lots. From the finished III press plaque select **Workshop → How to** on the IV preview. [The guide](fitting.png) has no funnel job. **Clockmaker** opens [the working bench](bench.png) with 59 kept and zero missing. Leave without starting an upgrade. The 15 connected targets stayed ready, the adjacent four stayed pending. The front kept all 16 conduits and the rear kept six mechanisms and three cogs.

[Selected red and green GameTest lines and the post-load client check](fitting.txt). The initial driver actions during world loading found no active rig. This extract starts with a fresh bind after the world opened. No new orders or independent player run in this check.
