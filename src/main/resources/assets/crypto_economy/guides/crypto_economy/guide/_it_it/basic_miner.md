---
navigation:
  parent: "category-mining.md"
  title: "Impianto di mining base"
  icon: "crypto_economy:basic_mining_rig"
  position: 80
item_ids:
  - "crypto_economy:basic_mining_rig"
---

# Impianto di mining base

<ItemImage id="crypto_economy:basic_mining_rig" scale="2" />

Inizia con una GPU funzionante. Aggiungere altre schede aumenta sia l'hashrate dell'impianto sia la potenza necessaria a ogni tick.

Tramogge e tubi per oggetti compatibili possono inserire GPU funzionanti da qualsiasi lato, anche a impianto acceso. Spegni l'impianto per estrarre una GPU.

## Primo avvio

1. Fornisci FE all'impianto e inserisci una GPU funzionante in uno slot di calcolo.
2. Scegli una moneta e controlla il destinatario dei pagamenti prima di attivare la macchina.
3. Controlla insieme produzione ed energia. Se l'impianto continua a fermarsi, controlla l'alimentazione FE e la modalità redstone.

## Due esempi senza modifiche

| GPU installate | MH/s | FE/t totali |
| --- | --- | --- |
| 1 × RTX 2060 Super | 32 | 120 |
| 6 × CMP 170HX | 1.458 | 4.520 |

## Dimensionare il collegamento energetico

Questi totali includono già il consumo della struttura di 20 FE/t. Il buffer predefinito di 35.000 FE immagazzina energia; non è la quantità di energia prodotta o richiesta dall'impianto a ogni tick.

## Produzione mining oraria nominale

Una moneta alla volta, alimentazione continua, impostazioni predefinite, nessuna miglioria e 20 tick al secondo. Questi esempi mostrano monete virtuali, non USDT o pagamenti garantiti.

| Configurazione | BTC / ora | ETH / ora |
| --- | --- | --- |
| 1 × RTX 2060 Super | 0,01 | ⅓ |
| 6 × CMP 170HX | 0,455625 | 15,1875 |

<RecipesFor id="crypto_economy:basic_mining_rig" fallbackText="" />


**Mining Netherite:** l'impianto base idoneo del proprietario originale contiene fino a 96 schede Velocità con impostazioni predefinite, anziché 64; le schede 65–80 aggiungono 5 punti percentuali ciascuna alla potenza base (arancione), e 81–96 ne aggiungono 10 ciascuna (rosso). Il buffer predefinito non cambia con gli obiettivi. Vedi [Obiettivi](achievements.md).

## Letture correlate

- [Schede grafiche](gpu.md)
- [Pagamenti mining](payouts.md)

[Mining e pagamenti](category-mining.md)
