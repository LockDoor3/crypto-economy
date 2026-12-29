---
navigation:
  parent: "category-shop.md"
  title: "Étudier, acheter et vendre"
  icon: "minecraft:emerald"
  position: 120
---

# Étudier, acheter et vendre

<ItemImage id="minecraft:emerald" scale="2" />

Un prix indique ce que coûte un objet. La marque de recherche indique si vous pouvez l'acheter. Ce sont deux vérifications distinctes.

Lorsque Jade est installé sur le client, regarder un bloc affiche juste sous son nom sa valeur en boutique et ton propre statut de recherche (coche verte ou croix rouge). Les blocs sans prix n'affichent pas cette ligne. Dans les paramètres du client, tu peux activer ou désactiver les prix des blocs dans Jade indépendamment des prix hors boutique.

Le solde USDT est affiché intégralement avec séparateurs de milliers jusqu'à mille milliards d'USDT (10^12) inclus ; il n'est abrégé qu'au-delà. Il s'agit uniquement d'un format d'affichage.

## De la recherche à l'achat

1. Trouvez l'objet par nom ou catégorie. Vérifiez le prix unitaire et la marque de recherche.
2. S'il est verrouillé, ouvrez ses conditions d'étude. Les objets ordinaires peuvent accepter une pile complète ou un objet et des frais. Le matériel spécial peut avoir ses propres frais et prérequis.
3. Une fois débloqué, choisissez une quantité et vérifiez le total avant de payer.

Placez tout objet du curseur dans un emplacement avant de lancer un achat, une recherche ou une vente en boutique. Vous pouvez toujours déplacer les objets entre emplacements comme d'habitude.

Un clic simple sur une fiche d'objet étudié achète **un objet dans votre inventaire principal**, pas au curseur. Maj-clic achète jusqu'à une pile, selon les fonds, l'espace et les lots tarifés entiers. Pour choisir une quantité, faites Ctrl-clic sur la fiche ; utilisez-le si un objet ne peut pas avoir un prix en centimes entiers.

## Pourquoi ce prix ?

Le calcul de prix de recettes compare le coût des ingrédients par objet produit, pas seulement par fabrication. La voie valide la moins chère l'emporte, sauf si un prix fixe ou manuel du monde s'applique.

Si un prix unitaire dérivé est inférieur à un centime, aucune offre automatique ni recherche n'est répertoriée pour ce résultat. Un prix fixe explicite ou manuel du monde peut toutefois définir une offre. La boutique mémorise votre catégorie, votre tri et le filtre des objets étudiés uniquement.

## Vendre sans confondre les raccourcis

Placez un objet étudié admissible dans l'emplacement de vente pour une vente manuelle. Maj + clic gauche sur une pile vendable de l'inventaire est un raccourci de vente, pas une façon de la déplacer vers le stockage.

**Que puis-je vendre ?** La vente manuelle, rapide et automatique exige un objet intact. Un GPU ou une cassette minière doit aussi avoir toute sa durabilité interne. Par exemple, une épée enchantée admissible à pleine durabilité se vend exactement au prix de catalogue de l'épée : les enchantements n'ajoutent pas de supplément. L'objet doit déjà avoir un prix, et les autres données, comme un nom personnalisé ou le contenu stocké, doivent toujours correspondre à l'échantillon du catalogue. La recherche utilise ses règles existantes.

## Si une vente est en attente

Si une vente dépasse la limite de solde USDT virtuel, ses objets restent réservés jusqu'à ce que le paiement entier puisse être accepté ; la boutique ne les prend pas une deuxième fois. Une vente interrompue non vérifiable reste en attente. Les échanges suivants dans la boutique de ce joueur attendent la vente en cours ; les autres joueurs et applications ne sont pas verrouillés.

## Réinitialiser la recherche

Un joueur avec commandes de triche activées en solo ou permission opérateur de niveau 2 ou supérieur sur un serveur peut modifier ses propres recherches. `/crypto_economy shop unlearn minecraft:stone` oublie la pierre ; `/crypto_economy shop unlearn *` efface toutes **vos** recherches en boutique. Aucune commande ne vend d'objets ni n'accorde de remboursement. Les autres joueurs conservent leurs recherches.


## Succès et visibilité de la boutique

Le filtre Non étudiés affiche également les objets sans prix. Dans JEI, le masquage groupé à côté des favoris est réversible et conserve les objets masqués manuellement. Désactiver le minage retire GPU, cassettes, fermes, serveurs de minage et améliorations associées de la boutique ; l'historique d'étude est conservé. Pour Netherite Boutique obtenu, la recherche d'une pile ordinaire de 64 exige 16 objets et le supplément des objets individuels vaut un équivalent-objet au lieu de quatre. Les recherches spéciales et prix d'achat/vente restent inchangés. Voir [Succès](achievements.md).

Le ghast desséché est volontairement sans prix dans Minecraft 26.3 ; sa recette ne rétablit pas un prix en boutique.

Les fusées de feu d'artifice ordinaires avec Vol 1, 2 et 3 ont des prix distincts basés sur les ingrédients réels de la recette ; leur recherche est commune. Les fusées à effets d'explosion ou données personnalisées non correspondantes ne sont pas échangées.

Ouvre l’historique pour voir les transactions confirmées de la boutique. Tout réunit achats et ventes ; chaque sens conserve jusqu’à 100 groupes. Les transactions ayant le même identifiant d’objet et le même sens pendant les 60 secondes fixes suivant la première transaction sont regroupées avec des quantités et des montants exacts. Les paiements restent immédiats. Des données anciennes ou indisponibles peuvent rendre l’historique incomplet.

## À lire également

- [Interfaces de marché](market.md)

[Boutique et automatisation](category-shop.md)
