---
navigation:
  parent: "category-realty.md"
  title: "Importer un schéma"
  icon: "minecraft:paper"
  position: 10
---

# Importer un schéma

<ItemImage id="minecraft:paper" scale="2" />

Ouvrez **Immobilier** sur l'ordinateur en solo, en LAN ou sur un serveur dédié exécutant la même version du mod. Sélectionnez **Dossier** pour ouvrir `schematics/crypto_economy` sur votre client. Pour les mondes partagés, seule la géométrie canonique limitée des blocs est envoyée ; le serveur valide votre accès, le site et le prix. Les transferts distants sont limités à 32 Mio compressés et 256 Mio décodés, au plus 16 777 216 cellules après allocation mémoire (ou des limites serveur et mémoire plus basses).

Copiez le fichier décompressé dans ce dossier puis sélectionnez **Actualiser**. Fichiers pris en charge : `.litematic`, `.schem` (Sponge), `.schematic` (ancien Java MCEdit Alpha) et `.nbt` (structure Java). Le ZIP n'est pas importé.

Le catalogue affiche le format détecté, les dimensions et un aperçu. Des fichiers portant le même nom peuvent contenir des blocs différents.

Seule la grille des blocs est importée. Les entités, les ticks planifiés et les données des entités de blocs (NBT) ne sont pas copiés. Ainsi, un tonneau rempli d'objets dans le schéma sera construit vide. Le fichier original n'est pas modifié. Certains pots de fleurs des anciens fichiers `.schematic` peuvent rester vides si la plante n'est pas reconnue. Un état moderne `potted_*` conserve la plante. Les états restreints comme les têtes de piston, pistons mobiles, bedrock, barrières et blocs de commande sont omis et ne deviennent pas des cellules à déblayer. Les colonnes de bulles sont importées comme de l'eau et les colonnes existantes correspondent aux sources d'eau ordinaires. Les nouveaux plans omettent les liquides qui coulent ou tombent sans transformer ces cellules en travaux de démolition ; les structures précèdent les sources de liquide, puis les plantes aquatiques sont placées après les sources. Le fil de redstone commence à une puissance de 0. Minecraft recalcule les états de redstone actifs sans changer leur orientation, délai ou mode.

L'importation ignore le décalage d'origine du placement. Le centre inférieur du schéma apparaît initialement un bloc au-dessus de l'ordinateur ; vous pouvez le déplacer ou le tourner avant de construire. Pour les schémas multirégions, les régions conservent leurs positions relatives.

## Liquides, rails et supports

Le NBT brut et les fichiers Litematic/NBT compressés GZIP sont pris en charge. Cette version (26.3) vérifie la DataVersion Litematic par rapport à la version Minecraft en cours. Les autres formats conservent leurs propres limites prises en charge ; les fichiers plus récents ne sont pas automatiquement compatibles.

L'eau et la lave qui coulent ou tombent sont exclues des nouveaux plans, listes de matériaux et déblaiements. La structure sèche précède les sources, puis les plantes aquatiques ; les colonnes de bulles comptent comme de l'eau. Les blocs attachés et rails respectent les supports et l'orientation prévue ; les blocs attachés véritablement sans support des nouvelles commandes sont ignorés sans utilisation de matériau ni facturation. Voir [Erreurs de construction](realty_errors.md).

Le feu ordinaire et le feu des âmes peuvent être importés et placés après leurs supports et les liquides. Étudiez d'abord le briquet : chaque flamme coûte exactement 0,01 USDT en matériaux, en plus de la main-d'œuvre de placement. La liste des matériaux affiche l'icône du briquet ; l'outil lui-même n'est pas consommé. Les supports existants invalides provoquent une pause sûre. Le feu vanilla peut se propager ou s'éteindre selon les règles du monde ; l'allumage de construction ne crée pas automatiquement de portail du Nether. Les commandes précédemment confirmées conservent leur liste de blocs d'origine.

Les ID de blocs inconnus de mods absents dans un schéma pris en charge sont des cellules protégées : elles sont répertoriées mais ne sont jamais placées, facturées ou utilisées comme cibles de déblaiement, même en mode Intégral. Cela n'étend pas la DataVersion prise en charge. Les schémas sans bloc plaçable sont refusés ; les anciens ID numériques MCEdit inconnus ne sont jamais devinés. Pour les torches murales et blocs attachés similaires, les supports prévus sont automatiquement placés d'abord ; si aucun support valide n'existe ni n'est prévu, le bloc attaché impossible est ignoré sans frais ni objet abandonné et le reste de la commande continue.

Pour les nouvelles commandes, Immobilier journalise les pistons qu'il installe réellement et diffère leur mouvement jusqu'à la fin ou l'annulation de la construction. Cela permet de placer la source d'eau avant qu'un nouveau piston puisse pousser du magma ou du sable des âmes dans sa colonne. Les pistons préexistants ou non liés ne sont pas désactivés ; les mécanismes différés sont revérifiés à l'aide des mises à jour d'alimentation Minecraft ordinaires quand les chunks environnants sont chargés. Les anciennes commandes acceptées conservent leur plan et comportement d'origine.

[Commander un bâtiment](realty.md) · [Sommaire du guide](index.md)
