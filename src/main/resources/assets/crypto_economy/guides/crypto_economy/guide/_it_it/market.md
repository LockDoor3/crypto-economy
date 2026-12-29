---
navigation:
  parent: "category-shop.md"
  title: "Interfacce di mercato"
  icon: "crypto_economy:market_interface"
  position: 130
item_ids:
  - "crypto_economy:market_interface"
  - "crypto_economy:advanced_market_interface"
  - "crypto_economy:me_market_interface"
---

# Interfacce di mercato

Con Jade opzionale installato, puntare un'interfaccia di mercato, ME, impianto di mining base, ASIC o una delle due metà di un miner server posseduti mostra in verde l'effettivo proprietario del blocco. Non è il destinatario dei pagamenti mining. La mod funziona anche senza Jade.

<Row>
  <ItemImage id="crypto_economy:market_interface" scale="2" />

  <ItemImage id="crypto_economy:advanced_market_interface" scale="2" />

  <ItemImage id="crypto_economy:me_market_interface" scale="2" />
</Row>

Un'interfaccia di mercato compra scorte per il suo proprietario e vende merci idonee in ingresso. Il campione indica cosa comprare; il campione stesso non è una scorta in vendita.

**Sia l'interfaccia di mercato normale sia quella avanzata possono acquistare e vendere un oggetto solo dopo che il proprietario del blocco l'ha ricercato nel negozio. Se l'oggetto non è ricercato, né l'acquisto né la vendita funzioneranno.**

Entrambe le interfacce usano le regole di vendita del negozio: solo merci integre, inclusa la piena durabilità interna per GPU e cassette mining. Un oggetto incantato idoneo rende il prezzo base del catalogo, senza sovrapprezzo. Oggetti senza prezzo e dati o contenuti personalizzati non corrispondenti sono ancora esclusi; i campioni d'acquisto e la ricerca restano invariati.

## Chi possiede il blocco?

Il giocatore che piazza una delle due interfacce ne è il proprietario. Controlla la ricerca in negozio di quel giocatore, accredita le vendite al suo portafoglio e finanzia gli acquisti da esso. Solo il proprietario può cambiare il campione o le impostazioni. Iniziando a estrarre il blocco appare il nome del proprietario sopra la barra rapida.

Un altro giocatore non può estrarre la tua interfaccia a mano o con uno strumento. Come proprietario, usa un piccone per maggiore velocità; funziona anche a mani nude. L'interfaccia avanzata ha la durezza della pietra. Se una transazione è ancora in sospeso, attendi che finisca prima di rompere il blocco.

L'oggetto interfaccia caduto mostra in verde il precedente proprietario. Piazzarlo di nuovo assegna come proprietario il nuovo giocatore che lo piazza; il nome cosmetico non trasferisce il vecchio portafoglio o le impostazioni.

## Scegli un'interfaccia

| Blocco | Ingresso / uscita | Scorte fino a |
| --- | --- | --- |
| Normale | 1 / 1 | 64 |
| Avanzata | 9 / 9 | 576 |
| ME | Catalogo di sola lettura / estrazione | Quantità acquistabile corrente |

## Configurare il rifornimento

1. Posiziona l'oggetto desiderato nello slot campione. Imposta un livello di scorte adatto all'uscita e al budget.
2. Controlla Compra dopo aver scelto o sostituito un campione. Abilitalo quando sei pronto a far spendere USDT al blocco. Vendi controlla separatamente le merci in ingresso.
3. Se il rifornimento si arresta, controlla ricerca, saldo, spazio di uscita e scorte correnti rispetto all'obiettivo.

Se il blocco non riesce a riconciliare un acquisto o una vendita ripristinati con la ricevuta del portafoglio, sospende l'operazione. Non eroga un altro acquisto o restituisce scorte di vendita sulla base di supposizioni. Chiedi all'amministratore di controllare il blocco; romperlo non è una procedura di recupero.

## Ripetere una configurazione

Una scheda di configurazione copia campione, obiettivo e interruttori. Non duplica gli oggetti in uscita o il denaro nel portafoglio.

<RecipesFor id="crypto_economy:market_interface" fallbackText="" />

<RecipesFor id="crypto_economy:advanced_market_interface" fallbackText="" />

## Interfaccia di mercato ME

