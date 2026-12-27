# Résultats des essais PingTuck

État du 27 décembre 2026. Cible demandée, Samsung Galaxy S23 FE sous Android 16 et One UI 8.5.

**État courant du code : 55 tests JVM PingTuck réussis** avec Robolectric 4.16.1, Android API 36 et JUnit 4.13.2. L’APK 0.8.23 est compilée, alignée et signée pour les essais ; le lanceur reprend le symbole vert et blanc avec un fond vert sans contour blanc. Les scénarios de notifications fictives sont maintenus dans le [dépôt indépendant Fictives](https://github.com/Thana-Teros/Fictives). Les observations sur le Galaxy consignées plus bas sont historiques et indiquent la version testée ; elles ne prouvent pas que chaque scénario a été rejoué sur le code courant.

Le 27 décembre 2026, ADB a installé l’APK 0.8.22 sur le Galaxy S23 FE puis PingTuck 0.8.23 et confirmé `versionCode=50` et `versionName=0.8.23`. Le test Robolectric confirme le titre PingTuck dans l’accueil et la couleur verte de fond prévue pour l’icône. L’écran du téléphone n’a pas été capturé pour vérifier visuellement l’icône après installation.

Pour la 0.7.4, le test du sélecteur de couleur couvre le collage depuis le presse-papiers, la mise à jour RVB, la copie du code au format `#RRGGBB`, le refus d’un code invalide et l’enregistrement d’un code valide.

Pour la 0.7.5, le test de palette couvre l’enregistrement dans une case libre, la réutilisation, le remplacement, l’annulation de la remise à zéro et la suppression confirmée des couleurs personnelles.

Pour la 0.7.6, le test de remplacement vérifie que le message indique l’ancienne et la nouvelle couleur et que la case reste inchangée tant que le remplacement n’est pas confirmé. Un second test vérifie les deux rangées de quatre teintes, l’espacement des commandes et la présence de l’aide sur le raccourci des réglages rapides.

Pour la 0.7.7, le test vérifie que les trois actions restent dans une barre horizontale séparée de la zone défilante. La visibilité sur le Galaxy reste à vérifier après installation, notamment avec le clavier ouvert.

## Environnement et portée

- **JVM**. Les tests Reporter chargent les classes Android 16 et les ressources de l’APK. Une simulation de `NotificationListenerService` fournit les notifications actives et les événements de retrait et de retour. Elle enregistre les demandes de report pour vérifier la clé, la durée et le nombre d’appels. Les scénarios applicatifs Fictives sont conservés dans son [dépôt autonome](https://github.com/Thana-Teros/Fictives).
- **Émulateur Android**. Image AOSP x86_64 API 36 révision 2, build BE2A.250530.026.D1. Le diagnostic Windows n’a trouvé aucun hyperviseur actif ni pilote d’accélération Android. Les versions 37.4.3, 36.2.11 et 35.6.11 de l’émulateur se sont arrêtées en mode logiciel avant qu’Android soit utilisable. Le serveur ADB de test a été arrêté. Toute modification de la virtualisation ou tout redémarrage du PC reste à décider séparément. [Accélération de l’émulateur](https://developer.android.com/studio/run/emulator-acceleration) · [Limites du mode logiciel](https://developer.android.com/studio/run/emulator-commandline)
- **Galaxy S23 FE, installation depuis Mes fichiers**. Le 14 décembre à 18 h 16, la capture de Reporter montre que Play Protect bloque l’installation pour accès potentiel à des données sensibles. À 18 h 18, Play Protect propose de poursuivre l’installation de Fictives. Le manifeste de Reporter déclare le service d’écoute des notifications. Google cite cette capacité pour ce blocage depuis un gestionnaire de fichiers. [Explication de Play Protect](https://developers.google.com/android/play-protect/warning-dev-guidance?hl=fr)
- **Galaxy S23 FE, essai de Fictives**. À 18 h 22, les deux captures du volet montrent la carte développée « Colis 42 · son normal », horodatée 18 h 21, sans cloche visible. À 18 h 28, Fictives affiche « Fiche 42 ouverte depuis la notification ». L’installation, l’affichage et l’action d’ouverture sont confirmés.
- **Galaxy S23 FE, réglages du report**. À 18 h 32, « Affichage touche de répétition » est désactivé. « Répéter alertes de notification » est activé pour Fictives avec un intervalle de 3 minutes et la vibration lors de l’émission du son.
- **Galaxy S23 FE, report natif de 15 minutes**. À 18 h 34, le volet propose quatre durées fixes de 15 minutes, 30 minutes, 1 heure et 2 heures. L’utilisateur a choisi 15 minutes et confirmé que Colis 42 avait disparu du volet, était revenu une seule fois avec un son et ouvrait la fiche 42. L’heure exacte du retour et l’état de la répétition automatique des alertes pendant cet essai n’ont pas été relevés. Le verrouillage, le redémarrage et l’historique restent à vérifier.

## Tests réellement exécutés

### Consultation et modification des reports (0.7.1)

Les tests JVM vérifient que l’écran affiche les originaux reportés des applications autorisées, que le bouton de modification ouvre le choix de date et qu’aucun report n’est envoyé avant validation. Ils couvrent l’envoi avec la clé d’origine, le refus au-delà de 72 h, le refus si la notification est déjà revenue et les restrictions d’édition des groupes.

Le code d’Android 16 QPR2 montre que le service système recherche aussi les clés déjà reportées et remplace leur alarme de retour. L’API de consultation ne fournit ni l’heure actuelle du retour ni un accusé de réception de la nouvelle échéance. [API Android](https://developer.android.com/reference/android/service/notification/NotificationListenerService#getSnoozedNotifications()) · [Service système AOSP](https://android.googlesource.com/platform/frameworks/base/+/android16-qpr2-release/services/core/java/com/android/server/notification/NotificationManagerService.java) · [Planification AOSP](https://android.googlesource.com/platform/frameworks/base/+/android16-qpr2-release/services/core/java/com/android/server/notification/SnoozeHelper.java)

La 0.7.1 a été installée sur le Galaxy S23 FE. L’essai de bout en bout du changement d’échéance et du retour unique de l’original reste à faire sur One UI.

La 0.7.2 mémorise la dernière échéance demandée par Reporter et permet un retour anticipé en demandant un délai d’une seconde via la même API publique. Le test JVM couvre la confirmation, la demande avec la clé d’origine, la mise à jour de l’échéance locale et son retrait au retour simulé. Le gestionnaire de paquets du Galaxy S23 FE confirme l’installation de la 0.7.2. L’utilisateur a validé cette version sur son téléphone sans préciser les mesures du retour anticipé. [API du service d’écoute](https://developer.android.com/reference/android/service/notification/NotificationListenerService#snoozeNotification(java.lang.String,long))

### Autres essais

Sur le Galaxy S23 FE (SM-S711B), ADB a installé Reporter après autorisation du débogage USB. Android a connecté le service autorisé. Reporter recevait Colis 42 et Fictives était cochée. La version initiale écartait la carte à cause de son expiration de 72 h. La version 0.3, installée par ADB et confirmée par le gestionnaire de paquets, permet un report avant l’expiration et fixe un plafond de 24 h. Le test JVM couvre la carte à expiration de 72 h, un report de 3 h, un refus au-delà de 24 h et un refus lorsque l’expiration devance le retour. Après l’installation du correctif et la proposition d’un essai court avec « Choisir une heure », l’utilisateur a confirmé que cela fonctionnait. Le délai précis et les observations détaillées de cet essai n’ont pas été communiqués.

| Point | Vérification sur JVM | À vérifier sur Android réel ou émulé |
|---|---|---|
| Applications | Listes initialement vides, sélection individuelle, deux commandes globales dans chaque écran, annulation, retrait en cascade, nouvelle application exclue | Noms du lanceur et des applications sans icône sur One UI |
| Groupes | Seule une application autorisée dans les deux listes propose un groupe. Une demande sur le résumé, deux confirmations simulées. Refus si changement, élément déjà reporté, alarme, appel ou tâche persistante | Traitement réel des résumés automatiques et simultanéité des retours |
| Délais | Requêtes de 900 000, 3 600 000 et 10 800 000 ms. Calcul de l’heure du jour, lendemain, heure passée, heure absente ou répétée à Zurich | Ponctualité en veille et après changement de fuseau |
| Report individuel | Le bouton 1 h attend la confirmation. Le retrait puis le retour simulés font disparaître et réapparaître une seule carte dans Reporter. Aucune notification émise par Reporter | Disparition puis retour effectifs dans le volet, nombre de cartes de l’application source |
| Échec | Une demande sans confirmation expire dans l’interface au bout de 5 s. Aucun nouvel essai automatique. Refus sur notification modifiée, heure expirée ou service déconnecté | Éventuel refus ou retard du système Samsung |
| Son | Rappel facultatif, désactivation, retrait de l’autorisation, garde-fous pour silence, vibreur, volume nul et filtres Ne pas déranger. Canal fictif silencieux vérifié | Son réellement joué par l’original et par le rappel, vibration seule, éventuel double son |
| Ouverture | Le `PendingIntent` de Colis 42 ouvre la fiche 42 de Fictives en simulation. Deux envois de Livre 17 avec le même identifiant donnent une seule notification simulée | Ouverture de la bonne fiche après le vrai report et après déverrouillage |
| Verrouillage | Le verrou simulé bloque toute nouvelle demande dans Reporter | Visibilité, son et action de la carte de retour sur écran verrouillé |
| Redémarrage et historique | Lecture du code AOSP | Retour et apparence dans l’historique sur One UI |

Les [53 tests PingTuck](tests/PingTuckTest.java) ont réussi. Dans la 0.6 corrigée, ils vérifient le focus des deux champs de recherche et les propriétés de fenêtre nécessaires au clavier. Ils vérifient aussi le regroupement de notifications de différents groupes Android dans la même application, l’exclusion d’un autre émetteur et des groupes Android protégés, la validation avant report et le maintien des actions individuelles. Pour la 0.7, ils couvrent la restauration du défilement au retour d’un groupe, la sauvegarde du thème et de l’accent, ainsi qu’un contraste d’au moins 4,5 pour les libellés avec les accents testés en clair et en sombre.

## Comportement documenté et limites

### Depuis le volet

Samsung décrit une cloche sur la notification développée, dans le volet ou sur l’écran verrouillé lorsque l’option est disponible. Le chemin d’activation figure dans le [guide d’installation](README.md). Le guide Samsung ne confirme ni 3 h ni une heure libre sur le S23 FE 8.5. Le code AOSP de référence utilise des choix configurables dont les valeurs par défaut sont 15, 30, 60 et 120 minutes. La tuile Reporter ouvre une liste après déverrouillage. Elle ne cible pas à elle seule la notification que l’on regardait. [Samsung](https://www.samsung.com/us/support/answer/ANS10002524/) · [Choix dans System UI](https://android.googlesource.com/platform/frameworks/base/+/android16-qpr2-release/packages/SystemUI/src/com/android/systemui/statusbar/notification/row/NotificationSnooze.java#273) · [Valeurs par défaut](https://android.googlesource.com/platform/frameworks/base/+/android16-qpr2-release/packages/SystemUI/res/values/config.xml#473)

### Original, ouverture et doublons

Reporter demande exclusivement `snoozeNotification(clé, durée)`. Android retire la notification avec le motif `REASON_SNOOZED`. À l’échéance, AOSP remet en file la notification conservée avec son paquet, son identifiant, son tag et son objet `Notification`. Son action d’ouverture peut ainsi être conservée. Une mise à jour de l’émetteur, une annulation, une action expirée ou un nouvel identifiant peuvent modifier ce résultat. Reporter ne publie aucune copie et n’appelle aucune API de suppression. [API Android](https://developer.android.com/reference/android/service/notification/NotificationListenerService#snoozeNotification(java.lang.String,%20long)) · [Remise en file AOSP](https://android.googlesource.com/platform/frameworks/base/+/android16-qpr2-release/services/core/java/com/android/server/notification/NotificationManagerService.java#3112)

Avec un résumé de groupe, Android peut inclure les enfants actifs et ceux déjà reportés. Reporter relit la sélection à la confirmation, bloque les groupes protégés ou déjà partiellement reportés et envoie une seule demande sur la clé du résumé. Une arrivée entre la dernière lecture et l’exécution par Android demeure possible. Un résumé automatique peut être recréé par System UI. Si la réponse est partielle, vérifiez le volet. Les appels et alarmes sont identifiés par les informations déclarées par l’émetteur. Un émetteur qui classe mal une notification peut la rendre impossible à reconnaître. [Traitement AOSP des groupes](https://android.googlesource.com/platform/frameworks/base/+/android16-qpr2-release/services/core/java/com/android/server/notification/NotificationManagerService.java#9778)

### Son et redémarrage

Dans AOSP étudié, le réveil du report passe `muteOnReturn=false`. Le système peut donc avertir à nouveau selon le canal, le groupe et les règles d’interruption. Le son effectif varie. Reporter consulte le dernier signal sonore **ou vibratoire** indiqué par Android. Le rappel facultatif utilise le son de notification, sans copie visuelle, au maximum 2,5 secondes. Une vibration seule, un classement indisponible, un décalage d’horloge, un retour tardif de plus de cinq minutes ou une déconnexion peuvent empêcher le rappel. L’indicateur Android ne prouve pas qu’un son a réellement été entendu. [Réveil de SnoozeHelper](https://android.googlesource.com/platform/frameworks/base/+/android16-qpr2-release/services/core/java/com/android/server/notification/SnoozeHelper.java#584) · [Indicateur de son ou vibration](https://developer.android.com/reference/android/service/notification/NotificationListenerService.Ranking#getLastAudiblyAlertedMillis())

À partir de la version 0.8.17, Reporter garde une copie locale temporaire des éléments nécessaires au rappel. Après un redémarrage, elle attend la connexion au service et l’échéance ; si l’original est toujours reporté, Reporter réessaie plus tard. Cette copie ne restaure pas la notification Android, son action exacte ni ses médias. Elle peut être tardive ou faire doublon. Un essai réel de redémarrage et ses limites sont consignés dans [la note 0.8.17](docs/SECOURS-REDEMARRAGE.md). Avant cette version, Android seul ne garantissait pas le retour.

La compilation locale de 0.8.17 a réussi et les 51 tests Robolectric du module Reporter sont passés. Ils couvrent le stockage local, l’absence de copie avant redémarrage et le nettoyage quand l’original revient. Ils ne remplacent pas les essais sur un Galaxy ni les contrôles de mode silencieux, Ne pas déranger, écran verrouillé et restrictions d’économie d’énergie. [Persistance AOSP](https://android.googlesource.com/platform/frameworks/base/+/android16-qpr2-release/services/core/java/com/android/server/notification/SnoozeHelper.java#442) · [Vérification à la nouvelle émission](https://android.googlesource.com/platform/frameworks/base/+/android16-qpr2-release/services/core/java/com/android/server/notification/NotificationManagerService.java#10093)

La version 0.8.18 rend les notifications enfants individuellement modifiables même quand Android conserve un résumé de groupe. La compilation et les 52 tests Reporter réussissent, avec un cas de régression où un enfant reporté reste modifiable pendant que son résumé est actif. Sur le Galaxy S23 FE sous Android 16, le test Fictives a reporté une seule fiche; la page des reports proposait Modifier le report. Le choix du lendemain a été accepté et la nouvelle échéance affichée. Les notifications Fictives de test ont ensuite été ramenées immédiatement. Le contrôle ne contient aucun texte de notification personnelle.


La version 0.8.19 compare les échéances groupées à la seconde, comme elles sont affichées dans l’interface. La compilation et les 52 tests Reporter réussissent. Sur le Galaxy S23 FE sous Android 16, deux notifications Fictives ont été reportées, une ramenée puis les deux réglées séparément à 23:00:00. La liste a affiché une échéance commune sans « Échéances différentes ». Le groupe fictif a ensuite été ramené immédiatement; le groupe fictif préexistant et les notifications personnelles sont restés intacts.

La version 0.8.20 affiche un libellé lisible dans la page de détail des groupes. La compilation et les 53 tests Reporter réussissent. Sur le Galaxy S23 FE, le détail du groupe fictif affichait « Groupe · Fictives » et les fiches 81 et 82; la clé Android brute est absente. Les états des notifications sont restés inchangés pendant ce contrôle.

### Historique natif

Dans Android 16 AOSP, lorsque l’historique est activé, l’écran des paramètres charge séparément les notifications actuellement reportées, les retraits récents et les entrées historiques par application. Un retrait pour report alimente la section des reports. À la réouverture de l’écran après retour, l’élément doit quitter la liste des reports en cours. La vue déjà ouverte peut être en retard. [Aide Google](https://support.google.com/android/answer/9079661?hl=fr) · [Chargement des sections](https://android.googlesource.com/platform/packages/apps/Settings/+/android16-qpr2-release/src/com/android/settings/notification/history/NotificationHistoryActivity.java#389) · [Traitement du motif de retrait](https://android.googlesource.com/platform/packages/apps/Settings/+/android16-qpr2-release/src/com/android/settings/notification/history/NotificationHistoryActivity.java#450)

L’historique par application enregistre certaines interruptions avec leur heure, titre et texte. La remise en file peut produire une nouvelle entrée si Android la considère comme une nouvelle interruption. Le nombre de lignes dépend du système. Deux lignes dans l’historique ne suffisent donc pas à établir que deux cartes étaient simultanément actives. Reporter ne lit pas la base historique, ne change pas son réglage et n’efface aucune entrée. Il consulte les reports **en cours** lorsqu’une application est autorisée en groupe. [Enregistrement AOSP](https://android.googlesource.com/platform/frameworks/base/+/android16-qpr2-release/services/core/java/com/android/server/notification/NotificationManagerService.java#3968) · [Regroupement par application](https://android.googlesource.com/platform/packages/apps/Settings/+/android16-qpr2-release/src/com/android/settings/notification/history/HistoryLoader.java#50)

## Protocole à exécuter sur Android 16 puis sur One UI 8.5

Pour chaque plateforme, relever la version, l’heure demandée, l’heure du retour, le nombre de cartes visibles, le son et la fiche ouverte. Employer uniquement les notifications de Fictives. Conserver l’historique natif en l’état sur le téléphone personnel. Si nécessaire, activer l’historique avant les essais sur un appareil de test vierge uniquement. Ne jamais vider l’historique pour préparer les essais.

1. **Référence native**. Avec Fictives seule, envoyer Colis 42, noter l’heure et le son initial. Déplier sa carte, relever les durées et essayer la cloche. Contrôler la disparition immédiate, puis le retour d’une seule carte et l’ouverture de la fiche 42. Refaire l’essai avec Livre 17.
2. **Reporter**. Suivre [l’installation](README.md). Avec les listes vides, vérifier que les cartes sont absentes de Reporter et restent dans le volet. Autoriser Fictives seule. Essayer une annulation puis une heure à deux minutes, puis 15 min, 1 h et 3 h sur des essais distincts. Garder la première série sans son facultatif. À chaque fois, compter les cartes par fiche et toucher la carte de retour.
3. **Historique**. S’il est actif, rouvrir les paramètres d’historique avant, pendant, après le retour et après l’ouverture. Sur Samsung, chercher **Notifications → Paramètres avancés → Historique des notifications**. Relever les rubriques, heures et nombres d’entrées pour Fictives. Comparer le report natif et Reporter.
4. **Son et verrouillage**. Répéter avec Livre 17 et le rappel coché, en mode normal, vibreur, silencieux puis Ne pas déranger. Verrouiller avant l’échéance. Vérifier la confidentialité de la carte, le déverrouillage demandé par la tuile et la fiche 17 après ouverture. Refaire avec Colis 42 pour vérifier le risque d’un double son. Restaurer le mode initial.
5. **Groupes**. Émettre « Groupe · deux fiches ». Activer le report groupé pour Fictives, vérifier le compte de deux, confirmer et contrôler les fiches 51 et 52 au retour. Tester le groupe mixte et les trois exclusions individuelles. Vérifier qu’une alarme empêche le report entier. Reporter d’abord une seule fiche, puis vérifier que son délai reste protégé. Tester aussi les deux boutons globaux dans les deux listes et le retrait en cascade.
6. **Redémarrage**. Sur un appareil de test, reporter Colis 42 de 15 min, redémarrer avant l’échéance et déverrouiller. Attendre l’échéance sans réémettre et noter le résultat. Dans un deuxième essai, réémettre le même identifiant après redémarrage, avant l’échéance. Distinguer cette nouvelle émission du retour spontané.

<a id="essai-daccessibilite-separe"></a>
## Piste d’accessibilité close

Le 15 décembre 2026, l’utilisateur a clos cette exploration, satisfait du fonctionnement de Reporter. La sonde indépendante (fichiers retirés du dépôt) a été compilée et son manifeste vérifié. Aucun essai d’activation ou d’exécution n’est prévu.

La liaison est protégée par `BIND_ACCESSIBILITY_SERVICE`. La configuration demande l’accès à la structure des fenêtres, les identifiants des vues et deux types d’événements de `com.android.systemui`. Après l’action manuelle, la sonde demande l’ouverture du volet avec `GLOBAL_ACTION_NOTIFICATIONS` puis inspecte temporairement les identifiants visibles. Elle ne consulte ni titres ni textes, ne clique pas et ne demande aucun report. Android donne un accès potentiellement étendu aux fenêtres. Le bénéfice attendu est un raccourci d’ouverture et un diagnostic de l’interface. L’API ne fournit pas de mécanisme général pour injecter une commande dans chaque carte ou personnaliser les durées de System UI. [API AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)

## Contrôles des APK locaux

Reporter 0.4 retire le blocage des captures dans la fenêtre principale et les dialogues. La mise à jour par ADB a réussi sur le Galaxy et les 17 tests de Reporter passent. L’utilisateur a fourni une capture du Galaxy montrant l’écran principal de Reporter avec Colis 42.

Reporter 0.5 a été installé par ADB et ouvert sur le Galaxy. L’activation et l’apparition de la notification de raccourci restent à confirmer sur le téléphone.

Reporter 0.6 a été installé par ADB et ouvert sur le Galaxy S23 FE le 15 décembre 2026. Android indique la version 0.6 et répertorie Reporter dans les applications récentes. Le parcours tactile des paramètres, la recherche et le traitement de la carte « autres notifications » restent à confirmer sur One UI.

La compilation corrective a ensuite été installée sur le Galaxy sous le même nom de version 0.6. Android confirme le code interne 7. L’ouverture réelle du clavier dans les deux listes et la navigation dans le détail des groupes restent à vérifier sur One UI.

La compilation qui regroupe par application a été installée et ouverte sur le Galaxy sous le nom de version 0.6, code interne 8. Le report groupé de plusieurs notifications dans le volet reste à vérifier sur le téléphone.

La compilation qui étend le report à 48 h a été installée et ouverte sur le Galaxy sous le nom de version 0.6, code interne 9. Les tests JVM couvrent l’acceptation de 48 h, le refus au-delà, le choix du surlendemain et le passage à l’heure d’été ou d’hiver. Un retour effectif à 48 h reste à vérifier sur le téléphone.

Le plafond actuel de Reporter est de 72 h. La compilation qui affiche le délai maximal en cas de refus a été installée et ouverte sur le Galaxy sous le nom 0.6, code interne 12. Les tests JVM vérifient l’acceptation de 72 h avec une notification qui expire plus tard, le refus à égalité avec l’expiration et le calcul du délai maximal en cas de refus. Pour un groupe, Reporter prend la première expiration parmi les éléments sélectionnés. Les 72 h relevées pour Colis 42 correspondent à son expiration observée sur le Galaxy. L’affichage du message de refus reste à vérifier sur One UI.

Le code interne 13 ajoute le choix de l’unité pour chaque durée personnalisée. Les tests JVM confirment la conservation d’un ancien réglage en minutes, le refus de 4 jours et la transmission de 25 secondes à Android après enregistrement depuis le formulaire.

Le code interne 14 affiche les dates disponibles avant le cadran horaire. L’APK a été installé et ouvert sur le Galaxy. Les tests JVM suivent le parcours jusqu’à la confirmation d’un report le troisième jour. Ils vérifient aussi qu’une échéance au-delà de 72 h est refusée et qu’une expiration plus proche réduit la fenêtre de choix. Le parcours tactile reste à vérifier sur One UI.

Reporter 0.7, code interne 15, a été installé et ouvert sur le Galaxy. Le rendu des thèmes, le sélecteur RVB et les tailles de texte restent à vérifier visuellement sur One UI.

La signature v3 et l’alignement sur 4 octets de l’APK de test ont été vérifiés. Son manifeste compilé cible l’API 36 et désactive la sauvegarde. Aucun accès Internet n’est déclaré. PingTuck contient le service d’écoute et la tuile, et demande `POST_NOTIFICATIONS` à l’activation du raccourci. Fictives maintient sa propre application et sa permission de notifications dans son dépôt.

| APK | Empreinte SHA-256 du fichier fourni |
|---|---|
| APK PingTuck archivée · 0.8.20 | `3097267F27DCF2E011BEB00A1A4257AC452E7403E0F3CFB0A044168A93645FF4` |
| APK Reporter antérieure · 0.8.20 archivée | `881859F135F67E20B312248BA621A8E2027DCB3B166D7526A649083168F7A351` |
| APK PingTuck archivée · 0.8.21 | `BAA9883059E00450C2BF30BE638B32746C274442850BB959C246C4D1E67EC329` |
| APK PingTuck archivée · 0.8.22 | `0D69879445CDAC91490E1C3A9F08C145DD2880692AB77B3A062AE764C9C4C323` |
| APK PingTuck · 0.8.23 | `635E692E1155354D955160DD3E3F49189E677447365794F8AA753DB93CE7DC0E` |
