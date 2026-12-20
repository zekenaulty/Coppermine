# Copperline art and assets

![Copper and walnut Project Table with the 64× pack](2026-12-19/bench.png)

## December 19, 2026 · Workshop

| File | What's inside |
| --- | --- |
| [64× resource pack](2026-12-19/Copperline-64x.zip) | 522 Copperline textures for [build 4ebcb6f](https://github.com/zekenaulty/Coppermine/commit/4ebcb6fa8a91d96c4507b30e46e9f515d6911040). Keep this ZIP intact. |
| [Source art](2026-12-19/Copperline-art-sources.zip) | Six full-size paintings, 15 finished sprites, import receipts and rebuild instructions. |
| [Workshop gallery](2026-12-19/Workshop.html) | Open the downloaded HTML offline to switch between the default and 64× views. |
| [Factory prototype](2026-12-19/Factory-prototype.html) | Explore Network, Craft plan, Workflow and Controls with sample data. |
| [Checksums](2026-12-19/ART-SHA256SUMS.txt) | SHA-256 fingerprints for all nine files. |

On GitHub, open a file and choose **Download raw file**. To see the original paintings, extract the **source art** ZIP into its own folder. Look under `jobs` for materials, metals and the workbench, `extra-paintings` for the shaft, reactor and cartridges, and `originals` for the finished sprites.

## Save on Windows

After pulling the repository, double-click **Save Copperline Assets.cmd** in this folder. It uses the same Python 3 installation as the texture tools. It checks the files, saves them under `D:\Copperline Assets\2026-12-19` and opens the assets folder. Run it again after future pulls. It skips matching files and stops if an existing file differs. You can also copy the [dated folder](2026-12-19/) by hand.

The tool leaves the installed packs in `D:\Copperline\client\resourcepacks` alone. To try the Workshop overlay, copy the pack there **under a distinct name** such as `Copperline-Workshop-64x.zip`. Select it above **Mod Resources** before entering a world. Keep your original pack.

## In the client

| [Alloys](2026-12-19/metals.png) | [Compact reactors](2026-12-19/reactors.png) |
| --- | --- |
| ![Bronze, rose gold, steel and tin](2026-12-19/metals.png) | ![Idle and active reactors](2026-12-19/reactors.png) |
| [Heat transfer](2026-12-19/copper.png) | [Shaft rotation](2026-12-19/Conduit.gif) |
| ![Copper heat conduit](2026-12-19/copper.png) | ![Hollow shafts turning at two speeds](2026-12-19/Conduit.gif) |

## Future artwork

Put approved Copperline exports in a new dated folder. Keep each snapshot flat and list the files in `ART-SHA256SUMS.txt` using `sha256sum` with two spaces between each digest and filename. Check the copies before publishing. Keep the private painting library, client directories, third-party packs and game builds out of this folder. See the [texture build guide](../docs/copperline-art.md) for the overlay workflow.
