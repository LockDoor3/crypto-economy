---
navigation:
  parent: "category-realty.md"
  title: "Configurare il piazzamento"
  icon: "minecraft:compass"
  position: 30
---

# Configurare il piazzamento

<ItemImage id="minecraft:compass" scale="2" />

Usa i controlli dell'anteprima per spostare, ruotare o specchiare lo schema. Scegli **Impostazioni velocità** per confrontare ritmo di piazzamento e prezzo della manodopera per i nuovi ordini. I vecchi ordini conservano le tariffe salvate.

| Modalità | Blocchi/s | USDT per blocco |
| --- | --- | --- |
| Lento | 4 | 5 |
| Normale | 10 | 15 |
| Veloce | 50 | 35 |
| Molto veloce | 200 blocchi/s a 20 TPS, in lotti | 75 |
| Istantaneo | Inizia senza attesa intenzionale; fino a 750 piazzamenti per tick del server, secondo il budget di tempo del lotto | 150 |

Usa una freccia di piazzamento per un blocco, oppure tieni premuto **Maiusc** e fai clic per dieci. Questo sposta lo schema, non il giocatore. Il limite di piazzamento resta valido.

## Leggere l'anteprima prima di costruire

Chiudere l'elenco materiali aperto dal piazzamento torna alla stessa anteprima, non al menu di avvio del portatile. Usa **Indietro** nella schermata di piazzamento per uscirne.

| Contatore | Cosa succede nella cella |
| --- | --- |
| Da piazzare | Un nuovo blocco entra nel mondo. Include le sostituzioni. |
| Da rimuovere | Il vecchio blocco viene rimosso e la cella resta vuota. |
| Da sostituire | Un vecchio blocco viene scambiato con uno nuovo. È già in **Da piazzare**; non sommarlo di nuovo. |

Tieni premuto il pulsante centrale del mouse per guardarti attorno e usa i normali tasti di movimento e salto. Spostare il giocatore non sposta lo schema. Se ti sei spostato così, **Indietro** chiude l'anteprima invece di riaprire il portatile. Anche uscire dall'area di anteprima di 500 blocchi la chiude. Ciò non estende il raggio di costruzione consentito.

## Modalità di sostituzione

**Sostituisci blocchi** modifica i blocchi esistenti solo dove lo schema piazza qualcosa. **Sostituisci completamente** può anche liberare celle esplicitamente registrate come aria. Una cella omessa da una struttura `.nbt` non è aria esplicita. Un materiale nascosto non viene trasformato in aria. Neppure i blocchi ignorati vengono trasformati in aria.

Entrambe le opzioni di sostituzione possono distruggere blocchi. Leggi la verifica separata prima di confermare la sostituzione completa. Si controllano comunque i blocchi con dati salvati e le posizioni protette. Entrambe le opzioni consentono di rimuovere una cassa singola o un barile semplice e vuoto solo dopo che il server ha verificato l'assenza di oggetti, tabella del bottino, nome personalizzato, lucchetto o altri dati memorizzati. I letti vanilla non occupati possono essere rimossi se entrambe le metà sono incluse nel piano confermato e autorizzate dal server. Tavoli per incantesimi semplici, fari non configurati, campane e sensori di luce diurna sono anche ammessi se privi di dati protetti e non in uso. Casse doppie e altre entità blocco non approvate restano protette. La verifica si ripete prima della rimozione; le posizioni protette restano tali.

[Ordinare un edificio](realty.md) · [Indice della guida](index.md)
