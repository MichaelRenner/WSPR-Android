# WSPR pour Android

[English](README.md) | [Deutsch](README.de.md) | **Français**

**Weak Signal Propagation Reporter sur votre smartphone ou tablette Android.**

Version de développement actuelle : **0.2.27**. Android 10 ou version ultérieure.

**0.2.27 bêta :** La confirmation de puissance CAT exige la même classe WSPR en dBm et un dépassement de la cible inférieur ou égal à 10 %. Hamlib intégré refuse les réglages prévus trop élevés avant écriture et vérifie la puissance relue. Il s’agit du réglage, et non de la puissance RF mesurée. Les ports CAT USB choisis explicitement sont enregistrés par modèle ; après reconnexion, un port correspondant de manière unique est restauré, sinon il faut le sélectionner à nouveau. Essais matériels en attente.

**0.2.26 bêta :** Le backend Hamlib intégré autorise désormais l’émission WSPR selon les capacités PTT CAT série et les plages TX USB/PKTUSB, sans liste fixe de modèles. Pour les nouveaux postes, sélectionner le port CAT USB. Le paramètre **PTT lead time** est enregistré par modèle (200 ms par défaut) sans modifier le début audio WSPR. Augmenter cette durée si le PTT est confirmé trop tard. La lecture de puissance RF et la vérification audio USB restent obligatoires. Les nouvelles configurations doivent être testées sur le matériel.

**0.2.25 bêta :** La réception locale continue lors de l’activation ou désactivation des rapports. Les envois WSPRnet via Hamlib exigent la confirmation USB/PKTUSB sur une fréquence WSPR connue. Tune (30 secondes maximum) et le volume multimédia sont disponibles dans TX. La puissance Hamlib sélectionnée reste affichée ; un écart de lecture bloque TX. Les essais bêta continuent.

**0.2.24 bêta :** CAT est réglé sur None lors d’une nouvelle installation. Le TH-D74 via Hamlib reçoit aussi sur 2 m (144,489 MHz) et 70 cm (432,300 MHz), bande B en USB et pas de réglage suffisamment fin. TH-D75 : Native USB CAT (RX uniquement) ; Hamlib 4.7.2 ne propose pas de modèle TH-D75. IC-7610 (Hamlib 3078) : CAT RX/TX, USB DATA, confirmation PTT et commande/lecture de puissance RF ; choisir CI-V Port A, le débit correspondant (115200 bauds par défaut), l’audio USB et désactiver le split. Les essais externes IC-7610 ont confirmé l’émission reçue et l’audio RX ; la puissance et les rapports RX restent à vérifier.


Développée par **DD0UL Digital Radio Labs**, WSPR pour Android transforme un appareil Android en interface de traitement numérique du signal et de commande d'une station radioamateur WSPR. Générez des signaux WSPR, décodez les transmissions reçues, observez la propagation et pilotez des émetteurs-récepteurs compatibles sans ordinateur dédié.

WSPR est un mode numérique pour signaux faibles conçu pour étudier la propagation radioélectrique. Les stations échangent des messages courts contenant l'indicatif, le locator et la puissance d'émission dans des créneaux synchronisés de deux minutes.

## À qui s'adresse cette application ?

- Aux radioamateurs intéressés par la propagation, les expérimentations d'antennes et le QRP.
- Aux opérateurs en portable souhaitant se passer d'ordinateur.
- Aux opérateurs qui installent une station de surveillance en réception seule.
- Aux radioécouteurs et débutants souhaitant découvrir WSPR avec la démonstration hors ligne avant de connecter un poste.

Le téléphone génère et traite des signaux audio ; il n'émet pas lui-même de radiofréquences sur les bandes radioamateur. La réception réelle nécessite un récepteur adapté, et l'émission nécessite un émetteur-récepteur ainsi que les autorisations appropriées.

## Fonctionnalités

