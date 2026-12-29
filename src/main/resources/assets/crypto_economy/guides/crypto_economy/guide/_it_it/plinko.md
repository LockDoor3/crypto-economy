---
navigation:
  parent: "category-games.md"
  title: "Plinko"
  icon: "minecraft:slime_ball"
  position: 230
---

# Plinko

<ItemImage id="minecraft:slime_ball" scale="2" />

Plinko regola una caduta usando lo scomparto inferiore in cui termina la pedina. L'etichetta dello scomparto mostra il moltiplicatore del pagamento.

## Lancia una pedina

1. Imposta puntata virtuale, numero di righe e livello di rischio. Controlla i moltiplicatori mostrati negli scomparti inferiori per quella configurazione.
2. Avvia la caduta. Il percorso della pedina è un'animazione; lo scomparto finale regola il giro.
3. Confronta il risultato visualizzato con la puntata e verifica il giro regolato in Cronologia.

## Leggere il pagamento di uno scomparto

Per una pedina, un moltiplicatore inferiore a 1 restituisce meno della puntata, 1 restituisce la puntata e oltre 1 restituisce di più. L'opzione da 100 palline lancia un lotto e addebita la puntata per 99 palline.

Le singole pedine usano ancora l'intervallo esistente di 200 ms, con massimo 30 pedine singole in volo. Il tempo di attesa condiviso di Gioco d'azzardo configurato parte solo dopo il regolamento dell'ultima pedina della serie; non interrompe una serie attiva.

## Letture correlate

[Come funzionano i giochi](games.md)

[Giochi](category-games.md)
