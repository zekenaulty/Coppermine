# Copper & Canvas from a published checkpoint

Use with the [retexture skill](../SKILL.md) before diagnosing missing art or continuing someone else's work. Verify the inputs for the particular task. A live library can be ahead of its last published snapshot for days. No sync, generation or production takeover is implied. Keep blind work separate and follow the assignment's limits on builds, captures and spending.

## Find the inputs

1. Check [asset provenance](https://github.com/zekenaulty/Coppermine/issues/584#issuecomment-8104252648), the [production checklist](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8104300064) and the relevant build record on [#516](https://github.com/zekenaulty/Coppermine/pull/516). Check for later reports. Record the edition, known changes since publication and unknowns. Preserve credit for the original work and checks.
2. In the code checkout list remote **names** with `git remote`. Choose the Coppermine remote, e.g. `remote=team` in Git Bash. Check both the orphan base and pending imports. A single-branch clone may have neither locally. Use the PR, upload report and advertised full commit IDs to identify the latest complete accessible checkpoint. A partial upload, larger suffix or newer timestamp alone proves nothing.

```bash
git ls-remote "$remote" 'refs/heads/assets/copper-canvas*'
gh pr list --repo zekenaulty/Coppermine --state open --base assets/copper-canvas --json number,headRefName,headRefOid
```

3. Record which import is pending review and which is merged. If the latest is incomplete, keep the previous verified pin for unaffected tasks and report the gap. For an offline handoff use the supplied repository and refs, date the observation and mark remote freshness unknown. Never merge the import as a setup step.

## Check the checkpoint

Use an isolated checkout. Set `repo` to the approved credential-free clone URL or local Git repository, `branch` to the selected short branch name, `asset` to its full commit, and `art` to a **new** directory outside the code tree. Use Git's credential helper. The following Bash commands fetch only the requested branch. Use a server supporting partial clone to avoid downloading the entire library for a single question.

```bash
git clone --single-branch --no-tags --depth 1 --filter=blob:none --no-checkout --branch "$branch" "$repo" "$art"
git -C "$art" rev-parse HEAD
git -C "$art" ls-tree -r --name-only "$asset" -- manifest
```

Stop if HEAD differs from the recorded commit. Recheck the refs and pin a coherent revision. Select the newest complete manifest on that commit, e.g. `manifest=manifest/snapshot-0001.json`. From the code root, check the manifest identity and every input needed by the task. Replace `states.json` with the actual paths, including both master and record and the relevant configuration. This reads Git blobs, independent of local checkout edits.

```bash
PYTHONPATH=scripts python3 - "$art" "$asset" "$manifest" states.json <<'PY'
from hashlib import sha256
import json, subprocess, sys
from canvas_assets import snapshot_id

folder, commit, manifest, *paths = sys.argv[1:]
def read(path):
    return subprocess.check_output(["git", "-C", folder, "show", f"{commit}:{path}"])

data = json.loads(read(manifest))
rows = {r["path"]: r for r in data["files"]}
if len(rows) != len(data["files"]) or snapshot_id([rows[p] for p in sorted(rows)]) != data["snapshot_id"]:
    raise SystemExit("Invalid manifest")
print("Snapshot", data["snapshot_id"], "uploader", data["pipeline_commit"])
incomplete = False
for path in paths:
    if path not in rows:
        print("Outside checkpoint", path)
        incomplete = True
        continue
    try:
        raw = read(path)
    except subprocess.CalledProcessError:
        print("Object unavailable", path)
        incomplete = True
        continue
    ok = len(raw) == rows[path]["size"] and sha256(raw).hexdigest() == rows[path]["sha256"]
    print("Verified" if ok else "Integrity failure", path)
    incomplete |= not ok
sys.exit(1 if incomplete else 0)
PY
```

Compare the printed ID with the publication record. A nonzero exit means the requested set is incomplete or invalid. Only verified paths support a result. Keep the scope of the check explicit. A missing Git object or offline fetch failure leaves that path unverified. A listed file with different bytes needs integrity investigation against the same pin. An unlisted newer input limits coverage. Neither justifies repainting.

For full verification when authorized, materialize the clean clone with `git -C "$art" checkout --detach "$asset"`, recheck HEAD and require empty output from `git -C "$art" status --porcelain`. Preserve dirty trees and use a new clone. Run `python3 scripts/canvas_assets.py check-tree "$art"` from the code root. This reads the entire checkout, including PNGs. A sparse checkout gives false missing-file reports. The current checker accepts a linked worktree’s root `.git` file and verifies the manifest chain. Older pinned checkers may flag the pointer or check just the newest manifest. Preserve the pointer and use a standalone clone for those tools. Verify historical bytes at each earlier pin if needed. The checker alone cannot detect a changed uploader field or prove a compatible build. See the [asset runbook](../../../../docs/canvas-assets.md) for the existing checker. Keep any generated outputs outside the input tree.

## Check the consumer

Record separately the asset SHA and manifest ID, uploader SHA, production code SHA and local code SHA (plus any local differences). The uploader's `pipeline_commit` comes from its own checkout. Find the actual production code in a build receipt or maintainer report. Check the pinned reader, configuration formats, plans, required passes and dependencies. An unknown pairing blocks exact reproduction. An incompatible reader blocks the affected task. A newer tip cannot supply an unpublished input.

For example, [Snapshot 1](https://github.com/zekenaulty/Coppermine/pull/662) at `c4ba44c5` lists `states.json`. [Uploader `08c5365e`](https://github.com/zekenaulty/Coppermine/blob/08c5365e86da6e0f2620f1f18d8534c03d874797/scripts/copper_canvas.py) lacks that handling. The [Test 26 reader](https://github.com/zekenaulty/Coppermine/blob/5dd805c9eee39594df6710764d00a9299f86c153/scripts/copper_canvas.py#L2594) supports it. Test 26 used newer artwork. Its historical ZIP identifies that edition only.

- Check the actual `Sources` paths on the selected revision. At `5dd805c9` the client defaults to `~/.gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar` even with a different Gradle home. Mods come from that checkout's `.local/mod-cache/coppermine`. Verify the Minecraft version, client hash and relevant JAR names and hashes against the matching build inputs and `coppermine/mods.lock.json`. Check for extras and duplicate providers.
- At that pin the first matching JAR wins, client first then sorted mods. Project resources override both. A missing client can silently drop vanilla entries. Even a complete result with matching lock files can use stale bytes. Check `Sources.index` for the provider of each required resource and verify its digest. Supply only approved matching inputs in an isolated workspace or defer the affected checks.
- Verify the configured library root (`COPPER_CANVAS`), dependent masters, records and metadata. The checkpoint omits private job history and some references. A missing receipt cannot authorize another request.
- For font sheets, [the Test 26 font lookup](https://github.com/zekenaulty/Coppermine/blob/5dd805c9eee39594df6710764d00a9299f86c153/scripts/art/canvas_font.py#L61-L75) searches installed font directories. Having the snapshot's font files under the library alone is insufficient. Verify the selected bytes against the manifest and the packaged notices against the licences. Report missing faces without changing shared installations.

## Continue without a sync

Keep the verified checkpoint immutable. Make a small task list with input paths and dependencies. For each task, classify what can proceed, the smallest missing input or decision, and the next check. Keep independent work on a separate branch or private draft keyed to the base. Keep private inputs outside the repository.

If the producer is unavailable for four days, the same rule holds each day. Continue approved checks on verified inputs. Defer a result specific to a later edition until its material is available. Record any unpublished changes as reported or unknown. No wait for chat history, parity sweep or forced upload. Claude retains production until the owner explicitly hands off the named scope to a fallback and the handoff is recorded. Confirm responsibility before any overlapping edit.

Pin the next checkpoint in a separate clean clone. Compare the previous manifest, incoming manifest and local draft by path and hash, including additions and deletions. If both commits are in one repository, start with `git diff --no-renames --name-status OLD NEW -- <paths>`. Confirm removals against a complete delivery. An absence in a partial transfer stays unknown.

| Change since the shared base | Next action |
| --- | --- |
| Incoming only | Stage the verified incoming change separately, including confirmed removals. |
| Local only | Carry the authorized draft separately after checking its dependencies against the incoming revision. |
| Both agree | Keep one result and retain both sources of evidence. |
| Different edits, deletion versus edit, or changed dependency | Preserve both versions and isolate the conflict. Have the responsible owner decide before applying either. |

## Later pack verification

When the assignment permits verification builds, build a local baseline from verified inputs. Record the revisions above, game and mod versions, settings, size, enabled passes, output digest, entry hashes, audit and known skips. For a historical match compare against the matching edition's evidence. A different baseline gets its own identity and clearance.

Reuse the baseline when the consumer and settings still match and dependencies are known. Work on a separate copy.

1. Trace changed inputs through **both old and new dependencies**, transitively. Include old and new names, derived layers, variants, models, states, shared atlas inputs, animation frames and `.mcmeta` files. A timing change can leave the PNG unchanged.
2. List outputs to refresh and retire. Check fallback providers and unchanged entry hashes. A higher pack cannot remove a lower file by omission. At [this revision](https://github.com/zekenaulty/Coppermine/blob/5dd805c9eee39594df6710764d00a9299f86c153/scripts/copper_canvas.py#L2456-L2478), `--only` expands current layers. [ZIP creation](https://github.com/zekenaulty/Coppermine/blob/5dd805c9eee39594df6710764d00a9299f86c153/scripts/copper_canvas.py#L3397-L3408) includes leftover files.
3. Compare outputs with the same pack name, size and settings. Where available, [`compare BEFORE AFTER --expect PATH ...`](https://github.com/zekenaulty/Coppermine/blob/30432d8d130202dd004e5efb1e27ecba0495702e/scripts/copper_canvas.py#L3525-L3555) rejects unexpected differences. Separately verify each required change actually occurred, including metadata and removals. A zero exit also permits no changes at all. See [Claude's example](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8104868254).
4. Use a clean full rebuild for an untrusted baseline, unknown dependencies, persistent obsolete entries, global scale, format or pipeline changes, or a complete comparison. Treat incremental equivalence as unverified until compared with a clean build.

Follow [playtest](../../copperline-playtest/SKILL.md) for client evidence. Record installed copies' hashes separately from the mod JAR, pack priority low to high including add-ons, successful reload and fallback warnings from that run's `--log`, then a targeted frame or atlas check. The configured list alone proves intent. Retain versioned inputs and compact reproducible build records. Preserve existing archives without requiring a permanent ZIP per iteration.

## Leave a dated handoff on the owning issue

- Owner, fallback, scope, reserved paths, branch and last push. Record any explicit transfer.
- Verified asset ref, manifest ID, uploader, production and tested code pins, local-only changes or unknowns.
- Edition, build command and settings, output identity, loaded resources, results and evidence links. Mark unrun steps.
- Work safe to continue, smallest blocker, next action and what to compare at the next sync.

Link sanitized provenance on [#584](https://github.com/zekenaulty/Coppermine/issues/584) and guidance gaps on [#583](https://github.com/zekenaulty/Coppermine/issues/583). Keep private paths, credentials, raw logs and blind mappings out of the report.

For a tagged pack or an offline replay, follow the [Copper & Canvas release runbook](../../../../docs/canvas-releases.md). The release definition identifies the exact code and asset inputs.
