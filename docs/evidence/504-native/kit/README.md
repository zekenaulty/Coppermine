# Newly added models and screens

The [current census](../current.json) uses the exact #828 squash `88e181dc5563f3c211fdd163ac29f32ddfa80a6a`, the previously traced shared slot list and the three matching Test 0033 ZIPs. Run `python3 current.py REPO DIRECTORY_OF_ZIPS` in the parent folder. It checks the pinned edition digests and stops if the underlying asset tree changed relative to the original census.

* Each pack includes 189 of 189 Coppermine block PNGs, 314 of 314 item PNGs, 34 of 35 entity PNGs and all eight distinct shared textures used by the new models. The exception is the Bench Golem, which inherits the mod texture.
* At 16×, the game supplies all 61 Coppermine GUI PNGs. Larger editions override 33. The numbers include inherited art and placeholders. They measure the files available to the renderer, not the fraction of screens that need new painting.
* The construction blueprint is a shared-texture item model. The new Sealed Blast Grate is a block. Its grate and inset use copper and lava. Check adjacent surfaces and motion before changing these shared materials.

## Actual client

Rows are 16×, 32× and 64× using one unmodified Test 0033 pack at a time. [Hotbar at native scale](hotbar.png) · [Held blueprint](hand.jpg) · [Placed grate and table](grate.jpg) · [Table](table.jpg) · [Empty library](library.jpg)

Same disposable client as [the creature study](../tall/README.md), 1280 by 720, GUI scale 2. Set a Sealed Blast Grate at (0, −60, 10) and a Schematic Table at (−2, −60, 10). Hold a Construction Blueprint in slot 1, with the grate and table in slots 2 and 3. Stand at (1.85, −60, 8.15), yaw 30, pitch 20. Hide the HUD to inspect the world model. With an empty hand at (−1.5, −60, 7.5), yaw 0, pitch 20.5, use the table and select Blueprints. Check the message, inactive controls, active Back control and return to the table.

The material slots rendered and the empty state was legible at every edition. The 16× interface uses the default font. The 32× and 64× libraries share a painted font. The panel itself uses Java fills. A new background PNG alone would not change it.

Still open on #504 after defect review:

1. Check populated library pages, material costs, selection and confirmation states, other GUI scales and translations.
2. Check MillUpgradeScreen using a completed builder-owned workshop in Survival and a book. A loose machine does not exercise that flow. Check the changed CoordinatorScreen and active Project Table through StationUi and StationArt.
3. Check adjoining grates, distant seams and animated materials in context. Check newly registered models and screens against the live branch before designing art. Keep the nine separately reviewed animation changes distinct from this release.
