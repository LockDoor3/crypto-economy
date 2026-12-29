---
navigation:
  parent: "category-games.md"
  title: "Plinko"
  icon: "minecraft:slime_ball"
  position: 230
---

# Plinko

<ItemImage id="minecraft:slime_ball" scale="2" />

Plinko règle une chute selon l'emplacement inférieur où termine le jeton. L'étiquette de l'emplacement indique son facteur de versement.

## Lâcher un jeton

1. Définissez la mise virtuelle, le nombre de rangées et le niveau de risque. Vérifiez les facteurs affichés dans les emplacements du bas pour cette configuration.
2. Lancez la chute. Le trajet du jeton est une animation ; son emplacement final règle le tour.
3. Comparez le résultat affiché à la mise et vérifiez le tour réglé dans Historique.

## Lire le versement d'un emplacement

Pour un jeton, un facteur inférieur à 1 rend moins que sa mise, 1 rend le montant misé et un facteur supérieur à 1 rend davantage. L'option 100 billes lance un lot et débite la mise pour 99 billes.

Les jetons individuels utilisent toujours l'intervalle de 200 ms existant, avec jusqu'à 30 jetons individuels en vol. Le délai partagé configuré des jeux d'argent commence seulement après le règlement du dernier jeton de la série ; il n'interrompt pas une série active.

## À lire également

[Fonctionnement des jeux](games.md)

[Jeux](category-games.md)
