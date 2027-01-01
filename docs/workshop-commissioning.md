# Workshop commissioning checks

The Pressing House is the first layout with an authored connection list. Drawings without a route supplier retain their normal physical inspections. A successful production probe is never a condition for registration or advancement.

## Which record owns the setup

The server resolves the building ID against the builder’s active personal plot, the in-place upgrade ticket or the completed building. The commissioning sheet points to that record. The player cannot choose a world position, filter stack or job definition in a menu packet. Every write checks the live site, access and installation. A Noticeboard requires machine reach for changes. The entrance plaque provides its own local access. A held guide works near its own site.

`WorkshopSetup` is distinct from the settlement’s paid commission flag. A new print gets a new identity and no operating state. A completed upgrade files the selected job and the set of learned connections on the original building. A changed layout must teach the outstanding connections before a bulk restoration is available.

## What the server checks

- Each target represents one physical conduit. The drawing specifies only its managed item faces and any required shaft ends. The inspector checks storage access, compatible primary rules, attached inventories, closed sides, active sources, matching receivers and competing exits. A different working speed or priority can remain in use.
- A lesson stores its settings with flow off. The final lesson rechecks the saved settings before enabling the prepared routes. Changing a face invalidates its pending match. Discarded plans can be replaced at the original ground corner or from the installed service view. Replacement invalidates the prior serial. Finishing removes the carried sheet.
- Product changes and restores require a fresh confirmation. Changes to an installed selector or managed face invalidate the preview. Check the work surfaces, press stroke, buffered craft, direct table transfers and partial conduit deliveries first. Clear a blockage or let old work finish before requesting the switch again.
- The Basin selector chooses the compacting recipe. Supplying heat is separate. The order table uses the installed shaped recipe, input toward the back of the lot and crafted output above. The recipe is a ghost pattern. The drawer still pays for every craft.
- Service reports the whole installation as powered only when the main drive and any installed Clockmaker pass inspection. `BenchFault` means the main drive passed and the installed bench failed. Use the specific fault to locate a missing part, disconnected hand or drive problem. A bench fault alone does not prevent setup.
- A service refresh reads a bounded observation of the selected outlet. Existing inventory cannot establish a new delivery. A separate tier III engineering probe watches the feed and delivery for up to 1,200 ticks, alongside the actual production callback. If the probe expires, start a new one.

## Reproducing the checks

Use a new disposable GameTest world on Java 21. Run the focused batches through the repository's Copperline verification procedure.

| Batch | Coverage |
| --- | --- |
| `workshop_connections` | Staged flow, edits, competing destinations, missing inventories, rates, reserves, exact samples and all four shipped recipe patterns |
| `workshop_commission` with the Pressing House layout | Registration, paid shell, in-place upgrade, private rotation, concealed access, loss, reach, repair, stale choices, recipe transitions, actual shipments and the optional bench |

The fixture uses Survival-mode server actors with staged materials and machines. Copying the project tag checks persisted state in isolation. It does not restart a server process. Parsing the four shipped recipe definitions checks the ghost layouts. Live production checks use the active test profile. These directed checks provide no evidence of unaided discovery.
