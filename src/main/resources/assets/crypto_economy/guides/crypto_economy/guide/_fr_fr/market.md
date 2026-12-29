---
navigation:
  parent: "category-shop.md"
  title: "Interfaces de marché"
  icon: "crypto_economy:market_interface"
  position: 130
item_ids:
  - "crypto_economy:market_interface"
  - "crypto_economy:advanced_market_interface"
  - "crypto_economy:me_market_interface"
---

# Interfaces de marché

Avec Jade, qui est facultatif, viser une interface de marché, une interface ME, une ferme de minage de base, un mineur ASIC ou une moitié d'un serveur de minage possédé affiche en vert le propriétaire réel du bloc. Il ne s'agit pas du destinataire du versement minier. Le mod fonctionne aussi sans Jade.

<Row>
  <ItemImage id="crypto_economy:market_interface" scale="2" />

  <ItemImage id="crypto_economy:advanced_market_interface" scale="2" />

  <ItemImage id="crypto_economy:me_market_interface" scale="2" />
</Row>

Une interface de marché achète du stock pour son propriétaire et vend les marchandises d'entrée admissibles. Son échantillon indique quoi acheter ; l'échantillon lui-même n'est pas du stock de vente.

**Les interfaces de marché standard et avancée ne peuvent acheter et vendre un objet qu'après son étude en boutique par le propriétaire du bloc. Si l'objet n'est pas étudié, ni l'achat ni la vente ne fonctionneront.**

Les deux interfaces utilisent les règles de vente de la boutique : uniquement des marchandises intactes, y compris une durabilité interne complète des GPU et des cassettes minières. Un objet enchanté admissible rapporte son prix de base du catalogue, sans supplément. Les objets sans prix et les données personnalisées ou contenus non correspondants restent exclus ; les échantillons d'achat et la recherche restent inchangés.

## À qui appartient le bloc ?

Le joueur qui pose l'une des interfaces en devient propriétaire. Elle vérifie ses recherches en boutique, verse les ventes dans son portefeuille et finance les achats depuis celui-ci. Seul le propriétaire peut modifier l'échantillon ou les paramètres. Commencer à miner le bloc affiche le nom du propriétaire au-dessus de la barre d'accès rapide.

Un autre joueur ne peut pas miner votre interface à la main ni avec un outil. En tant que propriétaire, utilisez une pioche pour miner plus vite ; à main nue est aussi possible. L'interface avancée a la dureté de la pierre. Si une transaction est encore en attente, attendez sa fin avant de casser le bloc.

L'objet d'interface récupéré affiche son propriétaire précédent en vert. Le reposer assigne le nouveau joueur qui le pose comme propriétaire ; ce nom cosmétique ne transfère ni ancien portefeuille ni réglages.

## Choisir une interface

| Bloc | Entrée / sortie | Stock cible jusqu'à |
| --- | --- | --- |
| Standard | 1 / 1 | 64 |
| Avancée | 9 / 9 | 576 |
| ME | Catalogue en lecture seule / extraction | Quantité actuellement abordable |

## Configurer le réapprovisionnement

1. Placez l'objet souhaité dans l'emplacement d'échantillon. Définissez un stock cible adapté à votre sortie et à votre budget.
2. Vérifiez Achat après avoir choisi ou remplacé un échantillon. Activez-le lorsque vous êtes prêt à laisser le bloc dépenser des USDT. Vente contrôle séparément les marchandises d'entrée.
3. Si le réapprovisionnement s'arrête, vérifiez la recherche, le solde, l'espace de sortie et le stock actuel par rapport à la cible.

Si le bloc ne peut pas réconcilier un achat ou une vente restaurés avec le reçu du portefeuille, il met cette opération en attente. Il ne distribue pas un nouvel achat et ne retourne pas le stock de vente par supposition. Demandez à l'administrateur de vérifier le bloc ; le casser n'est pas une procédure de récupération.

## Répéter une configuration

Une carte de configuration copie l'échantillon, la cible et les interrupteurs. Elle ne duplique pas les objets en sortie ni l'argent dans le portefeuille.

<RecipesFor id="crypto_economy:market_interface" fallbackText="" />

<RecipesFor id="crypto_economy:advanced_market_interface" fallbackText="" />

## Interface de marché ME