- Émission WSPR avec synchronisation UTC automatique, fréquence et niveau audio réglables.
- Formats de messages WSPR standard et étendus (types 1, 2 et 3).
- Récepteur/décodeur natif wsprd, spectrogramme en cascade d'environ deux minutes, niveau d'entrée et progression du créneau.
- Réception continue au premier plan entre les émissions, y compris pendant les créneaux TX sautés.
- Émissions uniques ou répétées avec probabilité d'émission réglable.
- Sélection manuelle de la bande et lecture de fréquence avec les équipements CAT compatibles.
- CAT par USB et CAT réseau via Hamlib rigctld ; PTT par CAT en option.
- Rapports de réception locaux et envoi facultatif à WSPRnet.
- Rapports de réception en ligne de vos propres émissions via wspr.live.
- Saisie manuelle du locator Maidenhead ou calcul à partir de la position.
- Paramètres de station persistants, affichage de la cascade réglable et interface en anglais, allemand et français.
- Démonstration hors ligne sans poste ni compte : aperçus RX et TX de dix secondes clairement identifiés comme simulations.
- Synchronisation facultative de la puissance RF, connexion CAT automatique et fonctionnement audio/VOX manuel.

## Prérequis et matériel pris en charge

Android 10 ou version ultérieure. Pour le fonctionnement réel, reliez la sortie audio du récepteur au téléphone et, pour émettre, la sortie audio du téléphone à l'émetteur. Selon le poste et le téléphone, une interface audio USB, un adaptateur USB OTG ou une interface audio isolée adaptée peut être nécessaire. Le CAT et l'audio constituent des connexions logiquement distinctes, même lorsqu'ils utilisent le même câble USB.

| Poste | Connexion CAT par USB | Débit par défaut (bauds) |
| --- | --- | --- |
| Yaesu FTX-1 | USB-C latéral, Enhanced (CAT-1) | 38400 |
| Kenwood TS-480HX / SAT | Port COM via adaptateur USB-RS-232 avec RTS/CTS | 9600 |
| Xiegu X6100 | DEV, CH342 SERIAL-B | 19200 |
| Kenwood TH-D74 / TH-D75 (RX uniquement) | USB CDC intégré, bande B | 9600 |
| Yaesu FT-897 / FT-897D | Adaptateur CAT, 8N2 | 4800 |
| Icom IC-705 / IC-706 / MkII / MkIIG | USB CAT ou adaptateur CI-V | 19200 / 9600 |

D'autres postes peuvent être utilisables en mode audio manuel ou via un serveur Hamlib rigctld compatible. La présence d'un profil CAT ne signifie pas que toutes les combinaisons audio/PTT ont été testées. Le FTX-1 a été testé avec l'audio USB, la lecture de fréquence, la commande PTT par CAT et la modulation WSPR.

### TH-D74 / TH-D75 en USB direct (expérimental)

Sur le poste, sélectionner Menu 980 USB Function > COM+AF/IF Output. Désactiver le TNC/KISS et les sorties série GPS/APRS non sollicitées pour les essais. Sélectionner la bande B seule, le VFO, la démodulation USB, la sortie AF (et non IF/detect) et le réglage fin ; régler d'abord manuellement une fréquence WSPR de référence (dial). Connecter directement un seul poste à l'hôte USB Android à l'aide d'un câble de données. Dans Settings, choisir USB CAT, le modèle Kenwood exact et 9600 bauds, puis établir la connexion. Autoriser l'accès USB. Sélectionner explicitement l'entrée audio USB du poste et autoriser l'accès au microphone. La fréquence de la bande B est interrogée par les commandes FO, VM et MD terminées par CR ; l'application vérifie l'ID avant tout changement de fréquence. La sélection explicite d'une bande conserve les données de l'enregistrement FO, sélectionne USB et vérifie la fréquence ; en cas de refus, régler manuellement. L'envoi des rapports RX exige la confirmation du VFO et du mode USB. L'émission et la tonalité de test sont désactivées pour ces profils. Aucun serveur rigctld n'est nécessaire. La validation matérielle reste à effectuer, notamment pour les descripteurs USB et le format audio du D75.

## Connexions testées

La [matrice des essais matériels (CAT backend, Transceiver, Baud rate, Status et Remarks)](TESTED-CONNECTIONS.md) répertorie les essais réalisés et ceux qui restent à effectuer. Un modèle présent dans Hamlib n'est pas nécessairement une connexion testée. Les nouveaux rapports de test sont bienvenus. Le tableau commun est tenu en anglais.

