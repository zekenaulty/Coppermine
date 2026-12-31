# Copper & Canvas releases

Download the named **Copper-and-Canvas-…zip** asset under [Releases](https://github.com/zekenaulty/Coppermine/releases).
Put it intact in the client's resourcepacks folder. GitHub's automatic source archives contain code, not playable editions.
To verify a download, save SHA256SUMS alongside it and run `sha256sum --check --ignore-missing SHA256SUMS`.

## What the tag means

One tag selects one reviewed definition and all its editions. The tag points to the commit containing this workflow
and the small JSON recipe. The recipe independently pins the processing code and artwork. This combines the code-tag
entry point with independent release definitions (#668) without requiring another branch or putting executable code
in the artwork history. It also works for pipeline commits older than the workflow. Keep pinned source commits reachable
even after import branches retire. Never retarget a published tag.

[0028](../releases/copper-canvas/test/0028.json) is a **test of the release system** using the verified Snapshot 1
checkpoint (#662) with the pipeline tagged for Test 27. It does not claim to contain later unpublished paintings or
match any particular historical ZIP. Test numbers here identify release recipes. Leave the original test tag intact.

## Prepare and review

1. Select full, accessible commit IDs using the [checkpoint guide](../.agents/skills/copperline-retexture/references/copper-canvas-checkpoint.md).
   Keep the artwork checkout standalone. Review the selected pipeline and dependencies before approving a recipe.
   The inventory's uploader revision may differ from the packer. Check the latest inventory in that checkout with
   `python scripts/canvas_assets.py check-tree ART` from the pipeline directory. Choose the exact checkpoint whose
   inventory you need. Do not relabel or silently fall back to other artwork if validation fails.
2. Copy the example to `releases/copper-canvas/test/NNNN.json` (4–8 digits, quoted version) or
   `releases/copper-canvas/release/X.Y.Z.json` (stable). Set schema 1, channel and matching version.
   Set pipeline, artwork, inventory, snapshot_id, minecraft, neoforge and lock_sha256 (SHA-256 of the pipeline's
   `coppermine/mods.lock.json`). The supported target is 1.21.1 / 21.1.268. Choose distinct editions from
   16, 32, 64 and 128. For example, `"editions": [16, 64]` makes two packs in one release. Unsupported sizes,
   unknown options and tag/recipe disagreement fail closed. Schema 1 uses the packer's standard variants and fonts.
3. Preview from the definition checkout. Omit the last two options for a schema-only preview. Use
   `--compare copper-canvas/test/0028` on a later definition to see input changes.

```bash
tag=copper-canvas/test/0028
python3 scripts/canvas_release.py "$tag" --pipeline ../pipeline --art ../artwork
```

4. Review the new file in a PR to main. The workflow's tests have read-only permissions. After merge, select the
   reviewed main commit containing the definition. Verify that it includes the workflow and expected recipe. With
   release authorization, create **one** new tag and push it. A tag creation publishes all editions automatically.

```bash
git tag "$tag" "$reviewed_commit"
git push origin "refs/tags/$tag"
```

For a GitHub client that can create branches but cannot create tags, create the **new branch**
`canvas-request/test/0028` at that same reviewed commit **instead**. This is an explicit request for a test
prerelease. The same workflow builds first, checks the assets, creates the missing tag with the job token and publishes
in that run. No second event is needed. Never use the request branch for stable releases. Use only one trigger.
The create event ignores updates to existing refs. No routine pushes to main, assets or development branches publish.

## Check contributor paintings

For [Living Gallery](../art-and-assets/copper-canvas/gallery/README.md) editions, the pipeline
pin also selects the mod's contributor index, variants, credits and finished PNGs. Retain the
reviewed pipeline commit and pair the download with a mod build containing those IDs. The
artwork snapshot still supplies its existing library. These additions leave vanilla coverage
and the shared canvas back unchanged.

The packer derives 16× and 32× from the native 64× sprites. Larger editions keep native detail.
Use a clean folder. A selective build accepts `--only coppermine:painting/gallery/<uuid>`.
The release builder checks the complete gallery in each final ZIP when the selected pipeline
contains the gallery checker. From that pipeline checkout repeat the check with
`python3 scripts/canvas_gallery.py PACK.zip 64`, substituting the requested edition size.
Missing, duplicate, stale or unexpected files in the gallery fail verification.

## Check inherited icons

Snapshot 6 inherits regeneration and the red and blue map banners from the game at
every size. The reader also accepts a complete set of three reviewed plates. When
present, use the exact banner cells at 16×, 32× and 64× and the regeneration cells
at 32× and 64×. At 16× the effect stays inherited. At 128× all three stay inherited.
Never stretch or crop a smaller cell to supply an unreviewed edition.

Use a fresh output folder. Inheritance requires the PNG and its metadata to be absent.
A selective ZIP includes the entire folder, so an old icon or sidecar can invalidate
a ZIP even when the selection contains only unrelated textures. The packer reports
the conflicting resource before writing the ZIP.

## Verify and recover

- Keep publish authority with trusted maintainers. Restrict creation, movement and deletion of release tags and
  request branches through repository rules. The workflow requires a commit reachable from main, but a ref author
  with permission to replace the workflow could also replace that check. The build has no write token. The publisher
  checks out the control revision independently, validates the staged files as data, and never executes the selected
  packer. Do not add secrets or image credentials.
- A manual run of **Copper & Canvas releases** takes the recipe tag as input. Select the original definition ref
  for replay. Manual runs only stage Actions artifacts. The runner checks out two additional shallow trees, verifies
  the client, mods and fonts and builds each edition in sequence. Check the logs for times and free space. Test
  tags publish prereleases. Neither test nor stable packs promote themselves to the mod's latest release.
- Inspect manifest.json, build-report.json and SHA256SUMS. Compare the report's per-entry hashes separately
  from the ZIP digests. The pack audit checks indexed misses, guide residue and atlas fit. Check the listed vanilla
  fallbacks. For the legacy single-frame Realms trial icon with six-frame metadata we omit only those two overrides
  in the disposable edition, preserving the game's animation. In-game playback still requires separate verification.
- Rerun failed jobs on the original Actions run for a transient failure. Only matching draft assets are reused.
  Missing files in a draft can be uploaded. A conflicting draft, partial public release or changed digest stops
  publication. If the creation event was missed, a maintainer can use the matching test request branch on the same
  commit. For stable releases use a new reviewed version after confirming the old release state. Roll back locally
  by selecting the prior pack. Never force-push or overwrite old downloads.
- To reproduce on Ubuntu x86_64 with Python 3.12 and two clean checkouts, use the following commands. No generation,
  game launch or paid credentials are needed. A previously downloaded client can be provided via CANVAS_CLIENT_JAR
  and must match the same checksum. Keep output outside the source directories.

```bash
python3 -m pip install --require-hashes --only-binary=:all: -r scripts/canvas-requirements.txt
python3 scripts/canvas_release.py "$tag" --pipeline ../pipeline --art ../artwork --output resolved.json
python3 scripts/canvas_build.py --manifest resolved.json --pipeline ../pipeline --art ../artwork --output packs
python3 -I scripts/canvas_publish.py --dry-run --tag "$tag" --commit "$(git rev-parse HEAD)" --manifest resolved.json --assets packs
```
