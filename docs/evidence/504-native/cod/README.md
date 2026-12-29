# Cooked cod · one optional icon

Keep this trial separate from Test 0033. The approved ZIPs stay unchanged. An original transparent repaint gives cooked cod three dark sear marks and a golden flank at the same angle. The existing sprite edition function uses the painted alpha. The final PNGs have one visible component, binary alpha, transparent black padding and a verified native-reader round trip.

* [Native game slots at GUI scale 2](cod.png), three rows per edition in 16×, 32×, 64× order. Each group shows the 0033 candidate, the one-item overlay and rollback. Left to right are cooked cod, raw cod, cooked salmon, raw salmon, comparator, repeater, raw cod ×12, cooked cod ×12 and cooked salmon ×12.
* [16× at GUI scale 1](small.png) repeats these three rows in a new uninstrumented client. No zoom or hover labels in either strip.
* [Enlarged comparison](trial.png), left to right, shows raw cod, approved cooked cod, trial cooked cod and cooked salmon. [Measurements](metrics.json) put the mean absolute difference per overlapping RGB channel between raw and cooked at 19.43 before and 66.29 after at 16×. The numbers describe color difference, not a player recognition study. The comparator and repeater retain different plates and post spacing, so this trial leaves them alone.
* [Slot check](../slots.py) compares nine cells per row in the original 1280×720 screenshots. [Hashes](../slots.json) confirm only columns 1 and 8 change and every row rolls back exactly. The same guarded client revision and disposable settings as the [reload test](../font/README.md) were used, with fresh worlds and the 0033 local builds. The normal-timing probe observed the GUI scale 2 run. The scale 1 run had no probe.

To preview, enable only the matching resolution overlay above the corresponding Test 0033 edition. To revert, disable that overlay. Prefer a cold start on a client without the reload correction. No raw master, review ZIP or new production entry is included in this evidence branch.
