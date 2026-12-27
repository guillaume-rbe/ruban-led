# Nouveautés

Chaque version publiée a ici sa section `## <versionName>` : `release.sh` la reprend comme texte de la release GitHub (et refuse de publier sans elle).

## 1.3

- **Passer à ton Binnacle, réparé** : l'écran A007 n'a pas la commande `su`, donc le remplacement de la 1.0 ne pouvait pas démarrer. L'app passe maintenant l'ADB de l'écran en root le temps du remplacement, comme `adb root` depuis un ordinateur, puis le remet comme avant. Elle vérifie aussi que le script a vraiment démarré, et ne relit plus le résultat d'un ancien essai.
- **Appels dans la Tesla (essai)** : une carte, visible une fois ton Binnacle installé, permet à l'écran de se connecter à la voiture comme un téléphone. Le son et le micro des appels CarPlay passent alors par la Tesla, la musique aussi. Rien n'est écrit dans le système : **un redémarrage de l'écran annule tout**, et il faut alors appuyer de nouveau. Si l'écran n'a pas les réglages nécessaires, l'app le dit et ne change rien. À faire en P. Pas encore essayé dans la voiture.

## 1.2

- **Le ruban réglable depuis Binnacle** (1.1.3 ou plus récent) : une page « Ruban LED » dans le panneau de droite (glisser du doigt) change la couleur permanente, la luminosité (celle de la nuit pendant la nuit), allume ou éteint le ruban, et active ou non l'animation à l'arrêt. Les réglages sont enregistrés ici, comme depuis l'app ou l'iPhone. Seul Binnacle peut envoyer ces ordres (permission propre à Binnacle), quatre en tout, chacun vérifié ; aucun n'est pris voiture verrouillée. Rien n'est envoyé à la voiture.

## 1.1

- **Le ruban dans Binnacle, en direct** : l'app envoie à Binnacle (celui de `guillaume-rbe/binnacle`, 1.1.0 ou plus récent) la couleur des 15 segments du **tableau de bord** (jamais les portières), à chaque image envoyée au ruban : Binnacle la dessine en ligne de lumière sous la vitesse, avec les animations. Dans un seul sens, des couleurs seulement, protégé par une permission propre à Ruban LED.

## 1.0

- **Passer à ton Binnacle en un appui** : si le Binnacle et le CarPlay de lotech sont installés, l'app propose (une fenêtre à l'ouverture, et une carte « Mon Binnacle ») de les remplacer par les tiens (`github.com/guillaume-rbe/binnacle`) : CarPlay qui se connecte tout seul, sans notifications du téléphone, mises à jour depuis ton GitHub. Elle télécharge la dernière version, vérifie la taille, l'empreinte et ta signature, puis, en root par l'ADB de l'écran : garde les réglages des deux applis, les désinstalle, installe les tiennes avec leurs autorisations, remet les réglages et l'appairage CarPlay de l'iPhone, refait de Binnacle l'écran d'accueil. Environ 1 min, voiture en P. Journal : `/data/local/tmp/ruban-switch/log`.

## 0.32

