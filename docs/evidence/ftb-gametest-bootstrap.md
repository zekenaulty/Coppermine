# FTB packet registration in the dedicated GameTest suite

On December 7, 2026, nine existing party and reward tests in the first 0.23.0 suite failed while encoding a packet. The exact same mod pins had passed in 0.22.0. A small server test isolated the problem to startup, before a test player could receive its first FTB Chunks login packet.

FTB Chunks 2101.1.24 registers its login packet during mod construction. FTB Library 2101.1.40 passes the registration to Architectury 13.0.12. The pinned Architectury bytecode writes a codec and its associated transformer into two ordinary Java hash maps. NeoForge normally runs multiple mod constructors concurrently. A missing map entry makes the subsequent send fail before the server player's packet listener receives it. Changing the local packet sink would leave the missing registration in place.

| Local server check | Observed result |
|---|---|
| Earlier one-player reproduction with the same dependency versions | A normal FTB team login reached `FTBChunks.loggedIn` at line 212, which sends `LoginDataPacket`. Architectury found no encoder for its ID. The full exception is in `.local/ftb-codec-diag/full.log`. |
| 0.23.0 parallel bootstrap, separate one-player probe | Login and party creation succeeded on this boot. There were 66 outgoing codec entries. The transformer for `ftbultimine:send_shape_packet` existed but its corresponding codec was absent. See `.local/refinery-ftb-boot/parallel-1.log`. |
| Same probe, world, quest files and player fixture with one initialization worker | Two separate server starts each registered 67 outgoing codecs, with no missing transformer-to-codec matches. Actual FTB login and party creation passed both times. See `.local/refinery-ftb-boot/serial-1.log` and `serial-2.log`. |
| Full 0.23.0 suite with one initialization worker | All 161 tests passed, including the real FTB login, advancement detection and reward-claim handlers. See `.local/quarry-refinery-release/final-suite.log`. |

Run `gradlew.bat --offline --project-cache-dir .gradle/copper-tests -Pdemo -PcopperTests runGameTestServer`. [The GameTest preparation task](../../gradle/guidance.gradle) sets `maxThreads = 1` in that run's own `config/fml.toml`. A staging check confirmed that an override of the test game directory receives both the quest graph and the loader setting, while unrelated settings and comments remain intact. This limits early mod initialization only. Ordinary clients, dedicated gameplay servers and exported packs keep their normal loader settings.

The inconsistent hash maps and the repeatable change under serial initialization are consistent with a race between upstream registrations. The probes did not capture the individual thread interleaving or establish its frequency in ordinary player sessions.
