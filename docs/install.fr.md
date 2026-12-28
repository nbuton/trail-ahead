[English](install.md) · **Français**

# Installation

Comptez environ 15 minutes, sans aucune programmation.

**Il vous faut :**

- Une des [montres Garmin compatibles](watches.fr.md). Seule la Forerunner 165 a été essayée en vrai, les autres dans le simulateur de Garmin.
- Un téléphone **Android** (Android 8 ou plus récent) avec Garmin Connect, déjà associé à la montre. Il n'y a pas de version iPhone.
- Un ordinateur et le câble USB de la montre, une fois pour l'installation.

**Quels fichiers ?**

| Je veux | Sur la montre | Sur le téléphone |
|---|---|---|
| **Seulement la carte** | `OFFLINEMAP.PRG` | `WatchRoutes.apk` |
| **Seulement la pente** | `PENTE.PRG` | `WatchRoutes.apk` |
| **Les deux** | les deux fichiers | `WatchRoutes.apk` |

Les deux fichiers pour la montre sont dans le zip de votre modèle. Quelques montres [n'ont droit qu'à la pente](watches.fr.md#bon-à-savoir).

Vous pouvez commencer par l'un et ajouter l'autre plus tard. La Forerunner 165 accepte deux écrans personnalisés par activité, donc les deux tiennent. D'autres modèles peuvent être différents.

## Cartes fixes et cartes variables

Pour la pente seule, passez cette partie.

![Environ 60 Mo de cartes fixes par câble USB, et 10 Mo de cartes variables par le téléphone](images/map-space-fr.svg)

| | Cartes fixes | Cartes variables |
|---|---|---|
| **Pour** | les régions où vous êtes la plupart du temps | des voyages, des courses, des endroits nouveaux, plusieurs à la fois |
| **Comment** | par câble USB, depuis un ordinateur | sans fil, depuis l'application du téléphone |
| **Ce qui tient** | environ 6 départements français | environ 25 zones de 5 km autour d'un point, ou les tours du Mont-Blanc, de la Vanoise et du Queyras avec 5 km de chaque côté ([détail](user-guide.fr.md#6-des-cartes-pour-un-voyage)) |
| **Place** | environ 60 Mo (31 Mo sur les Venu 2, 2 Plus, 2S, Sq 2 et Sq 2 Music) | 10 Mo, dont 9,6 utilisables |
| **Changer** | [quand vous voulez](#changer-vos-cartes-fixes-plus-tard), en refaisant le fichier et en le copiant de nouveau | ajouter ou enlever une zone dans l'application |

Les deux places sont séparées : remplir l'une ne prend rien à l'autre, et la montre affiche les deux sur le même écran.

**Notre conseil : dès l'installation, mettez en cartes fixes les départements ou les régions où vous êtes la plupart du temps.** Vous n'aurez plus à y penser, et les 10 Mo du téléphone restent libres pour vos voyages. Un département français prend en moyenne 9 à 10 Mo.

## 1. Mettre les écrans sur la montre

**La carte, avec vos régions :**

1. Sur l'ordinateur, ouvrez la [page des cartes](https://nbuton.github.io/trail-ahead/?lang=fr).
2. Choisissez **votre modèle exact** et les régions où vous êtes la plupart du temps, puis cliquez sur **Fabriquer le fichier**. Vous obtenez `OFFLINEMAP.PRG`, qui contient l'écran carte et vos régions.

**La pente, ou la carte sans région :**

1. Téléchargez le zip de **votre modèle exact** dans la [liste des montres](watches.fr.md).
2. Décompressez-le : double-clic sur un Mac, ou clic droit puis **Extraire tout** sous Windows. La montre ne sait pas lire le zip lui-même.
3. Prenez `PENTE.PRG` (pente). Le zip contient aussi un `OFFLINEMAP.PRG` **sans aucune région** : ne le prenez que si vous n'en avez pas fabriqué un sur la page des cartes.

Branchez ensuite la montre avec son câble, et copiez ces fichiers :

**Windows**

1. Ouvrez l'Explorateur de fichiers. La montre est dans « Ce PC ».
2. Ouvrez sa mémoire, puis le dossier `GARMIN`, puis `Apps`.
3. Copiez-y les fichiers.

**Mac**

1. Si la montre apparaît dans le Finder, ouvrez-la et passez à l'étape 3. La plupart des modèles n'y sont pas : installez alors l'application gratuite [OpenMTP](https://openmtp.ganeshrvel.com/).
2. Fermez Garmin Express et les autres programmes qui utilisent la montre, puis ouvrez OpenMTP.
3. Dans la mémoire de la montre, ouvrez le dossier `GARMIN`, puis `Apps`, et copiez-y les fichiers.

Débranchez la montre. Elle installe les fichiers toute seule, puis **les cache** : il est normal de ne plus les voir dans le dossier.

## 2. Mettre l'application sur le téléphone

Sur le téléphone, téléchargez [WatchRoutes.apk](https://github.com/nbuton/trail-ahead/releases/latest/download/WatchRoutes.apk) (0,7 Mo) : l'application envoie les parcours et les cartes à la montre, et télécharge les cartes quand vous le demandez.

Ouvrez le fichier téléchargé pour l'installer. Android demande si votre navigateur peut installer des applications : autorisez-le. Il peut aussi prévenir qu'il ne connaît pas le développeur, car l'application ne vient pas du Play Store.
[À partir de 2027, Android prévoit des étapes en plus](https://developer.android.com/developer-verification) pour ces applications.

Vous avez alors l'application **Parcours montre**.

## 3. Ajouter les écrans à votre activité

Sur la montre, une fois pour chaque activité (Course, Randonnée…). Ce sont les boutons et les menus de la Forerunner 165 ; d'autres modèles peuvent être différents :

1. Maintenez **UP** → activités et applications → votre activité → ses paramètres → écrans de données → ajouter → **Données personnalisées**.
2. Prenez la disposition à **un seul champ**, puis **Champs Connect IQ** → **Carte hors ligne**.
3. Recommencez pour **Pente**.

Plus de détails dans le [guide d'utilisation](user-guide.fr.md#1-ajouter-les-écrans-à-une-activité).

## 4. Les cartes du téléphone

Vos cartes fixes sont déjà sur la montre. Sans elles, l'écran carte est vide au début.

Téléchargez quand même les cartes sur le téléphone, une seule fois : l'application s'en sert pour les cartes variables, et pour trouver les bifurcations de vos parcours, même dans vos régions fixes.

1. Dans **Parcours montre**, ouvrez **Cartes** et touchez **Télécharger la France** (900 Mo, en Wi-Fi si possible), ou **Autres pays**, où se trouvent aussi les outre-mer. Vous pouvez fermer l'application pendant ce temps. Pour la pente seule, aucune carte n'est nécessaire si vos GPX contiennent les altitudes.
2. Pour un endroit en dehors de vos cartes fixes, touchez **Ajouter**, puis **Autour d'un point**. Choisissez un lieu et une distance. Commencez petit : le transfert prend 2 à 3 minutes par Mo.
3. Gardez le téléphone à côté, avec Garmin Connect connecté. Ouvrez l'activité sur la montre, sans la démarrer, et restez sur l'écran carte jusqu'à ce que l'application indique **Sur la montre**.

Pour les parcours, la navigation et tout le reste, voir le [guide d'utilisation](user-guide.fr.md).

## Changer vos cartes fixes plus tard

Vous pouvez changer vos cartes fixes quand vous voulez, aussi souvent que vous voulez : pour ajouter une région, ou en retirer une.

1. Sur l'ordinateur, ouvrez de nouveau la [page des cartes](https://nbuton.github.io/trail-ahead/?lang=fr). Dans le même navigateur, votre dernier choix y est encore. Dans un autre, tout est à cocher de nouveau.
2. Cochez **toutes** les régions que vous voulez sur la montre, celles à garder comme les nouvelles : **le nouveau fichier remplace l'ancien, il ne s'y ajoute pas**.
3. Fabriquez le fichier et copiez-le comme à l'[étape 1](#1-mettre-les-écrans-sur-la-montre). Le reste de l'installation n'est pas à refaire.

Vous ne savez plus quelles régions sont sur la montre ? À partir de la carte 0.7.5 et de l'application 1.9, leur liste est en bas de la page **Cartes** de l'application du téléphone. Après le changement, ouvrez l'écran carte de la montre près du téléphone pour la mettre à jour.

Si les zones ou le parcours envoyés par le téléphone manquent ensuite, renvoyez-les depuis l'application. Si vous retirez une région, une zone qui la touche peut avoir un trou : supprimez cette zone et refaites-la.

## Mettre à jour

Téléchargez les nouveaux fichiers et refaites les étapes 1 et 2, par-dessus les anciens. Mettez toujours à jour **la montre et le téléphone ensemble** : une version récente de l'un peut mal marcher avec une ancienne version de l'autre. Ne désinstallez pas l'application, sinon ses parcours et ses cartes sont perdus. Vos parcours et vos zones restent dans l'application du téléphone.

Si vous avez choisi des régions sur la [page des cartes](https://nbuton.github.io/trail-ahead/?lang=fr), refaites-y un fichier au lieu de prendre `OFFLINEMAP.PRG` dans le zip, qui ne contient aucune région. Si les zones ou le parcours envoyés par le téléphone manquent ensuite, renvoyez-les depuis l'application.

## Désinstaller

- **Montre :** supprimez « Carte hors ligne » et « Pente » avec Garmin Express sur un ordinateur, ou avec l'application Connect IQ Store.
- **Téléphone :** désinstallez « Parcours montre » comme toute application.

## En cas de problème

| Problème | À essayer |
|---|---|
| L'ordinateur n'affiche pas la montre | Déverrouillez la montre, débranchez-la et rebranchez-la. Prenez le câble d'origine : certains ne font que charger. |
| « Carte hors ligne » n'est pas dans la liste sur la montre | Vérifiez que le fichier a été copié dans `GARMIN/Apps`, qu'il vient du zip de votre modèle exact, et redémarrez la montre. |
| Android refuse d'installer par-dessus une application déjà là | Elle a une autre signature, par exemple parce que vous l'avez fabriquée vous-même. Désinstallez-la d'abord ; ses parcours sont alors perdus. |
| Le nouveau fichier de carte ne change rien sur la montre | Le nom doit être exactement `OFFLINEMAP.PRG`, pas `OFFLINEMAP (1).PRG`. Sinon, supprimez « Carte hors ligne » comme indiqué plus haut, et copiez le fichier de nouveau. |
| La carte reste vide | Vous êtes peut-être en dehors de vos cartes : ajoutez la région par câble (étape 1) ou envoyez une zone (étape 4). Avant le signal GPS, la montre montre la première zone qu'elle contient. |

Les autres problèmes sont dans le [guide d'utilisation](user-guide.fr.md#9-en-cas-de-problème).
