---
navigation:
  parent: "category-mining.md"
  title: "Ferme de minage de base"
  icon: "crypto_economy:basic_mining_rig"
  position: 80
item_ids:
  - "crypto_economy:basic_mining_rig"
---

# Ferme de minage de base

<ItemImage id="crypto_economy:basic_mining_rig" scale="2" />

Commencez avec un GPU fonctionnel. Ajouter des cartes augmente à la fois le taux de hachage de la ferme et l'énergie requise à chaque tick.

Les entonnoirs et tuyaux d'objets compatibles peuvent insérer des GPU fonctionnels depuis toute face, même lorsque la ferme est allumée. Éteignez-la pour extraire un GPU.

## Premier démarrage

1. Alimentez la ferme en FE et placez un GPU fonctionnel dans un emplacement de calcul.
2. Sélectionnez une monnaie et vérifiez le destinataire du versement avant d'activer la machine.
3. Vérifiez la production et l'énergie ensemble. Si la ferme s'arrête régulièrement, vérifiez l'alimentation en FE et le mode redstone.

## Deux exemples sans modifications

| GPU installés | MH/s | FE/t au total |
| --- | --- | --- |
| 1 × RTX 2060 Super | 32 | 120 |
| 6 × CMP 170HX | 1 458 | 4 520 |

## Dimensionner la connexion électrique

Ces totaux incluent déjà la consommation de 20 FE/t du châssis. La réserve par défaut de 35 000 FE stocke de l'énergie ; ce n'est pas la quantité d'énergie que la ferme produit ou nécessite par tick.

## Production horaire nominale du minage

Une monnaie à la fois, alimentation continue, paramètres par défaut, sans amélioration et 20 ticks par seconde. Ces exemples indiquent des monnaies virtuelles, pas des USDT ni des versements garantis.

| Configuration | BTC / heure | ETH / heure |
| --- | --- | --- |
| 1 × RTX 2060 Super | 0,01 | ⅓ |
| 6 × CMP 170HX | 0,455625 | 15,1875 |

<RecipesFor id="crypto_economy:basic_mining_rig" fallbackText="" />


**Minage Netherite :** la ferme de base éligible du propriétaire d'origine contient jusqu'à 96 cartes de vitesse aux paramètres par défaut, au lieu de 64 ; les cartes 65–80 ajoutent chacune 5 points de pourcentage à la consommation de base (orange), et les cartes 81–96 ajoutent chacune 10 points (rouge). La réserve par défaut n'est pas modifiée par les succès. Voir [Succès](achievements.md).

## À lire également

- [Cartes graphiques](gpu.md)
- [Versements miniers](payouts.md)

[Minage et versements](category-mining.md)
