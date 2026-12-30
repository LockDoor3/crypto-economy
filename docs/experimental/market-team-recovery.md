# Team USDT — market sale recovery / Обработка спорных продаж

## English

The regular and advanced Market Interfaces reserve treasury credit capacity durably before accepting goods. A restored machine may repeat a pre-crash operation number. An existing payment, released pin or unresolved pin is **not** a fresh authorization. On conflict or unavailable reservation, the current incoming stack remains with its source; the machine advances its operation number and logs the team, wallet receipt, block location, machine UUID and input slot.

The source inventory (including another mod's hopper) and the Market Interface chunk can be saved independently. A recovered pin alone does not establish that the source item removal reached disk. Therefore an ambiguous pin is kept, not automatically paid or released. A restored Market Interface escrow with no confirmed exact payment remains held, not converted into a fresh sale. Already paid exact receipts can be retired without paying again. The pin blocks disbanding the team even when its balance is zero.

Diagnostics:
- Owner: `/crypto_economy team_market recovery [page]` displays pending sale pins for their team.
- Operator: `/crypto_economy team_market recovery team <team-UUID> [page]` lists pins for the specified team.
- Compare actor, receipt, amount and creation time with the Minecraft server log. Preserve the affected machine/chunk, source inventory, team data, and USDT journal. The commands are read-only; they do not release or grant money.

If proof is incomplete after a crash, stop the relevant machine and preserve the evidence. There is deliberately no blind admin credit/release command for unknown block-sale provenance in this prototype.

## Русский

Обычный и улучшенный Market Interface резервируют возможность зачислить сумму в общую кассу до приёма предметов. После аварии сохранённый интерфейс может повторить старый номер операции: существующая оплата, отменённый или спорный резерв **не являются новой продажей**. При конфликте или недоступности резерва входящий стак остаётся в источнике. Номер операции меняется, в серверный журнал записываются команда, квитанция, координаты, UUID машины и слот.

Инвентарь источника (в том числе воронка другого мода) и чанк Market Interface могут сохраняться независимо. Один сохранённый резерв не доказывает, что изменение инвентаря источника дошло до диска. Поэтому спорный резерв не оплачивается и не отменяется автоматически. Восстановленная продажа без подтверждённой оплаты остаётся заблокированной. Уже оплаченная точная квитанция не создаёт повторную выплату. Спорный резерв не позволяет распустить команду даже при нулевом балансе.

Диагностика:
- Владелец: `/crypto_economy team_market recovery [страница]` — резервы своей команды.
- Администратор: `/crypto_economy team_market recovery team <UUID-команды> [страница]`.
- Сверьте UUID игрока, квитанцию, сумму и время с серверным журналом. Сохраните чанк машины, инвентарь источника, данные команды и денежный журнал. Команды ничего не меняют и не начисляют деньги.

Если после аварии недостаточно доказательств, остановите соответствующую машину и сохраните данные для разбора. В этой экспериментальной версии намеренно нет административной команды «вслепую» оплатить или отменить спорную продажу блока.
