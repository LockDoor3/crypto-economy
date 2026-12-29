---
navigation:
  parent: "category-games.md"
  title: "Plinko"
  icon: "minecraft:slime_ball"
  position: 230
---

# Plinko

<ItemImage id="minecraft:slime_ball" scale="2" />

Plinko rechnet einen Drop anhand des unteren Fachs ab, in dem der Chip ankommt. Die Beschriftung des Fachs zeigt seinen Auszahlungsfaktor.

## Einen Chip fallen lassen

1. Lege virtuellen Einsatz, Zeilenzahl und Risikostufe fest. Prüfe die für diese Konfiguration angezeigten Faktoren in den unteren Fächern.
2. Starte den Drop. Der Weg des Chips ist eine Animation; das Endfach entscheidet über die Abrechnung der Runde.
3. Vergleiche das angezeigte Ergebnis mit dem Einsatz und prüfe die abgeschlossene Runde im Verlauf.

## Die Auszahlung eines Fachs lesen

Bei einem Chip gibt ein Faktor unter 1 weniger als seinen Einsatz zurück, 1 genau den Einsatz und über 1 mehr als den Einsatz. Die 100-Kugel-Option startet eine Serie und berechnet den Einsatz für 99 Kugeln.

Einzelne Chips nutzen weiterhin das bestehende Intervall von 200 ms, mit bis zu 30 einzelnen Chips gleichzeitig in Bewegung. Die konfigurierte gemeinsame Glücksspielabklingzeit beginnt erst nach Abrechnung des letzten Chips der Serie; aktive Serien werden nicht unterbrochen.

## Weiterführende Informationen

[So funktionieren die Spiele](games.md)

[Spiele](category-games.md)
