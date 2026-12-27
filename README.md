# PingTuck

PingTuck est le dépôt privé et le nom de l’application Android de report différé de notifications. Il contient son code source, ses APK de test et sa documentation.

> **État du projet : prototype privé · version de test 0.8.22.** Corrige le titre de l’accueil et le nom de la tuile pour reprendre le nom PingTuck affiché par Android.

<p>
  <img src="docs/presentation/accueil-0.8.16.png" width="280" alt="Ancien écran d’accueil de Reporter 0.8.16 avec une notification fictive et ses durées de report">
  <img src="docs/presentation/aide.png" width="280" alt="Ancien écran d’aide de Reporter, conservé comme aperçu historique">
</p>

*Ces captures sont historiques : elles montrent Reporter 0.8.16, avant le renommage de l’application. La capture d’aide vient d’une version antérieure ; elle illustre le type de contenu disponible, pas les textes exacts de la 0.8.22.*

Le projet laisse l’utilisateur choisir manuellement une notification active et son échéance. Android reste responsable de la faire revenir. Rien n’est reporté automatiquement.

## Fonctionnalités

- **Choisir le bon moment** : trois durées personnalisables ou une date et une heure, jusqu’à **71 h 30**. Le raccourci « 3 j » correspond à cette durée ; la confirmation indique la durée exacte.
- **Garder le contrôle** : seules les applications que vous autorisez apparaissent et chaque report demande une confirmation. Aucun report n’est automatique.
- **Gérer les groupes** : autorisez le report groupé pour les applications de votre choix, ou ouvrez leur détail pour agir individuellement lorsque Android le permet.
- **Retrouver les reports** : consultez les notifications accessibles en cours de report, modifiez leur échéance ou demandez leur retour anticipé lorsque l’option est disponible.
- **Accéder rapidement à la liste** : utilisez, au choix, une notification de raccourci silencieuse ou une tuile de réglages rapides. Le report lui-même se confirme dans PingTuck.
- **Personnaliser l’apparence** : thème clair, sombre ou système et couleur d’accentuation au choix. L’aide intégrée est accessible depuis le **?** de l’accueil.

Après redémarrage, PingTuck peut tenter de rétablir une notification dont Android a perdu l’original. Cette copie locale peut revenir en retard, faire doublon ou n’ouvrir que l’application source.

L’application est proposée en français, anglais, espagnol, allemand, italien, portugais du Brésil et portugais du Portugal. L’anglais est la langue de repli lorsqu’Android ne trouve aucune des langues prises en charge parmi les préférences de l’appareil.

## Avant de commencer

Sur certains téléphones, le report natif peut suffire. Sur le Galaxy testé, activez **Paramètres → Notifications → Paramètres avancés → Affichage touche de répétition**, puis dépliez une notification et touchez la cloche. Les choix observés sont 15 min, 30 min, 1 h et 2 h. Un essai de 15 minutes a confirmé la disparition, le retour avec son et l’ouverture de la notification d’origine. [Détails des essais](RESULTATS.md)

PingTuck ajoute notamment le choix d’une date et d’une heure ainsi que des durées plus longues, depuis sa propre liste. Il demande à Android de reporter l’original et ne recrée pas une copie du contenu pour simuler le report.

Les appels, alarmes et notifications persistantes sont hors périmètre. L’application ne demande ni compte, ni cloud, ni télémétrie et ne conserve pas d’historique du contenu des notifications. L’accès aux notifications est requis pour afficher les cartes actives et demander leur report à Android.

## Installer une version de test

L’APK courant est [PingTuck-test.apk](apk/PingTuck-test.apk). Après installation, l’application apparaît sous le nom **PingTuck**. L’APK est signée pour les essais et ne provient pas d’un magasin d’applications.

1. Installez l’APK par ADB en suivant le [guide pas à pas](docs/INSTALLATION-ADB.md). Pour les essais sans contenu personnel, installez aussi [Fictives depuis son dépôt indépendant](https://github.com/Thana-Teros/Fictives) ; ce dépôt PingTuck ne contient plus son APK.
2. Dans les paramètres de PingTuck, choisissez les **applications autorisées** et activez explicitement l’**accès aux notifications** dans Android après avoir lu l’avertissement.
3. Dans Fictives, créez une notification. Dans PingTuck, choisissez une durée et confirmez. La notification réapparaît si Android et l’application d’origine la conservent.

**[Guide d’installation par ADB, pas à pas](docs/INSTALLATION-ADB.md)** · [Guide détaillé](GUIDE.md) · [APK et historique des versions](VERSIONS.md)

Sur le Galaxy testé, Play Protect a bloqué une installation depuis Mes fichiers ; l’installation de test par ADB a réussi. Gardez les protections actives et respectez les avertissements et demandes d’autorisation d’Android.

## Confidentialité et limites

L’accès aux notifications est nécessaire pour lire les cartes actives et demander à Android de reporter celle que vous choisissez. Cet accès est sensible : Android peut exposer au service des notifications et messages privés provenant de toutes les applications. PingTuck filtre localement les applications sélectionnées ; il ne requiert ni compte, ni cloud, ni accès réseau, ni télémétrie, et ne tient pas d’historique du contenu.

Les appels, alarmes et notifications persistantes sont hors périmètre. Le retour reste géré par Android. Après redémarrage, PingTuck tente de publier une copie locale si l’original manque ; elle peut arriver en retard, faire doublon ou ouvrir seulement l’application source. Certaines notifications groupées ne peuvent pas être modifiées individuellement. Voir les [limites du secours](docs/SECOURS-REDEMARRAGE.md) et les conditions du [rappel sonore](GUIDE.md#heure-et-son).

Les essais confirmés, leurs conditions et les points qui restent à vérifier sont distingués dans [RESULTATS.md](RESULTATS.md). L’historique natif des notifications d’Android n’est ni désactivé ni remplacé par PingTuck.

## État des vérifications

La suite locale compte **54 tests JVM**. Les essais sur le Galaxy S23 FE sont décrits séparément des résultats simulés dans [RESULTATS.md](RESULTATS.md). Ce fichier distingue aussi les points confirmés des limites et des essais encore à effectuer. Il ne s’agit pas d’une validation complète sur toutes les versions d’Android ni tous les fabricants.

## Versions et fichiers de relecture

- [Historique des APK et empreintes SHA-256](VERSIONS.md)
- [Archives des classeurs et kits de relecture](outputs/README.md)
- [Guide détaillé](GUIDE.md)
- [Classeur de traduction 0.8.17](outputs/traductions-0.8.17/Reporter-traductions-0.8.17.xlsx)

Les classeurs et APK des anciennes versions gardent leur nom historique Reporter afin de préserver les références et empreintes déjà documentées. Le tableau de traduction est un support de relecture ; il ne remplace pas la validation par des personnes maîtrisant les langues concernées.
