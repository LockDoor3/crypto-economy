---
navigation:
  parent: "category-hardware.md"
  title: "Cartes d'amélioration"
  icon: "crypto_economy:upgrade_energy"
  position: 60
item_ids:
  - "crypto_economy:upgrade_energy"
  - "crypto_economy:upgrade_muffling"
  - "crypto_economy:upgrade_speed"
---

# Cartes d'amélioration

<Row>
  <ItemImage id="crypto_economy:upgrade_energy" scale="2" />

  <ItemImage id="crypto_economy:upgrade_muffling" scale="2" />

  <ItemImage id="crypto_economy:upgrade_speed" scale="2" />
</Row>

Les cartes d'amélioration modifient une machine existante. Elles ne remplacent pas le GPU ou la cassette nécessaire à la production d'une ferme.

## Choisir l'amélioration adaptée au problème

| Carte | Choisissez-la quand… |
| --- | --- |
| Vitesse | Vous avez de l'énergie disponible et souhaitez produire davantage |
| Efficacité | La consommation énergétique est une contrainte |
| Insonorisation | Vous souhaitez un fonctionnement plus silencieux |

Avec les paramètres serveur par défaut, chaque carte de vitesse ajoute 2 % du taux de hachage de base. Les fermes de base et ASIC acceptent jusqu'à 64 cartes ; le serveur de minage jusqu'à 96. Sur les trois machines, les cartes 65–80 ajoutent chacune 5 points de pourcentage au multiplicateur de consommation de base (orange), et les cartes 81 et suivantes ajoutent chacune 10 points (rouge). Chaque carte donne toujours le même gain de taux de hachage configuré. Jusqu'à 16 cartes d'efficacité réduisent la consommation par incréments configurés (2 % par défaut).

## Installer une pile à la main

Tenez les cartes et faites Maj + clic droit sur une ferme de base, un serveur de minage ou un ASIC, même en fonctionnement. Seul le nombre de cartes qui tient dans la machine est inséré ; le reste reste dans votre main.

## Avant d'ajouter davantage de vitesse

Vérifiez d'abord les FE disponibles et l'usure des modules. Comparez la demande affichée avant et après la modification ; un réglage de vitesse supérieur sert peu si l'alimentation se coupe constamment.

<RecipesFor id="crypto_economy:upgrade_energy" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_muffling" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_speed" fallbackText="" />


## Capacité Netherite

Avec les limites par défaut, le succès Netherite Minage obtenu par le propriétaire d'origine augmente la ferme de base et l'ASIC de 64 à 96 cartes de vitesse, et le serveur de minage de 96 à 128. La propriété est enregistrée lors du premier placement de la machine et survit à son retrait, réinstallation ou transfert ordinaires. Les batteries fixes par défaut sont de 35 000 / 20 000 / 150 000 FE pour Base / ASIC / Serveur, indépendamment du bonus. Voir [Succès](achievements.md).

## À lire également

- [ASIC ROCK](asic.md)

[Matériel](category-hardware.md)
