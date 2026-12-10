# A companion who lives on the Copperline

Design note, December 6, 2026. A station companion is a proposal. The Copperline passenger quest is a separate use for a completed freight line.

## The first encounter

After you sign your second address, imagine inviting a porter to live at one of your stations. They have a name and a bunk. When a delivery arrives, they walk over to the barrel. Ask “What came in?” and they can tell you the last shipment. Ask “What’s here now?” and they check the current contents. If you took the torches out between those questions, the answers should differ.

That small distinction gives the character a reason to pay attention. Give them one useful job before giving them a large vocabulary. Let the player ask them to wait or follow, and let them admit that a door is blocked or a receiver is out of reach. The first job needs no mining privileges or access to the player's inventory.

## What we already tried elsewhere

- **MazeQuest / MazeEdit** has an actual Minecraft villager subclass with a persistent identity, a home anchor and a chat interaction. The source separates chat from the anchor behavior. Ordinary villager AI is explicitly disabled and the anchor returns a displaced character home. Reuse the identity and conversation pattern. Walking to a barrel and following the player would need their own behavior and playtest. This was a 1.21.11 project. Copperline runs on 1.21.1.
- **TurtleQuest** has the complementary example. Greg acted in a live Minecraft world through CC:Tweaked. One recorded job requested 256 logs and gathered 106. Finishing one tree did not finish the player's request. Reuse that distinction for a porter: an intention to inspect a chest, arrival at the chest, and a verified observation of its contents are three different events.
- **Copperline** already remembers personal station names and locations, first cargo, and the latest actual freight receipt. Those facts can give a companion something particular to say. The [authoring scaffold](authoring.md) can also accept a reviewed story draft today. A live Terra character would be a separate integration.

## Division of work

Minecraft owns the entity, movement, claims, inventories, and saved state. A small built-in routine should still work with no model connected. Terra could give the porter a voice using the facts they actually know. If players want delegated errands, Agentica could choose among a few permitted actions and decide what to try after each result. A casual conversation should never silently become permission to move cargo.

The first playtest would be one visit to a loaded station. Send a known stack, ask the porter to check, interrupt their path, clear it and ask again. On reaching the barrel they should report exactly what is there. Quit and reopen the world. The same porter should remember their station and the previous delivery without repeating it. Only then try longer errands.

## A passenger ticket

Registering a station records its address. Its barrel works immediately as ordinary local storage. The press and tuning open manual freight. Once a shipment has succeeded in each direction, a passenger can board at either signed, tuned barrel by crouching and using ordinary paper. Both endpoint chunks must be loaded. The intervening chunks can stay asleep.

One successful crossing costs a sheet in survival and records a personal journal entry. An unloaded or obstructed landing keeps both player and fare at the departure station. The service gives players a reason to lay out an accessible receiving platform. It does not require a porter, a waypoint teleport, or operator access.

## Local research trail

The historical Minecraft MazeQuest repository is at `C:/Users/Zythis/source/repos/__draft_old/MC NeoForge - MazeQuest/MazeQuest`. At the time of review the checkout was mid-rebase. Read the preserved commit without switching branches:

```powershell
git show db6fc48:src/main/java/com/zythis/mazequest/npc/server/MazeNpcEntity.java
git show db6fc48:src/main/java/com/zythis/mazequest/npc/server/trait/AnchorTrait.java
```

The [original MazeQuest development chat](codex://threads/019b3571-43a1-7a31-8c07-b1de6908a895) separates the basic NPC from the global builder. The saved Dev World contains a per-player NPC conversation. The builder's command receipts belong to a different system. In [Gather system context](codex://threads/019def6b-a46f-7170-a208-9e3b440dc378), the discussion also records work that remained on automated lookup. Neither establishes that the villager could independently build a room.

In `C:/Users/Zythis/source/repos/Agentica.TurtleQuest`, see `docs/turtle-chat-preflight.md`, the `PacedGatherLogsTask` in `mod/turtlequest-neoforge/src/main/java/com/turtlequest/TurtleQuestMod.java`, and the world trace `run/traces/tq-703ed740803f40d5ae4c27726b7f8595/events.jsonl`. The Codex chats **Inventory TurtleQuest active work** and **Assess custom turtle chat UI** distinguish working behavior from proposed UI. Agentica's local contract is in `C:/Users/Zythis/source/repos/Agentica/docs/Agentica.RuntimeContracts.md`.
