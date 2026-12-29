---
navigation:
  parent: "category-shop.md"
  title: "Marktinterfaces"
  icon: "crypto_economy:market_interface"
  position: 130
item_ids:
  - "crypto_economy:market_interface"
  - "crypto_economy:advanced_market_interface"
  - "crypto_economy:me_market_interface"
---

# Marktinterfaces

Wenn Jade optional installiert ist, zeigt das Anvisieren eines Marktinterfaces, ME-Interfaces, Basis-Mining-Rigs, ASIC-Miners oder einer beliebigen Hälfte eines Server-Miners den tatsächlichen Blockbesitzer in Grün an. Dies ist nicht der Mining-Auszahlungsempfänger. Der Mod funktioniert auch ohne Jade.

<Row>
  <ItemImage id="crypto_economy:market_interface" scale="2" />

  <ItemImage id="crypto_economy:advanced_market_interface" scale="2" />

  <ItemImage id="crypto_economy:me_market_interface" scale="2" />
</Row>

Ein Marktinterface kauft Waren für seinen Besitzer und verkauft geeignete Eingangswaren. Sein Muster gibt an, was gekauft werden soll; das Muster selbst ist keine Verkaufsware.

**Sowohl das normale als auch das erweiterte Marktinterface können einen Gegenstand erst kaufen und verkaufen, nachdem der Blockbesitzer ihn im Shop erforscht hat. Wurde der Gegenstand nicht erforscht, funktionieren weder Kauf noch Verkauf.**

Beide Interfaces verwenden die Verkaufsregeln des Shops: nur unbeschädigte Waren, einschließlich voller interner Haltbarkeit bei GPUs und Mining-Kassetten. Ein geeigneter verzauberter Gegenstand bringt seinen Grundkatalogpreis, keinen Aufschlag. Gegenstände ohne Preis und abweichende benutzerdefinierte Daten oder Inhalte bleiben ausgeschlossen; Kaufmuster und Forschung bleiben unverändert.

## Wem gehört der Block?

Der Spieler, der eines der Interfaces platziert, ist sein Besitzer. Es prüft dessen Shop-Forschung, schreibt Verkäufe seiner Wallet gut und bezahlt Käufe daraus. Nur der Besitzer kann Muster oder Einstellungen ändern. Beim beginnenden Abbau erscheint der Besitzername über der Schnellzugriffsleiste.

Ein anderer Spieler kann dein Interface weder von Hand noch mit einem Werkzeug abbauen. Nutze als Besitzer eine Spitzhacke zum schnelleren Abbau; die bloße Hand funktioniert ebenfalls. Das erweiterte Interface hat die Härte von Stein. Warte bei einem ausstehenden Handel auf dessen Abschluss, bevor du den Block abbaust.

Der gedroppte Interface-Gegenstand zeigt den vorherigen Besitzer in Grün an. Bei erneutem Platzieren wird der neue platzierende Spieler zum Besitzer; dieser rein optische Name überträgt weder die alte Wallet noch Einstellungen.

## Ein Interface auswählen

| Block | Eingang / Ausgang | Zielbestand bis zu |
| --- | --- | --- |
| Normal | 1 / 1 | 64 |
| Erweitert | 9 / 9 | 576 |
| ME | Schreibgeschützter Katalog / Entnahme | Derzeit bezahlbare Menge |

## Nachschub einrichten

1. Lege den gewünschten Gegenstand in den Musterslot. Stelle einen Zielbestand passend zu Ausgabeplatz und Budget ein.
2. Prüfe Kaufen nach Auswahl oder Austausch eines Musters. Aktiviere es, wenn der Block USDT ausgeben darf. Verkaufen steuert Eingangswaren separat.
3. Falls der Nachschub stoppt, prüfe Forschung, Guthaben, Ausgabeplatz und aktuellen Bestand gegenüber dem Zielwert.

Kann der Block einen wiederhergestellten Kauf oder Verkauf nicht mit dem Wallet-Beleg abgleichen, hält er den Vorgang zurück. Er gibt weder einen weiteren Kauf noch Verkaufsware auf bloßen Verdacht heraus. Bitte den Administrator, den Block zu prüfen; der Abbau ist kein Wiederherstellungsschritt.

## Eine Einrichtung wiederholen

Eine Konfigurationskarte kopiert Muster, Zielwert und Schalter. Sie dupliziert weder Gegenstände in der Ausgabe noch Guthaben in der Wallet.

<RecipesFor id="crypto_economy:market_interface" fallbackText="" />

<RecipesFor id="crypto_economy:advanced_market_interface" fallbackText="" />

## ME-Marktinterface

