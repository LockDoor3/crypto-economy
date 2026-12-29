---
navigation:
  parent: "category-exchange.md"
  title: "Portefeuille simple : acheter et vendre des monnaies"
  icon: "minecraft:gold_ingot"
  position: 140
---

# Portefeuille simple : acheter et vendre des monnaies

<ItemImage id="minecraft:gold_ingot" scale="2" />

Le solde USDT est affiché intégralement avec séparateurs de milliers sous 10^25 USDT ; à partir de ce seuil, il peut être abrégé. Il s'agit uniquement d'un format d'affichage.

## Votre première transaction spot

1. Ouvrez l'ordinateur et choisissez **Portefeuille**. Appuyez sur **Acheter** et sélectionnez une monnaie disponible à l'achat. Sélectionner une ligne de monnaie dans le portefeuille ouvre plutôt son graphique ; aucun ordre n'est placé.

2. Saisissez le montant à dépenser en USDT virtuels ou la quantité de monnaie sélectionnée que vous souhaitez acheter. L'autre champ s'actualise au cours actuel. Vérifiez les deux chiffres, puis appuyez sur **Acheter**.

3. Pour vendre, retournez dans **Portefeuille → Vendre** et sélectionnez la monnaie. Saisissez la quantité à vendre et vérifiez le total USDT avant d'appuyer sur **Vendre**. Seul le solde disponible peut être vendu. Retrouvez vos transactions dans **Historique → Spot**.


## Lire le portefeuille

**Valeur totale du portefeuille** comprend les USDT virtuels et les avoirs pouvant être valorisés. Si une cotation manque, l'avoir est exclu du sous-total jusqu'au retour du prix ; les monnaies n'ont pas disparu. Le total est toujours affiché en entier, avec séparateurs de milliers et sans abréviation d'unité. La variation sur une heure est un chiffre distinct. Un tiret indique qu'aucune comparaison adéquate n'est disponible.

Les monnaies épinglées restent en haut dans le portefeuille et la liste Acheter. Vendre n'affiche que les monnaies ayant un solde disponible positif, même si une monnaie masquée est épinglée. Ouvrez une monnaie pour consulter son graphique (jour, semaine, mois ou année) ou l'épingler. **Envoyer** ouvre un transfert vers un autre joueur, pas une vente.


Cliquez sur l'icône ou le texte du prix dans l'en-tête du graphique en mode simple pour ouvrir la même boîte d'informations de monnaie que le bouton Info de la vue avancée. Cela ne déclenche aucune transaction et ne change pas l'épingle.

## Changer de vue

Choisissez **Paramètres → Vue avancée** pour les ordres à cours limité et contrats à terme. Les deux vues utilisent le même portefeuille virtuel et le même historique. Les achats spot n'utilisent aucun levier.

L'interface mémorise la navigation, les périodes du graphique et les contrôles d'ordre. Les montants saisis et les transactions non envoyées ne sont pas repris automatiquement.


## Récompense des succès de la bourse

Le succès Netherite Bourse obtenu supprime les frais des transferts entre joueurs du propriétaire et augmente son plafond personnel de levier à terme de 125× à 150×. Les transferts normaux utilisent des frais de 2 % (arrondis vers le bas selon la précision de l'actif) ; la récompense ne change pas les prix de trading ni les frais des autres joueurs. Voir [Succès](achievements.md).

Les cotations crypto en direct sont activées par défaut sur le serveur. Une brève panne de transport conserve les prix déjà confirmés pendant la fenêtre de fraîcheur configurée au maximum (10 secondes par défaut, limite comprise). Les paires spot peu actives peuvent être reconfirmées par une nouvelle observation officielle ayant le même ID et prix de dernière transaction. Les contrats à terme conservent le prix réel de la dernière transaction grâce à un instantané vérifié du fournisseur et exigent toujours un prix de référence indépendamment récent. L'heure de la transaction d'origine est conservée. Une réponse échouée, périmée ou contradictoire ne peut pas renouveler une confirmation. Les paires suspendues et confirmations expirées ne peuvent pas autoriser d'ordres ; les derniers prix acceptés ou les prix de référence embarqués restent alors purement informatifs. Un nouveau monde hors réseau utilise les prix de référence embarqués jusqu'au rétablissement des données en direct. Après deux confirmations récentes du flux spot, les ordres en direct en attente sont examinés même si le prix reste inchangé. Les réponses tardives ne peuvent pas remplacer des prix acceptés plus récents. Un administrateur peut explicitement désactiver les cotations en direct pour les achats et ventes spot ordinaires à prix fixes ; les ordres spot avancés et les contrats à terme restent indisponibles.

Le mod ne demande les métadonnées spot que pour les 20 monnaies prises en charge, compresse les réponses de marché et limite le temps d'attente réseau. Un délai de transport dépassé ou une réinitialisation de connexion peut provoquer un basculement unique vers un autre hôte spot officiel Binance ; les restrictions du fournisseur, limitations de débit, réponses invalides et requêtes annulées ne déclenchent jamais ce basculement. Un basculement réussi conserve la source officielle de prix pour la session en cours.

Lors d'une connexion temporairement gelée, l'historique des bougies déjà chargé reste visible dans le même portefeuille ouvert. La monnaie, le marché, l'intervalle et la position de défilement sélectionnés sont conservés. Aucune nouvelle bougie n'est inventée ; le chargement de l'historique reprend après le rétablissement. Désactiver explicitement les cotations en direct conserve le comportement actuel à prix fixes.

## À lire également

- [Spot : échanger des monnaies au marché ou à cours limité](exchange_spot.md)
- [Contrats à terme : ouvrir et fermer une position](exchange_futures.md)
- [Portefeuille : fonds disponibles, réserves et positions](exchange_portfolio.md)
- [Historique : retrouver une transaction](exchange_history.md)
- [Versements miniers](payouts.md)

[Guide du portefeuille](category-exchange.md)