- **Trois nouvelles animations à l'arrêt, au hasard** : **Lucioles** (des points doux naissent n'importe où, dérivent puis s'éteignent), **Étoiles filantes** (des traînées partent d'un bout ou de l'autre, à vitesse variable), **Gouttes de couleur** (une goutte tombe sur un segment et s'étale en onde des deux côtés). Chaque lumière a sa teinte tirée autour de la couleur permanente ; tout s'allume et s'éteint en fondu. Réglables dans le fichier des animations (version 3) et dans le simulateur.
- **Autopilot : le ruban clignote en bleu quand la voiture demande de tenir le volant** (code 9 `driverwarning`, celui de l'effet bleu de Binnacle), tant que la demande dure ; plus vite si elle insiste (niveau 2). Même option que le bleu de l'Autosteer. Passe devant l'animation d'arrêt, pas devant une porte ouverte, les warnings ou la marche arrière.
- **Fenêtre Google « position désactivée » fermée toute seule** : au démarrage à froid, l'écran coupe la position un instant et « Localiser mon appareil » ouvre sa fenêtre avant que l'app ne remette la position (journal du 28 nov. : encore affichée 45 s après). L'app regarde maintenant pendant 2 min si elle est au premier plan et la ferme (touche Retour).
- **Vitesse 255 ignorée** : le boîtier CAN envoie `carspeed=255` (« inconnue ») pendant une charge au Superchargeur et la garde jusqu'au départ suivant (29 nov., 11:45 → 14:42). Ce n'est plus pris pour une vitesse. L'affichage 255 km/h vient de Binnacle, qui montre la valeur telle quelle.
- **Journal : flashs du ruban pendant une animation** : une commande « tout le ruban » (allumer, éteindre, couleur fixe) envoyée pendant une animation est notée avec ce qui jouait et d'où elle vient, et un état du ruban qui ne correspond à aucune des 8 dernières images envoyées est noté « ÉCART ».
- **Journal : panneau de limitation** : chaque changement de la limite de vitesse envoyée par le boîtier CAN (`speedlimit`) est noté, pas seulement une fois par minute (sur une semaine, jamais plus de 110 vu : à 130 sur autoroute, le boîtier envoie 0, d'où l'absence de panneau dans Binnacle).

## 0.31

- **Marche arrière sans blanc** : le ruban clignote toujours, par paliers jaune → ambre → orange → rouge selon le radar arrière le plus proche, de plus en plus vite à l'approche (jaune sans obstacle).
- **Après la nuit, la couleur et la luminosité d'avant** : au début de la nuit, l'app retient la couleur et le % du ruban, et les remet tels quels à la fin de la nuit (ou au prochain allumage si le ruban était éteint), au lieu d'une valeur par défaut.
- **Mode nuit en cours ou non**, en première ligne sous « Mode nuit » (écran et iPhone) : « ● Nuit en cours : ruban à 20 % jusqu'à 7 h, puis 60 % comme avant » ou « Jour : luminosité normale, nuit à 19 h ». La ligne se met à jour toute seule (toutes les 15 s sur l'écran). Dessous, les horaires, puis l'heure d'été ou d'hiver et la date du prochain changement.

## 0.30

- **Animation à l'arrêt à chaque arrêt** (c'était 1 fois sur 4). La fréquence se règle maintenant dans le **fichier des animations** (`arret.une_fois_sur`), donc avec « Mise à jour des animations », sans nouvelle version de l'app ; le champ « Arrêt : 1 sur » a disparu des réglages.
- **Marche arrière jaune → rouge** : l'app lit les radars arrière (code 4). Avec un obstacle, le ruban passe en couleur fixe du jaune (loin) au rouge (tout près) ; sans obstacle, le blanc qui respire comme avant. Seuils (`marche_arriere.rouge_a` / `jaune_a`) dans le fichier des animations.
- **Heure d'été / d'hiver affichée** sous « Mode nuit » (écran et iPhone) : celle que l'app voit, le fuseau, l'heure de début de la nuit ce soir et la date du prochain changement.
- **Portes ouvertes : clignotement jusqu'à la fermeture** (plus de durée maximale ; le champ « Durée max » a disparu).
- **Recharge sans alerte** : dès que la recharge commence, le ruban passe à la jauge verte même si une porte ou le coffre clignotait ; pendant la recharge, ouvrir ou fermer une porte, le coffre ou le frunk (et les warnings) ne fait plus clignoter en rouge.

## 0.29

