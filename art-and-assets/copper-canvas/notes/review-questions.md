# Review questions: a battery for every batch (#504)

The owner's suggestion (Dec 25): ask the same questions of every batch, from both sides. Part 1 asks after the
problems we have already found, each tied to its case in `description-cases.md`. Part 2 takes the player's and the
game's view to look for problems nobody has found yet. A batch's review answers both parts, and anything new found
becomes a case.

## Part 1: problems we have found

**Placement**
- Does every feature sit on its own square, where the game draws it? A face, eye or snout across a seam, or one
  portrait painted over a whole strip (the sheep, the bogged, the chicken: case 28). `face_drift` checks heads; the
  contact sheet checks everything else.
- Does every region keep its place and size against the game's layout (UV islands, a chest's latch, a bed's pillow)?
- On a small head (a cat's is five texels by four), is the face no wider than its square, and is a part with its own
  box (ears, gills, a beak) left off the head and not given the face (the cats, the axolotls, the chicken: case 30)?
- On a face sheet, is every cell only the face it names: the face on the front, and the sides, back and top plain,
  not the creature seen from that side (the black cat's profiles: case 30)?

**Layers and parts**
- Does this layer draw only what the game's layer draws? A face on a mask or brim that has none, or no face where the
  layer carries it (the armorers, the fletcher, the bogged's overlay: case 28).
- Is a part painted as the whole thing? A leaf texture as a whole plant, half of a tall plant as a whole plant, so two
  stacked textures show the subject twice (bamboo, dripleaf, peony, pitcher crop: case 27).
- Does a layer anchored on its base still match it in colour and shape after the base was repainted?

**Shape and coverage**
- Does a cut-out sprite cover the game's shape, or has it thinned to twigs or merged into a wall (saplings, sugar cane:
  case 27)? The thin check reports covers under 45%; anything under about 80% deserves a look.
- Is every cut-out edge crisp against empty space, with no blur, halo or dark rim (wheat, dripstone)?
- Is the fault small enough for a masked repair (a few faces or texels) rather than a repaint (case 32)?
- Does an eyes or glow layer light only its eyes in game, not the whole model (the dragon: case 31)?
- Is guide magenta gone everywhere, including thin frames and the faces nobody looks at (the skeleton's head-bottom
  frame still carries a purple tint)?

**Colour**
- Is a texture the game tints (grass, leaves, sheep fur, collars, leather, tropical fish) neutral enough for the game's
  colour to apply? Does it still read in the darkest dye (a black sheep) and the lightest?
- Is the game's colour identity kept (asurine blue, crimsite red, a creeper's green, the blue parrot that came back
  lavender: case 30)?
- Is a fault in the master also in the raw return? Calibration, despill and packing change a painting after the
  painter; the parrots' raw returns were clean and their masters pale (case 30).
- Does a state (angry wolf, sleeping fox, nectar bee) stay the same animal with only the game's change?

**Words**
- Did the words describe the texture's own layer in place, not the subject as a picture?
- Did the words say what to paint, without naming what to leave out (the bamboo leaves: case 28)?
- Did the describer read the layout right (a cross-model plant read as a wrap, a side half read as a rosette)?

**Delivery**
- Is the newest test pack on top of the owner's list (the last `resourcePacks` entry) and the older ones removed?
- Does every replaced texture keep the game's `.mcmeta` (a profession hat rule, an animation)?

## Part 2: problems we may not have found yet

**Every side of the model**
- What does the mob look like from behind, from above, and from below (under the jaw, under the belly, the soles of
  the feet)? A mob named Dinnerbone or Grumm is drawn upside down and shows every underside.
- How does a baby look? Babies scale the body but keep a large head, so a head's texture shows bigger.

**Motion**
- Does anything break when the model moves: legs swinging, a ghast's or blaze's tentacles and rods, a parrot's,
  bat's or phantom's wings, a horse's mouth and tail, an opening chest, shulker or bell?
- Where two faces meet at a joint that bends, does the seam open into a visible line?

**Light and place**
- How does it read at night, by torchlight, in rain, underwater, in the Nether's red haze and in the End?
- Layers the game draws full-bright (spider, enderman, phantom and dragon eyes, the warden's spots): does any texel
  other than the glow glow? A dark soft edge on a full-bright layer can show as a halo or box.
- Translucent layers (slime and magma cube outer layers, the end crystal's glass, stained glass): does the painted
  alpha keep the game's levels, or has a soft edge turned solid?

**Distance and size**
- Can a player tell what it is at play distance (ten to thirty blocks): ore from stone, a mob's face, a sign's wood?
- How does it look in the other editions: does detail turn to noise at 32x and 16x, does a face still read?
- How does it look at 16 pixels in the inventory, held in hand, in an item frame, dropped on the ground?

**Variety and neighbours**
- Tinted textures with many combinations (16 sheep colours, leather armour in any colour, 2,700 tropical fish): does
  the worst combination still read?
- Does a new batch look like the same pack as the villagers and blocks beside it?
- Is one texture used by more than one model or mod (Lootr's chests, Create's reuse of vanilla parts), and does it
  fit each?

**What the game does that we have not modelled**
- Does the game read anything else from the texture: an emissive layer, an animation, a mipmap that blurs a thin
  sprite at distance, a blend mode, a hidden easter egg (jeb_'s rainbow sheep, Toast the rabbit)?
- Could a colour or contrast choice fail a colour-blind player where the game's original did not (redstone, warnings)?

## How a batch uses this

1. Run the automatic checks (thin, spill, grid, face drift) and read their lines in the paint log.
2. Build the contact sheets for the batch (game left, painting right, the region outlined).
3. Answer Part 1 from the sheets and the checks; answer Part 2 in McBotty from at least two sides, by day and night.
4. Write anything new as a case with its check line, and add a question here if it was not asked.
