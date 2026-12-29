---
navigation:
  parent: "category-mining.md"
  title: "Versements miniers"
  icon: "minecraft:gold_nugget"
  position: 110
---

# Versements miniers

<ItemImage id="minecraft:gold_nugget" scale="2" />

Un mineur produit une monnaie sélectionnée pour son destinataire choisi. La monnaie minée n'est pas automatiquement vendue contre des USDT.

Chaque mineur copié obtient sa propre identité minière. Le travail impayé copié n'est pas compté à nouveau ; matériel, usure et réglages sont conservés. Un déplacement normal du bloc conserve la période inachevée d'origine si elle correspond à l'enregistrement serveur.

## Lire l'écran de versements

| Montant | Signification |
| --- | --- |
| Produit | Total de monnaie générée |
| Versé | Déjà crédité au destinataire |
| Produit − versé | Montant encore en attente de crédit |

## Lorsque le solde ne change pas

1. Sur la machine, vérifiez la monnaie sélectionnée et le destinataire. Sur l'ordinateur, recherchez la même monnaie dans Versements miniers.
2. Attendez une période de minage complète : 1 200 ticks de jeu actifs représentent environ une minute à 20 TPS. Un monde en pause ou lent prend plus de temps réel.
3. Comparez produit et versé, puis vérifiez le solde de la monnaie, pas celui des USDT. Pour obtenir des USDT, vendez la monnaie sur Spot.

Si **Produit** dépasse **Versé**, certaines monnaies peuvent encore appartenir à une période de minage ouverte. Si le crédit d'une période terminée échoue, le mineur met le crédit impayé en file pour une nouvelle tentative après 600 ticks du monde (environ 30 secondes à 20 TPS). Consultez [l'historique des transactions](exchange_history.md) du même destinataire plutôt que de compter un montant en attente comme disponible.

## Paramètres de minage serveur

Dans **Paramètres serveur → Minage**, le multiplicateur de versement est de 1× par défaut et peut aller de 0,1× à 100×. Il affecte les nouvelles monnaies accumulées par tous les mineurs, pas la consommation, l'usure, les améliorations de vitesse ou d'efficacité ni la production déjà accumulée. Désactiver le minage arrête l'accumulation, la consommation de FE et l'usure, et bloque les nouveaux échanges et recherches de matériel minier. La réactivation conserve les composants installés, les recherches précédentes et les crédits en attente.

## Exemple : une monnaie, une heure

Aux paramètres par défaut avec alimentation continue, une RTX 2060 Super à 32 MH/s produit nominalement 0,01 BTC par heure. L'ASIC à 96 MH/s produit nominalement trois fois plus : 0,03 BTC. La production réelle varie.


## Succès de minage

Seuls les versements confirmés font progresser les succès du minage. La valeur USDT est fixée au cours du paiement ; les variations ultérieures de la bourse ne la réévaluent pas. Les anciens versements dont le cours n'a pas été enregistré ne reçoivent pas de valeur USDT inventée. Voir [Succès](achievements.md).

## À lire également

- [Bourse crypto](exchange.md)

[Minage et versements](category-mining.md)
