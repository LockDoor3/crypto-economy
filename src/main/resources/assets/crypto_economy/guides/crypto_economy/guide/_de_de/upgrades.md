---
navigation:
  parent: "category-hardware.md"
  title: "Upgrade-Karten"
  icon: "crypto_economy:upgrade_energy"
  position: 60
item_ids:
  - "crypto_economy:upgrade_energy"
  - "crypto_economy:upgrade_muffling"
  - "crypto_economy:upgrade_speed"
---

# Upgrade-Karten

<Row>
  <ItemImage id="crypto_economy:upgrade_energy" scale="2" />

  <ItemImage id="crypto_economy:upgrade_muffling" scale="2" />

  <ItemImage id="crypto_economy:upgrade_speed" scale="2" />
</Row>

Upgrade-Karten ändern eine bestehende Maschine. Sie ersetzen weder GPU noch Kassette, die ein Rig zur Produktion benötigt.

## Upgrade passend zum Problem wählen

| Karte | Wähle sie, wenn… |
| --- | --- |
| Geschwindigkeit | Du überschüssige Energie hast und mehr Ertrag willst |
| Effizienz | Der Energieverbrauch begrenzt dich |
| Schalldämpfung | Du einen leiseren Betrieb möchtest |

Mit Standard-Servereinstellungen erhöht jede Geschwindigkeitskarte die Grundhashrate um 2%. Basis-Rigs und ASICs akzeptieren bis zu 64; der Server-Miner bis zu 96. Bei allen drei Maschinen erhöhen Karten 65–80 den Grundverbrauchsmultiplikator um jeweils 5 Prozentpunkte (orange) und Karten 81 und darüber um jeweils 10 Punkte (rot). Jede Karte liefert weiterhin denselben konfigurierten Hashratenzuwachs. Bis zu 16 Effizienzkarten senken den Verbrauch in konfigurierten Schritten (standardmäßig 2%).

## Einen Stapel von Hand einbauen

Halte die Karten und nutze Umschalt + Rechtsklick auf ein Basis-Rig, einen Server-Miner oder ASIC, auch während er läuft. Nur die passende Anzahl wird eingefügt; der Rest bleibt in deiner Hand.

## Vor einer weiteren Geschwindigkeitssteigerung

Prüfe zuerst verfügbare FE und Modulverschleiß. Vergleiche den angezeigten Bedarf der Maschine vor und nach der Änderung; höhere Geschwindigkeit nutzt wenig, wenn die Stromversorgung ständig ausfällt.

<RecipesFor id="crypto_economy:upgrade_energy" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_muffling" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_speed" fallbackText="" />


## Netherit-Kapazität

Bei Standardlimits erhöht der erworbene Netherit-Mining-Erfolg des ursprünglichen Besitzers Basis-Rig und ASIC von 64 auf 96 Geschwindigkeitskarten und den Server-Miner von 96 auf 128. Der Besitz wird bei erstmaliger Platzierung gespeichert und übersteht gewöhnlichen Abbau/Neuinstallation oder Übertragung. Die festen Standardakkus betragen 35.000 / 20.000 / 150.000 FE für Basis / ASIC / Server, unabhängig vom Vorteil. Siehe [Erfolge](achievements.md).

## Weiterführende Informationen

- [ASIC ROCK](asic.md)

[Hardware](category-hardware.md)
