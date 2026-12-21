# Moving to Create: Coppermine 0.41.0

**Start a new world in a separate instance.** This is the one-time registry change approved in [#382](https://github.com/zekenaulty/Coppermine/issues/382). The previous game stored blocks, inventories and dimensions under `mycraft`. A new world starts with zero progress. Nothing here deletes or converts your previous saves.

## Switching over

1. Stop the client and server. Back up the entire old instance, including all world directories, configs, mods, datapacks, resource packs and server settings. Keep the old build with the backup. Check that you can restore a copy in its own directory.
2. [Build](handoff/engineering.md#build-and-release) and import `dist/create-coppermine-0.41.0.zip` as a **new** instance. From a source checkout, open [Play Coppermine.cmd](../Play%20Coppermine.cmd). Use Java 21, Minecraft 1.21.1, NeoForge 21.1.268 and the [pinned dependencies](installed-mods.md), including Create. Use the same pack version on the server and every client.
3. Check that the Mods screen shows **Coppermine** once. A clean server uses a fresh working directory and an unused world name. Before opening it to players, [choose the industrial mode](industrial-difficulty.md#fresh-dedicated-server-or-reset). Reapply server access rules and allowlists. Keep the old world, player files, configs and quest database in their old instance.
4. Create a world or join the fresh server. Check `/coppermine status`, JEI and the quest book. Save, stop and reopen. For rollback, stop both sides, preserve the new world separately and restore the complete previous instance plus the matching backup. Never downgrade a Coppermine world in place.

If Coppermine refuses a save, leave the markers intact. The guard checks both level metadata files, the old industrial journal, dimension directory and saved-data markers before granting normal world access. Unreadable metadata also stops loading. Repair damaged backups using the original version. The check cannot identify every hand-edited world or detect old contents pasted into a new world. A missing warning does not certify compatibility.

## Identity map

| Previous | 0.41.0 |
| --- | --- |
| Mycraft: The Copperline pack, The Copperline mod | **Create: Coppermine** pack, **Coppermine** mod. The Copperline remains the freight network and its story. The project is independent of the Create team. |
| Coppermine repository | [Same owner and URL](https://github.com/zekenaulty/Coppermine) |
| Mycraft root, `demo/`, `-Pdemo`, `--profile demo` | Gradle root `coppermine`, `coppermine/`, `-Pcoppermine`, default packaging profile `coppermine`. Both demo flags alias the new build. Plain Gradle remains the development kit. `guidance` remains a separate 0.2.0 pilot. |
| `mycraft-copperline-*.jar`, `mycraft-demo-*.zip` | `coppermine-0.41.0.jar`, `create-coppermine-0.41.0.zip`. Update external installer patterns. Never install both JARs. |
| `Play Copperline.cmd`, `Copperline Textures.cmd` | `Play Coppermine.cmd`, `Coppermine Textures.cmd`. Old filenames forward to the current tools. |
| `runs/demo-client`, `runs/demo-server` | `runs/coppermine-client`, `runs/coppermine-server`. No save fallback. Only hash-verified dependency JARs can be reused from `.local/mod-cache/demo`. |
| `dev.mycraft.copperline` | `dev.zythis.coppermine`. Recompile integrations and update mixin targets, enum extensions, event subscribers and reflection. Existing Java class names such as `Copperline` remain internal. |
| `/copperline` | Use `/coppermine` in chat and `coppermine` in the server console. Update scripts and shortcuts. Coppermine leaves the old command name free for other mods. |
| NeoForge `mycraft`, `mycraft:<path>` | `coppermine`, `coppermine:<path>` for owned registry and packet IDs. For example, `mycraft:project_table` becomes `coppermine:project_table`. This includes items, blocks, entities, block entities, components, menus, recipe types, serializers and JEI categories. |
| `assets/mycraft`, `data/mycraft`, `*.mycraft.*` translation keys | `assets/coppermine`, `data/coppermine`, `*.coppermine.*`. Check models, Ponder scenes, templates, tags, loot, advancements, difficulty recipes and FTB face textures. Keep vanilla and third-party namespaces, including tags contributed under their names. |
| `mycraft-server.toml`, `copperline-view-filters.json`, `copperline-industrial.json` | `coppermine-server.toml`, `coppermine-view-filters.json`, `coppermine-industrial.json` in the new instance. Re-enter custom values deliberately. |

## Why the world boundary matters

- Chunk palettes, item components and block entities store registry keys. Belts, drawers, packed machines, refinery work, conduit filters, reservations, freight cargo and companion equipment can contain further inventories. Text replacements in a save cannot safely preserve their counts, owners or paid costs.
- The dungeon, Wilds, monster arena and proving ground now live under `dimensions/coppermine/`. Home and return positions, portals, offline respawns, companions, towns, claims, arenas, vaults and WorldEdit records refer to world-specific dimensions and UUIDs. Keep the matching `data/mycraft_*.dat` files with the old world. Fresh saved data uses `coppermine_*`.
- Player skills, XP, shop discoveries, production mastery, quest claims, team IDs, recipes and advancements start together in the new world. We retain the original FTB numeric ID hash input for stable book links. That preserves references without importing old completion state.
- Historical audit records, dated art, local Windows paths, internal task names and the `data/coppermine/copperline/` story directory retain their original names. [Retarget old resource packs](../art-and-assets/README.md#use-copperline-packs-in-coppermine-0410-and-later) independently of saved games. Check distribution slugs and loader-ID availability again before public release.
