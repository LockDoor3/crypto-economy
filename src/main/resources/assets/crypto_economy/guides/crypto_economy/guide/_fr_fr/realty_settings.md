---
navigation:
  parent: "category-realty.md"
  title: "Configurer le placement"
  icon: "minecraft:compass"
  position: 30
---

# Configurer le placement

<ItemImage id="minecraft:compass" scale="2" />

Utilisez les contrôles d'aperçu pour déplacer, tourner ou refléter le schéma. Choisissez **Paramètres de vitesse** pour comparer le rythme de placement et le prix de main-d'œuvre des nouvelles commandes. Les anciennes commandes conservent leurs tarifs enregistrés.

| Mode | Blocs/s | USDT par bloc |
| --- | --- | --- |
| Lent | 4 | 5 |
| Normal | 10 | 15 |
| Rapide | 50 | 35 |
| Très rapide | 200 blocs/s à 20 TPS, par lots | 75 |
| Instantané | Démarre sans attente volontaire ; jusqu'à 750 placements par tick serveur selon le budget de temps du lot | 150 |

Utilisez une flèche de placement pour un bloc, ou maintenez **Maj** et cliquez pour dix. Cela déplace le schéma, pas le joueur. La limite de placement s'applique toujours.

## Lire l'aperçu avant de construire

Fermer la liste des matériaux ouverte depuis le placement revient au même aperçu de placement, pas au lanceur de l'ordinateur. Utilisez **Retour** sur l'écran de placement lui-même pour le quitter.

| Compteur | Ce qui se passe dans cette cellule |
| --- | --- |
| Placer | Un nouveau bloc entre dans le monde. Cela inclut les remplacements. |
| Supprimer | L'ancien bloc est déblayé et la cellule reste vide. |
| Remplacer | Un ancien bloc est échangé contre un nouveau. Il figure déjà dans **Placer** ; ne l'ajoutez pas de nouveau. |

Maintenez le bouton du milieu de la souris pour regarder autour et utilisez vos touches habituelles de déplacement et de saut. Déplacer le joueur ne déplace pas le schéma. Si vous vous êtes déplacé ainsi, **Retour** ferme l'aperçu au lieu de rouvrir l'ordinateur. Quitter la zone d'aperçu de 500 blocs le ferme également. Cela n'étend pas le rayon de construction autorisé.

## Modes de remplacement

**Remplacer les blocs** modifie les blocs existants uniquement là où le schéma place quelque chose. **Remplacer entièrement** peut également déblayer les cellules explicitement enregistrées comme de l'air. Une cellule omise d'une structure `.nbt` n'est pas de l'air explicite. Un matériau masqué n'est pas non plus transformé en air. Les blocs ignorés ne deviennent pas non plus de l'air.

Les deux options de remplacement peuvent détruire des blocs. Lisez la vérification séparée avant de confirmer le remplacement intégral. Les blocs avec des données enregistrées et les positions protégées restent contrôlés. Les deux options autorisent la suppression d'un coffre simple ou tonneau ordinaire et vide uniquement après vérification par le serveur de l'absence d'objets, de table de butin, de nom personnalisé, de verrouillage ou d'autres données enregistrées. Les lits vanilla inoccupés peuvent être supprimés si leurs deux moitiés figurent dans le plan confirmé et si le serveur le permet. Les tables d'enchantement ordinaires, balises non configurées, cloches et capteurs de lumière du jour sont aussi admissibles s'ils ne contiennent aucune donnée protégée et ne sont pas utilisés. Les doubles coffres et autres entités de blocs non approuvées restent protégés. La vérification est répétée avant la suppression ; les positions protégées restent protégées.

[Commander un bâtiment](realty.md) · [Sommaire du guide](index.md)