Gli acquisti iniziano disabilitati a ogni nuovo piazzamento. Come proprietario, fai clic destro sul blocco con entrambe le mani vuote per abilitare o disabilitare gli acquisti. Quando sono disabilitati non vengono esposte scorte disponibili e non viene accettato alcun nuovo acquisto. L'interruttore viene salvato con il blocco piazzato, ma non si trasferisce al proprietario successivo attraverso l'oggetto caduto. Reti di archiviazione e tubi non forniscono un'identità giocatore all'interfaccia generica degli oggetti: proteggi il blocco abilitato e la rete collegata dall'accesso non autorizzato, perché l'automazione collegata spende il portafoglio del proprietario che l'ha piazzato.

Una normale transazione annullata può rimuovere soltanto il proprio ultimo record di riserva non confermato e verificato quando non vi è nulla dopo di esso; nessun acquisto, transazione storica o riserva incerta viene rimosso. Gli annullamenti intercalati conservano i loro record persistenti di rilascio. Una soglia di sicurezza di 250.000 annullamenti non terminali conservati sospende le nuove riserve generiche, non AE2 o operazioni del portafoglio non correlate; le riserve esistenti possono ancora essere regolate. I limiti di scrittura per tick proteggono la reattività del server; le richieste AE2 dirette estraggono al massimo la quantità rappresentabile in una sola operazione, anche quando la quantità mostrata nel catalogo è maggiore. Se serve un recupero, chiedi a un operatore autorizzato di controllare i record invece di modificare il registro.

L'interfaccia di mercato ME è un catalogo virtuale del negozio, di sola estrazione. Collega un ME Storage Bus AE2 o un altro sistema di automazione oggetti compatibile a qualsiasi faccia. In AE2, usa un solo bus di stoccaggio per catalogo virtuale del proprietario in una rete: montaggi multipli possono sommare le stesse quantità disponibili, ma non possono spendere il portafoglio condiviso due volte. AE2 è facoltativo; la normale capability oggetti NeoForge è disponibile anche senza di esso. L'anteprima oggetti di Jade può leggere la capability senza comprare nulla.

Vengono offerti solo gli oggetti attualmente idonei e ricercati dal giocatore che ha piazzato il blocco. L'importo mostrato è la quantità acquistabile con gli USDT disponibili del proprietario al prezzo corrente del negozio; tutti gli oggetti e le interfacce condividono lo stesso portafoglio, quindi queste quantità separate non possono essere acquistate tutte contemporaneamente. I lotti indivisibili con frazioni di centesimo vengono venduti solo come lotti interi, senza arrotondare i prezzi. Inserimenti e vendite sono rifiutati. Non esiste un inventario fisico o saldo indipendente da duplicare.

Le interrogazioni simulate di AE2 non effettuano acquisti. Altri client transazionali per oggetti riservano il prezzo esatto prima di un'estrazione provvisoria; un normale annullamento lo rilascia e solo un'estrazione confermata diventa un acquisto. Il server limita le richieste reali e provvisorie per tick per proteggere le prestazioni. In caso di interruzione, un trasferimento incerto non pagato/non consegnato non viene mai dedotto dallo stoccaggio esterno: una riserva persistente irrisolta viene trattenuta affinché un operatore la risolva. Nessuna mod può garantire che una mod di stoccaggio separata abbia salvato autonomamente un oggetto trasferito dopo un arresto anomalo. Un amministratore può controllare le riserve contestate con `/crypto_economy me_market recovery list` e risolvere un esito verificato con i comandi capture/release che richiedono conferma.

Solo il proprietario può rompere il blocco a mano; l'automazione usa il portafoglio di quel proprietario. Un blocco caduto mostra in verde il precedente proprietario, come le interfacce normale e avanzata; un nuovo giocatore che lo piazza ne diventa il proprietario. Il nuovo blocco può essere disabilitato indipendentemente nella configurazione server.

Fabbrica un'interfaccia di mercato ME usando quattro interfacce avanzate (angoli), tre lingotti di netherite, una stella del Nether (centro) e una scheda madre del portatile (centro in basso). Se la pietra è ricercata e costa 0,01 USDT, un saldo di 0,64 USDT espone 64 blocchi di pietra. Ogni oggetto idoneo segue la stessa regola.

<RecipesFor id="crypto_economy:me_market_interface" fallbackText="" />

## Letture correlate

- [Ricerca, acquisto e vendita](shop.md)
- [Scheda di configurazione](config_card.md)

[Negozio e automazione](category-shop.md)
