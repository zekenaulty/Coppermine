# Did the workshop finish before I got back?

[K3 · #825](https://github.com/zekenaulty/Coppermine/issues/825) · Examiner · informed player comparison · [replay, checks and limits](setup.md)

**Only the nearby case finished both jobs before return.** I saw the same settled counts and guidance in all three cases. In one, the eight stone were still untouched at first return. In another, four bricks were aboard and four more were paid for in the workshop. I made no repair and supplied nothing else. All three ultimately showed a paved path, four at the receiver and 64 protected at home.

## One change for Dispatch

Keep the existing away warning. On a visible one-time order, use the Trip tooltip to tell the player when it is useful to leave and what the counts can prove. Try this wording with the existing access checks.

> Stay within 128 blocks of the plan until pickup. Look for four aboard. Work can resume when you return. Port stock shows what’s there now. Arrival time is unknown.

If cargo is visible, the next useful action is to check the port before sending again. Leave the existing Recall guidance intact. Never turn an inaccessible port into zero, infer that elapsed time was productive, or assign a past cause from the present count. No persistent history or new control is needed to explain this limit. An exact history would require a separate decision.

[Trip already explains](../../../coppermine/src/main/java/dev/zythis/coppermine/client/CoordinatorScreen.java#L394-L440) that the builder needs proximity and port stock is current. The missing connection is that the [builder’s range check precedes the one-time pickup](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionJob.java#L143-L179). “Away · unknown output, no ETA” and “Live · Port once” did not tell me when to leave. I would stay for pickup if I wanted the port supplied first. That still cannot guarantee arrival.

## What I saw

I sealed a [prediction](prediction.md) and [player notes](accounts.sha256) before opening the instrumentation results or the specialist findings. I knew the proposed cuts and used a cargo condition to trigger the paid departure. The save, movement and clock were assisted. This does not measure uncoached play.

[Trip after the choice](frames/F-pick.png) said the port was first and the path would wait for four more. I supplied eight stone once. Below are the last position before leaving and the clock held for the return. The first physical inventory and block reads were made before allowing another game tick. The menu needed time to refresh.

| Run | Server ticks and wall interval | What had happened by first return | What Trip showed after ten steps |
| --- | --- | --- | --- |
| [N · 18 blocks from home](N-account.md) | 11724 → 12392, 668 ticks, 34.070 s | [No loose stone or open-plan banner](frames/N-approach.png). All four pavers placed, four arrived, empty dock | [Port 4, anchor a plan](frames/N-ten.png) |
| [F · distant before pickup](F-first-look.md) | 14956 → 15620, 664 ticks, 34.464 s | [Eight stone, 64 bricks, four gaps](frames/F-approach.png). Offer still set, zero cargo, empty port | [Power the builder, trip changed, port 0](frames/F-ten.png) |
| [P · distant with cargo](P-early.md) | 11861 → 12529, 668 ticks, 34.591 s | [64 bricks and four gaps](frames/P-approach.png). Empty port, four outbound, another four pending | [Once · OUTBOUND · cargo 4, Paid 4, Short 0](frames/P-ten.png) |

Two things made the first return hard to interpret.

1. [Checking this table](frames/F-first.png) was all I could read in Trip at the frozen instant. The later power warning also appeared [before a departure](frames/P-check10.png) during [single stepping](P-gate.md). It cleared with normal ticking. I would not diagnose a broken shaft or a departure bug from that warning. The HUD's four loose stone [at paid departure](frames/P-moment.png) lagged the same-tick server reading of zero loose and four paid. It cannot date the second payment.
2. On [late F](frames/F-late.png), [late N](frames/N-late.png) and [late P](frames/P-late.png), all 55,322 pixels in the counts area and 39,402 in the guidance area matched. The settled page asked for four more stone for Keep 68. It did not establish when either goal finished. See the [F](F-account.md) and [P](P-account.md) accounts. The new shortage was replenishment. No extra input was needed for the original two jobs.

| Settled inspection | Four new pavers, HUD hidden | Receiving table, four plain bricks |
| --- | --- | --- |
| Nearby | [N street](frames/N-path.png) | [N drawer](frames/N-port.png) |
| Before pickup | [F street](frames/F-path.png) | [F drawer](frames/F-port.png) |
| With cargo | [P street](frames/P-path.png) | [P drawer](frames/P-port.png) |

## Evidence while away

The distant player was [1,520.6 blocks from home](travel.tsv). Each [performance report](chunks.tsv) listed 1,369 Overworld chunks. Home was entity ticking at level 31 for N, absent from both distant reports while the player's distant chunk was entity ticking. The P arrival check at the distant point was still true for home. Later checks were false. I used the reports, [disk snapshots](disk.tsv) and [first reads](live.tsv) together. No continuous unload duration or tick-by-tick ticket history is claimed.

- N already had four pavers, four delivered and an empty dock on disk at LastUpdate 11949, well before 12392.
- F still had eight stone on disk at both samples, LastUpdate 14956. On return it still had eight. Only after normal ticking resumed did I see 68 at home and four stone left, then four delivered and four placed.
- P had four in the courier and a separate paid refill with 1,789.44 work left at departure, on disk at LastUpdate 11897, and on first return. The cell stayed at 23,998 DU across that cut. At tick 12551 I saw four outbound, 67 home and one paver. Eventually the dock was empty at 23,760 DU. F and N ended at 23,762 DU. I did not sample every return leg. No undelivered brick was left over.

## Reconciling the specialist returns

Both evidence heads descend from the exact #823 pin. These are separate server experiments. I checked the reports against the pinned revisions, without rerunning their fixtures.

- [Machinist, f114499f](https://github.com/zekenaulty/Coppermine/blob/f114499fbc9adf73ec497a23d58b4d4c2efd3bd1/docs/evidence/machinist-825/README.md) moved 160 blocks above a ticking street. Before pickup, four became free by +9 but waited until +411 for pickup after return. Already aboard, four reached the port at +95 while paving waited. Unloading instead preserved cargo. The street was paved by +465 after return, before delivery at +554. Quiet and sampled unloads agreed on custody. My F cut preceded payment and my P cut already included the refill payment. The runs agree on why an arrival time matters despite the different intermediate stocks.
- [Archivist, 3a64bc51](https://github.com/zekenaulty/Coppermine/blob/3a64bc51dcef18362e25e095a215aeecc4123b72/docs/evidence/archivist-825/README.md) restored paid four plus cargo four before work at tick 50. Immediate rejoin delivered at 132. With a ticking spawn site and an absent owner, the load returned at 170. At rejoin the table held 72, eight free, port empty and four holes. An approach lock produced the same visible return and charge. A distant owner still in the level is different from logout. [Insertion checks the owner in the level and access](../../../coppermine/src/main/java/dev/zythis/coppermine/GolemMobility.java#L490-L505). No inference about permission history is justified.

**Next check for Dispatch.** In an authorized client, ask when to leave and what “4 here” proves after showing late N and late F without their timestamps. A useful answer distinguishes pickup from arrival, names the current port count and leaves timing unknown. Keep #818’s uncoached trial separate.
