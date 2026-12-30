# Changelog / История изменений

## 1.2.2

### English

Minecraft **1.20.1 (Forge)** · **1.21.1 (NeoForge)** · **26.3 (NeoForge)**

#### Teams & shared economy
- Added Teams to the laptop, with online player heads, invitations, membership and founder-controlled settings. No external Teams mod is required. Team sharing is available on multiplayer/LAN; the button stays disabled in ordinary private singleplayer. Invitations have green Accept and red Decline chat actions and require explicit consent to the current settings.
- Shared research is on by default and shared USDT is off. These can be selected before the first invitation. The founder retains their personal USDT at creation; if the team starts with shared USDT enabled, only the joining player's free USDT is pooled upon acceptance. Turning sharing on later pools current members' free personal USDT, including offline members. Turning sharing off or leaving restores the personal account as the primary balance without automatically refunding the treasury.
- Shared USDT is the active balance for supported shop, wallet, mining, gambling, exchange and realty operations. Personal crypto holdings, positions, achievements and existing pinned obligations remain personal or attached to their original account. The sole remaining founder can disband the group and receive its settled balance automatically; unresolved obligations or an unsafe account limit block dissolution rather than destroying funds.
- Shared research exposes the union of verified personal discoveries while the setting is active, without permanently granting borrowed research. Leaving or disabling sharing removes borrowed access. Market and ME interfaces continue to enforce ownership and funding rules.
- Added optional anonymous balance visibility (private by default), with the target's current founder allowed to see their balance, and server-side authorization for targeted hover tooltips. Founders can change each sharing setting at most once per minute; both limits survive restart.
- Refined Team, Online, Invitations and Settings panels using the existing interface styles, controls and scrolling. Centered the title and compact shop category icon; enlarged mining payout rows to center coin icons without changing payout amounts.
- Hardened recovery and anti-duplication boundaries for team membership, exact receipt replay, wallet funding, pending market sales and verified research. Game/server state that cannot be safely reconciled is held for recovery instead of issuing a new credit or unlock. A complete world backup is recommended before upgrading; server and clients require the matching release, and rolling back a world after using Teams is unsupported.

#### Shop & transaction history
- Added Shop History with All, Purchases and Sales tabs. Keeps up to 100 grouped purchase rows and 100 grouped sale rows per player (not a limit on the number of individual transactions); identical item IDs are grouped separately in fixed 60-second windows from the first transaction.
- History shows the item icon, name, total quantity, amount and time; tooltips show the actual weighted average price per item. Purchases, sales and balance updates settle immediately, independently of display grouping; the financial journal is unchanged.
- Accelerated rapid Shift-click sales by batching only validated identical stacks at the same price. Ownership, inventory proofs, escrow, receipt recovery and duplicate prevention remain intact.
- Harmless service metadata no longer blocks eligible sales: empty vanilla container data, empty ForgeCaps, valid tooltip visibility flags and the exact (+NBT) marker. Damage, stored contents, unknown data and explicitly priced variants retain their checks.

#### Interface & rendering
- Unified close-button behavior: the animation plays while held; releasing inside the button closes instantly, releasing outside cancels. Escape and the configured inventory key close immediately, without a cooldown. Text input and original navigation destinations are preserved; held keys do not close two menus.
- Unified scrollbar styling and smooth scrolling across the mod; refined Wallet and History cell edges, tooltips and layout. Portfolio statistics reserve a stable scrollbar lane so content does not shrink when it appears.
- Prevented third-party native widgets from overlapping owned interface panels without disabling inventory slots, shortcuts or normal inventory screens. Independently rendered overlays are not filtered.
- Fixed Basic Mining Rig and ASIC Rock rendering with ConnectedTexturesMod using a pixel-identical static socket texture (decorative CTM connections on these sockets are bypassed). Removed hidden overlapping faces while preserving the original visible geometry, UVs, textures, animations and energy transfer.

#### Mining, achievements & integration
- Configuration Cards now copy the ON/OFF switch of ASIC Rock, Basic Mining Rig and Server Miner. Legacy cards without this field leave the destination state unchanged. Ownership and type checks, hardware, energy and earnings are preserved.
- Improved achievement progress with equally weighted condition percentages, a completed-condition counter, individual and next-tier progress. Clarified complete circulating-supply ownership and its percentage.
- Added an optional Jade block-price tooltip using the player-specific shop catalogue, exact price formatting and research indicator. Its separate setting is visible only with Jade installed.
- Added the official GitHub project link to launcher metadata.

#### Reliability & compatibility
- Refactored Wallet, Gambling, Shop, construction and ledger presentation into focused components without changing prices, odds or gameplay.
- Added shared-source synchronization and drift checks for 84 portable Java files, model surface verification, minimum/control-loader CI and expanded automated regression coverage for market reservations, recovery, quotes, chart retention, shop geometry and wallet history.
- Preserved all 17 languages, in-game guides, save formats and minimum loader requirements: Forge 47.0.0, NeoForge 21.1.1 and NeoForge 26.3.0.76 within the respective Minecraft versions.
- Corrected the 26.3 test fixture's CRLF/LF hash comparison; default pricing data is unchanged.

