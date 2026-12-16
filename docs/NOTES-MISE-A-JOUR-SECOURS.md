# Notes de mise à jour — 0.8.17

Ajoute une copie de secours locale pour les notifications reportées, afin de tenter de les rappeler après un redémarrage.

- Reporter conserve temporairement sur l’appareil les informations nécessaires à une copie de secours, pour les notifications reportées après l’installation de cette fonction.
- **Les notifications déjà reportées avant l’installation de cette fonction ne peuvent pas être récupérées par ce mécanisme.**
- La copie de secours peut arriver en retard ou faire double emploi si l’original revient ultérieurement. Elle peut ouvrir l’application d’origine sans retrouver la fiche ou la conversation exacte.
- Compilation de l’APK réussie ; les 51 tests automatisés Robolectric du module Reporter passent. L’essai réel de redémarrage sur Galaxy S23 FE est détaillé dans la documentation des limites.

Le fonctionnement, les limites et les résultats des essais figurent dans [Secours après redémarrage](SECOURS-REDEMARRAGE.md).
