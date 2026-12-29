---
navigation:
  parent: "category-exchange.md"
  title: "Einfaches Wallet: Coins kaufen und verkaufen"
  icon: "minecraft:gold_ingot"
  position: 140
---

# Einfaches Wallet: Coins kaufen und verkaufen

<ItemImage id="minecraft:gold_ingot" scale="2" />

Das USDT-Guthaben wird unter 10 Quadrillionen USDT (10^25) vollständig mit Zifferngruppierung angezeigt; ab dieser Grenze kann es abgekürzt werden. Das betrifft nur das Anzeigeformat.

## Dein erster Spot-Handel

1. Öffne den Laptop und wähle **Wallet**. Drücke **Kaufen** und wähle einen zum Kauf verfügbaren Coin. Das Auswählen einer Coin-Zeile in der Wallet öffnet hingegen ihren Chart; es gibt keinen Auftrag auf.

2. Gib den auszugebenden Betrag in Spiel-USDT ein oder die Menge des gewünschten Coins. Das jeweils andere Feld wird zum aktuellen Kurs aktualisiert. Prüfe beide Zahlen und drücke **Kaufen**.

3. Zum Verkaufen kehre zu **Wallet → Verkaufen** zurück und wähle den Coin. Gib die Verkaufsmenge ein und prüfe die USDT-Summe, bevor du **Verkaufen** drückst. Nur der freie Bestand kann verkauft werden. Deine Geschäfte findest du unter **Verlauf → Spot**.


## Die Wallet lesen

**Gesamtportfolio** umfasst Spiel-USDT und bewertbare Bestände. Fehlt ein Kurs, wird der entsprechende Bestand aus der Zwischensumme ausgelassen, bis der Kurs wieder verfügbar ist; die Coins sind nicht verschwunden. Der Gesamtwert wird immer vollständig mit Zifferngruppierung und nie mit abgekürzter Einheit angezeigt. Die Änderung der letzten Stunde ist eine separate Zahl. Ein Strich dort bedeutet, dass kein geeigneter Vergleich vorliegt.

Angeheftete Coins bleiben in der Wallet und Kaufliste oben. Verkaufen zeigt nur Coins mit positivem freien Bestand, auch wenn ein ausgeblendeter Coin angeheftet ist. Öffne einen Coin, um seinen Chart (Tag, Woche, Monat oder Jahr) anzusehen oder ihn anzuheften. **Senden** öffnet eine Überweisung an einen anderen Spieler, keinen Verkauf.


Klicke im Kopfbereich des Charts im einfachen Modus auf das Coin-Symbol oder den Preistext, um denselben Coin-Informationsdialog wie mit der Info-Schaltfläche der erweiterten Ansicht zu öffnen. Dies startet keinen Handel und ändert die Anheftung nicht.

## Ansichten wechseln

Wähle **Einstellungen → Erweiterte Ansicht** für Limitaufträge und Futures. Beide Ansichten nutzen dieselbe Spiel-Wallet und denselben Verlauf. Spot-Käufe nutzen keinen Hebel.

Die Oberfläche merkt sich Navigation, Chartzeiträume und Auftragsoptionen. Eingegebene Beträge und nicht abgesendete Transaktionen werden nicht automatisch fortgesetzt.


## Belohnung des Handelserfolgs

Der erworbene Netherit-Handelserfolg entfernt die Gebühr für Spieler-zu-Spieler-Überweisungen des Besitzers und erhöht sein persönliches Futures-Limit von 125× auf 150×. Normale Überweisungen kosten 2% Gebühr (abgerundet auf die Genauigkeit des Assets); die Belohnung ändert weder Handelspreise noch Gebühren anderer Spieler. Siehe [Erfolge](achievements.md).

Live Crypto ist auf dem Server standardmäßig aktiviert. Ein kurzer Verbindungsausfall behält bereits bestätigte Preise höchstens für das konfigurierte Aktualitätsfenster bei (standardmäßig 10 Sekunden einschließlich der Grenze). Ruhige Spot-Paare lassen sich durch eine neue offizielle Abfrage mit identischer letzter Handels-ID und identischem Preis erneut bestätigen. Futures behalten den tatsächlichen letzten Handelspreis mittels geprüftem Anbieter-Snapshot und benötigen weiterhin einen unabhängig aktuellen Mark-Preis. Die ursprüngliche Transaktionszeit bleibt erhalten. Eine fehlgeschlagene, veraltete oder widersprüchliche Antwort kann keine Bestätigung erneuern. Pausierte Paare und abgelaufene Bestätigungen können Aufträge nicht autorisieren; zuletzt akzeptierte oder mitgelieferte Referenzpreise bleiben dann reine Anzeigewerte. Eine neue Welt ohne Netzwerk verwendet mitgelieferte Referenzpreise, bis Live-Daten wieder verfügbar sind. Nach zwei aktuellen Bestätigungen des Spot-Feeds werden ausstehende Live-Aufträge auch bei unverändertem Preis geprüft. Verspätete Antworten können keine neueren akzeptierten Preise überschreiben. Ein Administrator kann Live Crypto ausdrücklich für gewöhnliche Spot-Käufe/-Verkäufe zu festen Preisen deaktivieren; erweiterte Spot-Aufträge und Futures bleiben dann unverfügbar.

Der Mod fragt Spot-Metadaten nur für seine 20 unterstützten Coins ab, komprimiert Marktantworten und begrenzt die Netzwerkwartezeit. Bei einem Verbindungs-Timeout oder Verbindungsabbruch kann einmal zu einem anderen offiziellen Binance-Spot-Host gewechselt werden; Anbieterbeschränkungen, Anfragelimits, ungültige Antworten und abgebrochene Anfragen lösen diesen Wechsel nie aus. Erfolgreiche Wechsel behalten die offizielle Preisquelle für die aktuelle Sitzung bei.

Während einer vorübergehend eingefrorenen Verbindung bleibt der bereits geladene Kerzenverlauf in derselben geöffneten Wallet sichtbar. Gewählter Coin, Markt, Intervall und historische Scrollposition bleiben erhalten. Es werden keine neuen Kerzen erfunden; weitere Verlaufsdaten werden nach Wiederherstellung geladen. Die ausdrückliche Deaktivierung von Live Crypto behält das bestehende Festpreisverhalten bei.

## Weiterführende Informationen

- [Spot: Coins zu Markt- oder Limitpreisen handeln](exchange_spot.md)
- [Futures: eine Position eröffnen und schließen](exchange_futures.md)
- [Portfolio: freie Mittel, Reserven und Positionen](exchange_portfolio.md)
- [Verlauf: eine Transaktion finden](exchange_history.md)
- [Mining-Auszahlungen](payouts.md)

[Wallet-Leitfaden](category-exchange.md)
