[English](install.md) · **Français**

# Installation

Comptez environ 15 minutes, sans aucune programmation.

**Il vous faut :**

- Une Garmin **Forerunner 165**. Les fichiers sont faits pour cette montre seulement, pas pour la Forerunner 165 Music ni d'autres modèles.
- Un téléphone **Android** (Android 8 ou plus récent) avec Garmin Connect, déjà associé à la montre. Il n'y a pas de version iPhone.
- Un ordinateur et le câble USB de la montre, une fois pour l'installation.

**Quels fichiers ?**

| Je veux | Sur la montre | Sur le téléphone |
|---|---|---|
| **Seulement la carte** | `OFFLINEMAP.PRG` | `WatchRoutes.apk` |
| **Seulement la pente** | `PENTE.PRG` | `WatchRoutes.apk` |
| **Les deux** | les deux fichiers | les deux fichiers |

Vous pouvez commencer par l'un et ajouter l'autre plus tard. La Forerunner 165 semble accepter deux écrans personnalisés par activité, donc les deux tiennent.

## 1. Mettre les écrans sur la montre

Sur l'ordinateur, téléchargez ce que vous avez choisi :

- Carte : [OFFLINEMAP.PRG](https://github.com/nbuton/trail-ahead/releases/latest/download/OFFLINEMAP.PRG)
- Pente : [PENTE.PRG](https://github.com/nbuton/trail-ahead/releases/latest/download/PENTE.PRG)

Branchez ensuite la montre avec son câble, et copiez les fichiers :

**Windows**

1. Ouvrez l'Explorateur de fichiers. La montre est dans « Ce PC ».
2. Ouvrez sa mémoire, puis le dossier `GARMIN`, puis `Apps`.
3. Copiez-y les fichiers.

**Mac**

1. Un Mac n'affiche pas la montre tout seul. Installez l'application gratuite [OpenMTP](https://openmtp.ganeshrvel.com/).
2. Fermez Garmin Express et les autres programmes qui utilisent la montre, puis ouvrez OpenMTP.
3. Dans la mémoire de la montre, ouvrez le dossier `GARMIN`, puis `Apps`, et copiez-y les fichiers.

Débranchez la montre. Elle installe les fichiers toute seule, puis **les cache** : il est normal de ne plus les voir dans le dossier.

## 2. Mettre l'application sur le téléphone

Sur le téléphone, téléchargez [WatchRoutes.apk](https://github.com/nbuton/trail-ahead/releases/latest/download/WatchRoutes.apk) (0,7 Mo) : l'application envoie les parcours et les cartes à la montre, et télécharge les cartes quand vous le demandez.

Ouvrez le fichier téléchargé pour l'installer. Android demande si votre navigateur peut installer des applications : autorisez-le. Il peut aussi prévenir qu'il ne connaît pas le développeur, car l'application ne vient pas du Play Store.
[À partir de 2027, Android prévoit des étapes en plus](https://developer.android.com/developer-verification) pour ces applications.

Vous avez alors l'application **Parcours montre**.

## 3. Ajouter les écrans à votre activité

Sur la montre, une fois pour chaque activité (Course, Randonnée…) :

1. Maintenez **UP** → activités et applications → votre activité → ses paramètres → écrans de données → ajouter → **Données personnalisées**.
2. Prenez la disposition à **un seul champ**, puis **Champs Connect IQ** → **Carte hors ligne**.
3. Recommencez pour **Pente**.

Plus de détails dans le [guide d'utilisation](user-guide.fr.md#1-ajouter-les-écrans-à-une-activité).

## 4. Envoyer votre première carte

Au début, l'écran carte est vide. Les cartes vont d'abord sur le téléphone, une seule fois, et de là vous envoyez à la montre les endroits dont vous avez besoin.

1. Dans **Parcours montre**, ouvrez **Cartes** et touchez **Télécharger la France** (900 Mo, en Wi-Fi si possible), ou **Autres pays**. Vous pouvez fermer l'application pendant ce temps. Pour la pente seule, aucune carte n'est nécessaire si vos GPX contiennent les altitudes.
2. Touchez **Ajouter**, puis **Autour d'un point**. Choisissez un lieu et une distance. Commencez petit : le transfert prend 2 à 3 minutes par Mo.
3. Gardez le téléphone à côté, avec Garmin Connect connecté. Ouvrez l'activité sur la montre, sans la démarrer, et restez sur l'écran carte jusqu'à ce que l'application indique **Sur la montre**.

Il y a de la place pour 9,6 Mo à la fois. Pour les parcours, la navigation et tout le reste, voir le [guide d'utilisation](user-guide.fr.md).

## Mettre à jour

Téléchargez les nouveaux fichiers et refaites les étapes 1 et 2, par-dessus les anciens. Vos parcours et vos zones restent dans l'application du téléphone.

**Vous aviez la version 1.7 ou plus ancienne de l'application ?** L'application séparée « Cartes de France (montre) » ne sert plus. Dans **Parcours montre**, ouvrez **Cartes** → **Cartes sur le téléphone** → **Reprendre les cartes** : rien n'est téléchargé à nouveau. Désinstallez ensuite l'ancienne avec le bouton qui apparaît.

Si vous avez fabriqué la carte vous-même avec vos départements, ne mettez pas le fichier `OFFLINEMAP.PRG` de la version publiée par-dessus : il ne contient aucun département.

## Désinstaller

- **Montre :** supprimez « Carte hors ligne » et « Pente » avec Garmin Express sur un ordinateur, ou avec l'application Connect IQ Store.
- **Téléphone :** désinstallez « Parcours montre » et « Cartes de France (montre) » comme toute application.

## En cas de problème

| Problème | À essayer |
|---|---|
| L'ordinateur n'affiche pas la montre | Déverrouillez la montre, débranchez-la et rebranchez-la. Prenez le câble d'origine : certains ne font que charger. |
| « Carte hors ligne » n'est pas dans la liste sur la montre | Vérifiez que le fichier a été copié dans `GARMIN/Apps`, que la montre est une Forerunner 165 (pas la Music), et redémarrez-la. |
| Android refuse d'installer par-dessus une application déjà là | Elle a une autre signature, par exemple parce que vous l'avez fabriquée vous-même. Désinstallez-la d'abord ; ses parcours sont alors perdus. |
| La carte reste vide | Envoyez une zone (étape 4). Avant le signal GPS, la montre montre la première zone qu'elle contient. |

Les autres problèmes sont dans le [guide d'utilisation](user-guide.fr.md#9-en-cas-de-problème).