- **« Mise à jour des animations » tout en haut**, sur la première ligne, à droite de l'état de la connexion au ruban. Les étapes et la barre s'affichent dans une fenêtre (aussi quand la mise à jour est lancée depuis l'iPhone).
- **Nouvelles animations proposées à l'ouverture** : seulement quand on ouvre soi-même l'app (pas au retour d'un écran d'Android ni au réveil de la voiture avec l'app affichée) ; si l'écran a Internet et que GitHub a d'autres animations que celles en place, une fenêtre demande « Mettre à jour les animations ? ». Rien ne s'affiche sans Internet ou si elles sont déjà à jour ; « Plus tard » ne redemande pas pour cette version.
- **Section « Debug » repliée** : envoi des journaux, journal détaillé, codes CAN et derniers événements sont sous un seul bouton.
- **Textes raccourcis partout** : état (portes et verrouillage sur une ligne, l'état de l'app CAN seulement en cas de souci), règles, page iPhone (le lien, le code et une ligne d'état), mises à jour. Boutons de test : « Tests » → Allumage, Extinction, Clignotement, Animation à l'arrêt.
- **Écran plus compact** : les deux couleurs côte à côte, tous les nombres (nuit, clignotement, animations) sous « Réglages » avec un seul « Enregistrer », « Mise à jour de l'app » et « Animations d'origine » dans « Ruban et application ».
- Page iPhone : mêmes textes raccourcis.

## 0.28

- **Mise à jour des animations sans réinstaller l'app** : carte « Animations », bouton « Mise à jour des animations ». Il ne télécharge que le fichier des animations (`animations/animations.json` sur GitHub) et montre chaque étape : recherche, téléchargement avec sa barre, vérification, mise en place. La carte dit quelle version est en place ; « Animations d'origine » revient à celles de l'app. Le fichier règle les animations à l'arrêt et peut en ajouter de nouvelles.
- **Animations à l'arrêt plus lisibles** : Croisement, Du centre vers les bouts et Scintillement sur fond éteint (seules les lumières qui bougent sont allumées, avec une traîne plus courte et moins d'étoiles à la fois) ; Respiration lente descend à 5 % au lieu de 20 %.
- **Page iPhone : mises à jour** : « Mise à jour des animations » et « Mise à jour de l'app » sur la page, avec les mêmes étapes et la même barre que sur l'écran (qui télécharge depuis GitHub, avec Internet). L'installation de l'app reste à confirmer sur l'écran de la voiture : fenêtre d'Android, ou notification « Mise à jour prête » si elle ne s'ouvre pas.
- **Simulateur** (dossier `simulateur` du dépôt) : une page web qui joue toutes les animations de l'app sur les trois rubans, avec les mêmes délais et couleurs, et prépare le fichier des animations.
- Le réglage « Écran : position activée » n'est plus affiché (il reste actif) ; ses relevés vont dans le journal au lieu de « Derniers événements ».

## 0.27

- **Vitesse presque plus journalisée** : elle ne sert qu'à reconnaître l'arrêt en D, déjà noté à part (« arrêt en D après avoir roulé », « repart »). Le journal détaillé ne l'écrit plus qu'au passage des seuils de cette règle (0, 1 et 15 km/h), et une fois par minute sinon. Le journal du 24 nov. passerait d'environ 22 800 à environ 1 800 lignes.

## 0.26

- **Page iPhone : plus de blocage sans raison** : les icônes que le navigateur demande tout seul (Safari, Firefox : `favicon`, `apple-touch-icon…`) comptaient comme des mauvais codes, et 5 suffisaient à bloquer l'iPhone 1 min (vu le 24 nov. à 7 h 36). Elles ne comptent plus, et un bon code efface les erreurs passées.
- **Page iPhone : interrupteurs rouges** quand ils sont activés, comme dans l'app (ils étaient verts).
- **Journal détaillé environ 3 fois plus léger** : un message de vitesse n'est écrit que si la vitesse ou un autre champ change (la puissance instantanée changeait à chaque message, toutes les 70 ms), et une animation fait une ligne de résumé (nombre d'images, accusés moyen et max) au lieu de deux lignes par image. Le 24 nov., cela aurait fait environ 7 000 lignes au lieu de 22 800.

## 0.25

- **Contrôle depuis l'iPhone pendant CarPlay** (option, activée par défaut, carte « Contrôle depuis l'iPhone ») : Ruban LED sert une page web sur le Wi-Fi de CarPlay, avec la même chose que son écran (état, allumer / éteindre / couleur permanente, boutons de test, couleurs permanente et d'alerte, règles, derniers événements). L'adresse (`http://…:8080/<code>`) s'affiche en grand dans la carte (hors CarPlay : la dernière adresse vue) et dans « Derniers événements » à chaque connexion de l'iPhone ; à mettre en favori ou sur l'écran d'accueil de l'iPhone depuis Safari. Elle ne répond que sur le Wi-Fi de CarPlay, jamais sur un autre réseau, et seulement avec le code à 6 chiffres de l'adresse (« Nouveau code » pour en changer). Ce qui est changé depuis l'iPhone s'affiche aussitôt sur l'écran de l'app.
- **Couleurs en trois barres** dans l'app, comme sur la page iPhone : teinte, saturation et luminosité, chacune avec son dégradé, au lieu des roues (toujours verrouillées par défaut).
- **« Alerte à l'ouverture »** : une seule option pour les portières, le coffre et le frunk, au lieu de « Clignoter quand une porte s'ouvre » et « … aussi coffre et frunk ».
- **Mode nuit** : début (hiver, été), fin et luminosité réglables sous un bouton « Horaires et luminosité », dans l'app et sur la page iPhone, avec leur propre bouton « Enregistrer les horaires ».
- **Plus d'animation d'arrêt pendant les manœuvres** : après une marche arrière, un arrêt en D ne compte qu'une fois la voiture repartie au-dessus de 15 km/h (le 23 nov., en alternant D et R pour se garer, une animation partait pour 0,3 s). Depuis P, le premier arrêt compte comme avant.
- Texte de la règle « Blanc en marche arrière » : le blanc respire.

## 0.24

- **Fenêtre « Aucun accès à la position » : vraie correction** : le mode « réseau seul, sans GPS » des versions 0.19 à 0.23 ne laissait aucun fournisseur de position sur l'écran (il n'a pas de position par le réseau), donc la position restait coupée pour toutes les applis et Google affichait toujours sa fenêtre. La position passe maintenant en mode **appareil seul (GPS)** : elle est activée, sans scans Wi-Fi ni réseau Google, et sans module GPS branché rien ne tourne.
- **Marche arrière : le blanc respire** (de 15 % à 100 % et retour, toutes les 2 s) au lieu d'être fixe.
- **Plus de fausse « Auto Hold » en P** : le champ que l'app prenait pour l'Auto Hold est en fait le frein de parking (vrai en P, faux en roulant et aux feux). Il n'est plus lu ; l'arrêt en D après avoir roulé reste la seule détection.
- **Limiteur de vitesse retiré** : le relevé `speedlimitsw` n'apparaît plus dans « Derniers événements ». Ce champ est l'affichage du panneau de vitesse, et le limiteur n'a aucun champ dans le flux de la voiture.

