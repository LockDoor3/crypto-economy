---
navigation:
  parent: "category-realty.md"
  title: "Errori di costruzione"
  icon: "minecraft:barrier"
  position: 40
---

# Errori di costruzione

<ItemImage id="minecraft:barrier" scale="2" />

**File mancante o illeggibile:** apri la cartella schemi dell'istanza corrente, estrai il file, controllane il formato e aggiorna. Un file o schema sovradimensionato può essere rifiutato durante la lettura.

**Sito bloccato:** sposta l'anteprima su terreno generato, caricato, entro il raggio consentito e il confine del mondo. Spostati se l'anteprima interseca il tuo personaggio. La mod controlla posizioni occupate, blocchi protetti e stoccaggio prima di costruire.

**Materiali o fondi:** i materiali del negozio non ricercati appaiono come mancanti, ma non impediscono l'ordine. Ricercali per continuare i piazzamenti. Per blocchi idonei senza prezzo, fornisci l'oggetto corrispondente o nascondi il materiale. Se la stima è cambiata, riaprila o aggiornala e controlla il nuovo totale prima di confermare. Un altro lavoro attivo può bloccarne uno nuovo.

**Limiti di dimensione:** valori predefiniti di 5.000.000 modifiche ai blocchi, 10.000.000 celle del sito controllate e 5.000.000 celle importate inclusa aria. Le impostazioni del server possono aumentare i limiti a 250.000.000 / 500.000.000 / 50.000.000. Il file compresso e l'NBT decodificato hanno valori predefiniti di 16 / 256 MiB e possono essere aumentati a 1.024 / 16.384 MiB. I limiti effettivi dipendono dall'heap JVM. Il raggio di piazzamento dal punto d'acquisto è comunque massimo 500 blocchi.

**Costruzione in attesa:** controlla **Le mie costruzioni** per pausa manuale, presenza di giocatori e chunk caricati. Fai clic su **In attesa di materiali**, o apri **Materiali mancanti** dall'ordine attivo. Usa **Prendi dall'inventario** con oggetti ordinari corrispondenti per colmare la quantità riservata / richiesta, o continua esplicitamente senza la quantità mancante. Portare gli oggetti da solo non rifornisce la riserva, e la mod non li compra automaticamente.

**Bloccata o in attesa di scorte:** un blocco imprevisto sospende l'ordine attivo senza rimborsare o consumare quel piazzamento. Ripristina il sito confermato per riprendere, o annulla esplicitamente. Il proprietario dell'ordine riceve una notifica chat privata nel gioco, non un annuncio generale. Il completamento riuscito mostra ancora il nome e il costo dell'edificio con il relativo suono, senza un messaggio chat di completamento.

**Recupero richiesto:** se un record di materiale o piazzamento ripristinato non può essere verificato, l'ordine mantiene il suo posto nell'unico slot di costruzione attiva del mondo. Non continua a piazzare blocchi né emette un rimborso automatico. Non è una pausa manuale: non inviare un secondo ordine o eliminare il primo. Conserva il backup del mondo per l'amministratore.

**Disabilitato sul server:** il pulsante Immobili non disponibile riflette l'impostazione del server, non un problema di saldo. Un operatore può controllare `/crypto_economy settings realty`; aggiungi `on` o `off` per cambiarla. Disabilitare l'accesso non annulla gli ordini accettati. Con JAR client e server corrispondenti, abilitare Immobili consente l'importazione locale degli schemi tramite geometria canonica limitata; permessi e limiti del server rimangono validi.

## Leggere la notifica di pausa

La notifica chat privata identifica la vera causa più precisamente dello stato generico «blocco di ostacolo». Un'entità vivente di ostacolo include nome/tipo, coordinate effettive e coordinate del blocco previsto; sposta l'entità. Una notifica di supporto mancante identifica l'elemento collegato e la posizione di supporto richiesta. Se il supporto è un altro piazzamento previsto, la costruzione ordina prima le dipendenze non pagate senza cambiare il prefisso pagato esistente. Se il supporto manca dopo averne completato il piazzamento, ripristinalo se consentito dal piano anziché rompere blocchi non correlati. Un supporto ciclico o non ricercato resta sospeso senza nuovi addebiti. Acqua/lava in movimento non richiede rimozione; le vere sorgenti, i contenuti protetti e le celle confermate modificate restano protetti. Esegui un backup del mondo prima di sostituire una build della mod: un ordine attivo può registrare un nuovo checkpoint dell'ordine delle dipendenze e una build precedente potrebbe non capirlo. Il messaggio ha un limite di frequenza; un lavoro sospeso mantiene il checkpoint e i fondi riservati. Non forzare mai la rimozione dei blocchi o scartare il checkpoint per aggirare la verifica.

Se il piazzamento di una sorgente d'acqua in un ordine precedente è bloccato da magma o sabbia delle anime accanto a un pistone appiccicoso, il meccanismo potrebbe aver spostato il proprio blocco nella futura colonna d'acqua. Non rimuovere il blocco alla cieca: potrebbe essere una parte pagata dell'ascensore. I nuovi ordini rinviano i propri pistoni appena installati; non modificano retroattivamente un ordine precedente accettato. Un registro di piazzamento dei pistoni non verificabile sospende il nuovo ordine anziché ipotizzare la proprietà del blocco.

[Ordinare un edificio](realty.md) · [Indice della guida](index.md)
