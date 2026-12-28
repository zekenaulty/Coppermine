# Copper & Canvas asset branch: runbook (#584)

`scripts/canvas_assets.py` copies Copper & Canvas's finished paintings to the orphan `assets/copper-canvas` branch,
one batch of about 64 MiB at a time. It runs on its own in PowerShell: it makes no model calls, and nothing needs to
watch it. It sends nothing without `--live`. Its state, checkpoint, log and lock live in `.local/canvas-assets`.

You need Python 3.11 or later (`py -3`), Git, and for a live run Git's usual GitHub sign-in (Git Credential
Manager). Run every command from the Coppermine checkout.

## What goes, and what stays local

| Goes to the branch | Stays local |
|---|---|
| the finished masters (`masters/**.png`) and their records (`.json`), in the library's own layout | raw model output, requests and receipts (`jobs/`) |
| `derived.json`, `recolored.json`, `states.json` | superseded masters (`history/`) |
| the fonts, once each one's licence text is beside it (`--licence-dir`; see [Fonts](#fonts)) | built packs (`editions/`), the playable ZIP ships apart |
| `README.md`, `LICENSE-ART.md` (All Rights Reserved for now), `ATTRIBUTION.md`, `.gitattributes` | benchmark and blind review material, contact sheets, McBotty captures |
| `manifest/snapshot-NNNN.json`: every file's size and SHA-256 | layout guides (`blobs/`), private references, logs, the spend ledger |

A deny list refuses any file shaped like private material, even inside `masters/`. The plan stops on a broken PNG or
record.

## Fonts

