---
navigation:
  parent: "category-realty.md"
  title: "Erreurs de construction"
  icon: "minecraft:barrier"
  position: 40
---

# Erreurs de construction

<ItemImage id="minecraft:barrier" scale="2" />

**Fichier manquant ou illisible :** ouvrez le dossier des schémas de l'instance actuelle, décompressez le fichier, vérifiez son format et actualisez. Un fichier ou schéma trop volumineux peut être refusé à la lecture.

**Site bloqué :** déplacez l'aperçu vers un terrain généré et chargé, dans le rayon autorisé et les limites du monde. Éloignez-vous si l'aperçu croise votre personnage. Le mod vérifie les positions occupées, les blocs protégés et le stockage avant de construire.

**Matériaux ou fonds :** les matériaux non étudiés en boutique apparaissent comme manquants, mais n'empêchent pas la commande. Étudiez-les pour poursuivre leur placement. Pour les blocs admissibles sans prix, fournissez l'objet correspondant ou masquez le matériau. Si le devis a changé, rouvrez-le ou actualisez-le et vérifiez le nouveau total avant confirmation. Un autre travail actif peut également bloquer le nouveau.

**Limites de taille :** les valeurs par défaut sont de 5 000 000 modifications de blocs, 10 000 000 cellules inspectées sur le site et 5 000 000 cellules importées, air compris. Les paramètres serveur peuvent les augmenter jusqu'à 250 000 000 / 500 000 000 / 50 000 000. Fichier compressé et NBT décodé : 16 / 256 Mio par défaut, pouvant être augmentés à 1 024 / 16 384 Mio. Les limites effectives dépendent de la mémoire JVM. La portée de placement depuis le point d'achat reste de 500 blocs au maximum.

**Construction en attente :** vérifiez dans **Mes constructions** une éventuelle pause manuelle, la présence de joueurs et les chunks chargés. Cliquez sur **En attente de matériaux** ou ouvrez **Matériaux manquants** depuis la commande active. Utilisez **Prendre dans l'inventaire** avec des objets ordinaires correspondants pour remplir la quantité réservée / requise, ou choisissez explicitement de continuer sans la quantité manquante. Transporter les objets ne réapprovisionne pas la réserve, et le mod ne les achète pas automatiquement.

**Bloqué ou en attente de stock :** un bloc inattendu suspend la commande active sans rembourser ni consommer ce placement. Rétablissez le site confirmé pour reprendre ou annulez explicitement. Le propriétaire reçoit une notification privée dans le chat du jeu, et non une annonce publique. L'achèvement réussi affiche toujours le nom du bâtiment et son coût avec le son prévu, sans message d'achèvement dans le chat.

**Récupération requise :** si un enregistrement de matériau ou de placement restauré ne peut pas être vérifié, la commande garde sa place dans l'unique emplacement de construction actif du monde. Elle ne continue pas à placer des blocs et n'émet pas de remboursement automatique. Ce n'est pas une pause manuelle : ne placez pas de deuxième commande et ne supprimez pas la première. Conservez la sauvegarde du monde pour l'administrateur.

**Désactivé sur le serveur :** le bouton Immobilier indisponible reflète le paramètre serveur, pas un problème de solde. Un opérateur peut vérifier `/crypto_economy settings realty` ; ajoutez `on` ou `off` pour le modifier. Désactiver l'accès n'annule pas les commandes acceptées. Avec les JAR client et serveur correspondants, activer Immobilier permet l'importation de schémas locaux via une géométrie canonique limitée ; les permissions et limites serveur restent applicables.

## Lire la notification de pause

La notification privée du chat identifie la cause réelle plus précisément que le statut général « bloc gênant ». Un obstacle vivant inclut son nom/type, ses coordonnées réelles et celles du bloc prévu ; éloignez l'entité. Une notification de support manquant indique le bloc attaché et la position du support nécessaire. Si le support correspond à un autre placement prévu, la construction ordonne d'abord les dépendances impayées sans modifier la partie déjà payée. Si le support manque après la fin de son placement, rétablissez-le si le plan le permet, plutôt que de casser des blocs sans rapport. Un support cyclique ou non étudié reste en pause sans nouveaux frais. L'eau et la lave en mouvement n'ont pas besoin d'être déblayées ; les sources réelles, les contenus protégés et les cellules confirmées modifiées restent protégés. Sauvegardez le monde avant de remplacer une version du mod : une commande active peut enregistrer un nouveau point de sauvegarde d'ordre des dépendances qu'une ancienne version ne comprend pas. Le message est limité en fréquence ; un travail suspendu conserve son point de sauvegarde et ses fonds réservés. Ne forcez jamais la suppression de blocs ni l'abandon du point de sauvegarde pour contourner la vérification.

Si le placement d'une source d'eau dans une ancienne commande est bloqué par du magma ou du sable des âmes à côté d'un piston collant, le mécanisme a pu déplacer son propre bloc dans la future colonne d'eau. Ne retirez pas le bloc à l'aveugle : il peut s'agir d'une partie payée de l'ascenseur. Les nouvelles commandes différeront le mouvement de leurs propres pistons nouvellement installés ; elles ne modifient pas rétroactivement une ancienne commande acceptée. Un journal de placement de pistons non vérifiable suspend la nouvelle commande plutôt que de supposer la propriété des blocs.

[Commander un bâtiment](realty.md) · [Sommaire du guide](index.md)