#### Published performance measurements
- ATM10 (1.21.1): **20 TPS with 280 powered Server Miners**, each with 96 Speed Cards. [Full report](https://github.com/LockDoor3/crypto-economy/blob/1.21.1/docs/benchmarks/atm10-1.2.2/README.md).
- Minecraft 26.3: **20 TPS with 1,000 powered Server Miners**, each with 96 Speed Cards; median tick 11.3 ms, P95 13.9 ms. [Full report](https://github.com/LockDoor3/crypto-economy/blob/26.3/docs/benchmarks/26.3-1.2.2/README.md).
- These are short, singleplayer integrated-server benchmarks of 1.2.2 development builds, not a guarantee of dedicated-server or long-run performance. FPS screenshots are snapshots with the debug overlay, not minute averages.

### Русский

Minecraft **1.20.1 (Forge)** · **1.21.1 (NeoForge)** · **26.3 (NeoForge)**

#### Команды и совместная экономика
- Добавлена система команд в ноутбуке: головы онлайн-игроков, приглашения, участники и настройки основателя. Внешний мод для команд не требуется. Команды доступны в мультиплеере и открытой LAN-игре, в обычной одиночной игре кнопка неактивна. В чате приглашения содержат зелёную кнопку «Принять» и красную «Отклонить»; игрок подтверждает актуальные условия.
- Общие изучения включены по умолчанию, общий баланс USDT выключен. Настройки выбираются до первого приглашения. При создании команды личный баланс основателя сохраняется; если общая касса включена сразу, свободные средства приглашённого переходят в неё только после принятия. Последующее включение общей кассы объединяет свободные личные USDT текущих участников, включая офлайн-игроков. При выходе или отключении общий баланс остаётся в кассе, а основной счёт снова личный; автоматического возврата нет.
- При включённой общей кассе её USDT используются в поддерживаемых операциях магазина, кошелька, майнинга, мини-игр, биржи и недвижимости. Криптоактивы, позиции, достижения и уже закреплённые обязательства сохраняют исходную принадлежность. Единственный оставшийся основатель при роспуске автоматически получает остаток кассы; незавершённые обязательства или небезопасный лимит счёта блокируют роспуск без уничтожения средств.
- Общие изучения дают доступ к объединению подтверждённых личных открытий без постоянного присвоения чужих знаний. При выходе или отключении настройки заимствованные изучения недоступны. Market Interface и ME Market Interface сохраняют правила владельца и источника финансирования.
- Добавлена анонимность баланса (включена по умолчанию): при ней сумму другого игрока видит только основатель его текущей команды. Доступ к тултипам проверяется сервером. Начальные настройки не запускают кулдаун; каждую настройку общих изучений и баланса основатель может изменить не чаще раза в минуту, в том числе после перезапуска.
- Оформлены вкладки команды, онлайна, приглашений и настроек в существующем стиле мода. Отцентрированы заголовок и иконка компактного меню магазина; увеличены строки выплат майнинга для аккуратного размещения монет без изменения выплат.
- Усилена защита от повторного начисления и ошибок восстановления состава команды, квитанций, денежных операций, незавершённых рыночных продаж и подтверждённых изучений. Неопределённые операции сохраняются для восстановления вместо повторной выдачи денег или изучений. Перед обновлением рекомендуется резервная копия всего мира; сервер и клиенты должны использовать одинаковый релиз, откат мира после использования Teams не поддерживается.

#### Магазин и история сделок
- Добавлена история магазина с вкладками «Все», «Покупки» и «Продажи». Хранится до 100 групп покупок и 100 групп продаж на игрока. Одинаковые ID предметов объединяются отдельно в фиксированные минутные окна с первой сделки.
- В истории отображаются иконка, название, количество, итоговая сумма и время. В подсказке видна фактическая средневзвешенная цена за штуку. Покупки, продажи и изменение баланса выполняются сразу, независимо от группировки истории; финансовый журнал не изменён.
- Ускорена быстрая Shift-продажа: объединяются только проверенные одинаковые стаки по одной цене. Проверки владельца, инвентаря, резервирование, восстановление операций и защита от дюпов сохранены.
- Безвредные служебные данные больше не мешают допустимой продаже: пустые данные контейнеров, пустые ForgeCaps, корректные флаги скрытия подсказок и точная отметка (+NBT). Проверки повреждений, содержимого, неизвестных данных и отдельно оценённых вариантов сохранены.

#### Интерфейс и рендер
- Единое поведение крестиков: анимация идёт при удержании, отпускание внутри кнопки мгновенно закрывает меню, за её пределами отменяет действие. Escape и настроенная клавиша инвентаря закрывают меню сразу, без кулдауна. Ввод текста и прежние переходы сохранены; удержание клавиши не закрывает два меню подряд.
- Унифицированы стиль скроллбаров и плавная прокрутка по всему моду, улучшены контуры ячеек Wallet и History, подсказки и отступы. В статистике Portfolio выделено постоянное место под скроллбар, чтобы список не сжимался при его появлении.
- Сторонние нативные виджеты больше не перекрывают панели Crypto Economy при открытии; слоты, горячие клавиши и обычные инвентари не отключаются. Независимо рисуемые оверлеи не фильтруются.
- Исправлен рендер Basic Mining Rig и ASIC Rock с ConnectedTexturesMod с помощью побайтно идентичной статической текстуры разъёма (декоративные соединения CTM для этих разъёмов не применяются). Убраны скрытые пересекающиеся грани; внешний вид, UV, текстуры, анимации и передача энергии сохранены.

#### Майнинг, достижения и интеграции
- Карты конфигурации сохраняют переключатель ВКЛ/ВЫКЛ для ASIC Rock, Basic Mining Rig и Server Miner. Старые карты без этого поля не меняют состояние целевого устройства. Проверки владельца и типа, оборудование, энергия и выплаты сохранены.
- Улучшено отображение достижений: средний процент условий, счётчик выполненных условий, индивидуальный прогресс и прогресс следующего уровня. Уточнено условие владения всей циркулирующей эмиссией и отображение доли.
- Добавлена опциональная подсказка цены блока в Jade с персональным каталогом магазина, точным форматированием и отметкой изучения. Отдельная настройка доступна только при установленном Jade.
- Добавлена ссылка на официальный GitHub в метаданных лаунчера.

#### Надёжность и совместимость
- Код Wallet, Gambling, Shop, строительства и отображения журнала транзакций разделён на отдельные компоненты без изменения цен, шансов и игровых механик.
- Добавлены синхронизация и проверка расхождений 84 общих Java-файлов, проверка поверхностей моделей, CI на минимальных и контрольных загрузчиках и расширенные регрессионные тесты резервов, восстановления, котировок, истории графиков, геометрии магазина и журнала кошелька.
- Сохранены все 17 языков, внутриигровые руководства, форматы сохранений и минимальные версии загрузчиков: Forge 47.0.0, NeoForge 21.1.1 и NeoForge 26.3.0.76 для соответствующих версий Minecraft.
- Исправлена проверка хеша CRLF/LF тестовых данных 26.3; стандартные цены не изменены.

#### Опубликованные бенчмарки
- ATM10 (1.21.1): **20 TPS при 280 работающих Server Miner**, по 96 Speed Cards на майнер. [Полный отчёт](https://github.com/LockDoor3/crypto-economy/blob/1.21.1/docs/benchmarks/atm10-1.2.2/README.md).
- Minecraft 26.3: **20 TPS при 1000 работающих Server Miner**, по 96 Speed Cards; медиана тика 11,3 мс, P95 13,9 мс. [Полный отчёт](https://github.com/LockDoor3/crypto-economy/blob/26.3/docs/benchmarks/26.3-1.2.2/README_RU.md).
- Это короткие замеры на встроенном одиночном сервере сборок 1.2.2 в процессе разработки, а не гарантия длительной работы или производительности выделенного сервера. FPS на скриншотах моментный, с включённым отладочным интерфейсом.

## 1.2.1

- Lowered the minimum stable NeoForge requirement for Minecraft 26.3 to 26.3.0.76. Beta loaders before the first stable release are not supported: the earliest beta lacks APIs required by the existing renderer and synchronized configuration.
- No changes to gameplay mechanics, rendering assets, data, or saves; updated the project version and MIT license with third-party notices.

- Не требуется обновлять Minecraft: поддерживается NeoForge 26.3.0.76 и новее в ряду 26.3. Beta-версии не поддерживаются; механики, рендер, ресурсы и сохранения не менялись.

### Localization

- Added 15 languages: German, Spanish, French, Italian, Japanese, Korean, Dutch, Polish, Brazilian Portuguese, Turkish, Ukrainian, Simplified Chinese, Traditional Chinese, Czech, and Indonesian.
- Localized the main interfaces, tooltips, achievements, and all 41 in-game guide pages for each Minecraft version. The language follows Minecraft's language setting.
- Refined terminology, number formatting, and compact labels. Large balance denominations now use the selected language without changing calculations.
- Retained compatibility with Forge 47.0.0+, NeoForge 21.1.1+, and NeoForge 26.3.0.76+ within their respective Minecraft versions.

Gameplay mechanics remain unchanged. All 17 language resource sets, native guide parsing, formatting, and server tests were verified on the minimum loaders.

- Добавлены 15 языков: немецкий, испанский, французский, итальянский, японский, корейский, нидерландский, польский, португальский (Бразилия), турецкий, украинский, китайский (упрощённый и традиционный), чешский и индонезийский.
- Локализованы все основные интерфейсы, подсказки, достижения и 41 внутриигровой гайд для каждой версии. Язык берётся из настроек Minecraft.
- Уточнены термины, форматирование чисел и компактные подписи. Исправлено отображение названий крупных сумм на новых языках без изменения расчётов.
- Сохранена совместимость с Forge 47.0.0+, NeoForge 21.1.1+ и NeoForge 26.3.0.76+ в соответствующих рядах Minecraft.

Игровые механики не изменены. Проверены все 17 наборов языковых ресурсов, нативный разбор гайдов, форматирование и серверные тесты на минимальных загрузчиках.

## 1.2.0

### Live Crypto reliability and laptop renderer / Стабильность Live Crypto и рендер ноутбука (27.12.2026)
- Market transport now requests compact metadata for the 20 configured Spot assets only, accepts gzip with bounded decoding and a bounded response deadline. A genuine timeout/reset may retry once through another official Binance Spot host and retain the successful source; restrictions, rate limits, malformed replies and mode changes never trigger failover. Market prices and candle intervals remain unchanged.
- Quiet Spot trades are verified against a fresh official observation with the same last-trade ID and price. Futures keep their actual last transaction price with a verified provider snapshot and independently fresh mark price. The default 10-second grace retains already confirmed prices without extending them on error, replay or contradiction; expired quotes cannot execute trades. Live recovery was observed with all 20 Spot and 20 Futures pairs.
- The wallet keeps previously loaded candle history and historical scroll position during a temporary frozen connection in the open screen, then resumes after recovery; stale prices remain informational and never replace a tradable quote. Monthly history tests now respect the existing request throttle.
- The laptop renderer uses non-overlapping boot progress fill/track geometry and greater depth separation for the baked panel and app icons. The boot icon is now a pixel-art Arch Linux symbol; the original shutdown glyph is retained. Both 8x7-pixel symbols are centered one pixel higher, with the progress bar and animation unchanged.
- Транспорт рынка запрашивает компактные метаданные только по 20 монетам спота, использует gzip с ограниченной распаковкой и жёстким сроком ожидания ответа. При сетевом тайм-ауте или обрыве возможна одна повторная попытка через другой официальный адрес Binance; успешный источник сохраняется, ограничения, лимиты, некорректные ответы и смена режима не вызывают переключения. Цены сделок и интервалы свечей не менялись.
- Для редких сделок спота используется свежее официальное подтверждение того же идентификатора и цены последней сделки. Фьючерсы сохраняют цену настоящей последней сделки по проверенному снимку поставщика и независимо свежей марк-цене. Подтверждённые цены действительны в пределах 10 секунд по умолчанию, без продления при ошибке, повторе или противоречии; истёкшие котировки не разрешают сделки. В реальной проверке восстановились все 20 спотовых и 20 фьючерсных пар.
- При временной заморозке открытый кошелёк сохраняет ранее загруженные свечи и позицию исторической прокрутки до восстановления связи. Устаревшие цены остаются информационными и не заменяют торговые котировки. Тест месячной истории учитывает существующее ограничение частоты запросов.
- В рендере ноутбука разделены геометрия заполнения и дорожки полосы загрузки, увеличено расстояние по глубине между встроенной панелью и иконками приложений. Значок запуска заменён на пиксельный Arch Linux; исходный знак выключения сохранён. Оба знака имеют размер 8×7 пикселей и центрированы на один пиксель выше, без изменений полосы или анимации.

### Balance formatting refinement / Уточнение формата баланса (26.12.2026)
- Balance formatting: Shop and Gambling abbreviate amounts strictly above 1 trillion USDT (10^12); exact equality remains fully printed. Wallet keeps the 10 septillion threshold (10^25); total portfolio remains unabridged. Realty/HUD, finances and payout rules are unchanged. Boundary and guide tests passed on all three versions.
- Формат баланса: магазин и мини-игры сокращают сумму строго больше 1 триллиона USDT (10^12); ровно триллион отображается полностью. Кошелёк сохраняет порог 10 септиллионов (10^25); общая стоимость портфеля никогда не сокращается. Realty/HUD, финансы и выплаты не изменились. Граничные тесты и проверка гайдов прошли на всех трёх версиях.


### Final three-version parity update (2026-12-26)
- Shop and Gambling use grouped digits and two fractional digits through 1 trillion USDT, while Wallet retains its 10 septillion USDT (10^25) threshold. No scientific-notation fallback. The total portfolio value is never abbreviated; the layouts adapt without changing in-game amounts, odds or payouts.
- The former Crypto Exchange app is now Wallet (EN/RU) in the app selector and its interface; spot, futures and achievement category names retain their meanings.
- ME Market Interface is now available in all three versions. Four Advanced Market Interfaces, three Netherite Ingots, a Nether Star and a Laptop Motherboard form the same recipe and six-faced original texture. Only researched, currently eligible items are exposed. A 0.64 USDT balance with researched 0.01 USDT stone exposes 64 stone. All goods and devices share the placing owner's wallet. The block starts with buying disabled; only its owner can enable it with both hands empty. No inventory insertion or selling.
- Optional AE2 integration supports true Storage Bus purchases, with no debit on simulation. Other compatible mods can use the standard item capability. On 1.20.1 / 1.21.1, the native IItemHandler simulates without writes and real extraction is durably debited before return; 26.3 uses the transactional reserve/capture/release path for generic clients. AE2 uses actual direct durable purchases. Multiple mounts of one catalogue in the same grid can sum the displayed quantity without increasing spending power. Protect enabled storage networks physically; external item automation does not carry a player identity.
- Dropped regular, Advanced and ME Market Interfaces show their previous owner in green; re-placement assigns the new placer. Optional Jade overlay on the block displays the actual owner of Market interfaces, basic, ASIC and both Server Miner halves, not a payout recipient. Works without Jade or AE2.
- Forge 1.20.1 now matches both NeoForge versions for ordinary Flight 1/2/3 firework rocket prices and shared research; explosions and incompatible item data remain ineligible. Existing financial rules and configured price overrides are preserved.
- Realty's final audit covers raw/GZIP Litematic, Sponge, Java structure NBT, legacy MCEdit, natural liquid flow, bubble columns, aquatic plants, fire, support ordering, piston deferral, protected gaps and exact settlement/recovery. The older versions retain their own DataVersion limits; unknown numeric legacy MCEdit mappings are rejected rather than guessed. No existing user plans/worlds were rewritten.
- English/Russian README and all 82 localized guide pages per version checked and aligned. Local ignore rules aligned; build artifacts and world data excluded.
- Final validation: 76 Forge, 74 NeoForge 1.21.1 and 96 NeoForge 26.3 registered verify programs (246 total), plus the additional dedicated checks detailed in FINAL_AUDIT_2026-12-26.md. All 246 localized guide pages passed the bundled parser and actual GuideME's Markdown/MDX parser. All three artifacts were checked for valid ZIP contents, identical ME texture and SHA-256. No visual client interaction or user-world launch in this release pass.

### Финальная синхронизация трёх версий (26.12.2026)
- В магазине и мини-играх баланс USDT отображается полностью с разделителями до 1 триллиона включительно; в кошельке сохраняется порог 10 септиллионов (10^25 USDT), без научной нотации. Общая стоимость портфеля никогда не сокращается. Интерфейс адаптируется к длине числа; баланс, шансы и выплаты не изменены.
- Приложение «Криптобиржа» переименовано в «Кошелёк» в выборе приложений и его интерфейсе (RU/EN). Названия торговых режимов и категории достижений не менялись.
- МЭ-интерфейс рынка появился во всех трёх версиях. Одинаковый крафт из четырёх расширенных рыночных интерфейсов, трёх незеритовых слитков, звезды Незера и материнской платы; одинаковая оригинальная текстура на шести гранях. В каталоге только изученные и доступные товары. При балансе 0,64 USDT и цене камня 0,01 USDT доступны 64 камня. Все товары и устройства расходуют общий кошелёк установившего блок игрока. Покупки изначально выключены, владелец включает их ПКМ с пустыми обеими руками. Вставка и продажа запрещены.
- Необязательная интеграция AE2 работает через настоящую шину хранения; симуляция не списывает средства. Другие совместимые моды используют стандартный API предметов. В 1.20.1 и 1.21.1 реальное извлечение списывает точную сумму до выдачи; в 26.3 транзакционные клиенты используют защищённое резервирование/подтверждение/отмену. AE2 использует прямое надёжное списание. Несколько шин одного каталога в одной сети могут суммировать показанные количества, но не дают потратить больше общего баланса. Защищай физический доступ к включённой сети, поскольку автоматизация не передаёт UUID запрашивающего игрока.
- На выпавших обычном, расширенном и МЭ-интерфейсе зелёным показывается предыдущий владелец; при установке владельцем становится установивший игрок. В Jade показывается настоящий владелец всех трёх рыночных интерфейсов, базовой фермы, ASIC и обеих половин серверного майнера, а не получатель выплат. Jade и AE2 не обязательны.
- В Forge 1.20.1 добавлена недостающая логика обычных фейерверков Flight 1/2/3: отдельные цены и общее изучение, как у NeoForge. Ракеты со взрывами и некорректными данными не торгуются. Основная экономика и пользовательские ценовые настройки сохранены.
- Финальный аудит Realty проверил raw/GZIP Litematic, Sponge, Java NBT, legacy MCEdit, жидкости, пузырьковые колонны, водоросли, огонь, настенную опору, отсрочку поршней, защищённые ячейки и точные расчёты/возвраты. У каждой версии свой допустимый DataVersion; неизвестные числовые ID в старом MCEdit намеренно отклоняются, а не угадываются. Пользовательские миры и заказы не переписывались.
- Синхронизированы README на двух языках, 82 страницы гайда каждой версии и правила .gitignore для локальных файлов.
- Финальная проверка: 76 программ Forge, 74 NeoForge 1.21.1 и 96 NeoForge 26.3 (246 всего), плюс отдельные нативные тесты из FINAL_AUDIT_2026-12-26.md. Все 246 локализованных страниц прошли встроенный парсер и настоящий Markdown/MDX-парсер GuideME. Проверены целостность ZIP, одинаковая МЭ-текстура и SHA-256 всех JAR. Визуальный клиент в этом проходе не запускался.


### Jade owner tooltip (26.3 dev, 2026-12-26)
- Optional Jade overlay shows the authoritative owner in green for the six player-owned device types: ordinary, advanced and ME Market Interface, Basic Mining Rig, ASIC and both halves of Server Miner. Actual owner is distinct from payout recipient; no balances or transaction details are exposed. Unassigned and unavailable owners are labelled appropriately. No Jade runtime dependency.
- 95 integrated regression programs, 66,606 standalone owner-label checks, 106 real Jade server checks, 25 client-provider checks and a native no-Jade startup passed. GUI rendering was not tested.

### Подпись владельца в Jade (26.3 dev, 26.12.2026)
- Необязательная подсказка Jade показывает настоящего владельца зелёным при наведении на обычный, расширенный и МЭ-интерфейс рынка, базовую майнинг-ферму, ASIC и обе половины серверного майнера. Получатель выплат не подменяет владельца, баланс и транзакционные данные не раскрываются; неизвестный и неназначенный владелец обозначаются отдельно. Jade не является обязательной зависимостью.
- Прошли 95 регрессионных программ, 66 606 самостоятельных проверок подписи, 106 серверных проверок с реальным Jade, 25 проверок обработчика клиентской подсказки и нативный запуск без Jade. Визуальный рендер в клиенте не проверялся.

### ME Market Interface (2026-12-26, 26.3 development)
- New original six-sided 16x16 Market-style block; the approved crafting recipe is four Advanced Market Interfaces, three Netherite Ingots, a Nether Star and a Laptop Motherboard. The recipe is available in the recipe book.
- Virtual extraction-only shop catalogue: learned, currently available priced items, exact available-owner-balance / current price (whole bundles for indivisible cent prices), no speculative or physical stock. AE2 Storage Bus uses an optional native fast path; standard NeoForge item capabilities work without AE2 and can be read by Jade.
- Owner is assigned on placement. New blocks start with buying disabled; only a real owner can switch purchases with an empty-handed right-click. The switch persists in the placed block, not in the dropped item. External networks must be physically protected, as the general item interface cannot identify requesting players. One storage bus per owner catalogue per ME network is recommended for accurate quantities: repeated mounts can double the displayed availability but cannot spend the shared wallet twice.
- Shared durable reservations preserve exact wallet balances, nested transaction rollback and no debit for simulation/ordinary abort; unresolved crash reservations are held for explicit administrator reconciliation. Only the exact last proven live cancelled reservation may be truncated; other records remain. At 250,000 retained non-tail cancellations, new generic reservations stop but AE2 and ordinary wallet operations continue. Per-tick write budgets protect the server. No independent storage mod's crash-save atomicity is assumed.
- Dropped ordinary, Advanced and ME interfaces show the previous owner's green name, matching the Server Miner appearance; re-placement assigns the new placer, not the former wallet. Cosmetic owner data is accepted narrowly by existing valid sale/research/template paths without relaxing other item-component validation.
- English and Russian guides and README updated. Originally introduced in the 26.3 development build; now ported into the final three-version 1.2.0 local release.

- Verification: 94 integrated Gradle programs, 231,195 wallet/price checks, 490 crash/recovery and journal-cap assertions, 58 native no-AE checks, 228 transactional and 161 real powered AE2/Jade assertions passed on the final JAR. Vanilla stone price 1 cent; 64-cent balance displayed 64 stone, buying 10 left 54 in both APIs.

### МЭ-интерфейс рынка (26.12.2026, разработка 26.3)
- Новый оригинальный блок с одинаковой текстурой 16×16 на шести гранях. Утверждённый крафт: четыре расширенных рыночных интерфейса, три незеритовых слитка, звезда Незера и материнская плата ноутбука. Рецепт добавлен в ванильную книгу.
- Виртуальный каталог только на извлечение: изученные доступные товары, точное количество из свободного баланса владельца и текущей цены; для неделимых цен целые пакеты без округления. Необязательная нативная интеграция AE2 Storage Bus, стандартный интерфейс NeoForge работает и без AE2, читается Jade.
- Владелец назначается при установке. Покупки по умолчанию выключены; только настоящий владелец включает и выключает их правым кликом пустыми руками. Состояние сохраняется в размещённом блоке, не переносится через выпавший предмет. Защищай доступ к сети: стандартная автоматизация не сообщает личность запрашивающего игрока. Для правильных цифр используй одну шину на каталог кошелька в одной МЭ-сети; повторные подключения могут суммировать отображаемое количество, но не позволяют тратить деньги дважды.
- Общие долговечные резервы, точные списания, вложенные откаты, отсутствие оплаты при симуляции и обычной отмене. Спорные резервы после аварии остаются до решения администратора. Удаляется только точная последняя доказанно отменённая запись живого резерва; другие записи сохраняются. После 250 000 архивных перемежающихся отмен защищённо останавливаются только новые стандартные резервы, AE2 и остальные операции кошелька продолжаются. Ограничены записи в тик. Независимое аварийное сохранение чужого мода не гарантируется.
- На выпавшем обычном, расширенном и МЭ-интерфейсе зелёным показывается предыдущий владелец, как у серверного майнера; повторная установка назначает нового владельца, не прежний кошелёк. Косметическая метка допускается существующими корректными путями продажи, изучения и шаблонов без ослабления остальных проверок компонентов.
- Обновлены GuideME и README на двух языках. Изначально добавлено в разработку 26.3; теперь перенесено во все три финальные локальные сборки 1.2.0.


- Проверка: 94 регрессионные программы Gradle, 231 195 проверок кошелька и цены, 490 проверок восстановления и лимита журнала, 58 нативных проверок без AE2, 228 транзакционных и 161 проверка настоящих AE2/Jade на итоговом JAR прошли. Камень стоит 1 цент; баланс 64 цента показывает 64 камня, после покупки 10 остаётся 54 в обоих API.

### Deferred piston activation (2026-12-26)
- Newly accepted Realty orders defer movement of only pistons and sticky pistons actually installed by that order. Water sources, aquatic plants and surrounding planned blocks can finish without a powered elevator moving magma or soul sand into pending water cells.
- On completion or cancellation, native redstone behaviour resumes through bounded rechecks in loaded chunks; unrelated and previously existing pistons behave normally. Existing accepted orders are not migrated and displaced blocks are not automatically destroyed or repaired.
- A durable order-specific journal protects ownership across restart. Missing, damaged or ambiguous placement evidence pauses the funded new order safely instead of guessing. Construction prices, wallet settlement and cancellation refund rules are unchanged. English and Russian Realty guides updated.
- Verification: all three builds passed 230 integrated regression programs (70 Forge, 70 NeoForge 1.21.1, 90 NeoForge 26.3), including 76 piston checks per version. Three isolated native server fixtures verified completion, cancellation, external pistons and durable recovery; a separate two-process 26.3 restart also passed, with exact one-time settlement.

### Отложенная активация поршней (26.12.2026)
- В новых заказах Realty временно блокируется движение только тех обычных и липких поршней, которые реально поставил сам заказ. Источники воды, водоросли и соседние блоки успевают установиться: работающий лифт больше не сдвигает магму или песок душ в незаполненные ячейки воды.
- При завершении или отмене заказа обычная ванильная работа редстоуна восстанавливается с ограниченной повторной проверкой в загруженных чанках. Чужие и уже существующие поршни не затрагиваются. Ранее принятые заказы не мигрируют; сдвинутые блоки автоматически не ломаются и не чинятся.
- Привязанный к заказу журнал сохраняет доказательство владения после перезапуска. При отсутствии, повреждении или неоднозначности записи новый оплаченный заказ безопасно приостанавливается. Цены, расчёт списаний и возврат при отмене не меняются. Обновлены гайды Realty на двух языках.
- Проверка: 230 регрессионных программ во всех трёх сборках (70 Forge, 70 NeoForge 1.21.1, 90 NeoForge 26.3), включая 76 проверок поршней на версию. Три изолированных нативных сервера подтвердили завершение, отмену, работу сторонних поршней и восстановление журнала; проверка настоящего двухпроцессного перезапуска 26.3 также прошла с точным однократным списанием.


### Mining battery and ASIC update (2026-12-26)
- Default fixed batteries: Basic 35,000 FE, Server 150,000 FE, ASIC 20,000 FE. Battery size no longer depends on the number of upgrades or Netherite. Existing standard configurations migrate once with rollback copies; subsequent explicit admin settings remain configurable.
- Netherite Mining now adds 32 speed-card slots for the original owner on all three mining machine types (Basic 64→96, ASIC 64→96, Server 96→128). All machines share the existing server power tiers: cards 65–80 add 5 percentage points each (orange); cards 81+ add 10 each (red). The base hash-rate increment and normal payout formula are unchanged. Existing cards and charge up to the configured capacity are preserved.
- ASIC at 96 speed cards: 280.32 MH/s, 936 FE/t without efficiency cards; Basic with six CMP 170HX and 96 cards: 21,154 FE/t. Updated EN and RU guides and README.

### Батареи и ASIC (26.12.2026)
- Стандартные фиксированные буферы: базовая ферма 35 000 FE, серверный майнер 150 000 FE, ASIC 20 000 FE. Размер больше не зависит от числа карт или достижения. Старые стандартные конфиги мигрируют один раз с резервной копией; явные настройки администратора остаются настраиваемыми.
- Незерит Mining теперь даёт +32 слота карт скорости первого владельца всем трём типам (базовая ферма 64→96, ASIC 64→96, серверный майнер 96→128). У всех действует одна шкала расхода: карты 65–80 добавляют по 5 процентных пунктов (оранжевый), карты 81+ — по 10 (красный). Базовый прирост хешрейта и формулы выплат не менялись. Установленные карты и заряд в пределах настроенной ёмкости сохраняются.
- ASIC с 96 картами: 280,32 MH/s, 936 FE/t без карт эффективности; базовая ферма с шестью CMP 170HX и 96 картами: 21 154 FE/t. Обновлены GuideME и README на двух языках.

- Mining update: **227 integrated regression programs** (69 Forge, 69 NeoForge 1.21.1, 89 NeoForge 26.3) passed, plus 18/18 targeted programs and a native 26.3 server fixture confirming actual migrated batteries, speed-card limits, FE/t, valid charge, packet sync, NBT, owner/payee separation and extraction. / 227 интеграционных программ, 18/18 целевых прогонов и нативная проверка 26.3 прошли. This update supersedes the earlier audit exports while preserving the original audit report.

### Final reliability audit (2026-12-26)
- Achievements now accept delayed server snapshots and label each Netherite reward separately in orange. Shop's 50%/80% tiers count only currently available priced items, excluding disabled mining equipment from both the total and studied counts. Earned tiers remain permanent.
- Live Crypto remains enabled by default. Offline display prices cannot execute trades while the feed is frozen. Pending spot and futures orders are rechecked on confirmed recovery even when the price is unchanged; out-of-order quotes cannot overwrite newer accepted prices. Market status messages distinguish offline/frozen from manually disabled.
- Mining rigs preserve saved energy up to the eligible original owner's actual Netherite capacity instead of truncating it to the base limit on load.
- Gambling records paid round state, exact wallet operations and results durably before publishing them. On process-crash recovery, paid Slots, Lottery and Plinko states are restored and confirmed settlements reconciled once. Truly unresolved paid Crash/Mines stakes are returned once without win or achievement credit; normal close/logout/shutdown retains the existing rules. Corrupt or inconsistent checkpoints pause new bets rather than guessing. Rates, RNG, stakes, odds, and normal payout formulae are unchanged.
- Malformed Cases/Lottery aggregate counters no longer prevent settlement or snapshots. The global Plinko cooldown starts after the last chip of a series, leaving individual chip cadence and the maximum simultaneous count unchanged.
- Realty accepts valid sparse Sponge palettes and protects unknown blocks on all three platforms, including missing server-side registry entries. Protected cells are never installed, charged or cleared in Full; existing DataVersion ceilings and accepted order terms stay intact. Import cache accounting includes protected cells and saturated upload queues resolve the session instead of hanging.
- Realty respects research in Full even for already-present blocks, protects technical blocks in Replace, and treats transient natural flow through cave air like normal air without bypassing source protection. Unsupported wall torches and similar attachments are skipped without a charge or drops; planned backing is installed first automatically. Updated the English and Russian guides.

### Итоговый аудит надёжности (26.12.2026)
- Окно достижений принимает запоздалый ответ сервера; награда за Незерит отделена оранжевой строкой «Награда: …». Тиры Shop на 50%/80% учитывают только актуальные доступные товары с ценами: отключённое оборудование Mining исключается из обоих счётчиков. Уже полученные тиры сохраняются.
- Live Crypto остаётся включённым по умолчанию. При обрыве связи справочные цены не используются для исполнения ордеров. После подтверждённого восстановления рынка ожидающие спотовые и фьючерсные ордера перепроверяются даже при неизменной цене; запоздавшие котировки не затирают более свежие. Сообщения различают заморозку и ручное отключение.
- Майнинг-стойки сохраняют энергию до действительной ёмкости с незеритовым бонусом первого владельца вместо обрезания до базового лимита при загрузке.
- Gambling сохраняет состояние оплаченного раунда, точную операцию кошелька и результат в устойчивом журнале до публикации. После аварии восстанавливаются оплаченные Slots, Lottery и Plinko; подтверждённые выплаты сверяются один раз. Для действительно незавершённых оплаченных Crash/Mines возвращается ставка без выигрыша и прогресса достижений. Обычное закрытие, выход и остановка сервера сохраняют прежние правила. При повреждении или противоречии журнала новые ставки блокируются. Шансы, RTP, RNG, ставки и обычные формулы выплат не изменены.
- Повреждённые агрегаты статистики Cases/Lottery не мешают расчёту и открытию интерфейса. Общая задержка Plinko начинается с последней рассчитанной фишки серии; скорость бросков и число фишек в полёте прежние.
- Realty корректно импортирует разреженные палитры Sponge. Неизвестные блоки, включая отсутствующие в реестре сервера, сохраняются как защищённые ячейки во всех трёх версиях: не строятся, не оплачиваются и не сносятся в Full. Прежние ограничения DataVersion и условия принятых заказов сохранены. Кэш учитывает защищённые ячейки, перегрузка очереди импорта корректно завершает сессию.
- В Full проверяется исследование даже уже стоящих блоков, Replace не демонтирует технические блоки, естественный поток через пещерный воздух не останавливает строительство. Настенные факелы и аналогичные крепления без опоры пропускаются без оплаты и выпадения предметов; запланированная опора ставится раньше автоматически. Гайды EN/RU обновлены.

- Final audit: **215** successful integrated regression programs (65 Forge, 65 NeoForge 1.21.1, 85 NeoForge 26.3), 1,977 crash-journal checks and 588 protected-import checks across the three platforms. Native isolated construction and exact wallet settlement confirmed on each platform; native 26.3 Gambling lifecycle passed 15/15, mining reproduced and preserved the original-owner energy capacity. Eight real Litematics imported in 26.3; public Binance Spot/Futures and CoinGecko smoke tests passed. Final ZIP archives and SHA-256 verified. / Итоговый аудит: 215 регрессионных программ, 1 977 проверок журнала и 588 проверок защищённого импорта; все три JAR проверены. Пользовательские миры при аудите не менялись.

### Fire in building schematics (2026-12-26)
- Ordinary fire and soul fire are retained on import and cost exactly 0.01 USDT per flame in material charges, independently of the shop price of flint and steel. Placement labour is separate. Study flint and steel first; neither the tool nor its durability is consumed. Both flame rows use the flint-and-steel icon in the material list and order history.
- Flames are placed after supports, liquids and aquatic plants; ordinary fire can use a sturdy floor or flame-supporting neighbours, and soul fire its valid native substrate. Late planned supports are safely placed first, subject to research and permissions. Invalid supports pause with a specific notice. Existing matching flames are not purchased twice; newly satisfied exact unpaid steps return unused labour/material charges. Vanilla spread/extinguishing rules remain unchanged. Realty ignition does not activate a Nether portal as an unintended side effect; ordinary player ignition still does. Existing accepted orders retain their frozen terms and block lists.

### Огонь в схематиках (26.12.2026)
- Обычный огонь и огонь душ сохраняются при импорте и стоят ровно 0,01 USDT за блок материала независимо от цены огнива в магазине. Работа оплачивается отдельно. Нужно предварительно изучить огниво; сам инструмент и его прочность не расходуются. В списке материалов и истории заказа у обоих видов огня отображается иконка огнива.
- Огонь ставится после опор, жидкостей и водной растительности. Обычный огонь может использовать прочную опору снизу или горючий соседний блок, а огонь душ — подходящее ванильное основание. Запланированные опоры при необходимости безопасно строятся раньше огня с учётом изучения и разрешений. При отсутствии опоры заказ приостанавливается с пояснением. Уже существующий огонь подходящего вида повторно не оплачивается; за точные неоплаченные шаги, выполненные естественным путём, возвращаются неиспользованные материалы и стоимость работы. Ванильное распространение и затухание огня не изменены. Установка в Realty не активирует портал в Незер автоматически; обычное зажигание игроком работает как прежде. Ранее принятые заказы сохраняют исходный список блоков и условия.

### Aquatic construction hotfix (2026-12-26)
- Kelp, Kelp Plant, Seagrass and Tall Seagrass that already contain a true water source now satisfy a planned ordinary water-source cell. Existing plants are preserved, not destroyed or purchased. A plant growing after order acceptance skips only the exact unpaid water step, with the original labor returned at settlement. Dry blocks, other waterlogged blocks, lava, existing removal permissions and paid or uncertain receipts remain strict.
- Both small and large quotes (normal, replacement and full modes) now exclude these already fulfilled cells; previews and missing-block counts match the server. Existing paused orders resume without altering their paid prefix.

### Исправление строительства в воде (26.12.2026)
- Kelp, Kelp Plant, Seagrass и Tall Seagrass с настоящим источником воды теперь засчитываются как уже выполненная ячейка обычного источника воды. Растения сохраняются и не оплачиваются повторно. Если водоросль выросла после покупки заказа, пропускается только подходящий неоплаченный шаг, а стоимость работы возвращается при расчёте. Защита остальных блоков, waterlogged, лавы, правил удаления и оплаченных/неопределённых операций не изменена.
- Обычная и крупная сметы (обычный режим, замена и полное строительство) исключают уже выполненные ячейки; предпросмотр и счётчик недостающих блоков согласованы с сервером. Зависший заказ возобновляется с сохранением оплаченного префикса.

- The Achievements overview and detail close controls now use the same visible 85 ms navigation press as Shop and Gambling. Duplicate clicks are blocked, and stale navigation is cancelled on screen replacement or resize.
- Крестик Achievements в обзоре и категории теперь прожимается как в Shop и Gambling: 85 мс, без повторных кликов; устаревший переход отменяется.

- Realty now orders legal dependencies between planned attachments (including sign-on-sign chains) before placement. Existing accepted orders can durably reorder only their unpaid suffix without rewriting the immutable plan, charging previously placed blocks, bypassing research, or losing reserved funds. Cyclic/invalid supports pause safely. Back up active orders before downgrading.
- Realty устанавливает законные зависимости опор прикрепляемых блоков (включая цепочки табличек) в правильном порядке. Уже принятый заказ может безопасно переупорядочить только неоплаченный остаток, без переписывания исходного плана, повторной оплаты, обхода изучения или потери резерва. Циклические/неверные опоры сохраняют паузу. Перед откатом версии сделайте резервную копию активного заказа.


- Updated the bundled GuideME and built-in guide in both English and Russian: all 30 tier requirements, six personal rewards, commands, corrected Shop/Mining/Exchange/Gambling and Realty behavior, and working navigation links.
- Обновлены GuideME и встроенный гайд на английском и русском: все 30 условий тиров, шесть персональных наград, команды, актуальные правила приложений и рабочие ссылки навигации.

- Slots now animates the actual confirmed scatter tokens into the matching Bonus/Super Bonus indicator when a bonus is triggered or extended, then illuminates the frame smoothly. Purchase without a real scatter does not synthesize a flight; odds, stakes, payouts and timing are unchanged.
- Gambling controls no longer restart their visual press when navigation rebuilds buttons; action dispatch is unchanged. Dried Ghast is explicitly unpriced in 26.3 even if a crafting recipe or override exists.
- Slots: реальные звёзды и сердца бонуса перелетают в соответствующую рамку, которая плавно подсвечивается после активации или честного продления бонуса. Покупка без звёзд не создаёт поддельную анимацию; шансы, ставки и выплаты не менялись.
- Gambling: при смене вкладки кнопки не повторяют визуальный эффект нажатия. Dried Ghast в 26.3 исключён из ценообразования, в том числе через рецепт.

- Achievement category cards now use the highest earned tier's hue, while detailed earned cards retain their own material hue across all global themes. Unlocked tier clicks smoothly accelerate rising particles and settle back to normal after two seconds, with uninterrupted trajectories.
- Карточки категорий окрашены по высшему полученному тиру, подробные карточки — по собственному тиру независимо от глобальной темы. Нажатие на полученный тир плавно ускоряет частицы на две секунды без скачков траекторий.

- Refine Netherite particles: distribute rising motes without paired overlaps; emit slow, subtle particles outward from the real rounded category badge contour, not the card frame. Warm the personal Netherite theme slightly toward plum while preserving its dark base and readable colors.
- Незерит: частицы распределены без парных наложений; лёгкие частицы плавно выходят из рамки самой иконки, не из рамки карточки. Персональная тема стала чуть теплее, ближе к тёмному сливовому, сохранив контраст и тёмную основу.

- All 31 advancement definitions announce genuine first-time completion in vanilla chat when the gamerule allows it, in addition to the native toast. False legacy native entries are reconciled even before a laptop craft; the root still requires a genuine craft, after which all earned tiers synchronize immediately.
- Все 31 достижение сообщают о первом выполнении в обычном чате Minecraft при включённом правиле, сохраняя всплывающие уведомления. Ошибочные старые записи исправляются; первое достижение по-прежнему требует настоящий крафт, после которого ранее заработанные тиры синхронизируются сразу.

- Achievement Diamond cards now use twice the rising particle density; Netherite uses three times the rising density plus a separate understated trail along the entire rounded frame.
- Choose Apps adds eased, glyph-aligned icon illumination, preserving existing card layouts and navigation.
- Diamond: вдвое больше восходящих частиц; Netherite: втрое больше и отдельный мягкий поток вдоль всей скруглённой рамки.
- Choose Apps: плавное свечение символов иконок с сохранением раскладки и навигации.

- Mining Payout rounds only the outer corners of the visible first and last rows, with a tighter radius; internal rows retain straight corners, spacing and hover colors.
- Mining Payout: скругляются только внешние углы первой и последней видимых строк; внутренние строки ровные, отступы и цвета наведения сохранены.

- Realty achievement spending now sums net costs of every completed or partially completed construction with placed blocks; cancelled and fully refunded orders do not count. Legacy visible partial orders are recovered once. Construction pauses identify the blocking mob or player, its coordinates and the target block.
- Mining and Exchange achievement accounting uses confirmed payout-time prices and trading basis; ownership of all circulating supply must be genuine. Gambling restores only proven historical settlements without double-counting or changing odds. All six categories have updated boundary and persistence regression checks.
- Realty суммирует фактические расходы по всем завершённым и частично завершённым стройкам с поставленными блоками; отменённые и полностью возвращённые заказы не учитываются. Старые видимые частичные заказы восстанавливаются один раз. При остановке строительства отображаются моб или игрок, его координаты и позиция блока.
- Mining и Exchange учитывают подтверждённый курс выплаты и основу торговой прибыли, владение всей эмиссией проверяется точно. Gambling восстанавливает только подтверждённые результаты без повторного подсчёта и изменения шансов. Все шесть категорий проверены на границы тиров и сохранение прогресса.

- 30 permanent personal achievements in six categories, copper, iron, gold, diamond and netherite. The laptop has a centered All overview, detailed progress and tier effects; the vanilla tree starts with crafting the laptop.
- Netherite rewards: black-purple theme, discounted Realty labor, lower Shop research fees, +32 owner-bound mining speed cards, fee-free transfers and 150x futures, themed Gambling win effects without changed odds.
- World-owned achievement data, receipt-time mining valuations, bounded progress packets and an administrator-only `/crypto_economy achievement <category> <tier> <player>` command. Disabled achievements keep progress; personal rewards and inaccessible categories are hidden until enabled again.
- 30 постоянных достижений в шести категориях, медный, железный, золотой, алмазный и незеритовый тиры. В ноутбуке есть All, подробный прогресс и эффекты; ванильная ветка начинается с крафта ноутбука.
- Бонусы незерита: чёрно-фиолетовая тема, льготная работа Realty, удешевлённое изучение Shop, +32 карты скорости у первого владельца, переводы без комиссии и плечо ×150, тематические эффекты Gambling без изменения RTP.
- Серверное сохранение прогресса, курс на момент выплаты, административная команда и отключение наград без потери прогресса.

- Achievement UI polish: cursor-anchored tooltips, Choose Apps-style recessed frame and raised cards, larger centered icons with captions below, tier glows and bounded glints, red Shop-style locks on unearned tiers, and a five-milestone overview. Sequential tiers prevent skipped rewards; legacy inconsistent tiers are repaired.
- Exchange retains the symmetric 4×2 leverage preset grid and adds the personal 150× button alongside the slider. Realty recognizes bubble columns as existing water sources without bypassing source removal consent.
- Интерфейс достижений: тултипы рядом с курсором, общая рамка и объёмные карточки в стиле Choose Apps, увеличенные центрированные иконки с подписью снизу, мягкое свечение и локальные блики, красный замок Shop у неполученных тиров и пять цветных отметок в All. Тиры открываются последовательно; ошибочные старые разблокировки исправляются.
- В Exchange сохранена симметричная сетка плеча 4×2, персональные 150× рядом с ползунком. В Realty пузырьковые столбы считаются источниками воды без обхода согласия на удаление источника.

- Build standing source water after the dry structure and before kelp/seagrass. Explicit aquatic vegetation retains naturally formed sources, avoiding scattered isolated streams during long builds; accepted historical job ordering is unchanged.
- Обычные источники воды строятся после сухой постройки и перед ламинарией/морской травой. Водная растительность сохраняет естественные источники, чтобы не создавать разрозненные потоки во время длинной стройки; уже принятый порядок старых заданий не меняется.

- Achievement navigation now opens each category in a separate wider five-tier window with a lower detail panel and no top tabs. Fixed-size category badges, a wallet icon for General, and smoothly eased rising card glints replace the old icon orbit.
- Достижения: отдельное широкое окно каждой категории с пятью вертикальными карточками, нижней панелью прогресса и без верхних вкладок. Фиксированный размер значков, кошелёк General и плавные восходящие частицы вместо орбиты вокруг иконки.

- Achievement polish: linear sampling for the six category textures, standard close-button size, centered matching completion/lock indicators, wider inspector with an integrated smooth pointer, and balanced localized captions. Vanilla advancements use the matching category and tier icons; historical root recovery requires a genuine laptop craft statistic.
- Полировка достижений: сглаженные иконки шести категорий, стандартный размер крестика, одинаковая позиция галочки и замка, широкая нижняя панель с цельным плавным указателем, симметричные локализованные подписи. Ванильные достижения используют те же иконки и цвета тиров; старый корень восстанавливается только по реальной статистике крафта ноутбука.

- Shop now hides all 14 mining equipment entries from every listing and search while server mining is disabled, including when a shop is already open. Re-enabling restores their original offer IDs, prices and research.
- При отключении майнинга магазин скрывает все 14 предметов майнинга во всех категориях и поиске, в том числе в уже открытом магазине. При включении сохраняются исходные ID предложений, цены и изучение.

- Tier captions keep their own material colour, including locked cards and the lower inspector. Exact amounts use locale-aware decimal and thousands separators. Achievement glow now follows the glyph itself instead of the rounded badge frame.
- Цвет названия тира соответствует его материалу, в том числе у закрытых карточек и в нижней панели. В суммах и дробях используются локализованные точки и запятые. Мягкое свечение следует за самим знаком, а не за рамкой значка.

- Administrative achievement command accepts self-targeting and all-category grants at the selected tier (bare all defaults to Netherite). Existing higher tiers and permissions remain intact.
- Административная команда достижений позволяет выдать выбранный тир себе или другому игроку, в том числе сразу во всех шести категориях (all по умолчанию — незерит). Более высокие тиры сохраняются, проверка прав не меняется.

- Realty construction pauses now identify the actual living entity blocking the cell, its coordinates, the intended block coordinates and other occupants if present; owner-only messages stay rate-limited.
- Пауза строительства Realty теперь указывает конкретного моба или игрока, его координаты и позицию будущего блока, а также число других мешающих существ. Сообщения владельцу не спамят.

### Earlier 1.2.0 changes / Предыдущие изменения 1.2.0

### English

- Animated available-balance badge in Realty catalogue, materials and orders, using the existing Gambling badge and shared wallet polling; hover and Ctrl+C copies the exact amount.

- Accept raw and gzip-compressed Litematic NBT, preserving the existing import and memory limits.
- Build supported redstone and attachments after structural blocks; safely skip unsupported attachments without consuming materials or billing, and preserve exact settlement and checkpoint recovery.
- Show unpriced materials in Unstudied. Add a reversible bulk Hide action beside Bookmark in JEI, with consistent grid alignment and preservation of manual hiding choices.
- Restore missing previously reviewed material prices, price lava contents at 0.32 USDT and milk at empty bucket plus 0.01 USDT, and calculate cake from its real consumed ingredients and returned buckets. Group kelp stems with kelp. Intentionally unpriced items remain unavailable for purchase.

### Русский

- Анимированный доступный баланс в каталоге, материалах и заказах Realty, с общей логикой виджета Gambling и запросов кошелька; Ctrl+C при наведении копирует точную сумму.

- Поддержка несжатого и gzip-сжатого NBT в Litematic с прежними лимитами импорта и памяти.
- Редстоун и закрепляемые элементы размещаются после опорных блоков; неподдержанные элементы безопасно пропускаются без расхода материалов и оплаты. Сохранены точные возвраты и восстановление заказов.
- В Unstudied показаны материалы без цены. Добавлено обратимое массовое скрытие рядом с Bookmark in JEI, с единой сеткой и сохранением ручных скрытий.
- Восстановлены ранее согласованные цены. Лава — 0,32 USDT за содержимое, молоко — пустое ведро плюс 0,01 USDT, стоимость торта рассчитана с учётом возврата вёдер. Стебель ламинарии объединён с ламинарией. Намеренно исключённые материалы остаются без цены.

### Construction hotfix / Исправления строительства

- Source-only fluid placement for new imports: flowing water and lava are not placed, priced or converted to demolition cells. Existing frozen orders retain their original terms. Ordinary flowing liquids at the site do not block an authorized placement.
- Preserve the confirmed vanilla rail shape when placing rails, without disabling their later native signal/physics behavior. Preserve uncertain placement receipts instead of issuing an unverified refund.
- Owner-only construction notices identify obstacles in yellow and actual coordinates in white, distinguish protected blocks, missing supports, waiting and cancellation causes, and avoid repeated messages.
- Только источники воды и лавы при новом импорте: клетки течения исключены из материалов, оплаты, размещения и сноса. Старые подтверждённые заказы сохраняют условия. Текучие жидкости не препятствуют разрешённому размещению.
- Рельсы сохраняют подтверждённую форму при установке и последующую обычную физику. Неопределённые размещения не приводят к непроверенному возврату.
- В сообщениях владельцу название препятствия жёлтое, координаты белые; отдельные причины ожидания, отсутствия опоры, защиты и отмены, без спама.

## 1.1.0

### 26.3 port / Порт 26.3

- Fixed the mod icon in launchers and the NeoForge 26.3 mod list.
- Исправлено отображение иконки мода в лаунчерах и списке модов NeoForge 26.3.

- Restored background blur across Realty menus; the in-world placement preview stays sharp. Improved item rendering quality, miner menu dimming and upgrade-window layering.
- Equalized copper prices across oxidation stages while retaining separate waxed prices; powder snow costs 0.04 USDT per construction block and a filled bucket costs the empty bucket plus 0.04 USDT.
- Standardized all vanilla wood logs, stripped logs, wood, stems and hyphae at 0.16 USDT; their planks now cost 0.04 USDT. Recalculated dependent recipes across the shop. Bamboo and unrelated resource prices remain unchanged; existing unpriced items stay unpriced.
- Fixed duplicate torch material rows and construction interruptions caused by flowing water. Source fluids remain protected under normal placement rules.

- Восстановлено размытие в меню недвижимости; предпросмотр в мире остаётся чётким. Улучшены качество отрисовки предметов, затемнение меню майнеров и слои окна улучшений.
- Цены меди выровнены по стадиям окисления, а вощёные варианты сохраняют отдельные цены. Рыхлый снег стоит 0,04 USDT за блок при строительстве, ведро — цена пустого ведра плюс 0,04 USDT.
- Все ванильные брёвна, обтёсанные брёвна, древесина, стебли и гифы стоят 0,16 USDT; доски из них — 0,04 USDT. Пересчитаны зависимые рецепты магазина. Цены бамбука и несвязанных ресурсов, а также предметы без цены остались без изменений.
- Устранены дубли факелов в списке материалов и остановки строительства из-за текущей воды. Источники жидкости остаются защищёнными обычными правилами размещения.

- Added a separate Minecraft 26.3 / NeoForge 26.3.0.119 build for Java 25, using native deferred rendering and SDL input.
- Rebalanced crafted prices against the loaded 26.3 recipe graph while preserving unrelated base-resource prices. Indivisible reversible nugget offers are excluded; custom price precedence remains unchanged.
- Imports Litematica, Sponge and structure schematics from supported Minecraft versions through 26.3. Unavailable block IDs appear as informational, unpriced materials and are excluded from direct placement and clearance.
- Preserves server-authoritative receipts and compatible namespaced save migration. Keep backups before updating an existing world.
- Includes responsive square shop tiles, 300 ms theme transitions, standardized header and close animations, and aligned game captions.

- Отдельная сборка Minecraft 26.3 / NeoForge 26.3.0.119 для Java 25 с нативной отложенной отрисовкой и SDL-вводом.
- Цены крафтов пересчитаны по рецептам 26.3 с сохранением цен несвязанных базовых ресурсов. Самородки без безопасной целой цены исключены; приоритет пользовательских цен сохранён.
- Импорт Litematica, Sponge и структур из поддерживаемых версий Minecraft до 26.3. Неизвестные блоки отображаются без цены и исключаются из непосредственного размещения и очистки.
- Сохранены серверные подтверждения операций и безопасная миграция собственных файлов сохранений. Перед обновлением мира сделайте резервную копию.
- Адаптивные квадратные ячейки магазина, смена темы за 300 мс, единообразные анимации закрытия и заголовки игр.

### English

- Administrative commands now require cheats in singleplayer or permission level 2+ on a server, including shop research, price management, wallet changes and administrative reports.
- Three starter houses by Reysun are included in Realty: Average house, Barn house and Hitech house. Existing schematic files are kept intact.
- The catalogue shows a schematic's author when the file contains valid author metadata.
- Eligible unpriced building materials are now taken from your inventory as construction needs them, with exact material counts (including double slabs). Previews do not consume items.
- Construction speed is selected from animated, theme-colored cards with estimated time and cost. Changing speed on a paused build shows the remaining work and applicable payment or refund.
- Improved construction feedback, material accounting, safe block replacement and cached schematic previews. Increased configurable limits for large schematics.
- Refined laptop spacing, centered close icons, button press animations, and a separate balance-position editor that does not open the inventory or JEI.
- Improved standard shop quick transfers and inventory-sale validation; fixed several pricing and catalogue issues.
- Optimized mining farms and their sound handling to reduce server tick work and client freezes when many farms are running.
- Completed Plinko summaries can be dismissed by clicking another available control. Smoothed portfolio rendering and removed animation-duration labels.
- Organized configuration files and added editable shop price overrides.

### Русский

- Административные команды теперь требуют читы в одиночном мире или права оператора уровня 2 и выше на сервере, включая изучение предметов, изменение цен и баланса, служебные отчёты.
- В недвижимости появились три стартовых дома от Reysun: Average house, Barn house и Hitech house. Существующие схемы пользователя сохраняются.
- В каталоге отображается автор схемы, если в файле указано корректное имя.
- Доступные материалы без цены автоматически берутся из инвентаря по мере строительства с точным учётом количества, включая двойные плиты. Предпросмотр не расходует предметы.
- Скорость строительства выбирается на анимированных карточках цвета темы с подсказками о времени и цене. Для приостановленной стройки учитываются оставшиеся работы и доплата или возврат.
- Улучшены сообщения об ошибках стройки, учёт материалов, безопасная замена блоков и кэширование схем. Повышены настраиваемые лимиты больших построек.
- Выровнены отступы ноутбука и крестики закрытия, добавлена анимация нажатия кнопок и отдельный редактор положения баланса без инвентаря и JEI.
- Улучшены стандартный быстрый перенос предметов и проверка продаж из инвентаря, исправлены некоторые цены и отображение каталога.
- Оптимизированы майнинг-фермы и их звуковое сопровождение, уменьшена нагрузка на сервер и клиент при большом числе ферм.
- Итоги Plinko закрываются при нажатии другой доступной кнопки. Сглажена диаграмма портфеля, убраны подписи длительности анимаций.
- Конфигурации объединены в папку, добавлен файл для редактирования цен магазина.

## 1.0.0

### English

- Refined laptop spacing and navigation, added a standalone balance-position editor, improved shop quick transfers and construction estimates, and made completed Plinko summaries dismissible with a click on another visible control. Construction speed cards use themed terracotta and show estimated time and cost.
- Standalone Minecraft 1.21.1 / NeoForge 21.1.148+ / Java 21 mod with a laptop launcher for Crypto Exchange, Gambling, Mining Payouts, Shop and Realty.
- Simple and advanced exchange views share the same virtual wallet; coin information, trading controls, history and portfolio statistics; settings persist. Click the selected coin in the simple chart header to open its existing information window.
- Mining rigs, ASIC and server miners; component automation with slot restrictions and safe extraction, research progression, global mining switch and payout multiplier.
- Item research, recipe-derived pricing, inventory purchasing and sale eligibility checks; regular and advanced market interfaces.
- Eight mini-games, shared history and appearance themes; centred double-width unlimited-round preset in Slots autoplay.
- Schematic preview and server-authoritative construction including multiplayer import, block/material pricing, reserves and missing-material handling, pause/resume, safe replacement, source-only liquid material accounting and recovery holds.
- World data migration, optional GuideME integration and a built-in fallback, Russian and English documentation.

### Русский

- Выровнены отступы и навигация ноутбука, добавлен отдельный редактор положения баланса, улучшены быстрые переносы в магазине и расчёт строительства. Карточки скорости используют терракоту под тему и показывают время и стоимость. Итог Plinko закрывается при нажатии другой видимой кнопки.
- Самостоятельный мод для Minecraft 1.21.1 / NeoForge 21.1.148+ / Java 21 с ноутбуком и пятью приложениями: биржа, игры, выплаты майнинга, магазин и недвижимость.
- Упрощённая и продвинутая биржа используют общий виртуальный кошелёк; информация о монетах, торговые операции, история и статистика портфеля; сохранение настроек. Нажатие на выбранную монету в заголовке графика открывает окно информации.
- Майнинг-фермы, ASIC и серверные майнеры; автоматизация компонентов с ограничениями слотов и безопасным извлечением, изучение оборудования, выключатель майнинга и множитель выплаты сервера.
- Изучение предметов, цены на основе рецептов, покупки в инвентарь и проверка допустимости продажи; обычный и продвинутый рыночные интерфейсы.
- Восемь мини-игр, история и темы интерфейса; кнопка бесконечного автовращения в слотах по центру, шириной в две кнопки.
- Предпросмотр схем и серверное строительство, включая мультиплеер, смету, резерв и недостающие материалы, паузу/возобновление, безопасную замену, учёт только источников жидкостей в смете и защиту при неоднозначном восстановлении.
- Миграция данных мира, необязательный GuideME и встроенный гайд, русская и английская документация.

All balances and transactions are virtual in-game values. / Все балансы и операции являются виртуальными игровыми величинами.

See [LICENSE](LICENSE) for permissions.
