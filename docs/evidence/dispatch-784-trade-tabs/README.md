# Village trades and commissions

**Astra — Dispatch | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

[Design brief](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8210239980) · Informed design review for Zeke. Keep this branch away from independent players. Offline mockup only.

[Compare the two views](preview.png) or download [merchant.html](merchant.html) and open it locally. No server, scripts from other sites or game install required. The letters stand in for item icons. The browser typeface and outer controls belong to the study.

## Try it

1. Start in **Trades**. The Mason's drawer offer is selected. Pick another offer if you like.
2. Open **Commissions**. The dot means the server last reported finished work here. The job replaces the list on the left. Check the two inputs and the result on the right, then switch back. The same trade and stack should still be there.
3. Open **Commissions** again and choose **Inspect and claim**. In this example the server accepts the job. The panel changes to **Paid**, disables the action and shows the actual amounts. The strip below illustrates the single existing chat receipt. In game, chat can sit behind the menu. Closing the screen should leave the receipt available in chat history.
4. Switch **Situation** to see a Farmer who cannot sign off a Mason's work, a full backpack with a retry, or an adult resident who cannot trade. Reset restarts that case. Inventory, trades, payment and server responses are illustrative. The mockup sends nothing and stores nothing.

## What the game does today

I checked a disposable Survival world named Merchant at 1280 × 720, GUI scale 2, with a staged bell, novice Mason, 12 emeralds, 14 clay balls and 6 bread. Local jar SHA-256 `59f924dd624d377b4a447d989fb4aeb99c7b1663839ab81e56531fb6ebfa3daf` from `aa0e9ddf9dbb1a8878d0a889201131ffbab30190`. The only runtime difference from this design base is the ordinary inspection message order. No commission was paid during the merchant check.

- The existing [pending exchange](pending.png) asks for six emeralds. Clicking its offer moved all twelve emeralds to the first input. The result remained untaken. [Closing and reopening](reopened.png) returned the stack to inventory and cleared the inputs and result. No tabs exist in these captures.
- An adult nitwit in the same settlement opened no trade screen. Empty-hand crouch-use still showed the commission list. That route must remain available. No new merchant screen is needed for a resident without trades.
- The installed MerchantScreen is 276 × 166 GUI units. MerchantMenu places the two input items at (136, 37) and (162, 37), and the output at (220, 37). Selecting an offer can move items and sends a trade-selection packet. A tab switch must do neither.

## Recommended boundary

Keep Trades first. Change the left rail in the same live merchant session. Preserve selection, scroll position and both inputs. Leave inventory visible. Guard the hidden offer buttons, scroll wheel, hotkeys, slot transfers and carried stack against unintended input while inspecting. Decline a switch mid-drag. Returning to Trades should restore focus. Never silently close or reopen the menu to switch tabs.

Use the server's actual customer and villager for this menu. The ordinary trade path [stocks offers](https://github.com/zekenaulty/Coppermine/blob/979d31176b4c318ee8d50da6ed8a8e9742b4f518/coppermine/src/main/java/dev/zythis/coppermine/VillageCommissions.java#L333-L349) without assigning the commission contact. Opening a merchant should never retarget a previous board contact. Treat stale state as a reason to refresh. On an explicit request, check the session, resident, existing eight-block check, dimension, village and job again on the server. Retain plot, role, inventory and duplicate checks. Use the [ordinary](https://github.com/zekenaulty/Coppermine/blob/979d31176b4c318ee8d50da6ed8a8e9742b4f518/coppermine/src/main/java/dev/zythis/coppermine/VillageCommissions.java#L603-L665) or [specialist](https://github.com/zekenaulty/Coppermine/blob/979d31176b4c318ee8d50da6ed8a8e9742b4f518/coppermine/src/main/java/dev/zythis/coppermine/VillageIndustry.java#L331-L351) inspection path with that resident. Never trust a client-supplied payout or reuse a stale chat contact. A failed grant leaves the job open. Show **Paid** only on acknowledged success.

Before implementation, check small GUI heights, translation wrapping, narration and keyboard focus. Keep the JEI rail and mod controls clear. A replaced merchant screen or insufficient space should preserve the original interface and conversation route. No live compatibility or player-discovery claim follows from a wireframe.

**Decision for Zeke** — Is replacing the offer list enough for a first version limited to inspecting existing work? Job selection can stay on the board and in conversation.