## 0.23

- **Animation à l'arrêt sans l'Auto Hold** : le boîtier CAN du kit ne transmet pas l'Auto Hold sur cette Model 3 (vérifié le 23 nov. : deux Auto Hold, aucun message). L'arrêt est donc reconnu autrement : voiture à **0 km/h en D après avoir roulé** (même au pas). L'animation part après 1 s d'arrêt, toujours une fois sur 4 au hasard, et s'arrête au départ ou en passant en P, R ou N. Si un jour le boîtier transmet l'Auto Hold, il compte aussi.
- Le journal note chaque « arrêt en D après avoir roulé » et chaque « repart ».

## 0.22

- **Plus de fermeture forcée au redémarrage du service** : le service répond à Android à chaque demande de démarrage (ouverture de l'app, chien de garde, mise à jour), et plus seulement la première fois. Le 23 nov., un redémarrage tombé pendant une de ces demandes avait fait fermer l'app par Android (elle était repartie seule 20 s après).

## 0.21

- **Page mieux répartie** : les cartes « Journaux » et « Derniers événements » passent à gauche, sous « Couleurs », et les deux colonnes finissent à la même hauteur : la page défile beaucoup moins.
- **Boutons alignés** : « Couleur permanente » (sur deux lignes) n'est plus décalé vers le bas, les trois boutons d'action ont la même hauteur ; même chose pour les champs des réglages (« Clignot. (ms) »).
- **Événement « Écran : position » lisible** : il ne contient plus le message d'erreur Android « Broken pipe ».

## 0.20

- **Journal de débogage** : tout ce que l'app voit et fait est gardé sur l'écran (un fichier par jour, 7 au plus : aujourd'hui et les 6 jours d'avant, d'après la date du fichier ; 150 Mo au plus, de quoi garder une semaine avec de longs trajets ; les plus anciens sont supprimés automatiquement, vérifié chaque heure et juste après minuit) : événements, décisions des règles avec leur raison (« Auto Hold : pas d'animation, recharge »…), chaque message CAN avec tous ses champs, chaque commande Bluetooth avec son accusé de réception et son délai, les réponses du ruban, l'état de la liaison, les commandes de l'écran et les plantages.
- **Journal détaillé** (option, activée par défaut) et **codes CAN en plus** (ex. `2,3,4` ou `0-127`) : enregistrer d'autres données de la voiture sans nouvelle version.
- **Bouton « Envoyer les journaux »** (24 h, ou tout) dans la carte « Journaux » : chaque étape s'affiche (✓ / ✗ avec la raison) avec une barre d'avancement. Jusqu'à 20 Mo compressés par envoi (150 à 200 Mo de texte), préparés et envoyés en flux sans tout charger en mémoire. Envoi chiffré avec certificat client vers un serveur personnel, ouvert seulement à la demande ; l'en-tête donne l'état complet de l'app et son logcat.

## 0.19

- **Plus de fenêtre « accès à la position désactivé » au démarrage** (option, activée par défaut) : cette fenêtre de Google (Localiser mon appareil, « Fermer / Activer la localisation ») venait de la Position coupée. À chaque démarrage, Ruban LED met la Position de l'écran en **mode réseau seul, sans GPS** (aucun module n'est branché ; la précision de la localisation Google étant coupée, pas de scans Wi-Fi non plus). Passe par l'ADB réseau de l'écran, comme Binnacle ; l'état avant / après et l'écran au premier plan un peu après le démarrage sont notés dans « Derniers événements ». Désactiver l'option remet le mode d'avant.

