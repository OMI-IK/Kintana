# KINTANA

KINTANA est un lecteur musical Android orienté écoute locale et fonctionnement hors ligne. Le dépôt contient l’application sous `app/`, les règles métier sous `docs/` et le pont natif Chromaprint utilisé par l’identification musicale.

## Documentation

- [Fonctionnalités et état d’implémentation](docs/FONCTIONNALITES_ET_ETAT.md) — ce qui est présent, ce qui demande encore une validation sur appareil et les limites connues.
- [Guide des contributeurs](CONTRIBUTING.md) — configuration, architecture, tests et règles de collaboration.
- [Règles métier et architecture](docs/REGLES_METIER_ET_ARCHITECTURE.md) — notation, sélection des morceaux et architecture générale.
- [Mémo opérationnel — release signée et conflit OAuth Google](operations/memo-release-et-oauth.md).
- [Compte Firebase, synchronisation Firestore et recommandations famille (1.4.20)](docs/FIREBASE_SYNC.md) — architecture, règles, état des étapes console (base Firestore créée, conflit OAuth résolu via client externe autorisé, claims `famille` posés, règles testées en émulateur puis déployées, `google-services.json` + secret GitHub mis à jour) et accords demandés.

## Organisation du dossier

| Chemin | Contenu |
|---|---|
| `app/`, `gradle/`, `scripts/`, `docs/` | Code, configuration, script de vérification et documentation du projet |
| `debug-runs/` | Rapports de tests sur appareil (captures, logcat, notes) |
| `releases/` | APK de travail (ici `KINTANA-1.4.12-code22-local-signed.apk`) |
| `archives/` | Archive des sources (`k22-src.tgz`) |
| `operations/` | Mémo release signée et OAuth Google |

Les dossiers de build (`app/build/`, `app/.cxx/`, `.gradle/`) et les fichiers locaux (`local.properties`, `app/google-services.json`) sont ignorés par Git et ne doivent pas être versionnés.

## Construire et tester

Le projet utilise le wrapper Gradle, Android SDK/API 37, NDK `27.2.12479018` et CMake `3.22.1`. Indiquez le SDK local dans `local.properties` (`sdk.dir=…`), fichier ignoré par Git.

Sous Bash (Linux, macOS, WSL) :

```bash
bash ./gradlew :app:testDebugUnitTest --no-daemon
bash ./gradlew :app:assembleDebug --no-daemon
```

