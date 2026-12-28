<p align="center"><img src="docs/images/logo.png" width="112" alt="Logo de Trail Ahead"></p>

<h1 align="center">Trail Ahead</h1>

<p align="center">
Cartes hors ligne et guidage pour la randonnée, la course et le trail,<br>
dans les activités Randonnée et Course des <b>montres Garmin sans cartes</b>.
</p>

<p align="center">
<a href="README.md">English</a> · <b>Français</b><br>
<a href="docs/install.fr.md"><b>Installer</b></a> · <a href="docs/user-guide.fr.md">Guide d'utilisation</a> · <a href="https://github.com/nbuton/trail-ahead/releases/latest">Dernière version</a>
</p>

![Une bifurcation sur la montre, un parcours dans l'application Android et une montée sur la montre](docs/images/hero-fr.png)

> Encore en test. Utilisé sur une vraie **Forerunner 165** ; [27 autres montres](docs/watches.fr.md), comme les vívoactive 5, Venu 3 et Forerunner 265, ont été essayées seulement dans le simulateur de Garmin. Il faut un téléphone **Android**. Il y a des cartes de la France et de ses outre-mer, de l’Allemagne, de la Belgique, du Luxembourg, de la Suisse, de l’Italie et de l’Espagne.
> C'est un projet personnel. Il n'est ni fait ni approuvé par Garmin.
> Ne comptez pas seulement dessus pour votre sécurité : la carte ne connaît pas tous les chemins.

## La carte hors ligne

<img align="right" src="docs/images/guidance-fr.gif" width="300" alt="Animation : la carte suit le coureur et montre le bon chemin à une bifurcation">

Une carte détaillée avec les chemins, le relief et le zoom, comme écran en plus dans votre activité habituelle. Pas besoin de téléphone ni d'internet en route.

- **Elle marche sans parcours**, et montre où vous êtes.
- **Avec un parcours GPX, elle vous guide.** Avant une bifurcation, elle dessine les chemins et montre le bon en rose.
- **Elle vous prévient** quand vous vous écartez du parcours, et montre comment y revenir.
- Couleurs de jour et de nuit, et six zooms de 300 m à 10 km.

<br clear="right">

![La carte pendant la course, une vue plus large et les couleurs de nuit à une bifurcation](docs/images/map-views-fr.png)

## L'écran Pente

Le profil de tout le parcours, puis chaque montée en détail dès 200 m avant son début : pente, longueur et ce qu'il reste. En dessous, jusqu'à trois valeurs au choix, comme l'allure, la distance et la fréquence cardiaque.

<p align="center"><img src="docs/images/slope-fr.png" width="640" alt="Le parcours entier, et une montée"></p>

## L'application Android

Elle montre vos parcours GPX sur la carte hors ligne avec leur profil, et en envoie un à la montre. Elle trouve un itinéraire simple d'un endroit à un autre sans internet, découpe des zones de carte autour d'un point ou le long d'un parcours, et contient gpx.studio.

![Un parcours avec son profil, le même en grand sur la carte, un itinéraire simple et les zones de carte sur la montre](docs/images/phone-app-fr.png)

*Les images viennent du simulateur de la montre et de l'application lancée sur un ordinateur, avec des parcours et des valeurs inventés. La montre et le téléphone autour sont dessinés.*

## Que voulez-vous installer ?

**Cherchez d'abord votre montre dans la [liste des montres compatibles](docs/watches.fr.md).** Chaque modèle a son propre fichier, un zip qui contient les fichiers ci-dessous.

| Choix | Sur la montre | Sur le téléphone |
|---|---|---|
| **Seulement la carte** | `OFFLINEMAP.PRG` | `WatchRoutes.apk` |
| **Seulement la pente** | `PENTE.PRG` | `WatchRoutes.apk` |
| **Les deux** | les deux fichiers | `WatchRoutes.apk` |

Les fichiers sont dans la [dernière version](https://github.com/nbuton/trail-ahead/releases/latest). Il n'y a rien à compiler, et n'importe quel ordinateur avec un port USB convient.

**[Installation pas à pas](docs/install.fr.md)**, puis le [guide d'utilisation](docs/user-guide.fr.md) pour la navigation, les zones de carte et les réglages.

### Cartes fixes et cartes variables

![Environ 60 Mo de cartes fixes par câble USB, et 10 Mo de cartes variables par le téléphone](docs/images/map-space-fr.svg)

**Dès l'installation, mettez en cartes fixes les régions où vous êtes la plupart du temps :** [choisissez-les sur cette page](https://nbuton.github.io/trail-ahead/?lang=fr) et copiez le fichier par câble USB. Les 10 Mo du téléphone restent libres pour vos voyages.

Ces 10 Mo contiennent plusieurs zones à la fois : environ 25 zones de 5 km autour d'un point, ou le Tour du Mont-Blanc, le tour du Queyras et le tour des Glaciers de la Vanoise ensemble, avec 5 km de chaque côté du tracé. [Plus d'exemples](docs/user-guide.fr.md#6-des-cartes-pour-un-voyage)

La [compilation](docs/build.md), le [fonctionnement du code](docs/how-it-works.md) et la [licence](README.md#licence) sont décrits en anglais.

## Données

© contributeurs OpenStreetMap et Overture Maps Foundation (ODbL). Altitudes : Copernicus DEM.
