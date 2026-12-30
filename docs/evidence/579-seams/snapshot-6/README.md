# Snapshot 6 · three still repairs on actual blocks

[Prior asurine pass](../0032/README.md) · [Sandstone and tuff trials](../edge-trials/README.md) · [RGB and PNG checksums](pins.csv) · [Client measurements](views.csv)

## Inputs

- Candidate `934415ba46467594f43c640378322f57c5a2d7bc` against its matching base `88e181dc5563f3c211fdd163ac29f32ddfa80a6a`. Main advanced to `7024837e29f91c0f896479ffd817641325f08bbf` during qualification. Only WorldStartGameTests.java changed.
- [Published Test 0033](https://github.com/zekenaulty/Coppermine/releases/tag/copper-canvas/test/0033) and [recipe](../../../../releases/copper-canvas/test/0033.json). SHA256SUMS digest `80a3ef27d76dcd2dcbfc91681a89dd8e1fdcda6becd0c2e8240f2f0d2767db60`. Verified all five assets.
- Producer `45972d314e9044cdfe01f56d4139e3178c6ae653` reads the 97 approved repairs. Main also includes the nine procedural animations. Their packer difference is the motion change. No block model, provider lock or tiling helper difference.
- Artwork `dea7d380cd82ce310d33a96ad030e1ccda587731`, snapshot ID `6d02cc39ee466a9190542b2582a4b07be68412d9d31d84149b314712248bd3b6`. Clean detached checkout, inventory identity and canvas_assets check-tree passed. The three masters and sandstone base matched the inventory and earlier SHA-256 values. Asurine gates on its master. Sandstone and tuff gate on the final uncorrected RGB, including composition. All six RGB pins matched the published PNGs after decoding.

## Reproduction

Use the locked authoring environment, Snapshot 6 and the [earlier selective command](../0032/README.md#reproduce-the-selective-build) in each clean checkout. Change the name to `test 0033`. Add all keys of [native-repairs.json](../../../../art-and-assets/copper-canvas/plans/native-repairs.json) to the 17 IDs after `--only`. Use empty output folders per build. Check the generated PNG hashes against pins.csv.

The clean selective outputs had identical inventories at each size, with 126, 133 and 133 entries. Each run validated all 97 approved repairs. The only three differing paths per edition were:

- `assets/create/textures/block/palettes/stone_types/cut/asurine_cut.png`
- `assets/create/textures/block/palettes/stone_types/cut/tuff_cut.png`
- `assets/minecraft/textures/block/sandstone_bottom.png`

Reused the verified complete 0032 and earlier motion builds for unchanged files. Repackaged with canvas_build.package and validated with inspect_zip. Replaying the 97 overrides and pack metadata on released 0032 reproduced each published 0033 ZIP byte for byte. Overlaying the base and candidate selections on the prior motion builds gave the following private client ZIPs. Equivalently, overlay the two selective outputs on verified 0033. These are selective rebuilds with full archive comparisons. No fresh full producer run.

| Size | Published 0033 SHA-256 | Main comparison SHA-256 | Candidate SHA-256 |
|---|---|---|---|
| 16 | d02cdcb3e46f9de65334842d899470e1776acd7e9fbf7f557406ffd0be41a4b1 | 0429e06d5f44fa9af86d5935c53457d3c384484fc4582bc1cd7c5f882546ba5d | 0ab7c573d269d2804edcc469c551a9c05e9b3ad565631d242e4ec6c2f1631f7a |
| 32 | 704883e9ac163e6186f577f4284cf53c57202ee90041bedd017e35084f88b5fc | b18a3d512dce6ee99de474b20fe7e774200dec8a5736c9c942945a7f905acc17 | 761768e3fb774b20a46cd01e2a4cd3b97af53ac77b3df28b2842869d535928e7 |
| 64 | ca6720940617faaec1993cfadd0898c477e2a2b04bbf051a3c237275ac5fcba4 | fe696cab2878199f204226e48d1864ef8e4a6d28a05630228fd3e34c635b1b8f | 630c876a634d4ac4ef46ba470a567368be0dd571099aee2470e265544dd80db0 |

The 16× comparison archives contain 3,958 entries and both larger editions 4,521. Relative to published 0033, the main archive replaces nine PNGs and adds their nine metadata files. Relative to that main archive, the candidate changes only the three stills. No additions or deletions. All 97 overrides, 70 native animation PNG/metadata pairs, nine motion pairs and every other entry match main. The 64× candidate hashes also agree with the earlier private trial pixels. The 64× checks here concern the producer and ZIP. Prior in-game evidence used real sandstone and tuff, with a cube proxy for the asurine trial.

Offline checks were requested while the branch waits for the shared queue. With WINDIR pointing to the private font setup and PYTHONPATH=scripts, `python -m unittest discover -s scripts -p '*canvas*test.py'` passed 282 tests without skips. Running the 16 scripts/art test modules by qualified module name passed another 102. Discovery without the font setup initially skipped seven font cases. Direct file discovery under scripts/art initially failed two relative imports. Both issues were resolved in the invocation. No CI claim or GameTests.

## Four standalone cold clients

The private runs used Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, the earlier 0032 Coppermine client build, MineClient Bridge 1.1.8+drag1 and llvmpipe at 1080×640. Each launched from its own empty disposable profile with one complete comparison ZIP active. Verified the loaded resource name and copied ZIP digest. No reload or proxy blocks. Use the [uniform lighting and projection procedure](../edge-trials/README.md#client-method-and-limits) with the [first pass coordinates](../0032/README.md#matched-private-client-views), explicit distances 2.5 and 8.0 metres, the real underside of sandstone and north faces of cut tuff, cut asurine and polished andesite.

| 8 m Y jump | 16× main → candidate | 32× main → candidate |
|---|---|---|
| Sandstone | 16.33 → 4.90 | 15.63 → 4.65 |
| Tuff | 10.98 → 3.23 | 13.33 → 3.93 |
| Asurine | 9.87 → 6.48 | 12.05 → 5.76 |

All 32 views matched their second exposure pixel for pixel. The four polished-andesite pairs matched across builds. No invalid animation index was observed. The clients exited cleanly and the display stopped.

In matched crops the sandstone ruler line softens, while a visible course remains. Tuff keeps the small facets. Asurine still has the diagonal motif and a small increase in X band range, up to 0.42 luma. Recommend grouped visual review of these three. This static comparison does not establish player acceptance, motion quality, a blind verdict, or a resolution of the two held art cases. No screenshots or private pack archives are in this receipt.
