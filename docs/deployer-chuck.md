# The Deployer Chuck

Design proposal for an Assembly or Artisan Golem wrist fitting. The ordinary Deployer already puts parts onto a workpiece. The chuck would let the same hand pick up an Omni-Tool, use one of its learned functions, and return to placing parts. A player could watch the collar close, the wrist turn and the jaws open at the end of the stroke.

![Concept art of a docked golem trimming sailcloth, with an exploded view of the chuck and interchangeable heads](diagrams/deployer-chuck-concept.png)

## Four workshop jobs

| Job | What the player supplies | What the wrist does | Where it fits |
| --- | --- | --- | --- |
| Restore a copper grate | An exposed copper grate and an Omni-Tool with its axe function | Scrapes one oxidation stage. One fresh copper grate comes back to the drawer. | The pack's installed Create 6.0.10 already has this deploying recipe and asks for a retained axe. The proposed chuck supplies that action. |
| Trim a rotor sail | Woven flax cloth and an Omni-Tool with Shearing | A clamp holds the cloth under tension. The shear makes one cut and delivers a cut sail panel to the next step. | A proposed alternate route for making white sails. It gives a flax grower and a golem with Shearing a joint order worth filling. |
| Seat a shaft collar | A shaft, a brass sheet and an Omni-Tool with Engineering | The Deployer fits the sheet to the shaft. The chuck then holds a socket for a quarter-turn that locks the collar. | A proposed rotor-service part. The real shaft and sheet are built into the part. Only the socket returns. |
| Crimp a cable lug | Copper sheet, a length of wire and a crimp head | The first stroke inserts the wire. The jaws close on the lug for the second stroke. The bench returns one finished terminal. | A possible future equipment or conduit part. The new head would teach a distinct operation without giving the golem a second inventory. |

**The first playable test should be the grate.** It already has a recipe, a familiar before-and-after appearance and a natural home on Copperline machines. The recipe is `create:deploying/copper_grate_from_deoxidising`. Exposed copper blocks provide a second real example with the same axe action. Precision Mechanisms make a good control case. Each loop still takes a small cog, a large cog and an iron nugget from the table. Likewise, a retained honeycomb block in Create's waxing recipes still has to be supplied as honeycomb. A retained ingredient alone is insufficient evidence of a tool action.

## What the operator should see

JEI would show a reusable head next to the workpiece, with wear per stroke where the operation charges wear. The golem would preview the exact function and what the table will consume. For the sail order, a useful status would read **Cutting rotor sail · needs Shearing on fitted Omni-Tool · 1 cloth reserved**. A blocked drawer would instead say **Sail panel finished · waiting for 1 output slot**. A full drawer has no dependable completion time; an active stroke can display remaining ticks at the current RPM.

Use the golem's existing paid-work record to keep the intermediate, its step index and the tool payment together. A completed stroke pays its configured wear or skill credit once. Reopening a world with a finished panel waiting for drawer space should deliver one panel and preserve precisely the wear already recorded. The dock's rotation supplies the stroke. A portable engine or battery can remain a future equipment decision.
