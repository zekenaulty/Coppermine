# Field talents

## Harvest

Learn the replant talent and run `/copperline harvest replant on`. Leave off the last word to check the setting. Use `off` to clear it, or crouch to skip a single break. New and refunded builds start with replanting off.

Breaking ripe wheat, beetroot, carrots or potatoes within reach spends **one matching seed or vegetable from that break** to plant an age-zero crop. You keep the rest. The plant must survive on that spot, and the server must allow both breaking and placing. A vetoed placement leaves the drops intact. If no plain seed drops, the field stays empty. Replanting never takes stock from your inventory or a bonus find. Right-click harvests keep their own reset behavior.

## Exploration

After learning return bearings, run `/copperline survey back` to see the compass direction, horizontal distance and elevation change to the last site you surveyed in this dimension. North points toward negative Z, east toward positive X. The command reads only your own atlas. It never searches terrain, loads the target chunk or pays XP.

Revisiting an old site updates the destination without earning the discovery reward again. Older saves have no visit order, so visit a site once after the update to establish a bearing.

## Mining

Run `/copperline mining focus` at Mining 15 or above to check your choices. Add `quartz`, `luminous`, `lapis` or `tin` to favor an eligible specimen. Use `off` to return to equal shares. Focus requires both the paid Mineral Discoveries milestone and its material introduction. It cannot add a locked item to the pool.

Each eligible personal mining or hand-sifting pocket keeps a 1 in 4 chance of one specimen award. The selected type takes extra shares in that draw. Every other active type keeps one share. With every milestone available at that rank learned and introduced, the table shows the expected split.

| Mining rank | Selected weight | Active types | Selected share | Selected awards per 100 pockets |
| --- | ---: | ---: | ---: | ---: |
| 15–24 | 2 | 2 | 2/3 | 16.67 |
| 25–39 | 3 | 3 | 3/5 | 15 |
| 40 | 4 | 4 | 4/7 | 14.29 |

With fewer known specimens, divide the selected weight by that weight plus the number of other active types. One eligible type always gets all 25 expected awards per 100 pockets. A closed pool pays zero. Focus leaves base loot, XP, award sizes and companion production unchanged.