Les achats sont désactivés à chaque nouveau placement. Faites un clic droit sur le bloc les deux mains vides en tant que propriétaire pour activer ou désactiver les achats. Lorsqu'ils sont désactivés, aucun stock disponible n'est exposé et aucun nouvel achat n'est accepté. L'interrupteur est enregistré avec le bloc posé, mais ne se transfère pas au propriétaire suivant via l'objet récupéré. Les réseaux de stockage et tuyaux ne fournissent pas d'identité de joueur à l'interface d'objets générique : protégez le bloc activé et le réseau connecté contre les accès non autorisés, car l'automatisation connectée dépense le portefeuille du joueur qui a posé le bloc.

Une transaction annulée ordinaire ne peut supprimer que son propre dernier enregistrement de réservation prouvé et non validé, si rien ne le suit ; aucun achat, historique de transaction ou réservation incertaine n'est supprimé. Les annulations intercalées conservent leurs enregistrements persistants de libération. Un plafond de sécurité de 250 000 annulations hors fin de journal conservées suspend les nouvelles réservations génériques, mais pas AE2 ni les opérations de portefeuille non liées ; les réservations existantes peuvent toujours être réglées. Les limites d'écriture par tick protègent la réactivité du serveur ; les demandes AE2 directes extraient au plus la quantité représentable en une seule opération, même si la quantité affichée du catalogue est supérieure. Si une récupération est nécessaire, demandez à un opérateur autorisé d'examiner les enregistrements plutôt que de modifier le journal.

L'interface de marché ME est un catalogue de boutique virtuel, en extraction uniquement. Connectez un bus de stockage ME AE2 ou un autre système d'automatisation d'objets compatible sur n'importe quelle face. Dans AE2, utilisez un bus de stockage par catalogue virtuel de propriétaire dans un même réseau : plusieurs connexions peuvent additionner les mêmes quantités disponibles, mais ne peuvent pas dépenser deux fois le portefeuille partagé. AE2 est facultatif ; la capacité d'objets NeoForge ordinaire est disponible sans lui. L'aperçu d'objets de Jade peut lire cette capacité sans rien acheter.

Seuls les objets actuellement admissibles et étudiés par le joueur ayant posé le bloc sont proposés. La quantité affichée est celle que le propriétaire peut acheter avec ses USDT disponibles au prix actuel de la boutique ; tous les objets et interfaces partagent le même portefeuille, ces quantités distinctes ne peuvent donc pas être achetées simultanément. Les lots indivisibles à prix fractionnaire de centime ne sont vendus que par lots entiers, sans arrondi de prix. Les insertions et ventes sont refusées. Aucun inventaire physique ni solde indépendant ne peut être dupliqué.

Les demandes simulées d'AE2 ne déclenchent aucun achat. Les autres clients d'objets transactionnels réservent le prix exact avant une extraction provisoire ; une annulation normale le libère et seule une extraction validée devient un achat. Le serveur limite les demandes réelles et provisoires par tick pour protéger les performances. En cas d'interruption, un transfert incertain non payé ou non livré n'est jamais déduit par supposition du stockage externe : une réservation persistante non résolue est maintenue pour résolution par un opérateur. Aucun mod ne peut garantir qu'un mod de stockage distinct a enregistré indépendamment un objet transféré après un crash. Un administrateur peut examiner les réservations contestées avec `/crypto_economy me_market recovery list` et résoudre une issue prouvée via les commandes de validation/libération exigeant confirmation.

Seul le propriétaire peut casser le bloc à la main ; l'automatisation utilise le portefeuille de ce propriétaire. Un bloc récupéré affiche son propriétaire précédent en vert, comme les interfaces standard et avancée ; un nouveau joueur qui le pose devient propriétaire. Le nouveau bloc peut être désactivé indépendamment dans la configuration serveur.

Fabriquez une interface de marché ME avec quatre interfaces de marché avancées (coins), trois lingots de netherite, une étoile du Nether (centre) et une carte mère d'ordinateur (milieu de la rangée du bas). Si la pierre est étudiée et coûte 0,01 USDT, un solde de 0,64 USDT expose 64 pierres. Chaque objet admissible suit la même règle.

<RecipesFor id="crypto_economy:me_market_interface" fallbackText="" />

## À lire également

- [Étudier, acheter et vendre](shop.md)
- [Carte de configuration](config_card.md)

[Boutique et automatisation](category-shop.md)
