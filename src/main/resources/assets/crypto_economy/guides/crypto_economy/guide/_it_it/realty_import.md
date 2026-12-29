---
navigation:
  parent: "category-realty.md"
  title: "Importare uno schema"
  icon: "minecraft:paper"
  position: 10
---

# Importare uno schema

<ItemImage id="minecraft:paper" scale="2" />

Apri **Immobili** sul portatile in giocatore singolo, LAN o un server dedicato con la stessa versione della mod. Seleziona **Cartella** per aprire `schematics/crypto_economy` sul client. Nei mondi condivisi, viene trasmessa solo la geometria canonica limitata dei blocchi; il server convalida accesso, sito e prezzo. I trasferimenti remoti sono limitati a 32 MiB compressi e 256 MiB decodificati, massimo 16.777.216 celle dopo il budget di memoria (o limiti server/heap inferiori).

Copia il file estratto in quella cartella e seleziona **Aggiorna**. File supportati: `.litematic`, `.schem` (Sponge), `.schematic` (Java MCEdit Alpha legacy) e `.nbt` (struttura Java). Non viene importato un file ZIP.

Il catalogo mostra formato rilevato, dimensioni e anteprima. I file con lo stesso nome possono contenere blocchi diversi.

Viene importata solo la griglia dei blocchi. Entità, tick programmati e dati delle entità blocco (NBT) non vengono copiati. Ad esempio, un barile con oggetti nello schema viene costruito vuoto. Il file originale non viene modificato. Alcuni vasi di fiori di file `.schematic` legacy possono restare vuoti se la pianta non è riconosciuta. Uno stato moderno `potted_*` conserva la pianta. Gli stati soggetti a restrizioni, come teste di pistone, pistoni in movimento, roccia madre, barriere, blocchi di comando, vengono omessi e non diventano celle di rimozione. Le colonne di bolle vengono importate come acqua e le colonne di bolle esistenti corrispondono a normali sorgenti d'acqua. I nuovi piani omettono il liquido in movimento e in caduta senza trasformare le celle in lavoro di demolizione; le strutture precedono le sorgenti di liquido e le piante acquatiche vengono piazzate dopo le sorgenti. La polvere di redstone parte a potenza 0. Minecraft ricalcola gli stati redstone in tempo reale senza cambiare orientamento, ritardo o modalità.

L'importazione scarta l'offset di piazzamento originale. Il centro inferiore dello schema appare inizialmente un blocco sopra il portatile; puoi spostarlo o ruotarlo prima di costruire. Per gli schemi a più regioni, le regioni mantengono le posizioni relative.

## Liquidi, binari e supporti

Sono supportati NBT grezzo e Litematic/NBT compressi GZIP. Questa build (26.3) verifica la DataVersion Litematic rispetto alla versione Minecraft in esecuzione. Gli altri formati mantengono i propri limiti supportati; i file più recenti non sono automaticamente compatibili.

Acqua e lava in movimento o in caduta sono escluse da nuovi piani, elenchi materiali e rimozione. La struttura asciutta precede le sorgenti, poi le piante acquatiche; le colonne di bolle contano come acqua. Elementi collegati e binari rispettano il supporto e l'orientamento previsto; gli elementi realmente senza supporto dei nuovi ordini vengono saltati senza consumo di materiale o addebito. Vedi [Errori di costruzione](realty_errors.md).

Fuoco normale e fuoco delle anime possono essere importati e piazzati dopo i relativi blocchi di supporto e liquidi. Ricerca prima l'acciarino: ogni fiamma costa esattamente 0,01 USDT in materiali, oltre alla manodopera del piazzamento. L'elenco materiali mostra l'icona dell'acciarino; lo strumento stesso non viene consumato. Supporti esistenti non validi sospendono in sicurezza. Il fuoco vanilla può diffondersi o spegnersi secondo le regole del mondo; l'accensione in costruzione non crea automaticamente un portale del Nether. Gli ordini precedentemente confermati conservano il loro elenco originale di blocchi.

Gli ID blocco sconosciuti di mod mancanti in uno schema supportato sono celle protette: vengono elencati ma non vengono mai piazzati, addebitati o usati come bersagli di rimozione, nemmeno in modalità Completa. Questo non estende la DataVersion supportata. Schemi privi di blocchi piazzabili vengono rifiutati, e gli ID numerici MCEdit legacy sconosciuti non vengono mai ipotizzati. Per torce a muro e elementi simili, i supporti previsti vengono automaticamente piazzati per primi; quando nessun supporto valido esiste o è previsto, l'elemento impossibile viene saltato senza addebiti o rilascio di oggetti e il resto dell'ordine continua.

Per i nuovi ordini, Immobili registra i pistoni effettivamente installati e ne rinvia il movimento finché la costruzione non finisce o viene annullata. Questo consente di piazzare l'acqua sorgente prima che un nuovo pistone possa spingere magma o sabbia delle anime nella sua colonna. I pistoni preesistenti o non correlati non vengono disabilitati, e i meccanismi rinviati vengono ricontrollati tramite normali aggiornamenti di potenza Minecraft quando i chunk circostanti sono caricati. Gli ordini precedenti accettati conservano piano e comportamento originali.

[Ordinare un edificio](realty.md) · [Indice della guida](index.md)