Sous Windows (PowerShell) :

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleRelease
```

Si le chemin du projet contient des caractères non ASCII (ex. `Projet par défaut`), deux contournements sont nécessaires sous Windows : ajouter `-Pandroid.overridePathCheck=true` à la commande Gradle, et placer `buildDir` dans un chemin ASCII via un script d'initialisation. Sans cela, le worker JUnit échoue sur toutes les classes (`ClassNotFoundException`) car le classpath passé dans l'argfile Java est mal décodé. Exemple de script `C:\Users\USER\AppData\Local\Kintana\kintana-build.init.gradle` :

```groovy
gradle.beforeProject { p ->
    p.layout.buildDirectory.set(new File('C:/Users/USER/AppData/Local/Kintana/build', p.path.replace(':', '/')))
}
```

Commande de test utilisée sur ce poste : `.\gradlew.bat :app:testDebugUnitTest --no-daemon -Pandroid.overridePathCheck=true -I "$env:LOCALAPPDATA\Kintana\kintana-build.init.gradle"` (définir `JAVA_HOME` vers un JDK 25 si `java` n'est pas dans le `PATH`). Sur ce poste, le projet de travail est la copie locale hors OneDrive `C:\Users\USER\Documents\Projet par défaut\Kintana` ; la synchronisation OneDrive est arrêtée (processus stoppés, démarrage automatique retiré et tâche de démarrage désactivée) et l'original reste intact dans `C:\Users\USER\OneDrive\Documents\Projet par défaut`. La redirection du `buildDir` hors d'OneDrive évite aussi les `AccessDeniedException` dues aux verrous de synchronisation.

Pour les tests instrumentés, configurez un appareil ou un émulateur Android puis lancez :

```bash
bash ./gradlew :app:connectedDebugAndroidTest --no-daemon
```

La build `release` active R8 et exige `app/google-services.json` (configuration Firebase locale, ignorée par Git) ; sans ce fichier la tâche `verifyReleaseConfiguration` échoue volontairement. La signature de release n’est lue que dans l’environnement : `KINTANA_RELEASE_STORE_FILE`, `KINTANA_RELEASE_STORE_PASSWORD`, `KINTANA_RELEASE_KEY_ALIAS` et `KINTANA_RELEASE_KEY_PASSWORD`. Sans ces quatre variables, l’APK produit est **non signé** et ne peut pas être installé.

Contrôle du drawable de secours de la notification dans un APK minifié :

```bash
python3 scripts/verify_release_notification_fallback.py app/build/outputs/apk/release/app-release.apk
```

Les valeurs de version déclarées actuellement dans `app/build.gradle.kts` sont `versionName = "1.4.26"` et `versionCode = 10426` ; la dernière release taguée est **`v1.4.26`** (`versionCode = 10426`, déduit automatiquement par `.github/workflows/release.yml` via la formule `major×10000 + minor×100 + patch`).

## Publication GitHub et mises à jour intégrées

Dépôt public : <https://github.com/OMI-IK/Kintana> (branche `main`).

### Workflow de release (`.github/workflows/release.yml`)

À chaque tag `vX.Y.Z` poussé (ex. `v1.4.14`), GitHub Actions :

1. déduit la version du tag : `versionName = X.Y.Z`, `versionCode = X×10000 + Y×100 + Z` (ex. `v1.4.14` → `1.4.14` / `10414`, passé aux builds via `-PversionNameOverride` / `-PversionCodeOverride`) ;
2. installe `platforms;android-37.0` (nom exact du paquet API 37, `platforms;android-37` n’existe pas), `build-tools;36.0.0`, NDK `27.2.12479018` et CMake `3.22.1` ;
3. reconstruit la clé de signature et `app/google-services.json` depuis les secrets du dépôt ;
4. lance `:app:testDebugUnitTest` et `:app:assembleRelease`, puis vérifie le drawable de secours de la notification ;
5. crée la release GitHub avec `KINTANA-<version>.apk` et `KINTANA-latest.apk` (lien stable).

Secrets Actions utilisés : `KINTANA_RELEASE_KEYSTORE_BASE64` (keystore encodé en base64), `KINTANA_RELEASE_STORE_PASSWORD`, `KINTANA_RELEASE_KEY_ALIAS`, `KINTANA_RELEASE_KEY_PASSWORD` et `GOOGLE_SERVICES_JSON_BASE64` (`app/google-services.json` encodé en base64). La clé actuellement configurée est la clé debug du poste, identique au certificat des APK historiques (`C3:B8:…:33:58`, SHA-256 `8f09fe97…beb2`) pour permettre les mises à jour sans réinstallation ; une clé de production dédiée reste recommandée à terme.

Publier une version :

1. reporter le nouveau numéro dans `res/raw/whats_new.json` et dans les valeurs par défaut de `app/build.gradle.kts` (`versionName` / `versionCode`), puis commiter et pousser sur `main` ;
2. créer et pousser le tag :

```bash
git tag vX.Y.Z
git push origin vX.Y.Z
```

Le workflow dure environ 7 minutes (build natif Chromaprint + R8 compris). En cas de correction après l’échec d’un run, on peut déplacer le tag (`git tag -fa vX.Y.Z`, puis `git push origin vX.Y.Z --force`) tant qu’aucune release n’a été publiée.

### Releases publiées

| Version | Date | Tag | `versionCode` | Release |
|---|---|---|---|---|
| 1.4.26 | 2026-12-30 | `v1.4.26` | 10426 | [KINTANA 1.4.26](https://github.com/OMI-IK/Kintana/releases/tag/v1.4.26) |
| 1.4.25 | 2026-12-30 | `v1.4.25` | 10425 | [KINTANA 1.4.25](https://github.com/OMI-IK/Kintana/releases/tag/v1.4.25) |
| 1.4.24 | 2026-12-30 | `v1.4.24` | 10424 | [KINTANA 1.4.24](https://github.com/OMI-IK/Kintana/releases/tag/v1.4.24) |
| 1.4.23 | 2026-12-29 | `v1.4.23` | 10423 | [KINTANA 1.4.23](https://github.com/OMI-IK/Kintana/releases/tag/v1.4.23) |
| 1.4.22 | 2026-12-29 | `v1.4.22` (`f668d30`) | 10422 | [KINTANA 1.4.22](https://github.com/OMI-IK/Kintana/releases/tag/v1.4.22) |
| 1.4.21 | 2026-12-29 | `v1.4.21` (`e7ae9d5`) | 10421 | [KINTANA 1.4.21](https://github.com/OMI-IK/Kintana/releases/tag/v1.4.21) |
| 1.4.17 | 2026-12-28 | `v1.4.17` (`98acd27`) | 10417 | [KINTANA 1.4.17](https://github.com/OMI-IK/Kintana/releases/tag/v1.4.17) |
| 1.4.16 | 2026-12-28 | `v1.4.16` (`12cccb3`) | 10416 | [KINTANA 1.4.16](https://github.com/OMI-IK/Kintana/releases/tag/v1.4.16) |
| 1.4.15 | 2026-12-28 | `v1.4.15` (`86d379b`) | 10415 | [KINTANA 1.4.15](https://github.com/OMI-IK/Kintana/releases/tag/v1.4.15) |
| 1.4.14 | 2026-12-28 | `v1.4.14` (`725fd16`) | 10414 | [KINTANA 1.4.14](https://github.com/OMI-IK/Kintana/releases/tag/v1.4.14) |
| 1.4.13 | 2026-12-21 | `v1.4.13` (`0e39f99`) | 10413 | [KINTANA 1.4.13](https://github.com/OMI-IK/Kintana/releases/tag/v1.4.13) |

- **1.4.26 (`v1.4.26`)** — **Vrai MP3 LAME, synchro des paroles pas à pas et historique réel** : le convertisseur Studio → Outils décode la piste audio de la vidéo (`MediaExtractor`/`MediaCodec`) et l’encode en **vrai MP3** (192 kbit/s stéréo, 128 kbit/s mono/basses fréquences, ID3v2 + ID3v1) avec l’encodeur embarqué **jump3r 1.0.5** (portage Java de LAME, LGPL-2.1+, sources dans `app/src/main/java/de/sciss/jump3r/`, `Jump3rMp3Encoder`, interface remplaçable `Mp3Encoder`/`AudioExtractor.mp3EncoderFactory`) et écrit `Musique/KINTANA/*.mp3` ; **À propos → Licences open source** affiche les notices jump3r et Chromaprint, les auteurs/copyright, les liens source et le texte intégral LGPL 2.1 (`assets/licenses/`) ; l’éditeur de paroles gagne un mode **« Synchro pas à pas »** (lecture/pause, ±3 s, position live, sélection et horodatage de chaque ligne avec avance automatique, effacement du temps, sauvegarde LRC relue en priorité sur le fichier) ; l’onglet **Historique** de Studio remplace la liste brute des vidéos par une chronologie réelle audio + vidéos réellement ouvertes (horodatage `video_history_times`, reprise et barre de progression `VideoResume`, clic reprend la lecture) ; tests `Jump3rMp3EncoderTest` (en-tête ID3v2, trame MPEG, ID3v1, mono) et `LyricsRepositoryTest` (synchro/formatage LRC). Limite : pas de validation sur le ZTE (aucune APK installée).
- **1.4.25 (`v1.4.25`)** — **Nouveau logo, file de lecture et Studio, métadonnées et LLM unifiés, barre verticale** : le logo officiel `logo-vectorise kintana.svg` remplace l’icône adaptative, les mipmaps et le bouton « Lecture aléatoire » de Musique (`kintana_play_logo.xml`) ; la barre verticale de Musique (`FastScrollLazyColumn`) descend jusqu’au bas de l’interface derrière la barre de lecture en cours au lieu de s’arrêter à la hauteur du bouton aléatoire ; compteur de file incluant la chanson en cours et restant au total du cycle en boucle, menu ⋮ d’« En cours » avec « Permets-moi d’en douter », quatrième onglet **Studio** (Notes, Étoiles, Paroles, Historique, Outils), paroles avec ligne active centrée et aperçu synchronisé cliquable, titres Musique/Vidéos/Studio harmonisés et Musique compactée ; métadonnées normalisées (`Song.releaseType`, `metadata_overrides.release_type`, SQLite v6, genres canoniques, artistes et collaborations, Single/Album indépendants) ; clé LLM unique reconnue au préfixe (OpenRouter, Groq, Claude, Google, OpenAI), chiffrée Keystore et exclue des sauvegardes, routeur prioritaire avec repli et classement vivant des modèles ; identification acoustique/LLM avec message court et confiance réelle ; réglages simplifiés et explications/licences dans « À propos ». Vérification : `:app:compileDebugKotlin` → `BUILD SUCCESSFUL` ; `:app:testDebugUnitTest` → **161 tests, 0 échec**. Run GitHub Actions n° `52810259279` réussi en 4 min 56 s ; release publiée avec `KINTANA-1.4.25.apk` et `KINTANA-latest.apk` (12 016 481 octets chacun).
- **1.4.24 (`v1.4.24`)** — **Débogage hors ligne et robustesse** (`MainViewModel.kt`, `MainActivity.kt`, `whats_new.json`) : la synchronisation Firestore vérifie désormais le réseau autorisé avant de démarrer (plus de blocage sur « Synchronisation en cours » ni de relances DNS en boucle hors ligne) et applique un délai maximal de 90 s ; la note (étoiles) met l’interface à jour immédiatement avant l’envoi Firestore, qui n’est tenté que si le réseau est autorisé (délai 20 s) ; suppression des `currentSong!!` du mini-lecteur. Vérification : `:app:compileDebugKotlin :app:testDebugUnitTest` → `BUILD SUCCESSFUL` ; `:app:lintDebug` sans erreur applicative (seule l’erreur de chemin `local.properties`, propre au poste Windows, est signalée). Run GitHub Actions n° `52740603390` réussi en 6 min 05 s ; release publiée avec `KINTANA-1.4.24.apk` et `KINTANA-latest.apk` (12 034 847 octets chacun).
- **1.4.23 (`v1.4.23`)** — **Correctif visuel de la section vidéo sur l’Accueil** (`EcranAccueil.kt` : `weight(1f)` sur le titre, libellé court « Vidéos à reprendre » / « Vidéos », « Tout voir » sur une seule ligne sans découpage vertical, cartes `16:9` épurées avec dégradé bas, icône lecture centrée et badge compact) et **prise en charge de la pochette dans « Permets-moi d’en douter »** (`MainViewModel.kt`, `MainActivity.kt` : recherche de la pochette officielle via `onlineCatalog.lookupExact(...)` en haute résolution, aperçu avant/après dans le dialogue, téléchargement respectant `NetworkAccessPolicy`, mise à jour immédiate de l’UI et intégration dans les tags audio). Vérification : `compileDebugKotlin` → `BUILD SUCCESSFUL`.
- **1.4.22 (`v1.4.22` / `f668d30`)** — **Correctif du clic sur une suggestion d’identification** (application immédiate de tout champ utile différent + sauvegarde SQLite et rafraîchissement des `StateFlow` avant le téléchargement de pochette, marquage vérifié) ; **section vidéo sur l’Accueil** avec miniatures animées silencieuses (`AnimatedVideoPreviewThumbnail`, 4 images clés en fondu basse résolution sans audio), déplacement du bloc **« Reprendre la vidéo »** hors de l’onglet Vidéos, et suggestions locales (`HomeVideoRecommendationEngine` : reprise, suite de série détectée `SxxExx`/`Episode N`, vidéos non vues, favoris) ; **écriture réelle des tags audio et renommage** dès acceptation dans **« Permets-moi d’en douter »** (via `MediaStore.createWriteRequest` sur Android 11+). Vérifications : `compileDebugUnitTestKotlin bundleDebugClassesToRuntimeJar` et `compileDebugKotlin` verts ; `HomeVideoRecommendationEngineTest` + `MetadataSuggestionUpdateTest` (`OK (6 tests)`).
- **1.4.21 (`v1.4.21` / `e7ae9d5`)** — Correctifs UX issus des captures vidéo `1.4.20` (insets système, `contentPadding` dynamique de toutes les listes, barre de navigation semi-opaque avec `navigationBarsPadding()`, tiroir de profil compact avec accès rapides et 3 sections thématiques, badge visuel explicite `.LRC` synchronisé vs texte brut et détection en direct dans l’éditeur, transitions de thèmes fluides avec `clairAlpha`/`vinyleAlpha` et icônes de barres système dynamiques), **Écran d’accueil** (avatar de profil déplacé à droite, « Sélection locale intelligente » remplacé par le nom d’utilisateur, découvertes en ligne et suggestions famille persistées localement et renouvelées une fois par jour sans jamais être vidées), **« Permets-moi d’en douter »** (vérification quotidienne par LLM web remettant en question titre, artiste, album et genre, priorité aux titres nouvellement ajoutés, marquage des titres déjà vérifiés, confirmation utilisateur avec avant/après, source et confiance), **chansons peu connues et malgaches** (repli recherche web LLM Groq proposant toujours une hypothèse pour les métadonnées et les paroles avec source et niveau de confiance `Sûr` / `Probable` / `Incertain`), **Liste de lecture (« En cours »)** (titre « Liste de lecture », description adaptée au mode actif, décompte décroissant façon Spotify et arrêt automatique sans boucle lorsque toute la liste a été lue y compris en aléatoire intelligent) et option **« Supprimer la chanson »** ajoutée au menu à trois points dans Musique. Compilation `compileDebugUnitTestKotlin assembleDebug` verte ; 34 tests unitaires JUnit ciblés validés (`OK (34 tests)`).
- **1.4.20 (en préparation, non taguée)** — Suppression de Google Drive ; compte KINTANA Firebase (e-mail/Google) avec vérification d’e-mail corrigée (erreur affichée, « Renvoyer », `reload()` + jeton forcé) ; synchronisation Firestore facultative et consentie des notes, écoutes, playlists, paroles, métadonnées, catégories et préférences (SQLite = cache hors ligne, jamais d’audio/chemins/clés) ; recommandations « Aimé par la famille » calculées sur l’appareil à partir des seules notes et titres partagés (pas de Blaze) ; assistant de démarrage affiché une seule fois à tous après la mise à jour. Tests JVM : 149 verts. Voir [docs/FIREBASE_SYNC.md](docs/FIREBASE_SYNC.md) : la base Firestore est créée (région eur3, mode production) ; claims `famille` posés sur les 3 comptes famille, conflit OAuth Google résolu via client externe autorisé, règles testées en émulateur (10/10 PASS) puis déployées, nouveau `google-services.json` déposé dans `app/` et secret GitHub mis à jour. Reste le test de réception réelle des e-mails de vérification sur les adresses famille (`lahiniriko10@gmail.com` vérifié, les deux autres comptes en attente).
- **1.4.16** — Run GitHub Actions n° `52291995411` réussi ; Worker Cloudflare `kintana-groq` déployé et variable Actions `GROQ_PROXY_URL` configurée. L'accueil, la commande Boucle/Aléatoire et Groq via proxy sont publiés. Mise à jour intégrée vers **1.4.16 / 10416 validée sur le ZTE sans perte de données** ; le parcours a couvert Accueil, lecteur, paysage, 320 dp et les langues FR/EN/MG.
- **1.4.17** — Run GitHub Actions n° `52313368607` réussi ; release publiée avec `KINTANA-1.4.17.apk` et `KINTANA-latest.apk` (10 002 840 octets chacun, SHA-256 `bf776737921fa0fffa4089a6a66bdbec3eefc5186bf8d881eb2999bb4f5d2c77`). Localise l’Accueil en FR/EN/MG et propose l’examen des titres notés 0,5★ après 31 jours ; la suppression audio reste manuelle et confirmée par Android. Tests JVM locaux : **139 tests, 0 échec**. Aucune APK 1.4.17 installée sur le ZTE.
- **1.4.15** — Run GitHub Actions n° `52273632804` : réussi en 5 min 02 s. Assets : `KINTANA-1.4.15.apk` / `KINTANA-latest.apk` (`9 953 804` octets, SHA-256 `5c64314d…7766b`, signature historique `8f09fe97…beb2` / `c3b8df54…3358` vérifiée). Ajoute Groq en priorité (`whisper-large-v3-turbo` + `llama-3.3-70b-versatile`) avec Gemini conservé en secours.
- **1.4.14** — Run GitHub Actions n° `52269649827` : réussi en 5 min 26 s. Assets : `KINTANA-1.4.14.apk` / `KINTANA-latest.apk` (`9 937 368` octets, SHA-256 `a2896771…63a361`, même signature historique). Inclut `DBG-20261227-01`, attribution créateur, localisation FR/EN/MG et nettoyage de `onActivePlayerSwapped` dans `MainViewModel`. Mise à jour intégrée **`1.4.13 → 1.4.14` validée sur le ZTE** (`2026-12-28 13:01:27`, signature `90fbd091`).
- **1.4.13** — Run GitHub Actions n° `50734299233` : réussi en 6 min 48 s (tests JVM + `assembleRelease` + vérification du drawable + publication).
- **1.4.18 et 1.4.19 (versions locales, non taguées)** : construites avec `-PversionNameOverride` / `-PversionCodeOverride` (les valeurs par défaut de `app/build.gradle.kts` restent `1.4.17` / `10417`) ; installées sur le ZTE via `adb install -r` (même signature), données conservées. 1.4.18 introduit le tirage vers le bas avec la découverte en ligne et la complétion du genre ; 1.4.19 corrige le masquage du logo du pull-to-refresh au repos.
- **Installation de départ** : les builds installées jusqu’à `1.4.12` / code 22 sont antérieures au vérificateur intégré ; il faut donc installer au moins la `1.4.13` une fois manuellement (`adb install -r`, même signature) pour que les mises à jour suivantes soient détectées automatiquement par l’application.

### Mise à jour intégrée à l’application

- `data/update/UpdateChecker.kt` interroge `https://api.github.com/repos/OMI-IK/Kintana/releases/latest` (au plus une fois par 12 h, ou immédiatement sur demande explicite), compare le `versionCode` à `BuildConfig.VERSION_CODE`, télécharge l’APK dans `cacheDir/updates/` et prépare l’installation.
- `ui/update/UpdatePrompt.kt` : boîte « Mise à jour disponible » au lancement (ou déclenchée depuis Réglages → Mise à jour ou une notification), progression du téléchargement, puis ouverture de l’installeur Android (autorisation « Installer des applications inconnues » requise une première fois).
- `data/update/UpdateCheckWorker.kt` + `UpdateNotifier.kt` : vérification en arrière-plan toutes les 15 heures (WorkManager, réseau requis) et notification « Mise à jour disponible » même app fermée.
- `ui/whatsnew/WhatsNew.kt` + `res/raw/whats_new.json` : pop-up « Nouveautés » affichée une seule fois par version après le splash, et accessible depuis Réglages → Mise à jour. Mettre à jour `whats_new.json` à chaque release. En 1.4.20, l’assistant de démarrage (`ui/components/OnboardingAssistant.kt`, `ONBOARDING_VERSION = 2`) s’affiche une seule fois à tous après le splash, avant les nouveautés.
- `data/sync/` : synchronisation Firestore consentie (`FirestoreSyncRepository`, clé stable `TrackKeys`), règles `firestore.rules` (comptes famille uniquement, claim `famille`) et recommandations calculées sur l’appareil (`CommunityRecommender`). Voir [docs/FIREBASE_SYNC.md](docs/FIREBASE_SYNC.md).
- Android demande toujours une confirmation avant d’installer : un appui sur « Installer » par mise à jour (pas d’installation silencieuse sans Play Store). Le `versionCode` doit augmenter et la même clé de signature doit être conservée.

## Travailler sur deux postes (synchronisation et signature)

GitHub (`OMI-IK/Kintana`) est la **source de vérité unique** : on ne s’échange pas le dossier du projet par copie, clé USB ou OneDrive. Chaque poste garde son propre clone, avec un chemin **ASCII hors OneDrive** (l’AGP refuse les chemins contenant des accents comme `Projet par défaut`, et le NDK/CMake peuvent échouer dessus).

Boucle quotidienne, sur chaque poste :

```powershell
git status --short --branch   # ne jamais écraser des changements existants
git pull --rebase             # avant de commencer, et avant de pousser
# ... modifications, puis :
git diff --check
git add -A
git commit -m "..."
git push
```

Sur l’autre poste, `git pull --rebase` avant de reprendre (avec un arbre de travail propre : pas de modifications non commitées avant un rebase). Le `push`/`pull` ne transporte **que du code source** : il ne modifie jamais la signature des APK et ne casse donc pas les mises à jour.

Fichiers locaux **non versionnés**, à copier une seule fois d’un poste à l’autre (coffre-fort ou Drive privé, jamais dans Git) :

- `local.properties` (`sdk.dir=…`, adapté au SDK de chaque poste) ;
- `app/google-services.json` (configuration Firebase, exigée par la build release) ;
- `~/.android/debug.keystore` **si** tu veux tester une installation « par-dessus » avec un APK debug compilé localement ;
- le keystore + les quatre variables `KINTANA_RELEASE_STORE_FILE`, `KINTANA_RELEASE_STORE_PASSWORD`, `KINTANA_RELEASE_KEY_ALIAS`, `KINTANA_RELEASE_KEY_PASSWORD` pour une release locale signée.

**Attention à la signature des builds locaux :** un `app-debug.apk` est signé avec le `debug.keystore` du poste qui compile. Sur un poste neuf, Gradle génère une clé différente du certificat historique (`8f09fe97…beb2`) : installer cet APK local par-dessus une version déjà en place échouera (« signature différente »). Ce build ne sert qu’à valider la compilation et les tests ; il n’est jamais publié.

Pour publier une mise à jour, quel que soit le poste utilisé : incrémenter `versionCode`/`versionName` dans `app/build.gradle.kts`, mettre à jour `res/raw/whats_new.json`, pousser sur `main`, puis pousser **un seul** tag `vX.Y.Z` depuis **un seul** poste. GitHub Actions reconstruit et signe l’APK avec les secrets du dépôt : la signature reste identique (`8f09fe97…beb2`), donc l’application se met à jour normalement sur tous les téléphones.

## Mémoire du projet

### Règles produit et principes

- Garder le code, la documentation et la configuration dans le dépôt GitHub `OMI-IK/Kintana` (public depuis le 2026-12-21 à la demande du propriétaire), les APK dans des Releases GitHub, et un seul responsable du code à la fois. Exiger que les nouveaux LLM surpassent les tests représentatifs isolés avant toute modification, et relire les diffs avant fusion.
- KINTANA doit fonctionner hors ligne et préserver ses données lors des mises à jour conservant le même package et la même clé de signature. Sauvegarder notes, écoutes, playlists, paroles, métadonnées, catégories et préférences dans Firestore uniquement avec un compte KINTANA (e-mail ou Google) et un accord explicite, en gardant l’audio en local et SQLite comme cache hors ligne ; sans compte, tout reste local. Ne partager les empreintes qu’avec consentement et résoudre manuellement les correspondances incertaines sans écraser les notes. Google Drive est supprimé depuis la 1.4.20.
- L’interface doit s’adapter à toutes les tailles et à tous les formats d’écran, pas seulement à l’appareil de test actuel. Pour l’écran de lancement, utiliser la vidéo de marque fournie en plein écran, muette, en boucle et en mode couverture ; afficher son affiche de première image ou une image statique de secours, sans logo ni slogan en double, conserver Discover inchangé au premier plan et utiliser une durée de trois secondes.
- Préserver le fondu enchaîné et la recherche dans la piste, et résoudre leurs problèmes sans supprimer ni désactiver ces fonctionnalités. Exclure les podcasts, la musique classique, les instrumentaux et les pistes des catégories personnalisées du mélange général, tout en autorisant le mélange au sein de leur catégorie. Sauvegarder les positions de reprise dans Room, mettre la musique en pause pendant la vidéo et libérer le lecteur à la sortie. Pour la transcription des menus malgaches, préserver les noms de plats et l’orthographe d’ODILON.
- Garder le logo turquoise et or haut de gamme, clairement associé à la lecture musicale sans copier Spotify ; ne pas modifier les pochettes d’album et donner aux surfaces de l’interface des reflets nocturnes brillants, avec un or visiblement lumineux (pas orange) et des accents turquoise. Dans le menu de profil, ouvrir le panneau du côté de son icône et attribuer à chaque entrée sa propre destination utile au lieu de faire pointer plusieurs boutons vers les mêmes réglages.

### Interface et animations

- Prioriser l’identité visuelle/les thèmes et les animations/micro-interactions, en commençant par un audit du code. Conserver le fondu des couleurs au changement de thème, la pastille glissante des contrôles segmentés, le bouton lecture/pause animé, les étoiles animées, l’indicateur animé de la barre de navigation et l’égaliseur du mini-lecteur. Dans un contrôle segmenté, utiliser une hauteur explicite : `fillMaxHeight` sous une colonne défilante fait disparaître la pastille.
- `SegmentedModeSelector` est défini mais non utilisé : le mode de lecture est piloté par les icônes du lecteur, donc ne pas chercher à le tester sur écran.

### Tests sur appareil (ZTE)

- Pour les tests sur ce poste, privilégier un téléphone physique en ADB Wi-Fi (ZTE Blade A35 Core, Android 13, `192.168.100.16:39297`) : l’émulateur API 37 de `D:\Android\Sdk` met 5 à 7 minutes à démarrer et affiche un écran noir (erreurs ColorBuffer/SwiftShader), même avec AEHD installé dans `I:\Android\Sdk`. Saisir les codes d’association ADB exactement tels que dictés et ne jamais les écrire sur disque.
- Après un redémarrage du serveur OpenCode, l’ADB Wi-Fi sur l’ancien port 39297 meurt : retrouver le téléphone avec `adb mdns services` (port observé 37815) et utiliser le nom mdns comme `-s`. `wm size`/`wm density` permettent de simuler 411 dp mais doivent toujours être annulés par `reset` (état final laissé en 480×854 / densité 240).
- Sur ce ZTE, l’ancienne version a été remplacée avec accord (données locales perdues) et 9 épisodes All American (~2,1 Go) supprimés avec accord pour libérer la place ; ne rien supprimer d’autre sans demande explicite. Les fichiers « (2) » de VisionQuest ne sont que de petits restes (0,5 et 1,5 Mo), pas de vrais doublons.

### Lots livrés et état Git

- **Lot `v1.4.26`, 2026-12-30 — vrai MP3 LAME, synchro des paroles pas à pas et historique audio/vidéo réel** :
  - **Convertisseur MP3** : `app/src/main/java/de/sciss/jump3r/{mp3,mpg}` (71 fichiers sources jump3r 1.0.5, en-têtes LGPL intacts), `Mp3Encoder` (interface remplaçable), `Jump3rMp3Encoder` (configuration LAME sans `javax.sound`, PCM 16 bits, ID3v2 + ID3v1), `AudioExtractor.extractToMp3` (décodage `MediaExtractor`/`MediaCodec` → PCM 16 bits/FLOAT/8 bits → MP3) ; `MainViewModel.convertirVideoEnAudio` produit `converted-*.mp3` (`audio/mpeg`, `Music/KINTANA`) avec titre ; `whats_new.json` et l’écran Studio → Outils mis à jour.
  - **Licences** : `assets/licenses/LGPL-2.1.txt`, `NOTICE-jump3r.txt`, `NOTICE-chromaprint.txt` ; bouton « Licences open source » dans « À propos » (notices, auteurs, liens source, texte intégral LGPL 2.1, remplacement des bibliothèques expliqué).
  - **Paroles** : `LyricsRepository.lignesEdition` / `formaterLrc` / `formaterTempsLrc` ; `LyricsEditDialog` déplacé dans `ui/components/LyricsEditDialog.kt` avec onglets « Texte / LRC » et « Synchro pas à pas » (lecture/pause, ±3 s, curseur, sélection de ligne, horodatage, avance automatique, effacement) ; `MainActivity` transmet lecture/position/durée/seek ; `chargerParolesBrutes` préfère le contenu enregistré puis le fichier LRC.
  - **Historique Studio** : `PreferencesKintana.recordVideoOpened` horodate chaque ouverture (`video_history_times`) ; l’onglet Historique (`EcranNotes.kt`) fusionne écoutes audio (`Song.lastPlayed`) et vidéos réellement ouvertes avec date relative, reprise/progression (`VideoResume`) et clic en mode reprise (`VideoOpenMode.PLAY`).
  - **Vérification** : `:app:compileDebugKotlin` → `BUILD SUCCESSFUL` ; `:app:testDebugUnitTest` → **167 tests, 0 échec** (40 suites), dont `Jump3rMp3EncoderTest` (ID3v2, trame MPEG, ID3v1, mono) et nouveaux tests `LyricsRepositoryTest`. Aucune APK installée sur le ZTE.
- **Lot publié `v1.4.25` (`1e41c65`), 2026-12-30 — nouveau logo, file/Studio, métadonnées, LLM unifié et barre verticale** :
  - **Logo** : `logo-vectorise kintana.svg` (disque bleu nuit, anneau cyan, bouton lecture doré) converti en icône adaptative (`ic_launcher_foreground.xml` + fond `#03091F`), en PNG par densité (`mipmap-*/ic_launcher*.png`) et en drawable vectoriel in-app (`drawable/kintana_play_logo.xml`) utilisé par le bouton « Lecture aléatoire » de Musique ; anciens WebP, artworks `kintana_launcher_art.png` et `kintana_play_logo.png` supprimés ; source SVG versionnée.
  - **Barre verticale** : `FastScrollLazyColumn` fixe la piste à 8 dp du bas réel au lieu d’utiliser `contentPadding.calculateBottomPadding()` (qui incluait la marge du bouton aléatoire) ; l’indicateur descend désormais jusqu’à la barre de lecture en cours / au bas de l’écran.
  - **File et En cours** : compteur incluant la chanson en cours et restant au total du cycle en boucle (`QueuePresentation`, `QueuePlaybackTest`) ; passer en boucle en cours de lecture démarre un nouveau cycle sur la chanson en cours ; en mode normal les titres terminés sortent du compteur et l’historique alimente Précédent ; menu ⋮ d’« En cours » relié à « Permets-moi d’en douter » (`douteViaRouteur`).
  - **Studio et paroles** : quatrième onglet `Studio` (`EcranNotes.kt` : Notes, Étoiles, Paroles, Historique, Outils) ; ligne active des paroles centrée verticalement et aperçu synchronisé cliquable dans l’onglet Lecture ; entrée « Paroles » ouvre l’éditeur LRC existant.
  - **Musique et réglages** : titres Musique/Vidéos/Studio à la même taille, Musique compactée (recherche + grille/tri sur une même ligne, quatre sections du bas resserrées), logo seul sur la file de lecture, message de changement de mode à 1,3 s ; réglages réduits à un nom de fonction et une phrase courte, explications longues, types de clés, fournisseurs et licences déplacés dans « À propos ».
  - **Métadonnées** : normalisation canonique des genres (`Afropop`/`afropop`/`AFRO POP`), reconnaissance des artistes (casse/accents), séparateurs de collaboration (`feat.` unique, `with`, sans fusion aveugle `&`/`and`), `Song.releaseType` + table `metadata_overrides.release_type` (SQLite v6), Single/Album indépendants, suggestions et correction LLM ; tests `MetadataNormalizationTest`.
  - **LLM et identification** : clé unique dans `LlmKeyVault` (Keystore, exclue des sauvegardes), fournisseur reconnu au préfixe de clé, `LlmRouter` prioritaire avec repli entre modèles/fournisseurs et classement vivant des modèles (gratuits d’abord puis capacité), recherche web seulement si le fournisseur la permet ; pop-up d’identification « Identification acoustique en cours… » avec confiance réelle (score AcoustID ou signaux vérifiables, pas de faux % LLM), détails dans « À propos ».
  - **Limites connues à ce stade** : convertisseur vidéo→audio sortant en `.m4a` sans encodeur LAME MP3 embarqué, synchronisation pas-à-pas type Musixmatch non implémentée (éditeur LRC uniquement), historique vidéo de Studio listant simplement les vidéos, aucune validation sur le ZTE.
  - **Vérification** : `:app:compileDebugKotlin` → `BUILD SUCCESSFUL` ; `:app:testDebugUnitTest` → **161 tests, 0 échec** ; `app/build.gradle.kts` (`1.4.25` / `10425`), `whats_new.json` et README mis à jour ; commit `1e41c65` et tag `v1.4.25` poussés sur `main` ; workflow « Publier l'APK » n° `52810259279` réussi en 4 min 56 s, release `v1.4.25` publiée avec `KINTANA-1.4.25.apk` et `KINTANA-latest.apk` (12 016 481 octets chacun).
- **Lot `v1.4.24`, 2026-12-30 — débogage hors ligne et robustesse** :
  - `MainViewModel.synchroniserCloud()` : contrôle `NetworkAccessPolicy.hasAllowedNetwork()` avant toute écriture Firestore, message explicite dans Réglages si hors ligne, délais maximaux (`SYNC_TIMEOUT_MS = 90_000L`) sur la synchro complète et les recommandations communautaires (y compris la lecture quotidienne) ;
  - `MainViewModel.setRating()` : application immédiate de la note dans l’interface (`appliquerNoteEnMemoire`) avant l’envoi `pushRating()`, celui-ci conditionné au réseau autorisé et borné à 20 s ;
  - `MainActivity.kt` : capture locale non nulle pour `MiniPlayerBar` (suppression des `currentSong!!`) ;
  - test sur ZTE hors ligne : blocage « Synchronisation en cours » et boucle de logs Firestore reproduits sur la 1.4.23, puis corrigés dans le code ; le tiroir de profil défile normalement (fausse alerte) ; aucun crash applicatif pendant les parcours (langue, assistant, compte, aide, lecteur vidéo, paroles, égaliseur) ;
  - `app/build.gradle.kts` (`1.4.24` / `10424`) et `whats_new.json` mis à jour ; tests JVM et compilation verts. Aucune APK installée sur le ZTE à ce stade.
- **Lot publié `v1.4.21` (`e7ae9d5`), 2026-12-29** :
  - **Correctifs UX issus de l’analyse vidéo `1.4.20`** (`BottomContentPadding.kt`, `MainActivity.kt`, `BottomNavBar.kt`, `FastScrollLazyColumn.kt`, `ProfileDrawerContent.kt`, `SongOptionsMenu.kt`, `LyricsRepository.kt`, `EcranAccueil.kt`, `EcranMusique.kt`, `EcranVideo.kt`, `EcranNotes.kt`, `EcranEnCours.kt`, `EcranParametres.kt`, `EcranLangue.kt`, `Color.kt`, `Theme.kt`, `KintanaAtmosphere.kt`, `KintanaStrings.kt`) :
    - `contentPadding` dynamique (`LocalKintanaBottomPadding`, `computeListBottomPadding`) sur toutes les listes/grilles et le `SnackbarHost`/`FastScrollLazyColumn`, fond semi-opaque et `navigationBarsPadding()` sur la barre inférieure, `statusBarsPadding().navigationBarsPadding()` sur `EcranEnCours` ;
    - tiroir de profil compacté pour `480×854` avec accès rapides (`Réglages`, `Langue`, `Notifications`) et 3 groupes thématiques (`Compte & démarrage`, `Préférences`, `Aide & informations`) ;
    - badge visuel explicite paroles synchronisées `.LRC` vs texte brut dans `EcranEnCours` et détection en direct dans `LyricsEditDialog` ;
    - transitions de thèmes fluides (`clairAlpha`/`vinyleAlpha` dans `KintanaTheme`), icônes des barres système adaptées au thème (`WindowInsetsControllerCompat`), pastilles de couleur et retour haptique dans Réglages.
  - **Accueil persistant & en-tête** (`EcranAccueil.kt`, `PreferencesKintana.kt`, `OnlineCatalogClient.kt`, `MainViewModel.kt`) : avatar de profil placé à droite, nom d’utilisateur affiché à la place de « Sélection locale intelligente », cache local des découvertes en ligne (JSON) et des suggestions famille (IDs) intégré dans « Découvrir en ligne » avec renouvellement quotidien sans suppression des éléments affichés.
  - **« Permets-moi d’en douter » & chansons peu connues / malgaches** (`GroqWebSearchClient.kt`, `AcoustIdLookupModels.kt`, `MainViewModel.kt`, `MainActivity.kt`, `EcranParametres.kt`) : vérification quotidienne (et manuelle) des titres/artistes/albums/genres avec priorité aux nouveautés, marquage des chansons vérifiées, dialogue de confirmation avant/après, et repli web LLM Groq (métadonnées + paroles) indiquant toujours la source et le niveau de confiance (`Sûr`, `Probable`, `Incertain`).
  - **Liste de lecture (« En cours ») & suppression depuis Musique** (`QueuePresentation.kt`, `QueuePlayback.kt`, `QueueSheet.kt`, `SongOptionsMenu.kt`, `EcranMusique.kt`, `MainActivity.kt`) : titre « Liste de lecture », description adaptée au mode actif, décompte décroissant façon Spotify avec suivi des titres joués (`playedIdsInCycle`) et arrêt automatique sans boucle, plus l’action « Supprimer la chanson » dans le menu ⋮ de Musique (confirmation Android `MediaStore.createDeleteRequest`).
  - **Vérification** : `compileDebugUnitTestKotlin assembleDebug` → `BUILD SUCCESSFUL` ; `JUnitCore` (7 suites dont `UxFixesPolicyTest`, `QueuePresentationTest`, `QueuePlaybackTest` et `LyricsRepositoryTest`) → `OK (34 tests)`. Tag `v1.4.21` poussé sur GitHub pour déclencher la release automatique.
- **Pull-to-refresh, découverte en ligne avec extraits et complétion du genre, 2026-12-28** : tirer vers le bas depuis le haut d’une liste (Accueil, Musique, Vidéos) relance une analyse MediaStore (une à la fois, plafond de temps) ; `LibraryDiff` détecte les nouveautés, modifications et retraits par identifiant, annonce un message et les nouveaux titres portent un badge « NOUVEAU » dans Musique. Avec le consentement distinct « Découvrir en ligne » (désactivé par défaut), la section « Découvrir en ligne » de l’Accueil propose des chansons absentes du téléphone : idées Groq web (via l’outil `browser_search` du Worker `groq-proxy.js`) le cas échéant, toujours vérifiées dans iTunes/Deezer, dédupliquées avec le local, avec un extrait officiel d’environ 30 secondes lu en flux par un lecteur séparé via `previewUrl` (aucun morceau complet téléchargé ; file et statistiques locales inchangées). Le genre inconnu fait désormais partie des champs complétables : recherché dans iTunes/Deezer après identification, sinon proposé par la recherche web Groq, toujours à confirmer et jamais appliqué sur une valeur explicite. Implémentation : `ui/components/KintanaPullRefresh.kt`, `data/scanner/LibraryDiff.kt`, `data/online/OnlineCatalogClient.kt`, `data/recognition/GroqWebSearchClient.kt`, `ui/MainViewModel.kt`, `ui/screens/EcranAccueil.kt`, `ui/screens/EcranMusique.kt`, `ui/screens/EcranParametres.kt`.
- **Lot P1 d’animations** : livré dans `app/src/main/java/com/omik/myapplication/ui/`, validé sur le ZTE (DEBUG REPORT DBG-20261130-01 dans `debug-runs/1.4.12-build22_ui-p1_20261130-1229/`) et commité sur `release/1.4.12-build22` sous `a485d93`.
- **Ergonomie sur écran compact (ZTE 320 dp), 2026-11-30** : dans `EcranEnCours.kt`, la rangée des six commandes passe en marges 16 dp / boutons 44 dp / lecture 60 dp avec des cellules de même hauteur (icônes alignées) et un libellé « Tirage/File » sur une seule ligne ; dans `QueueSheet.kt`, l’en-tête et les lignes passent sur deux niveaux (titre + durée, puis artiste + « Choisir ») pour libérer les titres, avec une cible « Choisir » conservée à 58×48 dp. Seuil commun `maxWidth < 380.dp` via `BoxWithConstraints` ; au-delà, la disposition d’origine est inchangée. Vérifié sur le ZTE avec la build debug 1.4.12/code 22 installée en `-r` : plus de troncature, ni crash, note d’« attention » restaurée à 0,5. Les deux fichiers ont ensuite été commités sous `e64f5f0`.
- **Mise à jour intégrée, dépôt public et release 1.4.13, 2026-12-21** : dépôt `OMI-IK/Kintana` passé en public ; workflow `.github/workflows/release.yml` (tag `vX.Y.Z` → build release signée + release GitHub avec `KINTANA-<version>.apk` et `KINTANA-latest.apk`) ; secrets Actions configurés (keystore debug compatible avec les APK historiques + `google-services.json`) ; dans l’app : `UpdateChecker`, `UpdatePrompt`, `UpdateCheckWorker` (15 h), `UpdateNotifier`, `WhatsNewAutoPopup` et entrée Réglages → Mise à jour. Commits `0e575b3`, `05f708f`, `195979f` et `0e39f99` poussés sur `main` et `release/1.4.12-build22`. Tag `v1.4.13` (`0e39f99`) poussé : workflow réussi en 6 min 48 s (run `50734299233`), release [KINTANA 1.4.13](https://github.com/OMI-IK/Kintana/releases/tag/v1.4.13) publiée avec les deux APK, `versionCode` 10413 vérifié. Première publication arrêtée par le paquet SDK `platforms;android-37` inexistant, corrigé en `platforms;android-37.0`.
- **Fluidité, 2026-11-30** : le GPU du ZTE reste rapide (p50 8–12 ms) mais le thread UI sature. Mesures `gfxinfo` contrôlées : changements de section 65,8 % de frames janky, onglets Lecture/Paroles 32,8 %, fondu de thème 4,8 % sur Réglages et 12,7 % au retour bibliothèque. Causes code : 24 animateurs de couleurs dans `Theme.kt` (recomposition globale), dégradés plein écran recréés à chaque navigation dans `KintanaAtmosphere.kt`, dérivations de listes non mémorisées dans `EcranMusique`/`EcranNotes`/`MainActivity`, pastille segmentée et égaliseur animés par layout. Corrections livrées et commitées sous `4639758` sur `release/1.4.12-build22` : une seule progression de fondu, `drawWithCache` pour l’atmosphère, `graphicsLayer` pour pastille/égaliseur, `remember` des calculs de bibliothèque. Après mesure sur le même appareil : sections 13,0 %, onglets 17,5 %, thème puis retour 9,4 % (tests JVM verts, notification 5 actions, aucun crash). Le téléphone reste une contrainte réelle (1,9 Go de RAM, ~86 Mo libres, swap utilisé) mais n’était pas la cause principale. APK debug réinstallé en `-r` sans perte de données, thème VINYLE et lecture en pause restaurés. `QueueSheet.kt` et `EcranEnCours.kt`, alors non commités, l’ont été ensuite sous `e64f5f0`. Rapport détaillé : `debug-runs/1.4.12-build22_perf_20261130-1803/report.md` (DBG-20261130-02).

- **Debogage utilisateur sur le ZTE, 2026-12-27 (DBG-20261227-01)** : parcours complet de la 1.4.13 installée (~20 min, sans modification des données ni réinstallation, aucun crash). Corrections livrées dans l'arbre de travail (à installer et valider sur appareil) :
  - désynchronisation de la session média en fondu détaché : `PlaybackService.swapPlayers()` notifie désormais le `MainViewModel` via `onActivePlayerSwapped` pour réobserver la platine active et resynchroniser le titre affiché ; la mise à jour de la file UI est ignorée quand `detachedQueueActive` est vrai (`PlaybackService.kt`, `MainViewModel.kt`) ;
  - paysage : suppression des paddings systèmes doubles sur le conteneur racine de `MainActivity` qui laissaient une bande du tiroir de profil visible sur la barre de navigation ;
  - écran compact (320 dp) : en-tête « Vidéos » tronqué en « Vid » (`EcranVideo.kt`, boutons 40 dp + titre 22 sp avec ellipsis), onglet « Genres » tronqué en « Ge » (`EcranMusique.kt`, onglets et actions compacts sous 380 dp), lecteur « EN COURS » resserré pour faire apparaître davantage la notation et la progression sans défilement (`EcranEnCours.kt`) ;
  - textes : « Version 1.4.1 » codée en dur remplacée par `BuildConfig.VERSION_NAME` dans Réglages → À propos (`EcranParametres.kt`), description du réglage « Autoriser les données mobiles » corrigée, pluriel des étoiles corrigé dans le filtre (« 1 étoile », « 3,5 étoiles »).
  - Vérification : `:app:compileDebugKotlin` et `:app:testDebugUnitTest` verts (26 classes, 118 tests JVM, 0 échec, dont le nouveau `FiltreEtoilesTest` couvrant « 1 étoile » / « 3,5 étoiles »), exécutés depuis la copie locale hors OneDrive. Validation visuelle sur le ZTE encore à faire après installation de l'APK.
- **Attribution et outillage Git, 2026-12-28** : les deux écrans « À propos » (Réglages et dialogue) indiquent désormais « Créé par LAHINIRIKO Odilon Michel — créateur des applications Bazary et KINTANA. ». Git for Windows 2.56.1 installé et configuré globalement (`Odilon Michel Lahiniriko <258292906+OMI-IK@users.noreply.github.com>`, `init.defaultBranch=main`, `pull.rebase=true`), installations portables redondantes retirées, GitHub CLI installé. Workflow manuel `.github/workflows/build-test-signe.yml` pour produire un APK signé par la clé CI en artefact sans publier de release.
- **Localisation hors ligne FR / EN / MG, 2026-12-28** : ajout de `ui/i18n/KintanaStrings.kt` (`LocalKintanaStrings` + résolution `FRANCAIS` / `ENGLISH` / `MALAGASY` / `SYSTEME`, 100 % local et gratuit, sans API externe) ainsi que des ressources `res/values-mg/strings.xml` et `res/values-en/strings.xml` (`slogan`). Raccordé immédiatement à `MainActivity` (dialogue « À propos »), `BottomNavBar`, `ProfileDrawerContent`, `EcranLangue` et `EcranParametres` (en-tête, Apparence, Bibliothèque, À propos, Mise à jour). Tests JVM `KintanaStringsTest` ajoutés ; `:app:compileDebugKotlin` et `:app:testDebugUnitTest` verts (27 suites, 122 tests, 0 échec) via `kintana-build.init.gradle` et `"-Pandroid.overridePathCheck=true"`. Aucun téléphone USB/ADB connecté lors de cette passe.
- **Releases `1.4.14` (`725fd16`) et `1.4.15` (`86d379b`), 2026-12-28** :
  - `1.4.14` : nettoyage de `playbackService?.onActivePlayerSwapped` dans `MainViewModel.onServiceDisconnected`/`onCleared` (évite une fuite du ViewModel en fondu détaché) + publication de `DBG-20261227-01`, attribution créateur et localisation FR/EN/MG ; mise à jour intégrée `1.4.13 → 1.4.14` constatée sur le ZTE (`lastUpdateTime=2026-12-28 13:01:27`).
  - `1.4.15` : ajout de Groq en priorité (`GroqKeyVault`, `GroqAudioAnalyzer` : `whisper-large-v3-turbo` → `llama-3.3-70b-versatile`, exclusions de backup XML, consentement distinct `groq_audio_actif`, section dédiée dans `EcranParametres`, tests `GroqAudioParserTest`) avec Gemini conservé en secours (tests JVM : 28 suites, 126 tests, 0 échec).
- **Lot publié `v1.4.16`, 2026-12-28** :
  - **Proxy Cloudflare Groq (modèle Bazary)** : ajout de `worker/groq-proxy.js`, `wrangler.jsonc` et `worker/README.md` (`FIREBASE_PROJECT_ID=kintana-c2d21`, en-tête `X-Kintana-Version`, limite `30/min`, `18 Mio`, vérification JWT RS256 Google) ; injection `BuildConfig.GROQ_PROXY_URL` dans `app/build.gradle.kts`, `.github/workflows/release.yml` et `build-test-signe.yml` ; `getIdToken()` dans `AccountAuthRepository`/`FirebaseAccountAuthRepository` ; `GroqAuthBridge` + `GroqRouting` dans `GroqAudioAnalyzer` (clé personnelle directe, sinon proxy Cloudflare avec compte KINTANA connecté) ; affichage du mode actif dans `EcranParametres`.
  - **Accueil intelligent inspiré de Spotify (100 % local, or & turquoise)** : ajout de `engine/HomeRecommendationEngine.kt` (scoring notes/écoutes/affinité artiste & genre/récence & redécouverte, adaptation moment de la journée, anti-répétition d’artiste, exclusion stricte `PODCAST`/`AUDIOBOOK`/`OTHER`/`isClassical`/`isInstrumental`/`customCategoryIds`) et `ui/screens/EcranAccueil.kt` (salutation, filtres `Tout`/`Favoris`/`Mixes`/`Découvrir`, grille rapide 2×3, carrousels horizontaux et mixes or/turquoise), calculé hors thread UI (`flowOn(Dispatchers.Default)` dans `MainViewModel.homeFeed`). Nouvel onglet 0 dans `BottomNavBar` (`Accueil` · `Musique` · `Vidéos` · `Mes notes`, FR/EN/MG ; `4 = Paramètres`).
  - **Bouton unique Boucle + Aléatoire dans `EcranEnCours`** : ajout de `data/model/PlaybackCycleMode.kt` (5 états : `Aléatoire intelligent` → `Aléatoire simple` → `Dans l’ordre` → `Répéter la file` → `Répéter le morceau`) et fusion des deux boutons en une seule commande cyclique (rangée épurée de 6 à 5 boutons ; clic = suivant + snackbar, appui long = menu direct).
  - **Vérification** : `node --check worker/groq-proxy.js` → OK ; `:app:testDebugUnitTest` → **BUILD SUCCESSFUL** (**31 suites, 135 tests, 0 échec, 0 ignoré**, incluant `PlaybackCycleModeTest`, `GroqProxyRoutingTest` et `HomeRecommendationEngineTest`).
- **Lot publié `v1.4.17`, 2026-12-28** : l’écran Accueil et ses salutations, filtres, raccourcis et titres de mixes suivent la langue FR/EN/MG ; le libellé malgache de l’onglet Mes notes est raccourci pour les écrans compacts. Après 31 jours depuis la dernière attribution de 0,5★, l’écran Mes notes propose l’examen ; « Supprimer » ouvre la confirmation Android et le fichier audio ainsi que sa note ne sont retirés qu’après acceptation. La note à 1★ conserve le fichier. Version `1.4.17` / `10417` publiée sous le tag `v1.4.17` ; aucune APK 1.4.17 installée sur le ZTE.

### Prochaines étapes convenues

1. **Valider `1.4.26` sur le ZTE** uniquement après autorisation explicite : convertir une vidéo en MP3 et lire le `.mp3` produit, caler des paroles en mode « Synchro pas à pas », vérifier l’historique audio/vidéo daté avec reprise, et contrôler « Licences open source ». Ne pas installer l’APK ni toucher aux données de l’appareil sans accord.
1bis. **Chantiers livrés en `1.4.26`** : vrai encodeur MP3 LAME embarqué (jump3r LGPL, licence documentée dans « À propos → Licences open source », sortie `.mp3`), synchronisation des paroles pas-à-pas type Musixmatch, historique audio/vidéo réel dans Studio. Reste ouvert : validation de bout en bout des identifications/LLM.
2. **Groq** : effectuer un essai d'inférence de bout en bout avec un morceau dont les métadonnées sont incomplètes ; l'activation du proxy et le consentement ont été constatés, mais aucune inférence réussie n'a encore été confirmée.
3. **Google** : conflit résolu — le client externe du projet `lecteur-513415` (package `com.omik.myapplication`, SHA-1 `c3:b8:df:54:51:9f:21:5c:9d:41:07:7d:b0:37:ab:1d:52:91:33:58`) est autorisé sur le fournisseur Google de `kintana-c2d21` (option a, aucune nouvelle clé de release). La connexion par e-mail fonctionne. Procédure détaillée dans [docs/FIREBASE_SYNC.md](docs/FIREBASE_SYNC.md).
3bis. **Firestore 1.4.20** : la base est créée (région `eur3`, mode production) ; claims `famille` posés sur les 3 comptes famille, règles testées en émulateur (10/10 PASS) puis déployées, nouveau `google-services.json` déposé dans `app/` et secret GitHub mis à jour (aucun paiement, pas de Blaze). Reste : test de réception réelle des e-mails de vérification sur les adresses famille (`lahiniriko10@gmail.com` vérifié, les deux autres en attente ; clé de service temporaire révoquée).
4. **Optionnel** : copier le keystore historique sur ce poste pour signer localement (hors Git), ou migrer vers une clé de signature de production dédiée (impose rotation v3/v3.1 ou réinstallation propre).

Ne pas réinstaller une APK ni toucher aux données du ZTE sans accord explicite.
