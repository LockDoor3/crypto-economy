---
navigation:
  parent: "category-mining.md"
  title: "Pagamenti mining"
  icon: "minecraft:gold_nugget"
  position: 110
---

# Pagamenti mining

<ItemImage id="minecraft:gold_nugget" scale="2" />

Un miner produce una moneta selezionata per il destinatario scelto. La moneta estratta non viene venduta automaticamente per USDT.

Ogni miner copiato ottiene la propria identità di mining. Il lavoro non pagato copiato non viene conteggiato di nuovo; hardware, usura e impostazioni vengono conservati. Uno spostamento normale del blocco conserva il periodo incompleto originale quando corrisponde al record del server.

## Leggere la schermata pagamenti

| Importo | Significato |
| --- | --- |
| Prodotto | Totale moneta generata |
| Pagato | Già accreditato al destinatario |
| Prodotto − pagato | Importo ancora in attesa di accredito |

## Quando il saldo non cambia

1. Sulla macchina, controlla moneta selezionata e destinatario. Sul portatile, guarda la stessa moneta in Pagamenti mining.
2. Attendi una finestra completa di mining: 1.200 tick di gioco in funzione corrispondono a circa un minuto a 20 TPS. Un mondo in pausa o lento richiede più tempo reale.
3. Confronta prodotto e pagato, poi controlla il saldo della moneta, non il saldo USDT. Per ottenere USDT, vendi la moneta su Spot.

Se **Prodotto** è maggiore di **Pagato**, alcune monete potrebbero appartenere ancora a una finestra di mining aperta. Se l'accredito di una finestra completata fallisce, il miner mette in coda il credito non pagato per un altro tentativo dopo 600 tick del mondo (circa 30 secondi a 20 TPS). Controlla la [cronologia transazioni](exchange_history.md) dello stesso destinatario anziché conteggiare un importo in coda come spendibile.

## Impostazioni mining del server

In **Impostazioni server → Mining**, il moltiplicatore dei pagamenti è predefinito a 1× e può variare da 0,1× a 100×. Influisce sulle nuove monete maturate da tutti i miner, non sul consumo di energia, usura, migliorie di velocità o efficienza, né sulla produzione già maturata. Disabilitare il mining interrompe maturazione, uso di FE e usura e blocca nuove transazioni e ricerche delle attrezzature mining. Riabilitando si conservano componenti installati, ricerche precedenti e crediti in sospeso.

## Esempio: una moneta, un'ora

Con impostazioni predefinite e alimentazione continua, una RTX 2060 Super a 32 MH/s ha una produzione nominale di 0,01 BTC all'ora. L'ASIC a 96 MH/s ha tre volte la produzione nominale: 0,03 BTC. La produzione effettiva varia.


## Obiettivo mining

Solo i pagamenti confermati fanno avanzare gli obiettivi mining. Il valore USDT è fissato al prezzo al momento del pagamento; le variazioni successive della borsa non lo rivalutano. Ai vecchi pagamenti la cui quotazione non era registrata non viene assegnato un valore USDT ipotetico. Vedi [Obiettivi](achievements.md).

## Letture correlate

- [Borsa crypto](exchange.md)

[Mining e pagamenti](category-mining.md)
