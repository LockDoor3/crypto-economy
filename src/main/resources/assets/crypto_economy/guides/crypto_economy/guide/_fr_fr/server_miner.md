---
navigation:
  parent: "category-mining.md"
  title: "Serveur de minage"
  icon: "crypto_economy:server_mining_rig"
  position: 90
item_ids:
  - "crypto_economy:server_mining_rig"
---

# Serveur de minage

<ItemImage id="crypto_economy:server_mining_rig" scale="2" />

Chacune des six baies serveur reçoit une cassette 170HX. Commencez par une baie ; un serveur complet nécessite six fois l'alimentation de calcul, plus la même consommation du châssis.

Les entonnoirs et tuyaux d'objets compatibles peuvent insérer des cassettes fonctionnelles sur toute face de chaque moitié du serveur, même lorsqu'il est allumé. Éteignez le serveur pour extraire une cassette.

## Mettre le serveur en service

1. Si vous l'achetez en boutique, étudiez la ferme de minage de base avant la recherche du serveur. Le prix d'achat et les frais de recherche sont distincts.
2. Fournissez des FE, insérez une cassette fonctionnelle puis choisissez une monnaie et un destinataire de versement.
3. Démarrez le minage. Si l'ajout d'une cassette arrête la production, vérifiez le débit FE/t que votre alimentation peut fournir.

## Charge par défaut, sans améliorations

| Baies utilisées | MH/s | FE/t au total |
| --- | --- | --- |
| 1 / 6 | 729 | 2 270 |
| 6 / 6 | 4 374 | 13 520 |

## Ne pas confondre les unités

Le stockage d'énergie par défaut est de 150 000 FE, indépendamment des succès et des améliorations. Le taux de hachage mesure la vitesse de minage, pas le revenu USDT : la machine produit la monnaie sélectionnée.

## Production horaire nominale du minage

Une monnaie à la fois, alimentation continue, paramètres par défaut, sans amélioration et 20 ticks par seconde. Ces exemples indiquent des monnaies virtuelles, pas des USDT ni des versements garantis.

| Configuration | BTC / heure | ETH / heure |
| --- | --- | --- |
| 1 × cassette 170HX | 0,2278125 | 7,59375 |
| 6 × cassettes 170HX | 1,366875 | 45,5625 |

<RecipesFor id="crypto_economy:server_mining_rig" fallbackText="" />


**Minage Netherite :** le serveur du propriétaire d'origine contient jusqu'à 128 cartes de vitesse aux paramètres par défaut, au lieu de 96 ; les cartes supplémentaires continuent à augmenter la demande énergétique. Voir [Succès](achievements.md).

## À lire également

- [Cassettes serveur](cassette.md)
- [Versements miniers](payouts.md)

[Minage et versements](category-mining.md)
