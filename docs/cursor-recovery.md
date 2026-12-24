# Shop cursor recovery

Shift quick transfer can sell **other** matching inventory stacks while the selected item stays on the cursor. Only items explicitly selected by the native transfer are sold. No cursor item is counted in the price. One batch uses one verified wallet receipt. An interrupted or uncertain cursor transfer is held as exact item evidence rather than automatically issuing a second item.

On a confirmed clean disconnect, the cursor item is put into a protected recovery record and delivered once to a safe empty inventory slot on login (or after a safe slot becomes available). If either native checkpoint conflicts, the item remains disputed. A failed delivery is not automatically repeated.

An operator (permission level 2+) may inspect the active evidence using the shop command's `cursor_recovery <player>` subcommand. It reports the exact owner-scoped receipt token, phase, item and count. Review the player's inventory/world and the recorded cursor evidence first:

- `cursor_recovery <player> ack_present <token> confirm`: confirm the item is already present/returned. No item or USDT is issued.
- `cursor_recovery <player> restore_lost <token> confirm`: explicitly confirm the original item is missing after reconciliation. Delivers the exact item once to a safe empty slot through a separate native checkpoint. It refuses a prior ambiguous delivery attempt. This command restores the entire recorded count, so use it only if the full original stack is confirmed missing; do not use it to compensate a partial split or loss.

Disputed evidence is never automatically granted. Preserve world backups and do not manually delete unresolved records. The observed-release archive is evidence only, not a second inventory. Use `cursor_recovery <player> archives` to list owner-scoped observed tokens, and `cursor_recovery <player> inspect <token>` to inspect the exact receipt identity, item, count and phase. The original exact item NBT is retained in the world record. An observed receipt may be reconciled via the same two explicitly confirmed actions above, only if no conflicting active receipt or native cursor marker exists. An archived receipt is atomically moved to the active record before disputed delivery; the old token cannot be issued again. A crash during promotion leaves nonspendable evidence, not an automatic grant.

Для просмотра сохранённых квитанций используйте `cursor_recovery <игрок> archives`, для точной квитанции — `cursor_recovery <игрок> inspect <токен>`. Архивную запись можно сверить и явно подтвердить через `ack_present` или `restore_lost`, только если нет другой незавершённой квитанции или конфликтующей метки курсора. Архивная запись перед выдачей атомарно переносится в активную: повторное использование токена запрещено. Восстанавливать разрешено только полностью утраченный исходный стак: частичную потерю нельзя компенсировать полной выдачей.

## Восстановление курсора

Shift-перенос продаёт только явно выбранные совпадающие стаки, а предмет на курсоре не списывается. При корректном отключении предмет сохраняется в защищённом резерве и выдаётся один раз в свободную ячейку после повторного входа. Спорные или прерванные операции хранятся до сверки и не восстанавливаются автоматически.

Администратор с уровнем разрешений 2+ может проверить запись командой магазина `cursor_recovery <игрок>`. Сначала сравните предмет, его количество, инвентарь и доказательства операции. `ack_present <токен> confirm` закрывает запись без выдачи; `restore_lost <токен> confirm` проводит единственную безопасную выдачу только после явного подтверждения потери оригинала. Если предыдущая выдача уже началась, повторная выдача запрещена до отдельной сверки. Не удаляйте спорные записи из сохранения вручную.
