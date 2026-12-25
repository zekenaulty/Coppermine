# The magenta check and the horses' noses (#504, Dec 25, after Test 9)

The owner tested Test 9 ("much much much better") and noticed:

1. The polar bears' ear tips were magenta.
2. The horses' noses had "the sheep face/camel problem".
3. The block-break cracks had magenta near the end. This came from an older pack: Test 9's cracks are pure grey
   (`GREY_OVERLAYS`).

They also asked: "is there a cheap magenta check we can do to our textures?"

## The magenta check

`copper_canvas.py magenta PACK` lists, texture by texture, the guide magenta that the game's own art does not
explain (`guides.stray_magenta`). Only pinks and magentas count: hue 280 to 350, by `guide_pink`'s test. A pink is
skipped when the game has any pink or purple within two game texels of it. A texture is skipped entirely when its
game art puts pinks or purples on 1% or more of its texels, so amethyst, chorus, magenta wool and the dragon's eyes
are left to the eye. Violet-blues are not counted: an early version flagged a blue shulker and a black cat's sheen,
and "fixing" them speckled the fur.

There are two kinds:

- **At a cut-out's edge**, within a game texel of a clear one. This is a sliver where the painting met the guide's
  ground. The polar bear's ears are this kind. Test 9 had it in about 360 textures, mostly entities:
  - wolves, cats, llama decor, zoglin and silverfish
  - signs and shulkers
  - the dragon's wing edges, and the black cat's collar band

  `pack` now refills these from the paint beside them (`guides.unmagenta`, which uses `despill`).
- **Inside a face**: strong magenta painted as part of the picture. Test 9 had it in about 10 textures:
  - the blue-and-yellow parrot, in part of the texture the game leaves white
  - the illusioner's robe dots
  - Create's nixie tube and indicators
  - a music disc and a shulker box

  These are only reported. A part painted in magenta needs a look, not a guess: recolouring them from the game's
  texels turned the parrot white.

`MAGENTA_KEEP` opts a texture out.

## The horses' noses

Each horse muzzle was painted as one portrait over its front face (texels 5,30 to 9,35) and its right side face (9,30
to 14,35). The nostrils were centred on the line between them, so in game half the nose sat on the muzzle's side.
`FACE_MOVES` / `guides.move_face` fixes this at pack time:

1. The nostrils are found as the darkest texels.
2. A window as tall as the front face, and half again as wide, is scaled into the front face.
3. The right side takes the plain left side, flipped.

This covers the seven horse coats, the zombie horse, the donkey and the mule. The skeleton horse has an open muzzle
frame and keeps its own fix (`CUTOUT_GAME_ALPHA`).