## 0.18

- **Plus réactif** : les images d'animation ne s'accumulent plus quand le Bluetooth ralentit (la plus récente remplace celle qui attend), pause entre deux envois réduite (40 → 8 ms, le ruban accuse réception), ruban prêt dès que ses notifications sont activées, et plus d'« allumer » inutile avant le clignotement d'une porte (il part un envoi plus tôt).
- **Connexion au réveil** : quand la voiture se réveille (écran allumé), l'app se connecte au ruban tout de suite au lieu d'attendre le prochain essai (jusqu'à 2,5 s), puis réessaie toutes les 0,5 s pendant 30 s.
- **Commande couleur courte** : une couleur unie part en 13 octets au lieu de 87. Cette commande n'a pas été capturée depuis l'app ZENGGE : l'app la vérifie une fois sur le ruban (« Derniers événements » dit si elle est reconnue) et garde la commande longue sinon.
- Code : une seule vérification « une animation tourne déjà » pour toutes les règles ; changer une couleur ne fait plus clignoter la jauge de recharge.

## 0.17

- **Animation à l'arrêt** (option, activée par défaut) : au feu rouge, quand la voiture tient l'arrêt en Auto Hold depuis plus d'1 s, une fois sur 4 au hasard, une animation au hasard sur le tableau de bord jusqu'au départ : respiration lente, croisement (une lumière part de chaque bout et rejoint l'autre), du centre vers les bouts, scintillement ou vague de couleur.
- **Coffre d'abord en arrivant** : si le coffre (ou le frunk) s'ouvre en premier en arrivant, le ruban clignote en rouge comme d'habitude (l'animation d'allumage s'arrête si elle tournait), puis l'**animation d'allumage** se joue quand une portière s'ouvre, au lieu du clignotement : on la voit en montant dans la voiture.
- **Bleu à l'Autosteer** (option, activée par défaut) : quand l'Autosteer s'active, le ruban passe 1 s dans le bleu de l'Autopilot de Binnacle, à la luminosité du moment, puis revient à la couleur permanente.
- **Blanc en marche arrière** (option, activée par défaut) : en marche arrière, le ruban passe en blanc doux, un peu plus fort que la couleur permanente (+30 points, 50 % la nuit), puis revient à la normale en D ou en P.
- **Limiteur de vitesse, à vérifier** : le champ `speedlimitsw` (sens inconnu) est noté dans « Derniers événements » à chaque changement, pour voir au prochain trajet s'il suit le limiteur.
- Réglage « Arrêt : 1 sur » (4 par défaut, 1 = à chaque arrêt).
- **Boutons de test masqués**, sous le bouton « Boutons de test », et renommés pour être plus clairs : « Animation d'allumage », « Animation d'extinction », « Clignotement d'alerte » et le nouveau « Animations à l'arrêt » (les 5 animations l'une après l'autre, 10 s chacune à chaque appui).

## 0.16

- **Mise à jour sans Internet** : le bouton « Mise à jour » ne reste plus bloqué sur « Téléchargement… ». Sans connexion, il abandonne en quelques secondes (30 s au plus) et affiche « Mise à jour impossible : pas de connexion Internet ».

## 0.15

- **Nouvelle jauge de recharge** : une barre verte fixe au milieu du tableau de bord, aussi large que le pourcentage de batterie (50 % = la moitié du tableau de bord). De chaque bout, un remplissage vert court vers elle, en boucle (~5 s).
- Sur les portes, c'est un remplissage vert de l'arrière vers l'avant qui finit dans la barre (à l'avant de la porte). À 100 %, tout est vert fixe.
- Toujours seulement voiture déverrouillée.

