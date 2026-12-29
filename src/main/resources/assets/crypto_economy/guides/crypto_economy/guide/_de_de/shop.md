---
navigation:
  parent: "category-shop.md"
  title: "Erforschen, kaufen & verkaufen"
  icon: "minecraft:emerald"
  position: 120
---

# Erforschen, kaufen & verkaufen

<ItemImage id="minecraft:emerald" scale="2" />

Ein Preis zeigt, was ein Gegenstand kostet. Die Forschungsmarkierung zeigt, ob du ihn kaufen kannst. Das sind zwei getrennte Prüfungen.

Ist Jade auf dem Client installiert, erscheinen beim Ansehen eines Blocks sein Shopwert und dein eigener Forschungsstatus (grüner Haken oder rotes Kreuz) direkt unter seinem Namen. Blöcke ohne Preis haben keine Preiszeile. In den Client-Einstellungen lassen sich die Blockpreise in Jade unabhängig von den Preisen außerhalb des Shops ein- und ausschalten.

Das USDT-Guthaben wird bis einschließlich einer Billion USDT (10^12) vollständig mit Zifferngruppierung angezeigt; erst oberhalb dieser Grenze wird es abgekürzt. Dies betrifft nur das Anzeigeformat.

## Von der Suche zum Kauf

1. Suche den Gegenstand nach Name oder Kategorie. Prüfe Stückpreis und Forschungsmarkierung.
2. Ist er gesperrt, öffne seine Forschungsbedingungen. Gewöhnliche Gegenstände können einen ganzen Stapel oder einen Gegenstand plus Gebühr verlangen. Spezialgeräte können eigene Gebühr und Voraussetzung haben.
3. Wähle nach der Freischaltung eine Menge und prüfe vor dem Bezahlen den Gesamtpreis.

Lege alles, was am Mauszeiger hängt, in einen Slot, bevor du Shop-Käufe, Forschung oder Verkäufe startest. Du kannst Gegenstände weiterhin wie gewohnt zwischen Slots verschieben.

Ein normaler Klick auf die Karte eines erforschten Gegenstands kauft **einen Gegenstand in dein Hauptinventar**, nicht an den Mauszeiger. Umschalt-Klick kauft bis zu einem Stapel, begrenzt durch Guthaben, Platz und vollständige Preiseinheiten. Halte Strg und klicke auf die Karte, um eine Menge zu wählen; nutze dies, wenn ein einzelner Gegenstand nicht in ganzen Cent bepreist werden kann.

## Warum dieser Preis?

Die Rezeptpreisberechnung vergleicht die Kosten der Zutaten pro erzeugtem Gegenstand, nicht nur pro Herstellung. Der günstigste gültige Weg gewinnt, sofern kein Festpreis oder eine Weltüberschreibung gilt.

Liegt ein abgeleiteter Stückpreis unter einem Cent, wird für dieses Ergebnis weder ein automatisches Angebot noch Forschung aufgeführt. Ein ausdrücklicher Festpreis oder eine Weltüberschreibung kann weiterhin ein Angebot festlegen. Der Shop merkt sich Kategorie, Sortierung und den Filter für nur erforschte Gegenstände.

## Verkaufen, ohne die Tastenkürzel zu verwechseln

Lege einen geeigneten erforschten Gegenstand für den manuellen Verkauf in den Verkaufsslot. Umschalt + Linksklick auf einen verkäuflichen Inventarstapel ist eine Verkaufsabkürzung, keine Möglichkeit, ihn ins Lager zu verschieben.

**Was kann ich verkaufen?** Der manuelle Verkaufsslot, Schnellverkauf und automatische Verkauf erfordern jeweils einen unbeschädigten Gegenstand. Eine GPU oder Mining-Kassette muss ebenfalls ihre volle interne Haltbarkeit besitzen. Beispielsweise wird ein geeignetes verzaubertes Schwert mit voller Haltbarkeit zum exakten Katalogpreis des Schwerts verkauft: Verzauberungen geben keinen Bonus. Der Gegenstand muss bereits einen Preis haben, und weitere Daten wie ein benutzerdefinierter Name oder gespeicherte Inhalte müssen weiterhin dem Katalogmuster entsprechen. Forschung verwendet ihre bestehenden Regeln.

## Wenn ein Verkauf wartet

Würde ein Verkauf das virtuelle USDT-Guthabenlimit überschreiten, bleiben seine Gegenstände reserviert, bis die vollständige Zahlung hineinpasst; der Shop nimmt sie kein zweites Mal. Ein unterbrochener Verkauf, der nicht überprüft werden kann, bleibt stattdessen zurückgehalten. Weitere Geschäfte im Shop dieses Spielers warten auf den ausstehenden Verkauf; andere Spieler und Apps sind nicht gesperrt.

## Forschung zurücksetzen

Ein Spieler mit aktivierten Cheats im Einzelspielermodus oder Operator-Berechtigungsstufe 2 oder höher auf einem Server kann die eigene Forschung ändern. `/crypto_economy shop unlearn minecraft:stone` vergisst Stein; `/crypto_economy shop unlearn *` löscht **deine** gesamte Shop-Forschung. Keiner der Befehle verkauft Gegenstände oder erstattet etwas. Andere Spieler behalten ihre Forschung.


## Shop-Erfolge und Sichtbarkeit

Der Filter Unerforscht zeigt auch Gegenstände ohne Preis. In JEI ist das gesammelte Ausblenden neben Vormerken umkehrbar und bewahrt manuell ausgeblendete Gegenstände. Das Deaktivieren von Mining entfernt GPUs, Kassetten, Rigs, Server-Miner und zugehörige Upgrades aus dem Shop; der Forschungsverlauf bleibt erhalten. Bei erworbenem Netherit-Shop erfordert gewöhnliche Forschung eines 64er-Stapels 16 Gegenstände und der Einzelgegenstandsaufpreis beträgt ein statt vier Gegenstandsäquivalente. Sonderforschung und Kauf-/Verkaufspreise bleiben unverändert. Siehe [Erfolge](achievements.md).

Der ausgetrocknete Ghast hat in Minecraft 26.3 absichtlich keinen Preis; sein Rezept fügt keinen Shop-Preis hinzu.

Gewöhnliche Feuerwerksraketen mit Flugdauer 1, 2 und 3 haben separate Preise basierend auf tatsächlichen Rezeptzutaten; ihre Forschung ist gemeinsam. Raketen mit Explosionseffekten oder abweichenden benutzerdefinierten Daten werden nicht gehandelt.

Öffne den Verlauf, um bestätigte Shop-Transaktionen zu sehen. Alle umfasst Käufe und Verkäufe; pro Richtung bleiben bis zu 100 Gruppen erhalten. Transaktionen mit derselben Gegenstands-ID und Richtung innerhalb der festen 60 Sekunden ab der ersten Transaktion werden mit exakten Mengen und Gesamtbeträgen zusammengefasst. Zahlungen erfolgen weiterhin sofort. Ältere oder fehlende Daten können den Verlauf unvollständig machen.

## Weiterführende Informationen

- [Marktinterfaces](market.md)

[Shop & Automatisierung](category-shop.md)
