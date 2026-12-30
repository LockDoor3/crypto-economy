# Teams / Команды

## English

- Added Teams to the laptop, with online player heads, invitations, membership and founder-controlled settings. No external Teams mod is required. Team sharing is available on multiplayer/LAN; the button stays disabled in ordinary private singleplayer. Invitations have green Accept and red Decline chat actions and require explicit consent to the current settings.
- Shared research is on by default and shared USDT is off. These can be selected before the first invitation. The founder retains their personal USDT at creation; if the team starts with shared USDT enabled, only the joining player's free USDT is pooled upon acceptance. Turning sharing on later pools current members' free personal USDT, including offline members. Turning sharing off or leaving restores the personal account as the primary balance without automatically refunding the treasury.
- Shared USDT is the active balance for supported shop, wallet, mining, gambling, exchange and realty operations. Personal crypto holdings, positions, achievements and existing pinned obligations remain personal or attached to their original account. The sole remaining founder can disband the group and receive its settled balance automatically; unresolved obligations or an unsafe account limit block dissolution rather than destroying funds.
- Shared research exposes the union of verified personal discoveries while the setting is active, without permanently granting borrowed research. Leaving or disabling sharing removes borrowed access. Market and ME interfaces continue to enforce ownership and funding rules.
- Added optional anonymous balance visibility (private by default), with the target's current founder allowed to see their balance, and server-side authorization for targeted hover tooltips. Founders can change each sharing setting at most once per minute; both limits survive restart.
- Refined Team, Online, Invitations and Settings panels using the existing interface styles, controls and scrolling. Centered the title and compact shop category icon; enlarged mining payout rows to center coin icons without changing payout amounts.
- Hardened recovery and anti-duplication boundaries for team membership, exact receipt replay, wallet funding, pending market sales and verified research. Game/server state that cannot be safely reconciled is held for recovery instead of issuing a new credit or unlock. A complete world backup is recommended before upgrading; server and clients require the matching release, and rolling back a world after using Teams is unsupported.

## Русский

- Добавлена система команд в ноутбуке: головы онлайн-игроков, приглашения, участники и настройки основателя. Внешний мод для команд не требуется. Команды доступны в мультиплеере и открытой LAN-игре, в обычной одиночной игре кнопка неактивна. В чате приглашения содержат зелёную кнопку «Принять» и красную «Отклонить»; игрок подтверждает актуальные условия.
- Общие изучения включены по умолчанию, общий баланс USDT выключен. Настройки выбираются до первого приглашения. При создании команды личный баланс основателя сохраняется; если общая касса включена сразу, свободные средства приглашённого переходят в неё только после принятия. Последующее включение общей кассы объединяет свободные личные USDT текущих участников, включая офлайн-игроков. При выходе или отключении общий баланс остаётся в кассе, а основной счёт снова личный; автоматического возврата нет.
- При включённой общей кассе её USDT используются в поддерживаемых операциях магазина, кошелька, майнинга, мини-игр, биржи и недвижимости. Криптоактивы, позиции, достижения и уже закреплённые обязательства сохраняют исходную принадлежность. Единственный оставшийся основатель при роспуске автоматически получает остаток кассы; незавершённые обязательства или небезопасный лимит счёта блокируют роспуск без уничтожения средств.
- Общие изучения дают доступ к объединению подтверждённых личных открытий без постоянного присвоения чужих знаний. При выходе или отключении настройки заимствованные изучения недоступны. Market Interface и ME Market Interface сохраняют правила владельца и источника финансирования.
- Добавлена анонимность баланса (включена по умолчанию): при ней сумму другого игрока видит только основатель его текущей команды. Доступ к тултипам проверяется сервером. Начальные настройки не запускают кулдаун; каждую настройку общих изучений и баланса основатель может изменить не чаще раза в минуту, в том числе после перезапуска.
- Оформлены вкладки команды, онлайна, приглашений и настроек в существующем стиле мода. Отцентрированы заголовок и иконка компактного меню магазина; увеличены строки выплат майнинга для аккуратного размещения монет без изменения выплат.
- Усилена защита от повторного начисления и ошибок восстановления состава команды, квитанций, денежных операций, незавершённых рыночных продаж и подтверждённых изучений. Неопределённые операции сохраняются для восстановления вместо повторной выдачи денег или изучений. Перед обновлением рекомендуется резервная копия всего мира; сервер и клиенты должны использовать одинаковый релиз, откат мира после использования Teams не поддерживается.

## Recovery / Восстановление

- [Team merge and disband recovery](experimental/teams-merge-recovery.md)
- [Market sale recovery](experimental/market-team-recovery.md)
- Keep the entire world, including the original ledger and team state, before an upgrade. Never edit/delete unresolved recovery markers to force a transaction.
- Перед обновлением сохраняйте весь мир, включая журнал и файлы команд. Не удаляйте спорные записи и маркеры восстановления для принудительного проведения операции.

[Release validation / Итоговые проверки](TEAM-VALIDATION.md)
