# The fonts in Copper & Canvas

The pack draws its text from bitmap sheets in `assets/copper_canvas/textures/font/`. Coppermine's pipeline
(`scripts/art/canvas_font.py`) renders them from two typefaces, as Windows installs them:

- **Zilla Slab Bold**, Version 1.1. Copyright 2017, The Mozilla Foundation. Licensed under the SIL Open Font
  License 1.1, with no Reserved Font Name: see `ZillaSlab-OFL.txt`. It draws the Latin letters and punctuation.
- **Noto Serif Bold**, Version 1.02. Copyright 2012 Google Inc. All Rights Reserved. Licensed under the Apache
  License 2.0: see `NotoSerif-LICENSE.txt`. It draws the accented, Greek and Cyrillic letters and the digits.

**What was changed.** Each face's glyphs were rendered to bitmaps at the game's text size and laid out on the game's
font sheets. The sheets are a Modified Version of Zilla Slab, so they're distributed under the SIL Open Font License
1.1. The glyphs rendered from Noto Serif keep its Apache License 2.0 terms. The font files themselves aren't in
the pack.

The pack's paintings are not covered by these licences.