Bei jeder neuen Platzierung sind Käufe zunächst deaktiviert. Klicke als Besitzer mit beiden Händen leer mit der rechten Maustaste auf den Block, um Käufe zu aktivieren oder zu deaktivieren. Solange sie deaktiviert sind, wird kein verfügbarer Bestand angezeigt und kein neuer Kauf angenommen. Der Schalter wird mit dem platzierten Block gespeichert, aber nicht über den gedroppten Gegenstand auf den nächsten Besitzer übertragen. Speichernetzwerke und Leitungen übermitteln der allgemeinen Gegenstandsschnittstelle keine Spieleridentität: Schütze den aktivierten Block und das angeschlossene Netzwerk vor unberechtigtem Zugriff, denn angeschlossene Automatisierung gibt Guthaben aus der Wallet des platzierenden Besitzers aus.

Eine gewöhnlich abgebrochene Transaktion darf nur ihren eigenen nachweislich letzten, noch nicht bestätigten Reservierungseintrag entfernen, wenn ihm nichts folgt; kein Kauf, historische Transaktion oder unsichere Reservierung wird entfernt. Dazwischenliegende Abbrüche behalten ihre dauerhaften Freigabeeinträge. Eine Sicherheitsgrenze von 250.000 gespeicherten Abbrüchen außerhalb des Endes pausiert neue allgemeine Reservierungen, nicht AE2 oder andere Wallet-Vorgänge; vorhandene Reservierungen können weiterhin abgewickelt werden. Schreiblimits pro Tick schützen die Reaktionsfähigkeit des Servers; direkte AE2-Anfragen entnehmen höchstens die in einem einzelnen Vorgang darstellbare Menge, selbst wenn die angezeigte Katalogmenge größer ist. Wenn eine Wiederherstellung erforderlich ist, bitte einen berechtigten Operator, die Einträge zu prüfen, anstatt das Journal zu bearbeiten.

Das ME-Marktinterface ist ein virtueller Shop-Katalog, aus dem nur entnommen werden kann. Schließe einen AE2-ME-Speicherbus oder ein anderes kompatibles Gegenstandsautomatisierungssystem an eine beliebige Seite an. Verwende in AE2 pro virtuellem Katalog eines Besitzers einen Speicherbus im Netzwerk: Mehrere Einbindungen können dieselben verfügbaren Mengen addieren, aber die gemeinsame Wallet nicht doppelt belasten. AE2 ist optional; die gewöhnliche NeoForge-Gegenstandsschnittstelle steht auch ohne AE2 zur Verfügung. Die Gegenstandsvorschau von Jade kann diese Schnittstelle lesen, ohne etwas zu kaufen.

Angeboten werden nur aktuell geeignete, erforschte Gegenstände des Spielers, der den Block platziert hat. Die angezeigte Menge ist die mit den verfügbaren USDT des Besitzers zum aktuellen Shop-Preis bezahlbare Anzahl; alle Gegenstände und Interfaces teilen dieselbe Wallet, daher können nicht alle Einzelmengen gleichzeitig gekauft werden. Unteilbare Bündel mit Bruchteilen von Cent werden nur als ganze Bündel ohne Preisrundung verkauft. Einfügen und Verkaufen werden abgelehnt. Es gibt kein physisches Inventar oder eigenes Guthaben zum Duplizieren.

Simulierte AE2-Abfragen führen keinen Kauf aus. Andere transaktionale Gegenstandsclients reservieren den exakten Preis vor einer vorläufigen Entnahme; ein normaler Abbruch gibt ihn frei, und nur eine bestätigte Entnahme wird zum Kauf. Der Server begrenzt echte und vorläufige Anfragen pro Tick, um die Leistung zu schützen. Bei einer Unterbrechung wird eine unsichere, unbezahlte/nicht zugestellte Übertragung nie anhand eines externen Speichers erraten: Eine dauerhaft gespeicherte, ungeklärte Reservierung wird zur Klärung durch einen Operator zurückgehalten. Kein Mod kann garantieren, dass ein separater Speichermod einen übertragenen Gegenstand nach einem Absturz unabhängig gespeichert hat. Ein Administrator kann strittige Reservierungen mit `/crypto_economy me_market recovery list` prüfen und ein nachgewiesenes Ergebnis mit den bestätigungspflichtigen capture/release-Befehlen abwickeln.

Nur der Besitzer kann den Block von Hand abbauen; Automatisierung nutzt dessen Wallet. Ein gedroppter Block zeigt seinen vorherigen Besitzer in Grün an, ebenso die gewöhnlichen und erweiterten Interfaces; ein neuer platzierender Spieler wird sein Besitzer. Der neue Block lässt sich unabhängig in der Serverkonfiguration deaktivieren.

Stelle ein ME-Marktinterface aus vier erweiterten Marktinterfaces (Ecken), drei Netheritbarren, einem Netherstern (Mitte) und einer Laptop-Hauptplatine (unten mittig) her. Wenn Stein erforscht ist und 0,01 USDT kostet, zeigt ein Guthaben von 0,64 USDT 64 Stein an. Jeder geeignete Gegenstand folgt derselben Regel.

<RecipesFor id="crypto_economy:me_market_interface" fallbackText="" />

## Weiterführende Informationen

- [Forschen, kaufen & verkaufen](shop.md)
- [Konfigurationskarte](config_card.md)

[Shop & Automatisierung](category-shop.md)
