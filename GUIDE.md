# Guide de PingTuck

Le projet et l’application Android s’appellent désormais **PingTuck**. Le bouton d’action de report conserve le libellé **Reporter** en français.

Prototype local conçu pour le Galaxy S23 FE sous Android 16 et One UI 8.5. Dans **Paramètres → Apparence → Langue**, choisissez le français, l’anglais, l’espagnol, l’allemand, l’italien, le portugais du Brésil, le portugais du Portugal ou la langue du système. À la première ouverture, **aucune application n’est autorisée**. Chaque report demande un choix de durée et une confirmation.

<img src="docs/reporter-galaxy-s23-fe.jpg" alt="Reporter 0.4 sur le Galaxy S23 FE avec la notification fictive Colis 42" width="320">

Les captures récentes figurent sur la [page de présentation](README.md).

## Essayer d’abord la cloche Samsung

1. Dans **Paramètres → Notifications → Paramètres avancés**, activez **Affichage touche de répétition**. C’est le libellé observé sur le Galaxy testé. Le réglage voisin **Répéter alertes de notification** gère la répétition automatique des alertes des applications sélectionnées.
2. Ouvrez le volet des notifications, dépliez une notification ordinaire avec la flèche et touchez la **cloche**. Sélectionnez une durée, puis validez avec **Enregistrer**. Samsung décrit aussi ce geste depuis l’écran verrouillé, selon les réglages de confidentialité.
3. Sur le Galaxy S23 FE testé, la cloche propose **15 minutes, 30 minutes, 1 heure ou 2 heures**. Ces quatre durées sont accessibles directement depuis le volet. Pour un délai de 3 heures ou une heure précise, le prototype propose un sélecteur dans sa liste locale. [Observation sur le Galaxy](RESULTATS.md) · [Guide Samsung, section « Snooze notifications »](https://www.samsung.com/us/support/answer/ANS10002524/)

Le test natif de 15 minutes sur le Galaxy a confirmé la disparition de Colis 42, son retour en un seul exemplaire, un son entendu à son retour et l’ouverture de la fiche d’origine. [Résultats et conditions du test](RESULTATS.md)

Android standard propose par défaut 15 min, 30 min, 1 h et 2 h dans la version étudiée. PingTuck ajoute le choix de **3 h** et d’une **heure précise**. Le bouton facultatif des réglages rapides ouvre la liste de PingTuck. Seule l’interface système fournit la commande directement sur une notification tierce. [Durées par défaut dans Android 16](https://android.googlesource.com/platform/frameworks/base/+/android16-qpr2-release/packages/SystemUI/res/values/config.xml#473) · [Boutons des réglages rapides](https://developer.android.com/develop/ui/views/quicksettings-tiles)

## Installer la version de test

**Sur le Galaxy testé, Play Protect bloque PingTuck depuis Mes fichiers.** Pour vérifier le report natif tout en gardant cette protection active, installez [Fictives depuis son dépôt indépendant](https://github.com/Thana-Teros/Fictives), autorisez ses notifications et envoyez Colis 42. Utilisez ensuite la cloche Samsung décrite ci-dessus. Les étapes propres à PingTuck ci-dessous concernent un environnement où son installation est autorisée.

Les APK sont signés localement pour Android 14 à 16, avec Android 16 comme cible. Les résultats et les essais restant à faire figurent dans [RESULTATS.md](RESULTATS.md).

Les APK antérieurs et leurs empreintes figurent dans l’[historique des versions](VERSIONS.md).

1. Transférez [PingTuck-test.apk](apk/PingTuck-test.apk) par câble USB dans **Téléchargements**. Pour créer des notifications de test, installez Fictives en suivant les consignes de son [dépôt indépendant](https://github.com/Thana-Teros/Fictives).
2. Dans **Mes fichiers → Téléchargements**, ouvrez l’APK de PingTuck puis choisissez **Installer**. Si Android demande d’autoriser cette source, vérifiez le nom du fichier et l’application utilisée pour l’ouvrir. Vous pouvez retirer cette autorisation après installation. En cas de blocage par la politique du téléphone, arrêtez cette installation et utilisez le report natif.
3. Dans PingTuck, ouvrez **Paramètres → Applications autorisées**, cochez les applications souhaitées et touchez **Enregistrer**. Vous pouvez commencer uniquement avec **Fictives** si vous avez installé l’APK de test.
4. Dans **Paramètres**, touchez **Gérer l’accès aux notifications**. Sélectionnez **PingTuck** dans l’accès aux notifications, lisez l’avertissement Android et confirmez si vous acceptez. Revenez dans PingTuck. Si le réglage est indisponible, respectez la restriction affichée par Android. [Paramètres restreints d’Android](https://support.google.com/android/answer/12623953?hl=fr)
5. Facultatif, dans **Paramètres → Depuis le volet**, touchez **Ajouter le bouton PingTuck** puis confirmez dans Android. Vous pouvez aussi modifier les boutons du panneau rapide avec le crayon. Si les volets Samsung sont séparés, ouvrez les réglages rapides depuis le coin supérieur droit.
6. Pour essayer, lancez Fictives, accordez-lui l’autorisation de publier ses propres notifications et touchez **Colis 42**. Ouvrez PingTuck, choisissez une durée ou touchez **Choisir une date et une heure**, puis confirmez avec **Reporter**. À l’échéance, touchez la notification d’origine pour vérifier l’ouverture de la fiche 42.

La piste d’accessibilité est close et PingTuck n’intègre aucun service d’accessibilité. Le compte rendu historique est conservé dans [les résultats](RESULTATS.md).

### Essai local par USB avec Android Debug Bridge

L’installation de PingTuck par ADB a réussi sur le Galaxy S23 FE testé. Pour une procédure indépendante des outils locaux du projet, consultez le [guide d’installation ADB](docs/INSTALLATION-ADB.md). Connectez le téléphone déverrouillé par un câble de données, activez **Débogage USB** dans les **Options de développement** et acceptez la demande d’autorisation du PC sur le téléphone. Gardez Play Protect actif. Si une protection du Galaxy empêche le débogage ou l’installation, arrêtez l’essai et relevez son message. [Préparer un appareil de test](https://developer.android.com/studio/run/device) · [Installation avec ADB](https://developer.android.com/tools/adb#move)

Depuis le dossier du projet sous PowerShell, si un seul appareil physique apparaît avec l’état `device`, installez PingTuck avec ADB.

```powershell
adb devices
adb -d install -r '.\apk\PingTuck-test.apk'
```

Après une installation réussie, ouvrez PingTuck et autorisez manuellement l’accès aux notifications dans les réglages Android. Pour le premier essai, installez Fictives depuis son [dépôt](https://github.com/Thana-Teros/Fictives), puis sélectionnez Fictives et choisissez une heure quelques minutes plus tard. Vous pouvez désactiver le débogage USB après l’installation.

### Ouvrir PingTuck depuis une notification

Dans **PingTuck → Paramètres → Depuis le volet**, activez **Notification de raccourci**, puis acceptez l’autorisation Android d’afficher les notifications. Une seule carte silencieuse **Notifications à reporter** apparaît dans le volet quand une notification compatible d’une application autorisée est disponible. Touchez-la pour ouvrir la liste et choisir manuellement quoi reporter.

Le raccourci disparaît quand la liste se vide. Si vous le balayez, il revient à la prochaine nouvelle notification compatible. Il est désactivé par défaut, masqué sur l’écran verrouillé et affiche uniquement un libellé générique. [Autorisation de publier des notifications Android](https://developer.android.com/develop/ui/views/notifications/notification-permission)

## Personnaliser l’apparence

Dans **Paramètres → Apparence**, choisissez **Suivre le système**, **Clair** ou **Sombre**. Le thème suit le téléphone par défaut. Dans **Couleur d’accentuation**, choisissez l’une des huit couleurs visibles ou utilisez les curseurs **Rouge**, **Vert** et **Bleu** pour l’ajuster. L’aperçu se met à jour à chaque choix. **Enregistrer** applique la couleur et **Réinitialiser** restaure le vert d’origine dans le sélecteur.

Touchez le code dans l’aperçu pour le saisir ou y coller une couleur hexadécimale à six caractères, avec ou sans `#`. Le bouton **Copier** place le code au format `#RRGGBB` dans le presse-papiers.

Les commandes **Annuler**, **Réinitialiser** et **Enregistrer** restent au bas du sélecteur. Les curseurs RVB sont présentés sur une ligne par couleur. Sur un petit écran ou avec le clavier ouvert, la partie contenant la palette et les curseurs peut défiler.

Sous **Mes couleurs**, touchez une case **+** pour y garder la couleur de l’aperçu, puis touchez la case remplie pour la réutiliser. Pour remplacer une couleur personnelle, **Enregistrer dans la palette** indique le code actuel et le nouveau code avant de vous demander de confirmer. **Rétablir la palette par défaut** demande confirmation avant d’effacer les quatre cases personnelles. Votre couleur d’accentuation appliquée reste sélectionnée jusqu’au prochain enregistrement.

Les cartes se détachent du fond dans les deux thèmes. PingTuck ajuste la couleur des libellés pour préserver le contraste avec la couleur sélectionnée.

## Choisir les applications et les groupes

- **Applications autorisées** propose les applications du lanceur, celles déjà cochées et, après connexion, les émetteurs des notifications actives du profil courant. Le nom technique permet de distinguer deux applications homonymes. Une application sans icône peut apparaître à sa première notification.
- **Report groupé** est une seconde sélection parmi les applications autorisées. Pour réunir les notifications d’une application sur une seule carte d’accueil et pouvoir les reporter ensemble, cochez aussi l’application dans cette liste. Le bouton reste grisé tant que la première liste est vide.
- Les deux listes proposent une recherche par nom ou identifiant technique. Les cases cochées sont conservées quand la recherche change. **Tout sélectionner** et **Tout désélectionner** s’appliquent aux résultats affichés. **Enregistrer** applique le choix. **Annuler** l’abandonne. Les nouvelles applications restent décochées.
- Décocher une application dans la première liste retire également son droit de groupe et arrête le suivi de ses rappels sonores en attente. Un report déjà accepté reste géré par Android. Réautoriser l’application laisse le report groupé désactivé.
- Avec le report groupé activé, l’accueil réunit au moins deux notifications sous **Nom de l’application · N notifications**, quels que soient leurs libellés ou leurs groupes Android. Touchez le nom et son chevron pour afficher les cartes individuelles. La ligne **Reporter N notifications** indique combien de cartes seront reportées par les boutons de durée de l’accueil. Le retour depuis le détail retrouve la position de défilement de l’accueil. Si Android n’accepte qu’une partie du report, PingTuck invite à vérifier le volet.
- PingTuck ignore les résumés automatiques signalés par Android et la carte système « N autres notifications » observée sur One UI en français. Les notifications individuelles compatibles restent disponibles selon les autorisations de leurs applications d’origine.

## Heure et son

Dans **Paramètres → Durées de report → Personnaliser les trois durées**, saisissez une valeur et choisissez **Secondes**, **Minutes**, **Heures** ou **Jours** pour chaque bouton. La plage va de **1 seconde à 71 h 30** (4 290 minutes). Un ancien bouton réglé sur 3 jours est ramené à ce maximum. Les valeurs par défaut sont **15 min, 1 h et 3 h**. **Réinitialiser** rétablit les valeurs dans le formulaire. **Enregistrer** les applique aux cartes.

Le raccourci correspondant à 71 h 30 est affiché **3 j** pour simplifier sa lecture. La confirmation indique la durée exacte et **Paramètres → Aide** explique la marge de 30 minutes sous 72 heures.

Avec **Choisir une date et une heure**, sélectionnez d’abord un jour dans la liste, puis l’heure sur le cadran. La liste se limite aux **71 h 30 prochaines** et tient compte de l’expiration de la notification. Le dernier jour affiche l’heure limite. Vérifiez le jour, l’heure et le fuseau indiqués avant de confirmer. Les délais fixes partent de la confirmation. Si la notification expire à l’échéance choisie ou avant, PingTuck refuse le report et affiche le délai maximal disponible, arrondi à la minute inférieure ou à la seconde inférieure sous une minute. Pour un report groupé, l’expiration la plus proche fixe ce délai.

L’option **Son de rappel si le retour est silencieux** est décochée à chaque report. Elle peut jouer le son de notification par défaut au retour, y compris pour un canal habituellement silencieux. PingTuck attend 1,5 seconde et vérifie les indications d’Android, le mode sonore, le volume et Ne pas déranger. Une vibration peut suffire à empêcher ce rappel. Un seul son supplémentaire est prévu par groupe. Le bouton **Couper les rappels sonores en attente** désactive ceux encore suivis.

Après redémarrage, Android peut perdre l’original. PingTuck conserve alors une copie temporaire et peut publier un rappel si l’échéance est passée et que l’original est absent. Cette copie ne garantit pas l’action exacte d’origine et un doublon ou un retard restent possibles. Le rappel sonore facultatif nécessite que PingTuck reste connecté au système. Voir les [détails et limites](docs/SECOURS-REDEMARRAGE.md) et les [résultats de tests](RESULTATS.md).

## Consulter ou modifier les reports en cours

Depuis l’accueil, ouvrez **Notifications reportées**. La page affiche le contenu qu’Android expose pour les notifications encore reportées de vos applications autorisées, y compris celles reportées depuis le volet système si Android les transmet. **Modifier le report** permet de choisir une nouvelle date et une nouvelle heure, dans la limite de 71 h 30 et avant l’expiration éventuelle de la notification.

À côté du nom de l’application, **Retour demandé le…** indique la dernière échéance connue de PingTuck. Les reports effectués depuis le volet Samsung ou avant cette version affichent **Échéance inconnue**, jusqu’à ce qu’une échéance soit demandée dans PingTuck. Android gère le retour et son API ne confirme pas la modification de l’heure.

**Faire revenir maintenant** demande à Android un nouveau délai d’une seconde pour la notification d’origine. Android peut prendre plus de temps. Pour un groupe natif entièrement reporté, les deux commandes sont disponibles sur le résumé si l’application est autorisée au report groupé. Un élément qui dépend encore d’un résumé Android peut rester consultable avec la modification individuelle indisponible.

## Données et retrait

L’accès Android aux notifications est large et peut exposer les messages de toutes les applications au service. Les listes de PingTuck filtrent localement les cartes affichées et les demandes de report. Les préférences privées enregistrent les réglages et, pour les reports en cours, l’échéance demandée associée à une empreinte de la clé technique. PingTuck retire ces échéances au retour observé ou lors de la prochaine consultation si Android ne liste plus le report. Les aperçus sont retirés de la vue lorsque l’activité passe en pause. Les clés techniques utilisées pour le rappel sonore restent en mémoire vive. L’application fonctionne sans compte, réseau, télémétrie ni historique du contenu. L’historique natif garde ses propres règles. [Accès aux notifications et report système](https://developer.android.com/reference/android/service/notification/NotificationListenerService)

Depuis Reporter 0.4, les captures d’écran de l’application sont autorisées et peuvent inclure les aperçus affichés.

Pour retirer l’accès, utilisez **Gérer l’accès aux notifications** dans PingTuck et désactivez PingTuck. Vous pouvez ensuite enlever le bouton des réglages rapides et désinstaller les APK dans **Paramètres → Applications**.

## Recompiler sous Windows

Avec PowerShell 7, un JDK 21, le SDK Android avec la plateforme 36 et les Build Tools 36.0.0, renseignez `JAVA_HOME` et `ANDROID_HOME`. Les outils extraits localement sous `.android-local` sont également reconnus en l’absence de ces variables. Le script génère une clé de test dans `build/test.jks`. Conservez-la pour mettre à jour une installation de test avec la même signature.

```powershell
./build.ps1
```

La compilation et les tests de ce dépôt concernent uniquement l’application PingTuck. Les essais avec notifications fictives utilisent Fictives, maintenue dans son [dépôt séparé](https://github.com/Thana-Teros/Fictives), avec ses propres consignes de compilation.
