# Chicken jockeys in a peaceful home (#388)

`tools/mcbotty/scenarios/home_jockeys.py`, run on a disposable dedicated server with an ordinary Overworld (seed 388), always midnight on Hard, and one player who wasn't an operator. The build was `dddc9702`; the spawn rules are the same on main. The server console moved the player between dimensions, except in the portal case, where the jockey itself went through.

| Check | Result |
|---|---|
| 6 round trips with the home unloaded while away: Wilds, Nether and End, twice each | No hostiles and no jockey chickens at home after any trip |
| The same 6 with the home kept loaded | The same |
| For comparison, the Wilds in the same conditions | 68 to 70 hostiles each time |
| A jockey the old bug left in the save, after one trip | Rider gone. Its chicken stays and is an ordinary chicken |
| A named jockey, a zombie villager in a minecart and an ordinary hen | All still there after every trip |
| An unnamed jockey walks home through a Nether portal | **It arrives, still riding.** After the home next unloads and loads, the rider is gone and the chicken is ordinary |

[saved.webp](saved.webp) shows the old bug's jockey (left) before and after one trip, with the hen and minecart in the middle and the named jockey on the right. [report.json](report.json) has every count.

The portal case ran twice. The first time, the jockey was free to move, and it and its chicken had left the home before the last count, so that run doesn't show what a reload does. The script now holds them still where they arrive and removes the home portal; the table gives the rerun.

**Not covered:** the player walking through real gates, and homes in the Hub's sky, stone and ocean worlds, which use the same rule.
