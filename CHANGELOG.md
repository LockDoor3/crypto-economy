# Changelog / История изменений

## Unreleased (26.3) / В разработке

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

## 1.2.0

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
