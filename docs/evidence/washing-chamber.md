# A compact four-fan washing chamber

On the pack’s Minecraft 1.21.1 server, four real Create 6.0.10 Encased Fans blew water currents through one depot. A separate depot had one fan. Each rig received a stack of 32 iron fines at the same time as a Hydraulic Washing Chamber. All shafts ran at 128 RPM. The harness verified each native water current had reached its depot before loading.

| Rig | Ticks until 64 washed iron grains | Shaft load at 128 RPM |
| --- | ---: | ---: |
| One native fan and depot | 303 | 256 SU |
| Four native fans crossing one depot | 76 | 1,024 SU |
| Hydraulic Washing Chamber | 76 | 1,024 SU |

The chamber uses Create’s configured fan processing time and works on one fixed stack. Create charges another processing interval for each group of up to sixteen items. Stock that arrives during a wash waits for its own turn. The original 1,000 mB of water remained after the wash.

## Stock, power and pickup

* A real vanilla hopper filled the top intake. With 999 mB of water and a running shaft, none of the sixteen iron fines moved into processing. The final millibucket enabled the batch. Removing the drive held both the same sixteen fines and their remaining processing time. Three later fines waited in the intake. Reversing the motor resumed work, and a second hopper collected all 38 grains in a barrel.
* With no output hopper, 64 fines washed into two full stacks of grains. Four further fines waited behind those products. A survival player mined and replaced the loaded machine. Its single packed item restored the water, both finished stacks and the four queued fines. Old item handlers could not insert or extract after the move. Reconnecting the new shaft washed the four remaining fines into eight more grains.
* Sixteen native Create crushed copper went through the actual bulk washing recipe. That produced 144 copper nuggets and eight clay balls on this run. The clay count is random. Twelve simulated extractions, a blocked discharge and saving and reading the machine did not change the rolled goods. Physical extraction paid precisely the stored amount. The same test paused and restored a partially processed batch before reconnecting its shaft.

All four focused [server GameTests](../../demo/src/testmod/java/dev/mycraft/copperline/HydraulicWashingChamberGameTests.java) passed in a separate disposable world. [Raw timing and yield receipts](washing-chamber-server.txt) · [Connected client views](fanworks-client.md).
