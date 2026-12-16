# Installer Reporter avec ADB

Reporter est un prototype signé pour les essais, destiné à Android 14 ou supérieur. La procédure ci-dessous utilise un ordinateur et un câble USB de données. L’installation et plusieurs essais ont été réalisés sur un Galaxy S23 FE ; les résultats détaillés sont dans [RESULTATS.md](../RESULTATS.md).

## Préparer le téléphone et l’ordinateur

1. Téléchargez les [SDK Platform-Tools officiels](https://developer.android.com/tools/releases/platform-tools), puis extrayez l’archive sur l’ordinateur. Dans les commandes ci-dessous, `adb` doit être accessible depuis le terminal ; sous Windows, vous pouvez ouvrir PowerShell dans le dossier `platform-tools` et utiliser `./adb.exe`.
2. Sur le téléphone, activez les options pour les développeurs et le **débogage USB**, puis connectez-le avec un câble de données. Déverrouillez-le et acceptez l’autorisation du PC lorsque la demande apparaît. Les étapes peuvent varier selon le fabricant. Consultez la [documentation Android](https://developer.android.com/studio/run/device).
3. Téléchargez [Reporter-test.apk](../apk/Reporter-test.apk). Pour un essai sans notification personnelle, téléchargez aussi [Fictives-test.apk](../apk/Fictives-test.apk), un émetteur de notifications de test indépendant.

## Installer

Dans un terminal où `adb` est accessible, placez-vous dans le dossier contenant les APK, puis vérifiez la connexion :

```text
adb devices
```

La liste doit afficher le téléphone avec l’état `device`. Si elle indique `unauthorized`, déverrouillez le téléphone et acceptez la demande d’autorisation. Si aucun appareil n’apparaît, vérifiez le câble, la connexion USB et le débogage. S’il y a plusieurs appareils, sélectionnez le téléphone avec `adb -s NUMÉRO_DE_SÉRIE` dans les commandes suivantes.

```text
adb install -r Reporter-test.apk
adb install -r Fictives-test.apk
```

La seconde commande est facultative. L’option `-r` met à jour une installation compatible tout en conservant ses données. Une mise à jour nécessite notamment la même signature ; en cas de conflit de signature, ne désinstallez pas automatiquement l’application existante : sa désinstallation effacerait ses réglages. Notez le message d’erreur avant de choisir la suite.

Dans PowerShell ouvert directement dans `platform-tools`, utilisez `./adb.exe` à la place de `adb` et indiquez le chemin des APK s’ils se trouvent dans un autre dossier, par exemple :

```powershell
./adb.exe devices
./adb.exe install -r 'C:\chemin\vers\Reporter-test.apk'
```

## Premier essai

1. Ouvrez Reporter et appuyez sur la roue dentée. Dans **Applications autorisées**, cochez **Fictives** et enregistrez.
2. Touchez **Gérer l’accès aux notifications**, puis autorisez explicitement Reporter dans les réglages Android après avoir lu l’avertissement. Cet accès peut exposer les notifications et messages privés d’autres applications ; Reporter en a besoin pour lire les notifications actives et demander leur report au système.
3. Ouvrez Fictives, autorisez ses notifications si Android le demande et créez **Colis 42**. Revenez dans Reporter, choisissez une durée courte et confirmez. Vérifiez ensuite le retour de la notification d’origine et son ouverture.

Reporter n’effectue aucun report automatiquement. Les appels, alarmes et notifications persistantes sont exclus. Android gère le retour de l’original. Après redémarrage, Reporter peut tenter d’afficher une copie locale si l’original manque ; elle peut être tardive, faire doublon ou ouvrir seulement l’application source. Consultez les [limites du secours](SECOURS-REDEMARRAGE.md) et les [résultats](../RESULTATS.md).

Gardez les protections de l’appareil actives. Si Android, Play Protect ou une politique de l’appareil bloque une étape, relevez le message affiché. Vous pouvez désactiver le débogage USB après les essais et retirer l’accès de Reporter aux notifications dans les réglages Android.
