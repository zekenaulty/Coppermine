# Ender Conduit removal and same-site replacement

[#774](https://github.com/zekenaulty/Coppermine/issues/774) · [Before, two launches](https://github.com/zekenaulty/Coppermine/tree/a37fb3b77983853c0eea08a7fe0a189332c1ac7e/docs/evidence/remote-removal-681) · [After, server observations](after.txt)

A player linked A and B with the Omni Tool, mined B, inspected A, cleared the selection and placed the single dropped B back at its original address. The server used to offer disconnection at both inspections. On [095bd0aa](https://github.com/zekenaulty/Coppermine/commit/095bd0aa0c749f22e565ae3555b7fc40bc9e0184) it offered a link at both. The remembered address alone made no connection. A fresh selection on each end created the link. The next two clicks disconnected it.

| When the player selected the first end | Old offer | New offer |
|---|---|---|
| Two fresh blocks | Link | Link |
| Old partner mined, address still loaded | Unlink | Link |
| New unpaired block at that address | Unlink | Link |
| Reciprocal pair | Unlink | Unlink |

The Battery's simulated acceptance before linking, after linking, after mining, after replacement, after relinking and after disconnect stayed **0, 200, 0, 0, 200, 0 FE**. The observer exercised server methods with a Survival player and mock connection. The strings are the server's messages. No client rendering, battery charge or paid steam assembly was part of this check.

## Replay

This one-off check records the original Survival break, drop and item placement, outside the default GameTest catalog. In a disposable checkout with the [verification prerequisites](../../../.agents/skills/copperline-verify/SKILL.md), use the same probe at its original evidence commit. Only its expected first message after mining changes. The source must hash to `f5f357445652a68ea27c58292ddbba8d8c31c522ea889c4af59616d3a177ea68` after the substitution.

```sh
git fetch origin archivist/681-remote-removal
before=a37fb3b77983853c0eea08a7fe0a189332c1ac7e:docs/evidence/remote-removal-681
probe=$(mktemp -d)
git show "$before/observer/Partner681.java" | sed 's/p.last.contains("Paired with")/p.last.contains("Unpaired.")/' > "$probe/Partner681.java"
git show "$before/observe.gradle" | sed "s|docs/evidence/remote-removal-681/observer|$probe|" > "$probe/observe.gradle"
sha256sum "$probe/Partner681.java"
bash ./gradlew --offline --project-cache-dir .gradle/copper-tests \
  -Pcoppermine -PcopperTests -PgameTests=partner681 \
  -I "$probe/observe.gradle" runGameTestServer --console=plain
```

Compare the recorded messages and route rows, allowing different coordinates. Require one passed test. The offline server could not fetch the Yggdrasil public key. It completed the isolated case without a client login.

The separate [hosted regressions](../../../coppermine/src/testmod/java/dev/zythis/coppermine/RemotePairGameTests.java) use the `remote_pair:0` batch. They cover a same-site replacement even with copied reciprocal metadata, competing actions, real FE delivery and redstone, saved selection, a changed FTB claim, actual unload and a dimension change with mixed cog and drive.

## Claim revocation before the item hook

[Independent review](https://github.com/zekenaulty/Coppermine/pull/777#issuecomment-8149209943) identified a second path. The first version checked permissions inside the item hook. The installed FTB Chunks can cancel a denied click before the hook runs. [A separate observer](claim.txt) recorded the final cancellation flag, interaction result, pending conduit selection and reciprocal link through the full server operation on `91a3a8eb` and after the correction.

To repeat, use `revocationAtEitherEndConsumesSelection` with a Survival visitor and a second team claiming A. Keep B just across the chunk boundary. With public interaction, link A to B and select B again. Make A private, attempt A, restore public interaction and select A, then B. The denied click must return FAIL, stay canceled and leave both endpoints connected. After access returns, selecting A must offer disconnection. Only B confirms it.

The observer also checked the cancellation flag at the lowest event priority. The hosted test checks the server result, messages and actual peer. Neither test required a socket client. The correction drops the matching pending selection without lifting the denial. Crouch-wrench overrides, companion assignments and unrelated interactions stay separate.
