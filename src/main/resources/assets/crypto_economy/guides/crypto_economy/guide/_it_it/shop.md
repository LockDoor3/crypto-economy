---
navigation:
  parent: "category-shop.md"
  title: "Ricerca, acquisto e vendita"
  icon: "minecraft:emerald"
  position: 120
---

# Ricerca, acquisto e vendita

<ItemImage id="minecraft:emerald" scale="2" />

Un prezzo ti dice quanto costa un oggetto. Il contrassegno della ricerca ti dice se puoi acquistarlo. Sono due verifiche separate.

Con Jade installato sul client, guardando un blocco vedrai direttamente sotto il nome il suo valore nel negozio e il tuo stato di ricerca (spunta verde o croce rossa). I blocchi senza prezzo non mostrano questa riga. Nelle impostazioni del client, i prezzi dei blocchi in Jade possono essere attivati o disattivati indipendentemente dai prezzi fuori dal negozio.

Il saldo USDT viene mostrato integralmente con separatori di cifre fino a un bilione di USDT (10^12) incluso; viene abbreviato solo oltre tale soglia. Si tratta solo di formattazione.

## Dalla ricerca all'acquisto

1. Trova l'oggetto per nome o categoria. Controlla il prezzo unitario e il contrassegno della ricerca.
2. Se bloccato, apri le condizioni di ricerca. Gli oggetti ordinari possono accettare una pila intera o un oggetto più un costo. Le attrezzature speciali possono avere costo e prerequisito propri.
3. Una volta sbloccato, scegli una quantità e controlla il totale prima di pagare.

Riponi qualsiasi cosa sul cursore in uno slot prima di avviare acquisto, ricerca o vendita nel negozio. Puoi comunque spostare oggetti tra slot come al solito.

Un clic normale sulla scheda di un oggetto ricercato compra **un oggetto nel tuo inventario principale**, non sul cursore. Maiusc-clic compra fino a una pila, limitato da fondi, spazio e lotti interi con prezzo. Per una quantità a scelta, Ctrl-clic sulla scheda; usalo quando il prezzo di un oggetto non è esprimibile in centesimi interi.

## Perché questo prezzo?

Il prezzo da ricetta confronta il costo degli ingredienti per oggetto prodotto, non solo per fabbricazione. Vince il percorso valido meno costoso, salvo un prezzo fisso o una sostituzione del prezzo nel mondo.

Se un prezzo unitario derivato è inferiore a un centesimo, non viene elencata alcuna offerta automatica o ricerca per quel risultato. Un prezzo fisso esplicito o una sostituzione del prezzo nel mondo può comunque definire un'offerta. Il negozio ricorda categoria, ordinamento e filtro solo ricercati.

## Vendere senza confondere le scorciatoie

Inserisci un oggetto ricercato idoneo nello slot di vendita per una vendita manuale. Maiusc + clic sinistro su una pila vendibile nell'inventario è una scorciatoia di vendita, non un modo per spostarla in un contenitore.

**Cosa posso vendere?** Slot di vendita manuale, vendita rapida e vendita automatica richiedono tutti un oggetto non danneggiato. Una GPU o cassetta mining deve avere anche la piena durabilità interna. Ad esempio, una spada incantata idonea con piena durabilità si vende esattamente al prezzo di catalogo della spada: gli incantesimi non aggiungono un bonus. L'oggetto deve avere già un prezzo, e gli altri dati come nome personalizzato o contenuti memorizzati devono comunque corrispondere al campione del catalogo. La ricerca usa le sue regole esistenti.

## Se una vendita è in attesa

Se una vendita supererebbe il limite del saldo USDT virtuale, gli oggetti restano riservati finché il pagamento completo ci sta; il negozio non li preleva una seconda volta. Una vendita interrotta non verificabile rimane invece sospesa. Le transazioni successive nel negozio di quel giocatore attendono la vendita in sospeso; gli altri giocatori e app non sono bloccati.

## Reimpostare la ricerca

Un giocatore con trucchi abilitati in giocatore singolo o livello operatore 2 o superiore su un server può cambiare la propria ricerca. `/crypto_economy shop unlearn minecraft:stone` dimentica la pietra; `/crypto_economy shop unlearn *` cancella tutte le **tue** ricerche nel negozio. Nessuno dei comandi vende oggetti o emette rimborsi. Gli altri giocatori conservano le proprie ricerche.


## Obiettivo Negozio e visibilità

Il filtro Non ricercati mostra anche gli oggetti senza prezzo. In JEI, Nascondi gruppo accanto ad Aggiungi ai preferiti è reversibile e conserva gli oggetti nascosti manualmente. Disabilitare il Mining rimuove GPU, cassette, impianti, miner server e relative migliorie dal negozio; la cronologia della ricerca rimane. Con Negozio Netherite ottenuto, la ricerca ordinaria di pila da 64 richiede 16 oggetti e il sovrapprezzo per singolo è uno anziché quattro oggetti equivalenti. Ricerche speciali e prezzi di acquisto/vendita restano invariati. Vedi [Obiettivi](achievements.md).

Il Ghast essiccato è intenzionalmente senza prezzo in Minecraft 26.3; la sua ricetta non aggiunge nuovamente un prezzo nel negozio.

I normali razzi pirotecnici con Volo 1, 2 e 3 hanno prezzi separati basati sugli ingredienti effettivi della ricetta; la loro ricerca è condivisa. I razzi con effetti di esplosione o dati personalizzati non corrispondenti non vengono scambiati.

Apri la Cronologia per vedere le transazioni confermate del negozio. Tutte riunisce acquisti e vendite; per ogni direzione vengono conservati fino a 100 gruppi. Le transazioni con lo stesso ID oggetto e la stessa direzione nei 60 secondi fissi dalla prima transazione vengono raggruppate con quantità e importi totali esatti. I pagamenti restano immediati. I dati precedenti o non disponibili possono rendere la cronologia incompleta.

## Letture correlate

- [Interfacce di mercato](market.md)

[Negozio e automazione](category-shop.md)
