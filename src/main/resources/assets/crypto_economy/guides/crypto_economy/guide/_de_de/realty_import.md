---
navigation:
  parent: "category-realty.md"
  title: "Schema importieren"
  icon: "minecraft:paper"
  position: 10
---

# Schema importieren

<ItemImage id="minecraft:paper" scale="2" />

Öffne **Immobilien** auf dem Laptop im Einzelspieler, LAN oder auf einem dedizierten Server mit derselben Mod-Version. Wähle **Ordner**, um `schematics/crypto_economy` auf dem Client zu öffnen. Bei gemeinsamen Welten wird nur begrenzte kanonische Blockgeometrie übertragen; der Server prüft Zugang, Baustelle und Preis. Übertragungen sind auf 32 MiB komprimiert und 256 MiB dekodiert begrenzt, höchstens 16.777.216 Zellen nach Speicherzuteilung (oder kleinere Server-/Heap-Limits).

Kopiere die entpackte Datei in diesen Ordner und wähle **Aktualisieren**. Unterstützte Dateien: `.litematic`, `.schem` (Sponge), `.schematic` (älteres Java MCEdit Alpha) und `.nbt` (Java-Struktur). Eine ZIP-Datei wird nicht importiert.

Der Katalog zeigt erkanntes Format, Abmessungen und eine Vorschau. Dateien mit demselben Namen können unterschiedliche Blöcke enthalten.

Nur das Blockraster wird importiert. Entitäten, geplante Ticks und Blockentitätsdaten (NBT) werden nicht kopiert. Ein im Bauplan mit Gegenständen gespeichertes Fass wird beispielsweise leer gebaut. Die Originaldatei wird nicht verändert. Einige Blumentöpfe aus älteren `.schematic`-Dateien können leer bleiben, falls die Pflanze nicht erkannt wird. Ein moderner `potted_*`-Blockzustand behält die Pflanze bei. Eingeschränkte Zustände wie Kolbenköpfe, bewegte Kolben, Grundgestein, Barrieren und Befehlsblöcke werden ausgelassen und nicht zu Räumzellen. Blasensäulen werden als Wasser importiert, und vorhandene Blasensäulen entsprechen gewöhnlichen Wasserquellen. Neue Pläne lassen fließende und fallende Flüssigkeiten aus, ohne diese Zellen zu Abrissarbeiten zu machen; Strukturen kommen vor Flüssigkeitsquellen und Wasserpflanzen nach den Quellen. Redstone-Leitungen beginnen mit Signalstärke 0. Minecraft berechnet aktuelle Redstone-Zustände neu, ohne Ausrichtung, Verzögerung oder Modus zu ändern.

Der Import verwirft den ursprünglichen Platzierungsversatz. Die untere Mitte des Bauplans erscheint zunächst einen Block über dem Laptop; du kannst ihn vor dem Bau verschieben oder drehen. Bei Bauplänen mit mehreren Regionen bleiben ihre relativen Positionen erhalten.

## Flüssigkeiten, Schienen und Befestigungen

Unkomprimierte NBT und GZIP-komprimierte Litematic/NBT werden unterstützt. Diese Version (26.3) prüft die Litematic-DataVersion gegen die laufende Minecraft-Version. Andere Formate behalten ihre eigenen unterstützten Grenzen; neuere Dateien sind nicht automatisch kompatibel.

Fließendes und fallendes Wasser/Lava werden von neuen Plänen, Materiallisten und Räumung ausgeschlossen. Trockene Strukturen kommen vor Quellen, dann Wasserpflanzen; Blasensäulen zählen als Wasser. Anbauten und Schienen beachten Befestigung und vorgesehene Ausrichtung; tatsächlich nicht gestützte Anbauten neuer Aufträge werden ohne Materialverbrauch oder Kosten übersprungen. Siehe [Baufehler](realty_errors.md).

Gewöhnliches Feuer und Seelenfeuer können importiert und nach ihren Stützblöcken und Flüssigkeiten platziert werden. Erforsche zuerst das Feuerzeug: Jede Flamme kostet exakt 0,01 USDT an Materialien, zusätzlich zur Platzierungsarbeit. Die Materialliste zeigt das Feuerzeug-Symbol; das Werkzeug selbst wird nicht verbraucht. Vorhandene ungültige Stützen führen zu einer sicheren Pause. Vanilla-Feuer kann sich gemäß den Weltregeln ausbreiten oder erlöschen; das Entzünden beim Bau erstellt nicht automatisch ein Netherportal. Bereits bestätigte Aufträge behalten ihre ursprüngliche Blockliste.

Unbekannte Block-IDs fehlender Mods in einem unterstützten Bauplan sind geschützte Zellen: Sie werden aufgelistet, aber nie platziert, berechnet oder als Räumziel verwendet, auch im vollständigen Modus. Dies erweitert die unterstützte DataVersion nicht. Baupläne ohne platzierbare Blöcke werden abgelehnt; unbekannte alte numerische MCEdit-IDs werden nie erraten. Bei Wandfackeln und ähnlichen Anbauten werden geplante Stützen automatisch zuerst platziert; wenn keine gültige Stütze vorhanden oder geplant ist, wird der unmögliche Anbau ohne Kosten oder Gegenstandsdrop übersprungen und der übrige Auftrag fortgesetzt.

Bei neuen Aufträgen protokolliert Immobilien die tatsächlich installierten Kolben und verzögert ihre Bewegung bis zum Abschluss oder Abbruch des Baus. Dadurch kann Quellwasser platziert werden, bevor ein neuer Kolben Magma oder Seelensand in seine Säule schiebt. Vorhandene oder unbeteiligte Kolben werden nicht deaktiviert; verzögerte Mechanismen werden mit gewöhnlichen Minecraft-Signalaktualisierungen erneut geprüft, wenn die umliegenden Chunks geladen sind. Angenommene ältere Aufträge behalten ihren ursprünglichen Plan und ihr Verhalten.

[Bau beauftragen](realty.md) · [Leitfadenübersicht](index.md)
