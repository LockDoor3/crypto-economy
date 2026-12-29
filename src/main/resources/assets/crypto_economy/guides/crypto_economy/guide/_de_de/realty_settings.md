---
navigation:
  parent: "category-realty.md"
  title: "Platzierung konfigurieren"
  icon: "minecraft:compass"
  position: 30
---

# Platzierung konfigurieren

<ItemImage id="minecraft:compass" scale="2" />

Nutze die Vorschau-Steuerung, um den Bauplan zu verschieben, zu drehen oder zu spiegeln. Wähle **Geschwindigkeitseinstellungen**, um Platzierungstempo und Arbeitspreis neuer Aufträge zu vergleichen. Alte Aufträge behalten ihre gespeicherten Tarife.

| Modus | Blöcke/s | USDT pro Block |
| --- | --- | --- |
| Langsam | 4 | 5 |
| Normal | 10 | 15 |
| Schnell | 50 | 35 |
| Sehr schnell | 200 Blöcke/s bei 20 TPS, in Stapelvorgängen | 75 |
| Sofort | Startet ohne absichtliche Wartezeit; bis zu 750 Platzierungen pro Servertick abhängig vom Zeitbudget des Stapelvorgangs | 150 |

Nutze einen Platzierungspfeil für einen Block oder halte **Umschalt** gedrückt und klicke für zehn. Dies verschiebt den Bauplan, nicht den Spieler. Die Platzierungsgrenze gilt weiterhin.

## Die Vorschau vor dem Bauen lesen

Das Schließen der aus der Platzierung geöffneten Materialliste führt zur selben Platzierungsvorschau zurück, nicht zum Laptop-Starter. Nutze **Zurück** auf dem Platzierungsbildschirm selbst, um ihn zu verlassen.

| Zähler | Was in dieser Zelle geschieht |
| --- | --- |
| Platzieren | Ein neuer Block kommt in die Welt. Dies beinhaltet Ersetzungen. |
| Entfernen | Der alte Block wird geräumt, die Zelle bleibt leer. |
| Ersetzen | Ein alter Block wird gegen einen neuen ausgetauscht. Er ist bereits unter **Platzieren** enthalten; zähle ihn nicht erneut. |

Halte die mittlere Maustaste gedrückt, um dich umzusehen, und nutze die üblichen Bewegungs- und Sprungtasten. Spielerbewegung verschiebt den Bauplan nicht. Wenn du dich so bewegt hast, schließt **Zurück** die Vorschau, statt den Laptop erneut zu öffnen. Auch das Verlassen des 500-Blöcke-Vorschaubereichs schließt sie. Dies erweitert den zulässigen Bauradius nicht.

## Ersetzungsmodi

**Blöcke ersetzen** ändert vorhandene Blöcke nur dort, wo der Bauplan etwas platziert. **Vollständig ersetzen** kann auch ausdrücklich als Luft gespeicherte Zellen räumen. Eine in einer Struktur-`.nbt` ausgelassene Zelle ist keine ausdrückliche Luft. Auch ein ausgeblendetes Material wird nicht in Luft verwandelt. Ignorierte Blöcke werden ebenfalls nicht in Luft verwandelt.

Beide Ersetzungsoptionen können Blöcke zerstören. Lies die separate Überprüfung vor der Bestätigung der vollständigen Ersetzung. Blöcke mit gespeicherten Daten und geschützte Positionen werden weiterhin geprüft. Beide Optionen erlauben das Entfernen einer gewöhnlichen leeren Einzeltruhe oder eines Fasses nur, nachdem der Server geprüft hat, dass keine Gegenstände, Beutetabelle, benutzerdefinierter Name, Schloss oder andere gespeicherte Daten enthalten sind. Unbelegte Vanilla-Betten können entfernt werden, wenn beide Hälften im bestätigten Plan enthalten und vom Server zugelassen sind. Gewöhnliche Zaubertische, nicht konfigurierte Leuchtfeuer, Glocken und Tageslichtsensoren sind ebenfalls zulässig, sofern sie keine geschützten Daten enthalten und nicht genutzt werden. Doppeltruhen und andere nicht zugelassene Blockentitäten bleiben geschützt. Die Prüfung wird vor dem Entfernen wiederholt; geschützte Positionen bleiben geschützt.

[Bau beauftragen](realty.md) · [Leitfadenübersicht](index.md)
