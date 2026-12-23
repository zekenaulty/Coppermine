# #434 at-a-glance quest cards: GUI scales 2 and 3

McBotty captured the six prototype cards from #455 in the quest book, as a player sees them. The scene is `tools/mcbotty/scenarios/quest_glance_cards.py`.

## Scene
- **Client.** A disposable QA client, window 1280×720 (`launch --window 1280x720`).
  - GUI scale 2 gives a 640×360 GUI.
  - GUI scale 3 gives 427×240, the smallest GUI a 720-pixel-high window allows at that scale.
- **World.** Creative, Superflat, on the Normal profile. The Expert frame comes from the same world after `/coppermine difficulty set expert` and a rejoin.
- **Cards.**
  - Four stone for the sill (the first kiln)
  - Parts for a second kiln
  - The shed with two wheels
  - Four times as fast
  - Four stones in a stream
  - Omni-Tool field notes
- **States.** For each card, the scenario completes the card's dependencies, resets the card and opens the book on it (`/ftbquests open_book <id>`). It then completes the card and opens it again.
  - Three cards (second kiln, two-wheel shed, four times as fast) are `hide_until_deps_complete`. A player never sees them locked; they appear once the dependency is done. Their "open" frame is the first view a player gets.
  - The other three have no dependencies and are open from the start.

## Frames

| File | What it shows |
|---|---|
| `scale2-open.webp` | All six cards at GUI scale 2, as first opened. |
| `scale2-completed.webp` | The same after their tasks are complete: ticked tasks, claim markers on rewards. |
| `scale2-scrolled-to-end.webp` | The four cards whose text runs past the panel at scale 2, scrolled to the end with the mouse wheel. |
| `scale3-open.webp`, `scale3-completed.webp` | All six cards at GUI scale 3. |
| `second-kiln-scale3.webp` | One full frame at scale 3, Normal. |
| `second-kiln-expert-scale3.webp` | The same card on Expert, which pays its own Pressure Frame and Thermal Regulator (#457). |
| `keys.webp` | The second-kiln card after Tab, Down and Right, then after Escape. |

## Findings
- **Wrapping.** Every glance line wraps inside the panel at both scales. No text is clipped at the sides, and the coloured labels stay with their lines.
- **Placement.** At scale 3 every glance block fits above the fold. Ada's story starts below it and scrolls. At scale 2 the glance and the start of the story fit together.
- **Counts can break from their item.** At a line end, "3 ×" can sit on one line with "Chest" on the next. No-break spaces between the count, the × and the item would keep them together. That needs a check that Minecraft's font draws U+00A0 at a normal space width. This is a presentation choice for the owner.
- **Completed cards read the same.** The glance is part of the description, so "Claim here" still reads the same after the rewards are claimed. FTB's own reward markers show what is left.
- **Keyboard.** Tab and the arrow keys do nothing on an open card, because FTB Library's quest screen has no keyboard focus. Escape closes the card to the chapter view. Scrolling needs the mouse wheel. The glance changes none of this.
- **Ada's story.** It is unchanged in all four profiles. A text comparison against the description before #455 shows each card's story lines identical, with the glance lines and one blank line added above. Parts for a second kiln was later reworded by #457 (the funding decision), not by the glance.
- **Transient toast.** A "Chapter completed!" toast from completing a dependency overlaps the first card's top corner at scale 3. It comes from the test setup, not the card.
