[English](user-guide.md) · **Français**

# Guide d'utilisation

Comment utiliser Trail Ahead une fois les écrans installés sur la montre et l'application sur le téléphone. Pour l'installation, voir [Installation](install.fr.md).

Ce guide correspond à la carte 0.7.8, à l'écran Pente 0.3.0 et à l'application Android 1.9.1. Il décrit les boutons et les menus de la Forerunner 165 ; sur les [autres montres](watches.fr.md), ils peuvent être différents. Les noms des boutons suivent la langue de la montre et du téléphone.

**Sommaire :** [Première sortie](#première-sortie) · [Ajouter les écrans](#1-ajouter-les-écrans-à-une-activité) · [Envoyer un parcours](#2-envoyer-un-parcours-à-la-montre) · [La carte](#3-lécran-carte) · [Navigation](#4-la-navigation) ([est-elle active ?](#la-navigation-est-elle-active-), [désactiver un parcours](#désactiver-un-parcours)) · [L'écran Pente](#5-lécran-pente) · [Zones de carte](#6-des-cartes-pour-un-voyage) · [L'application](#7-lapplication-du-téléphone) · [Tous les réglages](#8-tous-les-réglages) · [Problèmes](#9-en-cas-de-problème)

## Première sortie

1. Ajoutez les écrans « Carte hors ligne » et « Pente » à votre activité (une seule fois, voir la [partie 1](#1-ajouter-les-écrans-à-une-activité)).
2. Dans l'application « Parcours montre » du téléphone, touchez **Ajouter** et choisissez un fichier GPX.
3. Gardez le téléphone à côté, avec Garmin Connect connecté à la montre. Ouvrez l'activité sur la montre, sans la démarrer.
4. Restez sur l'écran carte jusqu'au message **Parcours reçu**. Passez ensuite sur l'écran Pente jusqu'à ce que le profil s'affiche.
5. Attendez le GPS, démarrez l'activité et courez. **La navigation se lance toute seule**, et vous n'avez plus besoin du téléphone.

La carte marche aussi sans GPX : elle montre où vous êtes. Seuls la navigation et l'écran Pente ont besoin d'un parcours.

## 1. Ajouter les écrans à une activité

Sur la montre :

1. Maintenez **UP** appuyé, puis choisissez les activités et applications, votre activité (Course ou Randonnée) et ses paramètres.
2. Choisissez les écrans de données, allez au bout de la liste, puis choisissez d'en ajouter un et **Données personnalisées**.
3. Prenez la disposition à **un seul champ**. La carte et le profil ont besoin de tout l'écran.
4. Comme champ, choisissez **Champs Connect IQ**, puis **Carte hors ligne**.
5. La montre demande « Modifier les paramètres du champ de données ? ». Vous pouvez répondre non : les réglages de départ conviennent pour commencer.
6. Faites de même pour **Pente**.

La Forerunner 165 accepte **deux écrans personnalisés par activité** ; d'autres modèles peuvent être différents. Si « Données personnalisées » n'est pas proposé, supprimez d'abord un écran personnalisé. Faites cet ajout pour chaque activité où vous voulez ces écrans.

Pendant l'activité, passez d'un écran à l'autre avec **UP** et **DOWN**.

## 2. Envoyer un parcours à la montre

**Mettez le parcours dans l'application**, de l'une de ces quatre façons :

- **Ajouter** → **Itinéraire simple** : choisissez où vous allez, l'application trouve le chemin. Voir [Itinéraire simple](#itinéraire-simple).
- **Ajouter** → **Choisir un fichier GPX**.
- Depuis une autre application (Komoot, Strava, vos e-mails, vos fichiers), partagez le fichier GPX vers « Parcours montre ».
- **Ajouter** → **Tracer avec gpx.studio** : tracez un parcours sur une carte, puis touchez **Envoyer à la montre** en haut. Il faut internet.

Un nouveau parcours est automatiquement choisi pour la montre. Pour un ancien, ouvrez-le dans la liste et touchez **Mettre sur la montre**.

**Laissez ensuite la montre le récupérer :**

1. Le téléphone est à côté et Garmin Connect est connecté à la montre.
2. Ouvrez l'activité sur la montre et restez sur l'écran carte. Avant le départ, la montre cherche un parcours environ toutes les 15 secondes.
3. La carte affiche l'avancement, puis **Parcours reçu**, et la montre vibre. L'écran Pente récupère le parcours de son côté.
4. Dans l'application, le parcours indique maintenant **Sur la montre**.

Cela marche aussi pendant une course, mais la montre ne cherche alors qu'une fois par minute, ou moins si le téléphone n'a pas répondu.

**La montre garde un seul parcours à la fois.** Le nouveau remplace l'ancien. Les autres restent dans l'application.

### Itinéraire simple

Pour un trajet du quotidien d'un endroit à un autre, sur les cartes du téléphone.

1. Le **Départ** est votre position. Pour partir d'ailleurs, touchez-le.
2. Choisissez l'**Arrivée** : touchez la carte, ou touchez **Arrivée** pour chercher une ville, des coordonnées ou une adresse.
3. Choisissez **Chemins calmes**, qui évite les routes passantes même si c'est plus long, ou **Le plus court**.
4. Regardez le chemin, sa longueur et son D+, puis touchez **Envoyer à la montre**. Le parcours rejoint votre liste comme les autres.

Cela marche sans internet. Seul **Chercher l'adresse** en a besoin : le texte tapé est alors envoyé au service public de l'IGN, pour la France seulement.
Les deux endroits peuvent être éloignés de 60 km au maximum, à vol d'oiseau.

**Les cartes n'indiquent pas les chemins privés ou fermés** : regardez le parcours avant de partir. Pour une boucle ou un parcours qui passe par des endroits choisis, utilisez gpx.studio.

## 3. L'écran carte

La carte montre les routes, les chemins, les forêts, l'eau, les courbes de niveau et les noms. Sur un parcours, la suite du parcours est en haut. Sans parcours, ou loin de lui, la carte tourne avec vous.

| À l'écran | Signification |
|---|---|
| Flèche rouge | Vous, et la direction où vous allez. Elle ne tourne pas quand vous êtes à l'arrêt |
| Point rouge | Vous, tant que la direction n'est pas connue : marchez environ 5 m |
| Point gris | Pas encore de GPS : ce n'est pas votre position |
| Ligne violette avec de petites flèches | Votre parcours et son sens (rose la nuit) |
| Ligne rouge | Sentier |
| Ligne marron | Chemin large, piste |
| Ligne fine marron clair | Courbe de niveau, avec son altitude |
| Rond rouge avec un N | Le nord |
| Étiquette violette en bas | Distance restante sur le parcours |
| Trait tout en bas | Échelle de la carte |

**Suis-je dans la bonne direction ?** Sur un parcours, regardez la flèche rouge. Elle pointe vers le **haut** quand vous suivez le parcours. Si elle pointe sur le côté ou vers le bas, vous allez ailleurs. Au départ et après un arrêt, il lui faut environ 5 m de marche. Si vous continuez ailleurs sur une dizaine de mètres, la carte s'oriente selon votre propre direction.

**Zoomer au toucher.** Touchez la carte près du bord gauche ou droit. Une fois **−** et **+** affichés, le tiers gauche dézoome et le tiers droit zoome ; le milieu ne fait rien. S'ils n'apparaissent jamais, chaque appui passe au zoom suivant. Il y en a six : environ 300 m, 600 m, 1,2 km, 2,4 km, 5 km et 10 km de large. La carte peut mettre quelques secondes à se redessiner.

**Sans toucher l'écran**, par exemple sur la Forerunner 255, utilisez **Zoom +** et **Zoom −** dans les [réglages du champ](#8-tous-les-réglages).

**Économiser la batterie.** Désactivez **Afficher la carte** dans les réglages du champ. L'écran devient noir, mais garde votre parcours, la distance restante et toutes les indications. Un appui sur l'écran fait revenir la carte.

## 4. La navigation

Il n'y a rien à activer : dès qu'un parcours est sur la montre, l'écran carte vous guide. Si vous partez du milieu du parcours, ou si vous le quittez pour le reprendre plus loin, la montre retrouve votre place.

![Tracé à 40 m, un peu à gauche à une bifurcation, et un virage à gauche](images/map-guidance-fr.png)

*Images du simulateur de la montre. De gauche à droite : vous vous écartez du parcours, une bifurcation approche, un virage approche.*

### La navigation est-elle active ?

Regardez l'écran carte avant de démarrer, dehors et une fois le GPS trouvé. La navigation marche si vous voyez **les deux** :

- l'**étiquette violette** en bas, avec la distance restante, et
- une **étiquette en haut** avec une flèche. Elle est bleue quand vous êtes sur le parcours. Loin du départ, elle est rouge, par exemple « Hors tracé : 2.4 km » : c'est normal, et sa flèche montre où est le parcours.

| Ce que vous voyez à la place | Signification |
|---|---|
| **Recherche GPS** | La navigation commencera une fois le GPS trouvé |
| **Recherche du parcours** | Encore quelques secondes |
| Aucune étiquette en haut ni en bas | Aucun parcours n'est actif : envoyez-en un, ou vérifiez **Parcours** dans les réglages de la carte |

Les réglages de la carte montrent aussi le nom du parcours chargé, sous **Parcours**. Les vibrations ne commencent que quand vous démarrez l'activité.

### Désactiver un parcours

**Sur la montre**, pour la carte : ouvrez les [réglages du champ](#8-tous-les-réglages) et appuyez sur **Parcours** jusqu'à voir **Aucun**. Le parcours reste dans la montre : appuyez encore pour le remettre. Il reste désactivé aussi pour les sorties suivantes, jusqu'à ce que vous le remettiez ou en envoyiez un autre.

**Depuis le téléphone**, pour la carte et l'écran Pente : ouvrez le parcours dans l'application et décochez **Carte** et **Pente**. Ouvrez ensuite l'activité sur la montre sans la démarrer, téléphone à côté. Le parcours disparaît des deux écrans, l'un après l'autre. **Supprimer** fait de même et efface aussi le parcours du téléphone.

### Ce que vous voyez en chemin


- **Étiquette bleue en haut :** la direction et la distance du prochain virage ou de la prochaine bifurcation. Après le dernier, c'est la distance jusqu'à l'arrivée.
- **Dessin d'une bifurcation**, à partir de 100 m avant : tous les chemins que la carte connaît, avec **le vôtre en rose**. La carte zoome quand les chemins sont proches les uns des autres.
- **« n° 1 des 2 connus » :** votre chemin, compté depuis la gauche. Il peut exister des chemins que la carte ne connaît pas : fiez-vous d'abord à la direction (« Un peu à gauche »).
- **Les virages serrés** sont dessinés aussi, à partir de 40 m avant.

### En cas d'erreur

| Message | Signification |
|---|---|
| Orange : **Tracé à 15 m** | Vous vous écartez du parcours, peut-être sur un chemin que la carte ne connaît pas. À partir de 12 m environ, le message s'affiche seulement ; à partir de 18 m environ, la montre vibre aussi. Avec un mauvais GPS, il peut apparaître à tort |
| Rouge : **Mauvais chemin** | Vous avez pris un autre chemin à la dernière bifurcation |
| Rouge : **Mauvais sens** | Vous suivez le parcours à l'envers depuis 40 m |
| Rouge : **Hors tracé : 60 m** | Vous êtes à plus de 40 m du parcours |

La flèche blanche du message indique **où retrouver le parcours**. Le message disparaît quand vous y êtes revenu.

### Ce que veulent dire les vibrations

| Vibrations | Signification |
|---|---|
| 1 longue | **À gauche** au prochain virage |
| 3 courtes et rapides | **À droite** au prochain virage |
| 1 courte | Tout droit au prochain croisement, ou vous êtes revenu sur le parcours |
| 4 moyennes | **Attention :** vous vous éloignez du parcours, mauvais chemin, ou hors du tracé |

La montre ne vibre que si l'activité est en cours, donc ni avant le départ ni en pause. À un croisement, elle vibre environ 60 m avant, et encore une fois juste avant si plusieurs chemins se ressemblent. Pour un virage serré sans croisement, elle vibre environ 40 m avant.

Le réglage **Vibrer aux virages** permet de choisir tous les virages, les croisements seulement, ou aucun. Quand vous le changez, la montre fait sentir la vibration de gauche, puis celle de droite.

## 5. L'écran Pente

Il a besoin d'un parcours sur la montre, et passe tout seul d'une vue à l'autre.

![Le parcours entier, et une montée](images/slope-fr.png)

*Images du simulateur de la montre, avec des valeurs inventées.*

- **Parcours entier** (à gauche) : ce qu'il reste à monter et la distance jusqu'à l'arrivée, le profil avec un point à votre position, et la distance jusqu'à la prochaine montée ou jusqu'à son sommet. La jauge le long du bord, en bas, se remplit avec le D+ fait sur le total. Ce qui est fait est en gris sur le profil.
- **Montée** (à droite), de 200 m avant une montée jusqu'à son sommet : le grand chiffre est la pente des **100 prochains mètres**, avec à côté le D+ qu'il reste et la distance du sommet. Avant le début de la montée, vous voyez à la place à quelle distance elle est. Sous le profil de la montée : sa pente moyenne, sa longueur et sa pente maximale. La jauge montre ce qui est fait de cette montée.

Sur un parcours sans montée, vous voyez la distance qu'il reste, et la jauge montre la distance faite. En dehors du parcours, le bord du haut indique en rouge à quelle distance il est.

Un appui montre l'autre vue pendant 15 secondes. La montre vibre deux fois 200 m avant une montée. Une montée compte à partir de 10 m de dénivelé et de 3 % en moyenne.

**Couleurs de la pente**

| Bleu | Vert | Jaune | Orange | Rouge | Violet |
|---|---|---|---|---|---|
| descente | plat, moins de 3 % | 3 à 6 % | 6 à 10 % | 10 à 15 % | 15 % et plus |

**Valeurs sous le profil.** Il y a de la place pour trois valeurs, à choisir dans les [réglages du champ](#8-tous-les-réglages) : allure, allure moyenne (ø), vitesse, distance, fréquence cardiaque, chrono ou altitude. Au départ, ce sont l'allure, la distance et la fréquence cardiaque. Avec **Aucune** pour les trois, le profil prend plus de place.

## 6. Des cartes pour un voyage

La montre a deux places séparées pour les cartes :

- **Cartes fixes**, environ 60 Mo, par câble USB : les régions où vous êtes la plupart du temps. [Choisissez-les ici](https://nbuton.github.io/trail-ahead/?lang=fr), de préférence dès l'installation. Vous pouvez en [ajouter ou en changer plus tard](install.fr.md#changer-vos-cartes-fixes-plus-tard).
- **Cartes variables**, 10 Mo, depuis le téléphone : plusieurs zones à la fois, autour de points ou le long de tracés GPX, à changer quand vous voulez. C'est le sujet de cette partie.

![Environ 60 Mo de cartes fixes par câble USB, et 10 Mo de cartes variables par le téléphone](images/map-space-fr.svg)

**Que tient dans ces 10 Mo ?** Plus qu'il n'y paraît, car vous pouvez y mettre plusieurs zones à la fois, par exemple :

- **Environ 25 zones de 5 km autour d'un point.** C'est de 20 à 39 selon la région, et de 10 à 16 à Paris et en petite couronne.
- **Ou plusieurs randonnées itinérantes des Alpes**, avec 5 km de chaque côté du tracé GPX :

| Zone le long du tracé | Taille |
|---|---|
| Tour du Mont-Blanc | 3,8 Mo |
| Tour du Queyras | 2,1 Mo |
| Tour des Glaciers de la Vanoise | 1,2 Mo |
| **Les trois ensemble** | **7,1 Mo** |

Il reste alors 2,5 Mo, soit environ 6 zones de 5 km autour d'un point. Avec 3 km de chaque côté, le tour de l'Oisans tient aussi : 8,5 Mo pour les quatre. *Tailles mesurées avec les cartes de l'application, sur des tracés approchés ; l'application indique la taille exacte de la vôtre avant l'envoi.*

**D'abord, une seule fois : les cartes sur le téléphone.** Ouvrez **Cartes** et touchez **Télécharger la France** (900 Mo, en Wi-Fi si possible). Pour d'autres pays, touchez **Autres pays**, ou plus tard **Cartes sur le téléphone**. Le téléchargement continue si vous fermez l'application, et reprend où il en était s'il s'interrompt. Ensuite, plus besoin d'internet.

Sans cartes sur le téléphone, les GPX marchent, mais sans fond de carte et sans dessin des bifurcations. Téléchargez donc les cartes avant d'ajouter un parcours.

**Ensuite, pour chaque voyage :**

1. Dans l'application, ouvrez **Cartes** et touchez **Ajouter**.
2. Choisissez :
   - **Autour d'un point :** une ville, des coordonnées ou votre position, puis une distance de 5 à 40 km.
   - **Le long d'un parcours :** un de vos GPX, puis une marge de 1 à 20 km de chaque côté. C'est aussi le bouton **Zone** dans les détails d'un parcours.
3. Chaque choix indique sa taille et la place qui resterait. Touchez celui que vous voulez.
4. Ouvrez l'activité sur la montre et restez sur l'écran carte, téléphone à côté, jusqu'à ce que l'application indique **Sur la montre**.

**Faites-le chez vous, avant de partir.** Le transfert est lent : environ 7 ko par seconde mesurés, soit 2 à 3 minutes par Mo. L'application affiche le temps restant. Si vous arrêtez en route, il reprendra la fois suivante.

**La liste de vos cartes fixes** est en bas de la page **Cartes**. C'est la montre qui la donne : ouvrez l'application, puis l'écran carte de la montre à côté du téléphone, et attendez environ 30 secondes. Il faut la carte 0.7.5 ou plus récente. L'application ne remet pas ces régions dans vos zones, pour garder la place. Si vous retirez une région fixe, refaites donc les zones qui la touchent.

Il y a **9,6 Mo** de place pour les zones. Pour en libérer, touchez la corbeille à côté d'une zone. Elle disparaît aussi de la montre à sa prochaine connexion.

**Les autres pays, et la place sur le téléphone.** **Cartes** → **Cartes sur le téléphone** montre la France, les autres pays et ce qui est sur le téléphone. La flèche télécharge un pays, la corbeille le supprime. Pays prêts : l'Allemagne, la Belgique, le Luxembourg, la Suisse, l'Italie et l'Espagne. Les outre-mer se téléchargent séparément, presque tous en quelques Mo : la Guadeloupe, la Martinique, la Guyane, La Réunion, Mayotte, Saint-Martin, Saint-Barthélemy, Saint-Pierre-et-Miquelon, la Nouvelle-Calédonie, la Polynésie française, et Wallis-et-Futuna. « Régions frontalières de la France » contient 25 km au-delà de la frontière, assez pour le Tour du Mont-Blanc ; c'est inutile pour un pays téléchargé en entier. La recherche d'une ville trouve aussi les lieux des pays présents sur le téléphone.

Si vous supprimez un pays, les zones complètes sur la montre y restent. Pour en envoyer d'autres, téléchargez-le à nouveau.

## 7. L'application du téléphone

![Un parcours, la grande carte, un itinéraire simple et la page Cartes](images/phone-app-fr.png)

*De gauche à droite : un parcours dans la page Parcours, le même en grand sur la carte, un [itinéraire simple](#itinéraire-simple) et la page Cartes.*

**Page Parcours.** Touchez un parcours pour ouvrir ses détails, et encore une fois pour les fermer. Un seul est ouvert à la fois. Les détails montrent le parcours sur la carte, son profil, le nombre de montées et de virages, et les altitudes minimale et maximale.

| Bouton | Effet |
|---|---|
| **Mettre sur la montre** | Envoie ce parcours à la place de celui de la montre |
| Cases **Carte** et **Pente** | Choisissent quel écran de la montre reçoit le parcours |
| **Renvoyer** | Envoie encore une fois le parcours, par exemple après l'avoir renommé |
| **Agrandir** | Ouvre la carte en plein écran |
| **Zone** | Crée une zone de carte le long de ce parcours |
| **Renommer** | Change le nom, 24 caractères au maximum |
| **Supprimer** | Supprime le parcours du téléphone, et [de la montre](#désactiver-un-parcours) s'il y est |

Les cases et « Renvoyer » n'apparaissent que pour le parcours choisi pour la montre.

**Carte agrandie.** Déplacez-la avec un doigt, zoomez avec deux doigts ou un double appui. Les boutons à droite remontrent tout le parcours et passent d'une carte claire à une carte sombre. Glissez le doigt sur le profil pour voir l'endroit sur la carte, son altitude et sa pente.

**Ce que dit l'application**

| Texte | Signification |
|---|---|
| **En attente de la montre** | Prêt à envoyer : ouvrez l'activité sur la montre |
| **Envoi : 40 %** | Restez près de la montre |
| **Sur la montre** | C'est fait |
| **Non envoyé** | La case de cet écran est décochée |
| **Retrait en attente** | Ouvrez l'activité sur la montre sans la démarrer, et le parcours y sera retiré |
| **Écran pas encore vu** | L'écran Pente n'a jamais contacté l'application : ouvrez-le sur la montre |

L'application marche sans internet, sauf pour gpx.studio, la recherche d'adresse et le téléchargement de cartes. Les parcours vont du téléphone à la montre par Garmin Connect, sur le téléphone lui-même.

## 8. Tous les réglages

**Pour ouvrir les réglages d'un écran :** maintenez **UP** → activités et applications → votre activité → ses paramètres → écrans de données → l'écran voulu → **Champs de données**. Choisissez **Champs Connect IQ**, puis à nouveau le même champ. À la question « Modifier les paramètres du champ de données ? », appuyez sur **START** pour oui. Le plus simple est de le faire avant la course. Chaque appui sur une ligne passe au choix suivant.

**Carte hors ligne**

| Réglage | Effet | Au départ |
|---|---|---|
| Zoom + / Zoom − | Zoome ou dézoome sans toucher la carte | 1,2 km |
| Parcours | Le parcours à suivre, ou Aucun | le dernier reçu |
| Téléphone | Cherche tout de suite un nouveau parcours ou une carte, et affiche le résultat | |
| Afficher la carte | Désactivé : écran noir avec seulement le parcours et les indications, pour économiser la batterie | activé |
| Carte orientée | Désactivé : le nord reste en haut | activé |
| Parcours vers le haut | Sur un parcours, la carte montre la suite du parcours vers le haut. Désactivé : toujours votre propre direction | activé |
| Zoom aux bifurcations | Zoome tout seul là où les chemins sont proches | activé |
| Couleurs | Automatique (sombre après le coucher du soleil), Jour ou Nuit | Automatique |
| Vibrations | Toutes les vibrations de la navigation | activé |
| Vibrer aux virages | Tous les virages, Croisements seulement, ou Non. Les alertes hors du parcours restent | Tous les virages |

**Pente**

| Réglage | Effet | Au départ |
|---|---|---|
| Vue | Automatique, ou toujours Parcours entier ou Montée | Automatique |
| Valeur 1, 2, 3 | Les valeurs sous le profil, ou Aucune | allure, distance, fréquence cardiaque |
| Vibrer avant une montée | Deux vibrations 200 m avant chaque montée | activé |

## 9. En cas de problème

| Problème | À essayer |
|---|---|
| L'application reste sur **En attente de la montre** | Vérifiez que Garmin Connect est connecté à la montre et que l'activité est ouverte sur l'écran carte. Dans les réglages de la carte, appuyez sur **Téléphone** pour chercher tout de suite. Si cela ne suffit pas, quittez l'activité et rouvrez-la. |
| Les réglages de la carte affichent **Tél. : erreur -300** | Le téléphone n'a pas répondu à temps. Ce n'est pas un problème si l'application n'a rien à envoyer : elle arrête d'écouter environ 5 minutes après le dernier envoi. Si un parcours est en attente, ouvrez l'application, vérifiez Garmin Connect et appuyez encore sur **Téléphone**. |
| L'écran Pente affiche **Pas de GPX** | Restez une minute sur cet écran, téléphone à côté. Dans l'application, vérifiez que la case **Pente** est cochée. |
| **Pas de carte ici** | Cet endroit n'est pas sur la montre : envoyez une [zone](#6-des-cartes-pour-un-voyage). |
| Le parcours est là, mais aucun dessin de bifurcation | Le téléphone n'avait pas la carte de cet endroit quand vous avez ajouté le GPX. Installez ou téléchargez la carte, puis supprimez le GPX et ajoutez-le à nouveau. |
| **Recherche du parcours** | La montre cherche votre place sur le parcours. Attendez quelques secondes. |
| Pas de vibrations | Démarrez l'activité, et vérifiez **Vibrations** dans les réglages du champ ainsi que les vibrations de la montre elle-même. |
| L'application dit qu'une autre application utilise la connexion | Redémarrez le téléphone et réessayez. |
| L'application dit qu'il n'y a pas assez de place | Supprimez d'abord une zone. |
| Le champ n'affiche qu'un pourcentage, ou une toute petite carte | Utilisez une disposition à un seul champ. |

**À garder en tête :** la carte ne connaît pas tous les chemins, et le GPS peut se tromper de 10 m ou plus sous les arbres. Ne comptez pas seulement sur la montre pour votre sécurité.
