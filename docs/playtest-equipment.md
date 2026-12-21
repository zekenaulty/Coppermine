# Playtest equipment allowance

This playtest build issues one base Clockwork helmet, chestplate, leggings and pair of boots, plus one Work Belt with a fitted drawer providing 27 storage groups. The belt has no magnet or storage matrices. This is a testing allowance, separate from the normal crafting and progression rewards.

The server setting `playtesting.playtestEquipmentKit` in the save's `serverconfig/coppermine-server.toml` enables the allowance. It defaults to `true` in this playtest build so an existing world receives the new setting when upgraded. Set it to `false` for ordinary Survival balance. Disabling it stops pending deliveries and does not remove equipment already delivered. Re-enabling it resumes only outstanding pieces.

New and existing players receive the allowance on login, or on the next retry after joining or freeing space. Empty armor slots are equipped first. A new belt uses an empty Curios belt slot, with an empty offhand as the fallback; an already equipped belt keeps priority. Other pieces go into free inventory slots. Occupied equipment is never replaced. A full inventory leaves undelivered pieces pending rather than dropping them or discarding them.

The receipt tracks each delivered piece separately in the player's saved data. Death, respawn, logout, dimension changes and team travel do not create another kit. Losing or giving away a delivered piece does not reset its receipt. Each player has their own allowance within the saved world. The allowance does not award XP, skill progress or personal crafting credit, and it does not modify the starting barrel.
