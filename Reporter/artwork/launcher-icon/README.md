# Icône de lancement PingTuck

L’icône validée associe un cadran ivoire et ses deux aiguilles évidées à une punaise violet orchidée `#B13FE4`, sur fond indigo `#29234F`. Le cadran mesure 48 dp de diamètre; le motif complet reste dans la zone centrale de 66 × 66 dp du canevas adaptatif 108 × 108 dp.

- `01-fond.svg` : fond opaque, à bord perdu.
- `02-motif-couleur.svg` : cadran et punaise couleur, fond transparent.
- `03-motif-monochrome.svg` : motif blanc monochrome, fond transparent; aiguilles et séparation au chevauchement évidées.
- `preview-couleur-1024.png` et `.svg` : aperçu carré de 1024 × 1024 px.
- `preview-masques-48.png` et `.svg` : rendus à 48 px sous masques rond et carré arrondi, en couleur et en monochrome.
- `render-previews.ps1` : script d’export des aperçus.

L’icône adaptative Android référence les calques de premier plan couleur, fond et monochrome dans `../res/mipmap-anydpi-v26/ic_launcher.xml`. `ic_report` (petite icône de notification) n’est pas modifiée.