## Installation

Le projet fournit actuellement des APK de développement via [GitHub Actions](https://github.com/MichaelRenner/WSPR-Android/actions/workflows/android.yml).

1. Ouvrir une exécution réussie du workflow de la branche main.
2. Télécharger **WSPR-Android-debug** dans Artifacts (une connexion à GitHub peut être nécessaire).
3. Extraire le fichier ZIP et ouvrir app-debug.apk sur l'appareil Android.
4. Si nécessaire, autoriser l'installation depuis l'application utilisée pour ouvrir l'APK.

Autre possibilité : utiliser ADB et activer le débogage USB sur un ordinateur Linux :

```sh
apkdir=$(mktemp -d)
unzip "$HOME/Downloads/WSPR-Android-debug.zip" -d "$apkdir"
adb -d install -r "$apkdir/app-debug.apk"
```

Les mises à jour nécessitent des clés de signature compatibles. La désinstallation efface les paramètres de l'application. La distribution via Google Play et F-Droid est prévue, mais n'est pas annoncée comme disponible actuellement.

## Captures d'écran

Captures d'écran réelles de la version 0.2. Les images provisoires floutées sont explicitement signalées et seront remplacées après de nouveaux essais matériels.

| Démo RX | Démo TX | RX réel |
| --- | --- | --- |
| <img src="docs/screenshots/demo-rx.png" width="230" alt="Démo RX"> | <img src="docs/screenshots/demo-tx.png" width="230" alt="Démo TX"> | <img src="docs/screenshots/live-rx.png" width="230" alt="RX réel"> |
| Réception synthétique accélérée et décodage natif | Aperçu audio et exemples de rapports | Réglages de la cascade et stations décodées |

| Connexion CAT | Sélection du poste | Paramètres audio |
| --- | --- | --- |
| <img src="docs/screenshots/settings-cat.png" width="230" alt="Connexion CAT"> | <img src="docs/screenshots/settings-radio.png" width="230" alt="Sélection du poste"> | <img src="docs/screenshots/coming-soon.png" width="230" alt="Image provisoire"> |
| Audio/VOX manuel, USB CAT et rigctld | Profils de postes disponibles | **Capture d'écran à venir** |

| TX réel | Rapports de réception TX réel | Dialogue de connexion USB |
| --- | --- | --- |
| <img src="docs/screenshots/coming-soon.png" width="230" alt="Image provisoire"> | <img src="docs/screenshots/live-tx-reports.png" width="230" alt="Rapports de réception TX réel"> | <img src="docs/screenshots/usb-attachment.png" width="230" alt="Sélecteur d'application USB Android"> |
| **Capture d'écran à venir** | Rapports de réception réels sur 2 m de DL2RN à 100 km | Android propose WSPR pour Android : Just once ou Always |

| Types de messages WSPR et puissance RF | | |
| --- | --- | --- |
| <img src="docs/screenshots/live-tx-message-types.png" width="230" alt="Types de messages WSPR et puissance RF"> | | |
| Types 1, 2, 3 et Auto ; lecture de puissance et tonalité audio | | |

## Prise en main : essayer la démonstration

Les nouvelles installations démarrent en mode Demo Mode. Les stations déjà configurées conservent le mode réel. Ouvrir RX pour lancer ou rejouer un signal de test WSPR généré localement et observer la cascade ainsi que le message décodé. Ouvrir TX pour découvrir la génération du signal. Les rapports de démonstration sont des exemples et non des rapports de réception radio réels.

La démo RX présente 120 secondes de données synthétiques dans un aperçu de dix secondes clairement identifié, suivi d'un véritable décodage natif. La démo TX visualise également un créneau de 120 secondes en dix secondes et diffuse un extrait audio à sa hauteur tonale réelle via la sortie multimédia Android habituelle. Cet extrait n'est pas un message WSPR complet et décodable. La synchronisation du WSPR réel reste inchangée. Déconnecter l'audio du poste ou désactiver le VOX avant la lecture. Aucune commande CAT, autorisation microphone, localisation, compte, connexion Internet ou transmission de spots n'est nécessaire. Un bandeau permanent identifie la simulation. Settings permet de passer au mode réel ; Privacy policy ouvre la notice de confidentialité intégrée, hors ligne, dans la langue sélectionnée.

## Prise en main : recevoir des signaux réels

1. Relier la sortie audio du récepteur à l'appareil Android.
2. Passer en mode réel dans Settings et sélectionner l'entrée audio adaptée.
3. Régler le récepteur sur une fréquence WSPR de référence en USB ou dans un mode de données USB adapté. Désactiver RIT/XIT.
4. Autoriser l'accès au microphone si nécessaire et ouvrir RX.
5. Garder l'application au premier plan et attendre un créneau UTC complet commençant à une minute paire, plus le temps de décodage.

La cascade affiche l'audio reçu ; les stations décodées apparaissent dans la liste RX. Régler le gain et le niveau de noir de la cascade pour améliorer la lisibilité ; ces réglages ne modifient pas l'entrée du décodeur. Veiller à la synchronisation de l'horloge de l'appareil. La réception est possible sans activer TX ni les rapports en ligne.

## Configuration de la station et émission

Dans Settings, choisir la langue, les entrées/sorties audio et, éventuellement, le mode de commande du poste. CAT None permet un fonctionnement audio/VOX manuel ; USB et rigctld se connectent automatiquement au retour au premier plan ou lors d'une modification de configuration, avec possibilité de réessayer. La synchronisation facultative de puissance RF lit la consigne à la connexion et la convertit en valeur WSPR en dBm la plus proche ; les modifications explicites sont vérifiées par relecture. Les profils USB directs compatibles avec cette fonction sont FTX-1 et TS-480 ; la prise en charge Hamlib dépend du backend. Les profils RX seuls ne peuvent ni émettre ni synchroniser la puissance. Dans TX, saisir votre indicatif autorisé, le locator Maidenhead et la puissance d'émission en dBm. L'icône de localisation permet de déterminer le locator ; la saisie manuelle est aussi possible.

| Puissance RF | Puissance WSPR |
| --- | --- |
| 100 mW | 20 dBm |
| 1 W | 30 dBm |
| 5 W | 37 dBm |
| 10 W | 40 dBm |

Régler la fréquence et le niveau audio WSPR. Commencer avec un faible niveau audio et vérifier la propreté de la modulation et la puissance RF réelle. Sélectionner USB ou le mode de données USB adapté sur le poste avant d'émettre ; vérifier le mode même avec le CAT.

Start TX arme une émission pour le prochain créneau UTC techniquement disponible, quelle que soit la probabilité configurée. Activer Repeat et régler la probabilité TX pour alterner émissions et réception. Après la première émission, les créneaux suivants sont tirés au sort à l'avance selon la probabilité indépendante configurée (par exemple 20 %, et non systématiquement un créneau sur cinq). Next TX affiche l'heure effectivement programmée et le compte à rebours ; avant l'armement, Next possible TX indique le prochain créneau admissible. Les créneaux sautés sont comptabilisés à leur début ; la réception continue pendant l'attente. STOP suivi de START TX démarre une nouvelle session avec un premier créneau garanti sous réserve des vérifications habituelles du poste, de l'audio et de la synchronisation. Le mode de message Auto alterne les messages codés après les émissions terminées. STOP annule les émissions programmées et demande le retour en réception.

Les émissions WSPR commencent aux minutes UTC paires et durent environ 111 secondes. Les pages TX et RX affichent la fréquence de référence du poste lorsqu'elle est disponible. Par exemple, une fréquence de référence de 144,489000 MHz et une tonalité audio minimale de 1500 Hz correspondent à une fréquence RF de 144,490500 MHz en USB. Vérifier les plans de bandes locaux et les droits d'émission avant toute transmission.

## Câblage (Wiring)

WSPR for Android offre plusieurs possibilités de connexion entre un appareil Android et un émetteur-récepteur. Les exemples suivants distinguent la commande du poste (CAT/PTT) des liaisons audio en réception et en émission.

### Single-cable setup – commande complète par USB

![Single-cable setup](docs/wiring/single-cable.png)

Un seul câble USB de données transporte l'audio RX/TX et les commandes CAT, notamment la fréquence et le PTT, si le poste et le backend sélectionné prennent en charge ces fonctions. La puissance RF peut également être synchronisée si elle est prise en charge. Selon le téléphone, le poste et le câble, un adaptateur OTG peut être nécessaire côté téléphone ; ce cas a notamment été observé avec le Xiegu X6100.

Dans Settings, sélectionner USB CAT, le modèle/backend approprié ainsi que l'entrée et la sortie audio. Autoriser l'accès USB. Cette configuration est particulièrement pratique en portable, sans ordinateur.

### Audio + network CAT setup – commande via le réseau

![Audio + network CAT setup](docs/wiring/network-cat.png)

Un ordinateur portable ou un autre ordinateur exécute le service Hamlib `rigctld`. Configurer le modèle du poste, l'interface série, le débit et la méthode PTT sur cet ordinateur. Exemple sous Linux :

```sh
rigctl -l
ls -l /dev/serial/by-id/
rigctld -m 3087 -r /dev/ttyACM1 -s 19200 -P RIG -T 192.168.1.50 -t 4532
```

Cette configuration du X6100 est donnée à titre d'exemple ; adapter le numéro de modèle, le chemin du périphérique, le débit, la méthode PTT et l'adresse locale du serveur. Le port TCP par défaut est 4532. Dans Settings, choisir **rigctld (TCP)**, puis saisir le nom d'hôte ou l'adresse IP de l'ordinateur et le port. Le téléphone communique avec l'ordinateur par Wi-Fi, et l'ordinateur commande le poste via CAT. L'audio circule directement entre le téléphone et le poste, et non via rigctld. Le poste doit disposer d'interfaces audio et de commande utilisables séparément.

Utiliser un réseau local de confiance et ne pas exposer de ports rigctld non authentifiés à Internet. Configurer une temporisation maximale d'émission sur le poste avant d'activer le PTT par CAT. Voir [Network CAT](NETWORK-CAT.md).

### Audio / VOX setup – fonctionnement sans CAT

![Audio / VOX setup](docs/wiring/audio-vox.png)

Les postes sans interface CAT ou audio USB appropriée peuvent également être utilisés. Un adaptateur audio adapté relie le téléphone à l'entrée microphone (MIC) du poste et, pour la réception, à la sortie haut-parleur/casque ou à une connexion audio DATA/ACC appropriée. Selon le matériel, l'adaptateur peut assurer la conversion audio USB, l'adaptation des niveaux et des impédances ainsi que l'isolation galvanique. La prise microphone seule ne fournit que le trajet audio d'émission.

Dans Settings, sélectionner **None (Audio / VOX)**. Régler manuellement la fréquence, le mode et la puissance RF sur le poste. Le passage en émission peut être commandé par le VOX audio du poste ou par une interface externe avec PTT déclenché par l'audio, si disponible. Régler les niveaux audio et le VOX, puis vérifier le retour fiable en réception avant tout fonctionnement sans surveillance.

### Autres possibilités de câblage

Ces exemples ne sont pas exhaustifs. Des configurations mixtes, des cartes son externes, des interfaces à isolation galvanique, des hubs USB et des circuits PTT séparés sont également envisageables. Chaque station radioamateur peut être très particulière ; la meilleure configuration dépend du poste, de l'appareil Android, des interfaces disponibles et des besoins de l'opérateur. Toutes les combinaisons n'ont pas été testées.

## Commande du poste

### CAT direct par USB

Dans Settings, sélectionner USB CAT, le profil du poste et les paramètres série correspondants, puis brancher le câble de données USB. Le CAT se connecte automatiquement si possible ; utiliser Retry CAT connection si nécessaire. Autoriser l'accès USB Android lorsque cela est demandé. Vérifier la fréquence VFO affichée avant de choisir une bande WSPR ou d'activer le PTT.

Pour le FTX-1, respecter CAT-1 RATE (normalement 38400 bauds) et utiliser un bit d'arrêt. Dans Settings, sélectionner l'entrée et la sortie audio USB du poste. Vérifier la lecture du VFO, puis sélectionner une bande WSPR et confirmer le mode USB. N'activer le CAT PTT facultatif que si nécessaire. En cas de synchronisation de puissance RF, confirmer la consigne relue avant d'armer TX. Le TS-480 utilise le menu 56 (4800 bauds nécessitent deux bits d'arrêt) ; le profil X6100 utilise l'adresse CI-V A4.

Les changements de bande sont manuels et disponibles lorsque TX est désarmé. L'application vérifie la fréquence lue et redémarre la réception après le réglage. Le routage audio reste configurable séparément.

### CAT réseau avec Hamlib

Dans Settings, choisir rigctld (TCP), saisir le nom d'hôte ou l'adresse IP du serveur Linux et le port (normalement 4532), puis se connecter. Configurer sur le serveur le modèle du poste, le périphérique série, le débit et la méthode PTT.

Sur les systèmes Linux dérivés de Debian, installer Hamlib :

```sh
sudo apt install libhamlib-utils python3
rigctl -l
ls -l /dev/serial/by-id/
```

Consulter [CAT réseau et configuration Linux](NETWORK-CAT.md) (en anglais) pour la configuration complète du serveur, le proxy de protection, les mesures de sécurité PTT et le dépannage. Le CAT réseau transporte les commandes de contrôle, pas l'audio.

Le CAT PTT est désactivé par défaut au démarrage de l'application. Ne l'activer qu'après vérification de la connexion et configuration d'une temporisation maximale d'émission sur le poste, notamment en réseau. Ne pas exposer de ports rigctld non authentifiés à Internet. Si la connexion échoue pendant une émission, vérifier le poste sur place et le remettre en RX si nécessaire. Garder l'application au premier plan.

## Rapports de réception et services Internet

La page TX récupère via l'interface publique wspr.live les rapports distants des émissions terminées. Ces rapports comprennent la station réceptrice, le locator, la fréquence, le SNR et la distance. Ils peuvent arriver avec plusieurs minutes de retard ; l'absence de résultats ne prouve pas que personne n'a reçu votre signal.

Pour contribuer avec vos propres rapports de réception, activer **Send reception reports to WSPRnet** dans Settings. L'envoi est désactivé par défaut. Configurer d'abord un indicatif de réception valide, un locator et une fréquence de référence USB connue. Seuls les nouveaux spots décodés admissibles sont envoyés. Désactiver l'envoi lors de l'utilisation de signaux synthétiques ou de test locaux.

L'audio n'est pas envoyé. Les rapports en ligne nécessitent un accès Internet. L'application peut générer et décoder WSPR localement sans Internet.

## Confidentialité

Les paramètres de station et les préférences audio sont enregistrés localement. L'accès à la localisation sert au calcul du locator sur demande. Les consultations des rapports en ligne et les envois facultatifs des rapports de réception échangent avec les services concernés des identifiants de station, des informations temporelles et des données de réception. Les rapports WSPRnet sont publics.

Ouvrir **Privacy policy** dans l'application pour lire la notice intégrée en anglais, allemand ou français, ou consulter le [code source de la notice de confidentialité](docs/privacy.html). La publication publique via Pages et les coordonnées définitives relatives à la confidentialité doivent être confirmées avant la soumission aux boutiques d'applications.

## Compilation à partir du code source

Prérequis : JDK 17, Gradle 8.9, compilateur C et Make, Android SDK Platform 35, Build-Tools 35.0.0, NDK 28.2.13676358 et CMake 3.22.1. Définir ANDROID_HOME sur le répertoire du SDK.

```sh
git clone https://github.com/MichaelRenner/WSPR-Android.git
cd WSPR-Android
git submodule update --init --recursive
bash tools/build-wsprd.sh
export WSPRD_HOST="$PWD/build/wsprd-host/wsprd"
export WSPR_FIXTURE="$PWD/build/wsprd-host/wspr_fixture"
gradle testDebugUnitTest assembleDebug --warning-mode all
adb -d install -r app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions exécute les tests unitaires et empaquette le décodeur natif pour quatre ABI Android.

- [Workflow de compilation](.github/workflows/android.yml)
- [Intégration du décodeur natif](WSPRD-INTEGRATION.md)
- [CAT réseau et rapports de réception](NETWORK-CAT.md)
- [Historique des modifications](CHANGELOG.md)

## État du projet et contributions

Cette application expérimentale open source est en développement actif. Tous les postes, appareils Android et scénarios de rapports de réception radio n'ont pas encore été vérifiés. Les évolutions prévues comprennent le changement automatique de bande, des essais matériels plus étendus et la préparation à la distribution via Google Play et F-Droid.

Les rapports de bogues, suggestions de fonctionnalités et contributions sont les bienvenus via [GitHub Issues](https://github.com/MichaelRenner/WSPR-Android/issues). Pour les problèmes matériels, préciser la version de l'application, la version d'Android, le modèle du poste, la connexion audio/CAT et les étapes permettant de reproduire le problème.

## Développement logiciel assisté par l'IA

Une part importante du code source propre à WSPR for Android a été générée à l'aide de l'intelligence artificielle (OpenAI ChatGPT). La conception, les exigences fonctionnelles, l'évaluation technique et les essais pratiques sont réalisés sous la direction de Michael Renner (DD0UL), avec le soutien de bêta-testeurs bénévoles. Les composants open source intégrés, tels que Hamlib et wsprd, ont été développés indépendamment de ce projet.

## Licence et références

GPL-3.0-only.

- [Guide d'utilisation WSJT-X](https://wsjtx.github.io/wsjtx/guide-full.html)
- [WSPRnet](https://wsprnet.org/)
- [wspr.live](https://wspr.live/)
- [Documentation Hamlib rigctld](https://hamlib.sourceforge.net/html/rigctld.1.html)
- [Générateur indépendant de signaux de test WSPR](https://github.com/pavel-demin/wsprd/blob/master/wsprsim_utils.c)

73 de Micha, DD0UL

## Intégration native de Hamlib (expérimentale)

Le backend Hamlib USB intégré déduit les fréquences WSPR disponibles des plages de réception et des modes USB/PKTUSB du modèle choisi (y compris LF/MF et VHF/UHF si le profil implémenté le permet). La liste apparaît après connexion dans Settings et RX. Les bandes sans plage d'émission applicable ou profil TX autorisé sont indiquées **RX uniquement**. L'émission WSPR est bloquée si la fréquence et le mode relus ainsi que le décalage audio ne correspondent pas à une plage TX. Les données manquantes sont traitées de manière prudente. La première liste RX renseignée et sa liste TX correspondante décrivent la variante par défaut de Hamlib, et non une autorisation d'émettre locale ou une validation matérielle. La liste fixe des modèles USB/PTT est remplacée par des vérifications de capacités ; les limites de réglage de la bande B du TH-D74 restent inchangées. Les modèles nécessitant un CAT non série ou un adaptateur USB non pris en charge ne sont pas couverts. Vérifier les limites régionales et la configuration du poste. Native USB CAT et rigctld externe conservent leur sélection de bande actuelle. Avec **None (Audio / VOX)**, toutes les bandes WSPR manuelles restent disponibles ; sélectionner la fréquence USB réelle avant les envois WSPRnet. Les envois via Hamlib intégré exigent une fréquence WSPR connue confirmée en USB/PKTUSB.

Pour le TH-D74, une exception RX uniquement complète la plage HF manquante dans Hamlib 4.7.2 pour la bande B (100 kHz–54 MHz; 2 m and 70 cm). Les réglages TX sont masqués pour les profils et les bandes WSPR Hamlib RX uniquement. Le CAT natif affiche l’état de connexion et les commandes de connexion/déconnexion.

Hamlib est destiné uniquement à la commande CAT des émetteurs-récepteurs. La commande des rotateurs et des tuners d’antenne externes est hors périmètre. Le fonctionnement autonome du tuner intégré reste inchangé. La compilation native et le transport USB sont encore en développement ; les pilotes CAT existants restent disponibles.
