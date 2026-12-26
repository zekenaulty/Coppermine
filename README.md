# Copper & Canvas artwork (never merge into main)

This branch holds the finished paintings of Copper & Canvas, Coppermine's resource pack (#504, #584): each master
PNG with its record, the pipeline's config, and the fonts it draws text with. It has its own history, unrelated to
Coppermine's code. Imports arrive through `assets/copper-canvas-import-NNNN` branches and one pull request each.

- **Never merge this branch into main.** Git refuses without `--allow-unrelated-histories`.
- **Code work doesn't need it.** `git clone --single-branch --branch main` skips it. In an existing clone, run
  `git config --add remote.origin.fetch "^refs/heads/assets/*"` and later fetches leave it out.
- **To use it with the pipeline,** clone it beside Coppermine and point `COPPER_CANVAS` at the clone:
  `git clone --single-branch --branch assets/copper-canvas <url> copper-canvas-art`.
- Every file's SHA-256 is in `manifest/`. Snapshot 1: `66059ff5664b8718071aa7f7cd97b14f43a9b4c13ba2aad8b7958146a19fa6d9`.