## 0.14

- **Couleurs verrouillées** : les roues de couleur et les jauges de luminosité sont verrouillées (et grisées) par défaut, pour qu'un doigt qui fait défiler la page ne change plus une couleur par erreur (la couleur d'alerte était passée au bleu le 17 nov.).
- Un bouton dans la carte « Couleurs » les déverrouille ; elles se reverrouillent en quittant l'app ou 2 min après le dernier réglage.

## 0.13

- **Musique à la connexion CarPlay** (option, activée par défaut) : quand l'iPhone se connecte et que rien ne joue 3 s plus tard, l'app envoie « lecture » à CarPlay, et l'iPhone relance sa dernière appli audio (YouTube Music…).
- Demande une fois l'accès aux notifications d'Android (bouton dans la carte « Règles »), pris en compte dès qu'il est donné, sans redémarrer l'app.

## 0.12

- **Verrouillage mieux reconnu** : un déverrouillage à moitié vu (un seul des deux flashs) n'est plus pris pour un verrouillage qui éteignait le ruban à l'arrivée.
- Une porte ouverte voiture « verrouillée » compte comme une arrivée, même pendant une animation.

## 0.11

- **Dépôt à part** : l'app a son propre dépôt, `guillaume-rbe/ruban-led`, et y cherche désormais ses mises à jour.
- README complet (captures, explications), documentation des données CAN utilisées, licence GPL-3.0 comme Binnacle.
