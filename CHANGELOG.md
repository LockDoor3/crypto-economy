# Changelog / История изменений

## 1.2.0

### English

- Flowing water no longer blocks the initial placement estimate or adds an unnecessary replacement fee. Preserve a water source only when the prescribed waterlogged target retains it.

- Accept raw and gzip-compressed Litematic NBT, without extending the supported Minecraft data versions or import limits.
- Place supported redstone and attachments after structural blocks, and safely skip genuinely unsupported attachments from new orders without consuming materials or billing. Preserve the authoritative wallet and checkpoint recovery.
- Show unpriced items in Unstudied, add reversible bulk Hide beside Bookmark in JEI, and preserve manual hiding choices.
- Reuse the animated Gambling balance badge on Realty screens. Hover and Ctrl+C copies the exact available balance.
- Price milk at the empty bucket plus 0.01 USDT; price cake from consumed ingredients and returned buckets. Restore agreed missing prices and fluid-content costs when absent, preserving the existing recipe and explicit override rules. Group kelp stems with kelp.

### Русский

- Текущая вода больше не блокирует исходную смету и не добавляет лишнюю плату за снос; источник воды сохраняется только при установке соответствующего waterlogged блока.

- Поддержка несжатого и gzip-сжатого NBT в Litematic без расширения поддерживаемых версий Minecraft и лимитов импорта.
- Редстоун и закрепляемые элементы размещаются после опорных блоков; неподдержанные элементы нового заказа безопасно пропускаются без расхода материалов и оплаты. Сохранены точные расчёты и восстановление заказов.
- В Unstudied показаны материалы без цены. Добавлено обратимое массовое скрытие рядом с Bookmark in JEI с сохранением ручных скрытий.
- Виджет баланса Gambling переиспользован в Realty; Ctrl+C при наведении копирует точную доступную сумму.
- Молоко стоит пустое ведро плюс 0,01 USDT; торт рассчитан с учётом расходуемых ингредиентов и возврата вёдер. Восстановлены согласованные отсутствующие цены и стоимость жидкостей, сохранены рецепты и ручные переопределения. Стебель ламинарии объединён с ламинарией.

## 1.1.0

### English

- Rebalanced vanilla logs, wood, Nether stems and hyphae (including stripped forms) to 0.16 USDT; their planks to 0.04 and sticks to 0.02. Dependent recipes are recalculated using whole-cent trade prices; bamboo and unrelated base resources remain independently priced.
- Refined the laptop interface: smooth theme transitions, responsive square shop tiles, aligned Gambling titles, and rounded speed-card highlights. Simplified Exchange settings and standardized close buttons.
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

- Баланс древесины: брёвна, древесина, стебли и гифы (включая обтёсанные) — 0.16 USDT, доски — 0.04, палки — 0.02. Цены производных предметов пересчитаны с учётом торговли целыми центами. Бамбук и несвязанные базовые ресурсы сохранили свои цены.
- Улучшен интерфейс ноутбука: плавная смена тем, адаптивные квадратные ячейки магазина, ровные заголовки Gambling и скруглённая подсветка карточек скорости. Упрощены настройки биржи, кнопки закрытия приведены к единому стилю.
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