The pack draws its text with Zilla Slab Bold and Noto Serif Bold, the copies Windows installs. Each goes only when
its own name table declares the licence `FONTS` expects and that licence's text is in `--licence-dir`. Checked Dec 26
against their upstream releases (#584):
- **Zilla Slab Bold, Version 1.1** (Copyright 2017, The Mozilla Foundation), under the SIL Open Font License 1.1 with
  no Reserved Font Name. It's a glyph subset of Mozilla's v1.002 release (975 of 1,056 glyphs), with the same
  version string and identical hinting and `OS/2` tables. `ZillaSlab-OFL.txt` is that release's `LICENSE`.
- **Noto Serif Bold, Version 1.02** (Copyright 2012 Google Inc.), under the Apache License 2.0. It's older than any
  build in Google's public Git history (1.03 onward) and shares their hinting tables. `NotoSerif-LICENSE.txt` is the
  `LICENSE.txt` Google Fonts kept beside Noto Serif while it was under Apache 2.0. That folder had no NOTICE file.

Both go unmodified. `ATTRIBUTION.md` names each font's version, copyright, licence and source.

```powershell
py -3 scripts/canvas_assets.py plan --licence-dir D:\Copperline\canvas-uploader\licences
```

## The commands

The plan freezes the snapshot: every file's SHA-256, and the batches. Read `.local/canvas-assets/report.md` afterwards.

```powershell
py -3 scripts/canvas_assets.py plan
```

Build the commits locally. This sends nothing; it checks the whole staged tree against the plan before anything
can go.

```powershell
py -3 scripts/canvas_assets.py build
```

A dry run against GitHub lists the pushes, their sizes and the time. It sends nothing.

```powershell
py -3 scripts/canvas_assets.py run --remote https://github.com/zekenaulty/Coppermine.git
```

Start for real:

```powershell
py -3 scripts/canvas_assets.py run --remote https://github.com/zekenaulty/Coppermine.git --live
```

Check progress from another window: batches confirmed, MiB sent, retries, the last error and the last log lines.

```powershell
py -3 scripts/canvas_assets.py status
```

Stop gracefully. The run finishes the batch it's sending, then exits with code 3.

```powershell
py -3 scripts/canvas_assets.py stop
```

**Resume** after a stop, a reboot, a power cut or a lost connection: run the same `run ... --live` command again.
It reads the remote branches first and carries on from the first batch the remote doesn't have. Nothing is sent
twice.

**Verify** from a clean clone. `run` does this by itself at the end; this repeats it. The snapshot counts as complete
only when every file matches.

```powershell
py -3 scripts/canvas_assets.py verify --remote https://github.com/zekenaulty/Coppermine.git
```

A clone of the branch (a cloud worker's, or the branch's own check) can be checked against its manifest with no
local state:

```powershell
py -3 scripts/canvas_assets.py check-tree path\to\clone
```

To rehearse the whole thing without GitHub, give `--remote` a local bare repository, made with
`git init --bare D:\rehearsal.git`. A local remote needs no `--live`.

## Exit codes

| Code | Meaning | What to do |
|---:|---|---|
| 0 | done | nothing |
| 2 | usage or setup problem | read the message |
| 3 | stopped on request | run again to resume |
| 4 | network errors outlasted the retries | run again when the connection is back |
| 5 | authentication or permission failed | sign Git in to GitHub, then run again |
| 6 | the library changed since the plan | finish or abandon this snapshot; plan the next one after |
| 7 | the remote has history this plan didn't make | nothing was forced or deleted; look before going on |
| 8 | preflight or verification failed | nothing is marked complete; read the problems listed |
| 9 | another copy is running | wait, or check `status` |

## How it keeps a long upload safe

- **One writer.** The lock in the state folder names its process and when it started. A lock left by a crash or a
  power cut belongs to a process that's gone, so the next run takes it over. A running copy keeps it.
- **Checkpoints.** After each confirmed batch the checkpoint is written to a temporary file and swapped in, so a crash
  leaves either the old one or the new one.
- **The remote is the truth.** Each run starts by reading both remote branches. The commits are built once from the
  plan, with fixed author, dates and messages, so they always have the same ids. A remote branch at one of them
  confirms it and every batch before it. That covers a push GitHub accepted just before a crash or a dropped
  connection, when the answer never arrived.
- **Never forced.** A push is never forced. Remote history the plan didn't make stops the run with code 7.
- **Retries.** Network errors are retried after 30 s, 1, 2, 5 and 10 minutes, then the run pauses (code 4).
  Authentication failures and rejected pushes pause at once.
- **Changed inputs.** Before sending, the run checks every file still matches the plan, and pauses (code 6) if any
  changed.
- **Pacing averages; it doesn't cap.** Git can't limit a push's speed. So after each push the run waits until that
  batch's push plus wait averages `--rate-mbps` (default 1.5). Each push itself still goes as fast as the line
  allows: about 6 minutes of a 2 Mbps line, flat out, per 64 MiB. To cap the push itself, see the optional
  [Windows QoS cap](#optional-a-windows-qos-cap-off-by-default) below.
- **After a power cut.** Nothing restarts by itself; run the `run ... --live` command when the machine is back.
  A crash leaves a stale lock, which the next run takes over. To have Windows do that at sign-in, a scheduled task
  could run the same command (`Register-ScheduledTask` with an `-AtLogOn` trigger, starting in this checkout). That
  changes startup behaviour, so it's documented here and not set up.

## Sizes and times (snapshot 1, Dec 26)

Measured from the real library, Dec 26:
- **Contents.** 6,089 files are planned: 3,043 masters, 3,043 records and 3 config files, 2,351.4 MiB
  (2.30 GiB). The branch adds 4 generated documents and the manifest, so a clean checkout holds 6,094 files.
- **Batches.** There are 37 batches after the base commit, at a median of 64.5 MiB. The largest is 65.7 MiB; the
  smallest, the last, is 27.5 MiB.
- **Local work.** The build hashes every file and writes the objects in 78 s. Its repository takes 2,346.5 MiB: PNGs
  barely compress.

**Wire time.** These figures are bytes only, before any overhead or interruptions:

| Line | Whole snapshot | One 64 MiB batch | Largest batch |
|---|---:|---:|---:|
| 2 Mbps | 2h 44m | 4m 28s | 4m 36s |
| 1.5 Mbps (default pacing) | 3h 39m | 5m 58s | 6m 07s |
| 1 Mbps (the QoS cap) | 5h 28m | 8m 57s | 9m 11s |

**Disk.** Allow about 7 GiB free where the state folder is: 2.3 GiB for the build. Verify adds about 4.6 GiB more
while it holds a clean clone and its checkout, then deletes it. Use `--state D:\...` to keep it off C:.

**Retry cost.**
- **A push that fails part way** sends its whole batch again: up to 65.7 MiB, about 6 minutes at 1.5 Mbps.
- **A lost acknowledgement costs nothing.** The run reads the remote and moves on.
- **A stop or a reboot between batches costs nothing.**
- **The final verify downloads the 2.3 GiB once.**

**Local rehearsal.**
- **The full snapshot** went to a local bare repository in 136 s, with all 37 batches confirmed.
- **The verify clone** matched all 6,094 files against the manifest.
- **A crash right after a push:** the rerun carried on from the next batch with no duplicate commits.

## Optional: a Windows QoS cap (off by default)

This caps the upload itself at 1,000,000 bits/s, so the rest of the house keeps the remaining uplink while a batch
is going. It's opt-in. None of it is set up on this machine, and it changes nothing for any other program.

**Isolate the sender first.** Over HTTPS the program that holds the connection is Git's helper,
`git-remote-https.exe`. `git send-pack` and `git pack-objects` hand it the data through pipes, and it sends it. A rule on
that name would slow every Git HTTPS push on the machine. So give the uploader its own copy under its own name, and
put the rule on that copy's full path:

1. Copy the helper to a folder of its own. Only this uploader uses the copy, and the install is untouched.
   Recopy it after updating Git for Windows.

   ```powershell
   New-Item -ItemType Directory -Force D:\Copperline\canvas-uploader
   ```

   ```powershell
   Copy-Item "C:\Program Files\Git\mingw64\libexec\git-core\git-remote-https.exe" D:\Copperline\canvas-uploader\git-remote-canvasup.exe
   ```

2. In the PowerShell window that will run the upload, put that folder first on the path for this window only, and
   point Git at its system config. Git for Windows finds that config relative to the running program, so the copy
   would otherwise miss it, and with it `credential.helper manager`: pushes then fail asking for a username (exit 5;
   found Dec 26, read-only checks had passed). Then name the remote with the helper's prefix:

   ```powershell
   $env:PATH = "D:\Copperline\canvas-uploader;$env:PATH"
   ```

   ```powershell
   $env:GIT_CONFIG_SYSTEM = "C:\Program Files\Git\etc\gitconfig"
   ```

   ```powershell
   py -3 scripts/canvas_assets.py run --remote canvasup::https://github.com/zekenaulty/Coppermine.git --live
   ```

   Git runs `git-remote-canvasup` for a `canvasup::` URL and sends through the copy. Everything else is unchanged,
   including Git Credential Manager and the checks. Tested Dec 26: `git ls-remote` and an authenticated
   `git push --dry-run` through the copy work.

3. In an **administrator** PowerShell, add the rule. `ActiveStore` keeps it out of the saved policies, so a reboot
   removes it. Write the rate as a plain number: PowerShell's `1MB` means 1,048,576.

   ```powershell
   New-NetQosPolicy -Name CopperCanvasUpload -AppPathNameMatchCondition "D:\Copperline\canvas-uploader\git-remote-canvasup.exe" -ThrottleRateActionBitsPerSecond 1000000 -PolicyStore ActiveStore
   ```

**Remove it** when the upload is done. It's gone after a reboot anyway, and the uploader still works after that, at
full speed:

```powershell
Remove-NetQosPolicy -Name CopperCanvasUpload -PolicyStore ActiveStore -Confirm:$false
```

**Check it before trusting it.** This is for a later, authorized test; nothing has been measured yet.
- While a batch is going, watch the sustained outbound rate. It should sit near 1 Mbit/s (about 125,000 bytes/s):
  `Get-Counter '\Network Interface(*)\Bytes Sent/sec' -SampleInterval 5 -MaxSamples 12`.
- Time an unrelated Git push of similar size with the rule on and with it off. The two should match.
- Throttling applies to what this machine sends. The verify clone at the end is a download, so it isn't slowed.
- If the rate doesn't hold, or the unrelated push slows too, remove the rule and rely on the pacing alone.

Leave the cap off and the pacing alone carries the average.

## Keeping code work light

The branch's history is unrelated to main's and holds about 2.3 GiB.

- **A plain `git clone`** fetches every branch, including this one. To get only main:
  `git clone --single-branch --branch main https://github.com/zekenaulty/Coppermine.git`.
- **An existing clone** can leave it out of future fetches:
  `git config --add remote.origin.fetch "^refs/heads/assets/*"`.
- **GitHub Actions** checks out one ref, so CI isn't affected.

## Checks on the asset path

- **GameTests and the Java build don't run on it.** GitHub reads workflow files from the commit being built, and the
  asset branches have no `.github/` folder.
- **Pushes to `assets/...` branches** trigger nothing.
- **Main's checks are unchanged.**

The proposal below is a light asset check that runs once, on the import's pull request. It is not added anywhere
yet. It would live on `assets/copper-canvas` itself, as `.github/workflows/assets.yml`:

```yaml
name: Copper & Canvas assets
on:
  pull_request:
    branches: [assets/copper-canvas]
jobs:
  check:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
        with: {path: art}
      - uses: actions/checkout@v4
        with: {ref: main, path: tools, sparse-checkout: scripts/canvas_assets.py, sparse-checkout-cone-mode: false}
      - run: python3 tools/scripts/canvas_assets.py check-tree art
```


## Verify a handoff

Use a clean, complete asset checkout. A linked worktree is fine. In a separate code checkout run
`python3 scripts/canvas_assets.py check-tree ART_DIR` and require exit 0. A sparse checkout can
omit required files. The command reads local files only. Verify the Git ref, clean status, producer,
game and mod inputs separately using the [checkpoint guide](../.agents/skills/copperline-retexture/references/copper-canvas-checkpoint.md).

The checker validates consecutive numbered manifests starting at 0001. Each public file row contains
only `path`, `size` and `sha256`. To reproduce an inventory ID, sort the rows by path. For each row feed
the UTF-8 path, a single **tab** byte, the lowercase hexadecimal SHA-256 and LF into one SHA-256
digest. The size is checked separately. For every later manifest check the previous number, its
recomputed ID and the exact set of added, changed and removed paths in `based_on.changed`.

The checkout holds the **latest** file bytes. The checker compares those against the inventory,
checks PNG integrity and font licences and rejects unexpected files and links. Root documentation,
the numbered manifests and the proposed `.github/workflows/assets.yml` are tracked separately.
The tool does not establish the Git parents or read historical file content. For historical byte
verification check each pinned revision in its own clean checkout. Run the proposed workflow only
on a finished PR after upload verification, leaving partial batches alone.

### Published checkpoints

Claude’s imports [#662](https://github.com/zekenaulty/Coppermine/pull/662),
[#666](https://github.com/zekenaulty/Coppermine/pull/666), [#667](https://github.com/zekenaulty/Coppermine/pull/667)
and [#671](https://github.com/zekenaulty/Coppermine/pull/671) contain the original art.
Snapshots 2–4 used NUL in their digest input. [#726](https://github.com/zekenaulty/Coppermine/pull/726)
preserves those commits and corrects the three IDs and two dependent links. The Test 28 handoff
pairs producer `f59803ec59b2669362ad728771b82bac112e4b43` with asset commit
`1768af80bb2ef52b5fddf30041f21e68f72f2830`. Compare the actual remote and manifest before use.
Historical release recipes keep their own pinned tools and inputs.

The uploader in this checkout still creates only snapshot 1. A later incremental uploader needs a
verified parent, batches containing only new or modified files and explicit removals in the final
commit. Keep working art on its isolated history.
