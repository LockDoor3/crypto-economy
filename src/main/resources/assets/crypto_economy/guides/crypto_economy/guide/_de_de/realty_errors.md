---
navigation:
  parent: "category-realty.md"
  title: "Baufehler"
  icon: "minecraft:barrier"
  position: 40
---

# Baufehler

<ItemImage id="minecraft:barrier" scale="2" />

**Datei fehlt oder ist unlesbar:** Öffne den Bauplanordner der aktuellen Instanz, entpacke die Datei, prüfe ihr Format und aktualisiere die Ansicht. Eine zu große Datei oder ein zu großer Bauplan kann beim Einlesen abgelehnt werden.

**Baustelle blockiert:** Verschiebe die Vorschau auf generiertes, geladenes Gelände innerhalb des zulässigen Radius und der Weltgrenze. Tritt zur Seite, falls sich die Vorschau mit deinem Spieler überschneidet. Der Mod prüft belegte Positionen, geschützte Blöcke und Speicher vor dem Bauen.

**Materialien oder Guthaben:** Unerforschte Shop-Materialien erscheinen als fehlend, verhindern aber keinen Auftrag. Erforsche sie, um ihre Platzierungen fortzusetzen. Stelle bei geeigneten Blöcken ohne Preis den passenden Gegenstand bereit oder blende das Material aus. Hat sich die Kostenschätzung geändert, öffne oder aktualisiere sie und prüfe vor der Bestätigung den neuen Gesamtpreis. Ein anderer aktiver Auftrag kann einen neuen ebenfalls verhindern.

**Größenlimits:** Standardmäßig 5.000.000 Blockänderungen, 10.000.000 geprüfte Baustellenzellen und 5.000.000 importierte Zellen einschließlich Luft. Servereinstellungen können sie auf 250.000.000 / 500.000.000 / 50.000.000 erhöhen. Komprimierte Dateien und dekodierte NBT sind standardmäßig auf 16 / 256 MiB begrenzt und können auf 1.024 / 16.384 MiB erhöht werden. Effektive Limits hängen vom JVM-Heap ab. Die Platzierungsreichweite vom Kaufpunkt beträgt weiterhin höchstens 500 Blöcke.

**Bau wartet:** Prüfe unter **Meine Bauten** eine manuelle Pause, Spieleranwesenheit und geladene Chunks. Klicke **Warte auf Materialien** oder öffne **Fehlende Materialien** des aktiven Auftrags. Nutze **Aus Inventar entnehmen** mit gewöhnlichen passenden Gegenständen, um die reservierte / benötigte Menge aufzufüllen, oder setze ausdrücklich ohne die fehlende Menge fort. Das bloße Mitführen der Gegenstände füllt den Vorrat nicht auf, und der Mod kauft sie nicht automatisch.

**Blockiert oder wartet auf Vorrat:** Ein unerwarteter Block pausiert den aktiven Auftrag, ohne diese Platzierung zu erstatten oder zu verbrauchen. Stelle die bestätigte Baustelle wieder her, um fortzufahren, oder brich ausdrücklich ab. Der Auftragsbesitzer erhält eine private Chatnachricht im Spiel, keine öffentliche Meldung. Bei erfolgreichem Abschluss werden weiterhin Bauname und Kosten mit zugehörigem Ton angezeigt, ohne Abschluss-Chatnachricht.

**Wiederherstellung erforderlich:** Kann ein wiederhergestellter Material- oder Platzierungsdatensatz nicht geprüft werden, behält der Auftrag den einzigen aktiven Bauplatz der Welt. Er platziert keine weiteren Blöcke und erstattet nicht automatisch. Dies ist keine manuelle Pause: Erteile keinen zweiten Auftrag und lösche den ersten nicht. Bewahre die Weltsicherung für den Administrator auf.

**Auf Server deaktiviert:** Die unzugängliche Immobilien-Schaltfläche spiegelt die Servereinstellung wider, kein Guthabenproblem. Ein Operator kann `/crypto_economy settings realty` prüfen; füge `on` oder `off` hinzu, um sie zu ändern. Das Deaktivieren des Zugangs bricht angenommene Aufträge nicht ab. Bei übereinstimmenden Client- und Server-JARs erlaubt aktiviertes Immobilien den lokalen Bauplanimport durch begrenzte kanonische Geometrie; Serverberechtigungen und -limits gelten weiterhin.

## Die Pausenmeldung lesen

Die private Chatmeldung benennt die tatsächliche Ursache genauer als der allgemeine Status „Block im Weg“. Bei einem blockierenden Lebewesen zeigt sie Name/Typ, tatsächliche Koordinaten und die Koordinaten des vorgesehenen Blocks; bewege das Wesen zur Seite. Eine Meldung über fehlende Befestigung nennt den Anbau und die benötigte Stützposition. Ist die Stütze eine andere geplante Platzierung, ordnet der Bau zunächst die unbezahlten Abhängigkeiten, ohne den bereits bezahlten Anfang des Plans zu ändern. Fehlt die Stütze nach Abschluss ihrer Platzierung, stelle sie wieder her, sofern der Plan dies erlaubt, statt unbeteiligte Blöcke zu zerstören. Eine zyklische oder unerforschte Stütze bleibt ohne neue Kosten pausiert. Fließendes Wasser und Lava müssen nicht entfernt werden; tatsächliche Quellen, geschützte Inhalte und geänderte bestätigte Zellen bleiben geschützt. Sichere die Welt vor einem Wechsel der Mod-Version: Ein aktiver Auftrag kann einen neuen Abhängigkeitsreihenfolge-Speicherstand erfassen, den eine ältere Version möglicherweise nicht versteht. Die Meldung ist ratenbegrenzt; ein pausierter Auftrag behält Speicherstand und reservierte Mittel. Entferne niemals gewaltsam Blöcke und verwerfe niemals den Speicherstand, um die Prüfung zu umgehen.

Wenn die Platzierung einer Wasserquelle in einem älteren Auftrag von Magma oder Seelensand neben einem klebrigen Kolben blockiert wird, kann der Mechanismus seinen eigenen Block in die zukünftige Wassersäule verschoben haben. Entferne den Block nicht blind: Er könnte ein bezahlter Teil des Aufzugs sein. Neue Aufträge verzögern ihre eigenen neu installierten Kolben; sie ändern einen angenommenen älteren Auftrag nicht nachträglich. Ein nicht prüfbares Journal der Kolbenplatzierung pausiert den neuen Auftrag, statt den Blockbesitz zu erraten.

[Bau beauftragen](realty.md) · [Leitfadenübersicht](index.md)
