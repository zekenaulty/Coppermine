# Integrated Kiln and Freight Station

## Freight station regressions

The station tests exercise Copperline's production interaction handler with survival players on a local NeoForge server. The new station stores its 27 real cargo slots in a block entity. Its menu, comparator, item handlers and freight service read that same inventory.

- An original barrel at home paired with a Freight Station 128 blocks away. The integrated stop signed with copper under a solid ceiling. A second surveyor could not take the occupied address. Early foil, redstone and paper all stayed with the player.
- The original tuning score still applied. An incorrect final note left the foil untouched. Correcting it spent one copper sheet. Sending ten named torches delivered eight and kept two at home. One dust paid for each direction. Only the return delivery earned passenger access.
- A retrofit of the home stop kept the original personal route data, including tuning and return-freight history. A survival passenger could then travel between the two compact stations for one paper. A recorded address in a never-loaded chunk accepted neither freight nor fare, and stayed unloaded.
- A locked, named legacy barrel held named paper and an axe in opposite ends of its inventory. A stranger with its key and its owner without the key both failed to refit it. The owner's successful refit preserved the block entity's saved inventory, lock, name and ownership. One station item paid for the refit and the owner recovered the single old barrel and rod. Repeating the action yielded nothing extra. Breaking the station dropped one block and its actual contents.
- All six item-handler faces exposed 27 slots. A block-entity save/load preserved all stock and its metadata. Ordinary menu access kept the original named lock.

## Running these checks

From the workspace, run `gradlew.bat --project-cache-dir .gradle/copper-tests -Pdemo -PcopperTests runGameTestServer`. The combined GameTests use a disposable server world. Production does not force-load a route. Passenger tests explicitly keep their fixture endpoints loaded while exercising the paid trip.
## Workshop and machine checks

The combined suite covers fabrication at a real Project Table, rejection without the original mastery, side-specific automation, furnace timing and experience, reusable fuel buckets, backpressure, installed capacity, partial-page protection and drops. A separate full run used a vanilla hopper to carry the kiln's finished stock directly into an integrated station. Test-only progress and identities stay out of the release.

In the connected survival test, the fixture provided a stocked Project Table, an empty Integrated Kiln, one liner, cobblestone, coal, redstone and two previously signed barrel addresses. One temporary test ticket kept the field station 128 blocks away loaded. The fixture supplied original tuning and return-freight history. Kiln mastery began locked and was subsequently granted to exercise both JEI states without replaying the earlier age.

1. The native JEI runtime listed all three integration plans. A locked kiln plan refused transfer on the stocked table. Once the kiln mastery was present, JEI moved the actual ingredients into the grid. Taking the result produced one Integrated Kiln and its native fabrication receipt.
2. The player converted the signed home barrel with the held Freight Station. The original barrel and rod came back to the player's inventory. A separate locked-barrel GameTest verifies the stationary cargo-preserving conversion.
3. Through the kiln window, the player supplied eight cobblestone and three coal. Fitting the liner through a crouched block interaction expanded each of three bays from 32 to 59 slots. The active furnace cooked at its normal rate.
4. The player moved one finished stone from the Output bay to their backpack, placed it into the 27-slot Freight Station and dispatched it with redstone. The original field barrel contained the actual stone. The home station was empty and the original three dust had become two.

## Release and photographs

The connected test used Minecraft 1.21.1, NeoForge 21.1.268 and Copperline 0.7.0 with JAR SHA-256 `FF550B6694D75F8EB67EF37A4BD05491B3551879B4BB70C051A77FAF83B0688D`. The game rendered at 1440 × 900 on a private desktop using its own disposable save. The player's existing session and worlds were untouched.

| Native Minecraft capture | What to look for |
|---|---|
| [Workshop](integrated-machines.png) | The Project Table, lit kiln and refitted Freight Station stand together on an intact spruce floor. |
| [Integrated Kiln](integrated-kiln-screen.png) | One finished stone rests in the 59-slot Output bay while the next charge cooks. |
| [Freight Station](freight-station-screen.png) | The same stone has reached the dispatch inventory. |
| [JEI fabrication plan](integration-plans-jei.png) | JEI displays the Project Table layout and the original four-stone kiln requirement. |

[Read the connected-client receipt](integration-client-receipt.txt). This was a targeted equipment check with an explicitly prepared world. It does not measure a fresh player's time to earn the machines.
