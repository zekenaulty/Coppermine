# Mobile workers and supported island villages

Verified December 12, 2026 with the staged play jar SHA-256 `765da491d819229cfe2777729897e96f51fbf70a09da0e080830dc5246c0b196`. The client used its own disposable profile and world, separate from the player's open game and saves.

The native Survival interaction linked an Artisan with the Omni-Tool, registered a barrel and an irrelevant stone block, inspected both registrations, removed and restored the irrelevant one, and opened **Power and routes**. A real inventory transfer fitted a Spring Cell. The dock wound it from a 64 RPM motor while the top shaft stayed at 64 RPM and the rear Project Table stayed linked. The recipe ghost sample used the same callback and server payload as JEI drag-and-drop.

![A fitted Spring Cell, separate engine slot and route controls](power-and-routes.png)

The worker navigated around the stone wall, collected 16 iron ingots from the barrel and returned them once to its shared drawer. The barrel finished empty and the same worker UUID remained at the dock. Close views showed the smaller tracked model travelling and seated in its frame. Road wheels rotate on fixed axles; tread movement follows travelled distance. The vacant dock keeps its installed drive.

A second native trial paused navigation after collection, saved the world and shut down the client normally with 16 ingots in the dock-owned cargo. A fresh client process restored worker `0df7c3f1-94b5-402c-94d7-c2ad6768c0ba`, walking entity `993196df-3817-410f-87a4-b05681fbf802` and its returning trip. After navigation resumed, the shared drawer received exactly 16 ingots and the source remained empty. Both client processes exited with code zero.

![The Artisan travelling beside the obstacle](travelling.png)

The server suite passed **476 required GameTests**, including the existing stationary and equipment regressions. Mobile checks cover paid-work admission, return reserves, blocked exits, registered faces, irrelevant and replaced blocks, four concurrent workers, protected stock, full delivery targets, fluid trips, gardener crop choice, engine removal, rear shaft transmission, saved cargo and packing/revocation. A full basin and protected remote supply cause no departure. A vanished supply clears the earlier charging message. A drawer with one free space fetches one item without repeating an empty trip. Clearing an order recalls its automatic fetch and leaves the remote stock intact.

In the four-worker sample, each worker made at most six native path requests; the largest cumulative search time for one worker was 14.20 ms. This is a fixture measurement, not a universal timing guarantee. Production evaluates at most eight ports every 40 ticks, caps capability scans at 4,096 slots and requests paths at most every 40 ticks. It does not force chunks. Navigation fixtures own temporary chunk tickets and release them after their batch, so an unspawned test player cannot accidentally invalidate the test area.

The native Sky village at **53832, 90, 53368**, seed **672941**, had the saved final support piece. Of 345 sampled plank, cobblestone and farmland floor blocks, **zero had air immediately beneath them**. The screenshot below shows the same generated village after its chunks reached the client. The foundation GameTest additionally checks clipped writes, preserved building blocks and water, grass caps, idempotence and serialization. Existing saved village starts are not rewritten.

![Newly generated Sky village with its supported grass deck](village-foundations.png)

Automatic lost-worker replacement, remote sowing/watering, thermal engines and team controllers remain future work. See [the player and runtime guide](../../mobile-golems.md) for current recovery and operating limits.

The exported `mycraft-demo-0.36.1.zip` embeds the same staged jar, verified by hashing the embedded bytes. Archive SHA-256: `9785c54a7de3062690ebf7d109202eae9dade2c35a0178992c3c690e9b646ad8`. Its pure-MDK server boot loaded ten quest chapters and 151 quests and shut down cleanly. The unchanged Python suite passed 18 tests, and the quest compiler check passed before packaging.
