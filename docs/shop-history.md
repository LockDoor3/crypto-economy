# Shop history

The History page is a read-only projection of completed shop item trades (ordinary and quick laptop purchases/sales, settled market interfaces, and committed ME market purchases where the item's receipt evidence is recorded). It is not a second balance or journal. Each trade still settles at the existing instant.

- Purchases and sales are separate, newest group first, up to 100 groups each per player UUID; All shows their combined newest-first list (up to 200 groups).
- Each item ID gets a fixed 60-second window starting at the first qualifying committed ledger timestamp. A trade at exactly +60 seconds starts another group. Counts and whole cents use exact arbitrary-precision integers. The Wallet-style tooltip shows the weighted historical average unit price (total paid cents divided by total quantity), rounded half-up to cents and marked approximate only when a fractional cent was rounded. The existing Wallet keeps its own history unchanged.
- Requests contain the current laptop menu ID/session and a generation only, never another player's UUID, prices, or quantities. The server verifies ownership and active menu, allows only one pending query per player, and rate-limits repeated requests. No network request is made for each row or each render.
- Existing saves have only limited item-receipt attribution. Older available receipt details are matched with the ledger and grouped; old missing evidence or ambiguous clamped counts is not fabricated. New grouped summaries store validated committed receipt values. History can be incomplete after crash recovery, partial old data, or display-storage failure, independently of the wallet.
- The display-only stamp cache retains 65,536 recent committed shop receipts; missing stamps can be checked asynchronously in the authoritative ledger. There are no additional journal writes, payments, or synchronous financial I/O for History.
- Active receipt UUIDs prevent duplicates, including save/reload; finalized groups discard their member sets, retaining exact summaries. Late historical replays cannot mutate or recreate finalized or evicted groups; unrepairable late evidence is marked incomplete rather than risk a duplicate. At most 65,536 open receipt UUIDs per direction and 4,096 temporary evicted-window tombstones are retained per player. If an extreme active window exceeds its receipt bound, its incomplete total is hidden and the History warning appears; gameplay/trades continue. Older/unknown details are never presented as complete.
- Variants are distinguished by item identity as represented by the shop receipt's item ID. The old receipt format does not preserve arbitrary stack NBT as purchase-history identity.
- In the joined desktop catalogue, the History button shares the All category button's x position and width and the search bar's y position and height. In the compact drawer layout, it shrinks to preserve the search/sort controls.

This is display-only gameplay history, not an audit log or a replacement for the authoritative wallet journal.

## История магазина

Кнопка «История» открывает операции покупки и продажи (по 100 групп на игрока), в том числе подтверждённые операции рыночных интерфейсов, если есть достоверная информация о предмете. Одинаковый предмет в одном направлении объединяется в фиксированном интервале 60 секунд с первой подтверждённой операции. Покупки и продажи списывают и начисляют деньги сразу, как прежде. История кошелька не изменена.

Старые записи без информации о предмете не восстанавливаются искусственно. При неполных архивных данных, редком позднем восстановлении или исчерпании ограничения на историю интерфейс сообщает об этом, не меняя баланс и не отображая неполные суммы как точные.
