# Reporter

**Retrouvez une notification au moment qui vous convient.**

Reporter est une application Android de test qui permet de reporter manuellement une notification compatible. Elle demande à Android de masquer temporairement la notification d’origine, puis de la faire revenir à l’échéance choisie.

> **État du projet : prototype privé · version 0.8.17.** Le report natif et une copie de secours après redémarrage ont été essayés sur un Samsung Galaxy S23 FE sous Android 16 et One UI. Les traductions attendent encore une validation humaine.

<p>
  <img src="docs/presentation/accueil-0.8.16.png" width="280" alt="Accueil de Reporter avec une notification fictive et les durées proposées">
  <img src="docs/presentation/aide.png" width="280" alt="Aide de Reporter expliquant le report et le retour anticipé">
</p>

*Captures réalisées avec des notifications fictives. La capture de l’aide provient d’une version précédente ; son contenu reste accessible dans la version actuelle.*

## Ce que propose Reporter

- **Choisir le bon moment** : trois durées personnalisables ou une date et une heure, jusqu’à **71 h 30**. Le raccourci « 3 j » correspond à cette durée ; la confirmation indique la durée exacte.
- **Garder le contrôle** : seules les applications que vous autorisez apparaissent et chaque report demande une confirmation. Aucun report n’est automatique.
- **Gérer les groupes** : autorisez le report groupé pour les applications de votre choix, ou ouvrez leur détail pour agir individuellement lorsque Android le permet.
- **Retrouver les reports** : consultez les notifications accessibles en cours de report, modifiez leur échéance ou demandez leur retour anticipé lorsque l’option est disponible.
- **Accéder rapidement à la liste** : utilisez, au choix, une notification de raccourci silencieuse ou une tuile de réglages rapides. Le report lui-même se confirme dans Reporter.
- **Personnaliser l’apparence** : thème clair, sombre ou système et couleur d’accentuation au choix. L’aide intégrée est accessible depuis le **?** de l’accueil.

L’application est proposée en français, anglais, espagnol, allemand, italien, portugais du Brésil et portugais du Portugal. L’anglais est la langue de repli lorsqu’Android ne trouve aucune des langues prises en charge parmi les préférences de l’appareil.

## Avant de commencer

Sur certains téléphones, le report natif peut suffire. Sur le Galaxy testé, activez **Paramètres → Notifications → Paramètres avancés → Affichage touche de répétition**, puis dépliez une notification et touchez la cloche. Les choix observés sont 15 min, 30 min, 1 h et 2 h. Un essai de 15 minutes a confirmé la disparition, le retour avec son et l’ouverture de la notification d’origine. [Détails des essais](RESULTATS.md)

Reporter ajoute notamment une date et une heure choisies ainsi que des durées plus longues, depuis sa propre liste. Il utilise le report système et ne recrée pas une copie du contenu de la notification.

## Installer et essayer

Reporter cible Android 16 et nécessite **Android 14 ou supérieur**. Les APK fournis sont des versions de test signées localement, sans publication sur un magasin d’applications.

1. Installez [Reporter-test.apk](apk/Reporter-test.apk). Pour les essais, vous pouvez aussi installer [Fictives-test.apk](apk/Fictives-test.apk), qui crée des notifications sans contenu personnel.
2. Dans les paramètres de Reporter, choisissez les **applications autorisées** et activez explicitement l’**accès aux notifications** dans Android après avoir lu l’avertissement.
3. Dans Fictives, créez une notification. Dans Reporter, choisissez une durée et confirmez. La notification réapparaît si Android et l’application d’origine la conservent.

**[Guide d’installation par ADB, pas à pas](docs/INSTALLATION-ADB.md)** · [Guide détaillé](GUIDE.md) · [APK et historique des versions](VERSIONS.md)

Sur le Galaxy testé, Play Protect a bloqué une installation depuis Mes fichiers ; l’installation de test par ADB a réussi. Les protections et demandes d’autorisation d’Android doivent rester respectées.

## Confidentialité et limites

L’accès aux notifications est nécessaire pour lire les cartes actives et demander à Android de reporter celle que vous choisissez. Cet accès est sensible : Android peut exposer au service des notifications et messages privés provenant de toutes les applications. Reporter filtre localement les applications sélectionnées ; il ne requiert ni compte, ni cloud, ni accès réseau, ni télémétrie, et ne tient pas d’historique du contenu.

Les appels, alarmes et notifications persistantes sont hors périmètre. Le retour reste géré par Android. Après redémarrage, Reporter tente de publier une copie locale si l’original manque ; elle peut arriver en retard, faire doublon ou ouvrir seulement l’application source. Certaines notifications groupées ne peuvent pas être modifiées individuellement. Voir les [limites du secours](docs/SECOURS-REDEMARRAGE.md) et les conditions du [rappel sonore](GUIDE.md#heure-et-son).

Les essais confirmés, leurs conditions et les points qui restent à vérifier sont distingués dans [RESULTATS.md](RESULTATS.md). L’historique natif des notifications d’Android n’est ni désactivé ni remplacé par Reporter.

## Archives de traduction et de relecture

Les classeurs des anciennes versions et les captures par langue sont conservés dans [outputs](outputs/README.md).

## Pour contribuer aux vérifications

- [Résultats et limites des essais](RESULTATS.md)
- [Historique des versions et empreintes des APK](VERSIONS.md)
- [Tableau de relecture des traductions 0.8.16](outputs/traductions-0.8.16/Reporter-traductions-0.8.16.xlsx)
- [Compilation et tests sous Windows](GUIDE.md#recompiler-sous-windows)

Le tableau de traduction est un support de relecture et ne remplace pas la validation par des personnes maîtrisant les langues concernées.
