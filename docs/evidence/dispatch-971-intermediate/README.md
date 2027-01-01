# Presses before the new hardware arrives

Dispatch · Directed engineering check for #971. Keep separate from first encounters.

The two adjacent plaques opened the older workshops at 960×720 and GUI scale 3. The [water press](legacyII.png) offers Workshop → [Clockmaker](clock.png) → [How to](beforeHowII.png) for its optional bench. Upgrades → [III](nextIII.png) → [Plan and bill](billIII.png) previews the next build. Start upgrade is separate. The [installed automatic press](legacyIII.png) describes the barrels and sheets. Its [next upgrade](beforeHowIII.png) is a preview. Neither overview offered Service or promised a Project Table. The [server](receipts.txt) found no commissioning targets for either press.

## Reproduce the intermediate snapshot

Use 1f3117f3d354f958ee4d58b62955bdae5f1d9420. Apply only the main Java changes in 76249915..541e579e (Deep). Add the Java, authored quests and generated overrides from 6440994e..88c8e75c (Dispatch). Set the pressing tier III benefit to “Use barrels for bulk jobs. Collect pressed sheets.” This excludes the later Pressing House layout and guide. The combined tree was ab1126d17ad1577f45ee7efc259bd1b29e87384e. The release build passed package verification with SHA-256 75da9181d12600ea62228827754f80fe40009cfc7784b59c76f7b7e01a059dec. The quest check covered all four profiles.

In a separate disposable build only, add [the staging source](DispatchShop971.java.txt) as DispatchShop971.java. Test jar SHA-256 1f3e7d7681f11367ed08315cc2839bf2aed9c4cd78df3c51753214b1eec39da0. Use disposable flat singleplayer Survival, Peaceful, seed 971805. [Setup](setup.txt) includes command timing, camera positions, supplied items and the two staged buildings. Use an empty hand on the two plaques at (4,81,3) and (13,81,3) and follow the controls above. The four commands used from the test source stage each workshop and read it once each. No materials earned, upgrade started, job changed or shipments inferred from this check. The [commissioning run with the new machinery](https://github.com/zekenaulty/Coppermine/blob/927d02907e7df6e5487d94e7efa8e86bd0bfe3d0/docs/evidence/dispatch-971-service/README.md) is separate.
