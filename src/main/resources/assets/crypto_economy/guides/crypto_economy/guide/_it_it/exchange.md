---
navigation:
  parent: "category-exchange.md"
  title: "Portafoglio semplice: acquisto e vendita di monete"
  icon: "minecraft:gold_ingot"
  position: 140
---

# Portafoglio semplice: acquisto e vendita di monete

<ItemImage id="minecraft:gold_ingot" scale="2" />

Il saldo USDT viene mostrato integralmente con separatori di cifre sotto i 10 quadrilioni USDT (10^25); a partire da quella soglia può essere abbreviato. Si tratta solo di formattazione della visualizzazione.

## La tua prima transazione spot

1. Apri il portatile e scegli **Portafoglio**. Premi **Compra** e seleziona una moneta disponibile per l'acquisto. Selezionare invece la riga di una moneta nel portafoglio ne apre il grafico; non invia un ordine.

2. Inserisci l'importo da spendere in USDT di gioco o la quantità della moneta selezionata che vuoi comprare. L'altro campo si aggiorna alla quotazione corrente. Controlla entrambi i numeri, poi premi **Compra**.

3. Per vendere, torna a **Portafoglio → Vendi** e seleziona la moneta. Inserisci quanto vendere e controlla il totale USDT prima di premere **Vendi**. Si può vendere solo il saldo libero. Trova le tue transazioni in **Cronologia → Spot**.


## Leggere il portafoglio

**Portafoglio totale** comprende gli USDT di gioco e gli asset che possono essere valutati. Se manca una quotazione, il relativo asset viene escluso dal subtotale finché il prezzo non torna; le monete non sono sparite. Il totale è sempre mostrato per intero con separatori di cifre, mai con unità abbreviate. La variazione di un'ora è un dato separato. Un trattino indica che non c'è un confronto idoneo.

Le monete fissate restano in alto nel portafoglio e nell'elenco Compra. Vendi mostra solo le monete con saldo libero positivo, anche se una moneta nascosta è fissata. Apri una moneta per consultarne il grafico (giorno, settimana, mese, anno) o fissarla. **Invia** apre un trasferimento a un altro giocatore, non una vendita.


Fai clic sull'icona della moneta o sul testo del prezzo nell'intestazione del grafico in modalità semplice per aprire la stessa finestra di informazioni sulla moneta usata dal pulsante Info avanzato. Ciò non avvia una transazione né cambia il fissaggio.

## Cambiare vista

Scegli **Impostazioni → Vista avanzata** per ordini limite e futures. Entrambe le viste usano lo stesso portafoglio e cronologia di gioco. Gli acquisti spot non usano leva.

L'interfaccia ricorda navigazione, periodi dei grafici e controlli degli ordini. Gli importi inseriti e le transazioni non inviate non vengono ripresi automaticamente.


## Ricompensa obiettivo Borsa

Borsa Netherite ottenuto elimina la commissione sui trasferimenti tra giocatori del proprietario e alza il limite personale futures da 125× a 150×. I trasferimenti normali applicano una commissione del 2% (arrotondata per difetto alla precisione dell'asset); la ricompensa non cambia i prezzi delle transazioni o le commissioni degli altri giocatori. Vedi [Obiettivi](achievements.md).

Live Crypto è abilitato per impostazione predefinita sul server. Una breve interruzione del trasporto mantiene i prezzi già confermati per non oltre la finestra di validità configurata (10 secondi per impostazione predefinita, limite incluso). Le coppie Spot con poche transazioni possono essere riconfermate da una nuova osservazione ufficiale con lo stesso ID e prezzo dell'ultima transazione. I futures conservano il vero ultimo prezzo scambiato usando uno snapshot del fornitore verificato e continuano a richiedere un mark price aggiornato in modo indipendente. L'ora della transazione originale è preservata. Una risposta fallita, obsoleta o contraddittoria non può rinnovare una conferma. Coppie sospese e conferme scadute non possono autorizzare ordini; gli ultimi prezzi accettati o quelli di riferimento inclusi restano solo visibili. Un mondo nuovo senza rete usa i prezzi di riferimento inclusi finché i dati in tempo reale non si ripristinano. Dopo due nuove conferme del feed Spot, gli ordini in tempo reale in sospeso vengono controllati anche se il prezzo non cambia. Risposte ritardate non possono sovrascrivere prezzi accettati più recenti. Un amministratore può disabilitare esplicitamente Live Crypto per acquisti/vendite Spot ordinari a prezzi fissi; ordini Spot avanzati e Futures restano indisponibili.

La mod richiede i metadati Spot solo per le 20 monete supportate, comprime le risposte di mercato e limita i tempi d'attesa della rete. Un timeout del trasporto o un reset della connessione può far passare una volta a un altro host Binance Spot ufficiale; restrizioni del fornitore, limiti di richiesta, risposte non valide e richieste annullate non attivano mai il passaggio. I cambi riusciti conservano la fonte ufficiale dei prezzi per la sessione corrente.

Durante un congelamento temporaneo della connessione, la cronologia delle candele già caricata resta visibile nello stesso portafoglio aperto. Moneta, mercato, intervallo e posizione di scorrimento storica selezionati si conservano. Non vengono inventate nuove candele; il caricamento di altra cronologia riprende dopo il ripristino. Disabilitare esplicitamente Live Crypto mantiene il comportamento esistente a prezzi statici.

## Letture correlate

- [Spot: scambio di monete a mercato o a limite](exchange_spot.md)
- [Futures: aprire e chiudere una posizione](exchange_futures.md)
- [Portafoglio: fondi liberi, riserve e posizioni](exchange_portfolio.md)
- [Cronologia: trovare una transazione](exchange_history.md)
- [Pagamenti mining](payouts.md)

[Guida al portafoglio](category-exchange.md)
