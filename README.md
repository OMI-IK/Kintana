# KINTANA

KINTANA est un lecteur musical Android orienté écoute locale et fonctionnement hors ligne. Le dépôt contient l’application sous `app/`, les règles métier sous `docs/` et le pont natif Chromaprint utilisé par l’identification musicale.

## Documentation

- [Fonctionnalités et état d’implémentation](docs/FONCTIONNALITES_ET_ETAT.md) — ce qui est présent, ce qui demande encore une validation sur appareil et les limites connues.
- [Guide des contributeurs](CONTRIBUTING.md) — configuration, architecture, tests et règles de collaboration.
- [Règles métier et architecture](docs/REGLES_METIER_ET_ARCHITECTURE.md) — notation, sélection des morceaux et architecture générale.
- [Mémo opérationnel — release signée et conflit OAuth Google](operations/memo-release-et-oauth.md).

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

Pour les tests instrumentés, configurez un appareil ou un émulateur Android puis lancez :

```bash
bash ./gradlew :app:connectedDebugAndroidTest --no-daemon
```

La build `release` active R8 et exige `app/google-services.json` (configuration Firebase locale, ignorée par Git) ; sans ce fichier la tâche `verifyReleaseConfiguration` échoue volontairement. La signature de release n’est lue que dans l’environnement : `KINTANA_RELEASE_STORE_FILE`, `KINTANA_RELEASE_STORE_PASSWORD`, `KINTANA_RELEASE_KEY_ALIAS` et `KINTANA_RELEASE_KEY_PASSWORD`. Sans ces quatre variables, l’APK produit est **non signé** et ne peut pas être installé.

Contrôle du drawable de secours de la notification dans un APK minifié :

```bash
python3 scripts/verify_release_notification_fallback.py app/build/outputs/apk/release/app-release.apk
```

Les valeurs de version déclarées actuellement dans `app/build.gradle.kts` sont `versionName = "1.4.13"` et `versionCode = 10413` (formule `major×10000 + minor×100 + patch`, également utilisée par le workflow pour les tags `vX.Y.Z`). Elles ne signifient pas, à elles seules, qu’une version a été publiée sur un magasin d’applications.

## Publication GitHub et mises à jour intégrées

Dépôt public : <https://github.com/OMI-IK/Kintana> (branche `main`).

### Workflow de release (`.github/workflows/release.yml`)

À chaque tag `vX.Y.Z` poussé (ex. `v1.4.13`), GitHub Actions :

1. déduit la version du tag : `versionName = X.Y.Z`, `versionCode = X×10000 + Y×100 + Z` (ex. `v1.4.13` → `1.4.13` / `10413`, passé aux builds via `-PversionNameOverride` / `-PversionCodeOverride`) ;
2. installe Android SDK/API 37, NDK `27.2.12479018` et CMake `3.22.1` ;
3. reconstruit la clé de signature et `app/google-services.json` depuis les secrets du dépôt ;
4. lance `:app:testDebugUnitTest` et `:app:assembleRelease`, puis vérifie le drawable de secours de la notification ;
5. crée la release GitHub avec `KINTANA-<version>.apk` et `KINTANA-latest.apk` (lien stable).

Secrets Actions utilisés : `KINTANA_RELEASE_KEYSTORE_BASE64` (keystore encodé en base64), `KINTANA_RELEASE_STORE_PASSWORD`, `KINTANA_RELEASE_KEY_ALIAS`, `KINTANA_RELEASE_KEY_PASSWORD` et `GOOGLE_SERVICES_JSON_BASE64` (`app/google-services.json` encodé en base64). La clé actuellement configurée est la clé debug du poste, identique au certificat des APK historiques (`C3:B8:…:33:58`) pour permettre les mises à jour sans réinstallation ; une clé de production dédiée reste recommandée à terme.

Publier une version :

```bash
git tag v1.4.13
git push origin v1.4.13
```

### Mise à jour intégrée à l’application

- `data/update/UpdateChecker.kt` interroge `https://api.github.com/repos/OMI-IK/Kintana/releases/latest` (au plus une fois par 12 h, ou immédiatement sur demande explicite), compare le `versionCode` à `BuildConfig.VERSION_CODE`, télécharge l’APK dans `cacheDir/updates/` et prépare l’installation.
- `ui/update/UpdatePrompt.kt` : boîte « Mise à jour disponible » au lancement (ou déclenchée depuis Réglages → Mise à jour ou une notification), progression du téléchargement, puis ouverture de l’installeur Android (autorisation « Installer des applications inconnues » requise une première fois).
- `data/update/UpdateCheckWorker.kt` + `UpdateNotifier.kt` : vérification en arrière-plan toutes les 15 heures (WorkManager, réseau requis) et notification « Mise à jour disponible » même app fermée.
- `ui/whatsnew/WhatsNew.kt` + `res/raw/whats_new.json` : pop-up « Nouveautés » affichée une seule fois par version après le splash, et accessible depuis Réglages → Mise à jour. Mettre à jour `whats_new.json` à chaque release.
- Android demande toujours une confirmation avant d’installer : un appui sur « Installer » par mise à jour (pas d’installation silencieuse sans Play Store). Le `versionCode` doit augmenter et la même clé de signature doit être conservée.

## Mémoire du projet

### Règles produit et principes

- Garder le code, la documentation et la configuration dans le dépôt GitHub `OMI-IK/Kintana` (public depuis le 2026-12-21 à la demande du propriétaire), les APK dans des Releases GitHub, et un seul responsable du code à la fois. Exiger que les nouveaux LLM surpassent les tests représentatifs isolés avant toute modification, et relire les diffs avant fusion.
- KINTANA doit fonctionner hors ligne et préserver ses données lors des mises à jour conservant le même package et la même clé de signature. Sauvegarder les notes, évaluations et préférences sur le Google Drive d’ODILON, en gardant l’audio en local. Exiger une connexion par e-mail ou Google ; ne partager les empreintes qu’avec consentement et résoudre manuellement les correspondances incertaines sans écraser les notes.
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

- **Lot P1 d’animations** : livré dans `app/src/main/java/com/omik/myapplication/ui/`, validé sur le ZTE (DEBUG REPORT DBG-20261130-01 dans `debug-runs/1.4.12-build22_ui-p1_20261130-1229/`) et commité sur `release/1.4.12-build22` sous `a485d93`.
- **Ergonomie sur écran compact (ZTE 320 dp), 2026-11-30** : dans `EcranEnCours.kt`, la rangée des six commandes passe en marges 16 dp / boutons 44 dp / lecture 60 dp avec des cellules de même hauteur (icônes alignées) et un libellé « Tirage/File » sur une seule ligne ; dans `QueueSheet.kt`, l’en-tête et les lignes passent sur deux niveaux (titre + durée, puis artiste + « Choisir ») pour libérer les titres, avec une cible « Choisir » conservée à 58×48 dp. Seuil commun `maxWidth < 380.dp` via `BoxWithConstraints` ; au-delà, la disposition d’origine est inchangée. Vérifié sur le ZTE avec la build debug 1.4.12/code 22 installée en `-r` : plus de troncature, ni crash, note d’« attention » restaurée à 0,5. Les deux fichiers ont ensuite été commités sous `e64f5f0`.
- **Mise à jour intégrée et dépôt public, 2026-12-21** : dépôt `OMI-IK/Kintana` passé en public ; workflow `.github/workflows/release.yml` (tag `vX.Y.Z` → build release signée + release GitHub avec `KINTANA-<version>.apk` et `KINTANA-latest.apk`) ; secrets Actions configurés (keystore debug compatible avec les APK historiques + `google-services.json`) ; dans l’app : `UpdateChecker`, `UpdatePrompt`, `UpdateCheckWorker` (15 h), `UpdateNotifier`, `WhatsNewAutoPopup` et entrée Réglages → Mise à jour. Commit `0e575b3` poussé sur `main` et `release/1.4.12-build22`.
- **Fluidité, 2026-11-30** : le GPU du ZTE reste rapide (p50 8–12 ms) mais le thread UI sature. Mesures `gfxinfo` contrôlées : changements de section 65,8 % de frames janky, onglets Lecture/Paroles 32,8 %, fondu de thème 4,8 % sur Réglages et 12,7 % au retour bibliothèque. Causes code : 24 animateurs de couleurs dans `Theme.kt` (recomposition globale), dégradés plein écran recréés à chaque navigation dans `KintanaAtmosphere.kt`, dérivations de listes non mémorisées dans `EcranMusique`/`EcranNotes`/`MainActivity`, pastille segmentée et égaliseur animés par layout. Corrections livrées et commitées sous `4639758` sur `release/1.4.12-build22` : une seule progression de fondu, `drawWithCache` pour l’atmosphère, `graphicsLayer` pour pastille/égaliseur, `remember` des calculs de bibliothèque. Après mesure sur le même appareil : sections 13,0 %, onglets 17,5 %, thème puis retour 9,4 % (tests JVM verts, notification 5 actions, aucun crash). Le téléphone reste une contrainte réelle (1,9 Go de RAM, ~86 Mo libres, swap utilisé) mais n’était pas la cause principale. APK debug réinstallé en `-r` sans perte de données, thème VINYLE et lecture en pause restaurés. `QueueSheet.kt` et `EcranEnCours.kt` restent modifiés et non commités. Rapport détaillé : `debug-runs/1.4.12-build22_perf_20261130-1803/report.md` (DBG-20261130-02).

### Prochaines étapes convenues

Le lot fluidité est clos et livré ; l’utilisateur veut reprendre le reste le 2026-12-01. Ordre d’attaque convenu :

1. Produire la release signée avec les 4 variables `KINTANA_RELEASE_*` saisies localement par le propriétaire, jamais dans le chat ni dans un fichier, puis valider la notification sur le ZTE (voir `operations/memo-release-et-oauth.md`).
2. Inventorier le client OAuth Google en conflit avant toute modification, puis régénérer `google-services.json`.
3. Committer ou abandonner explicitement les deux fichiers d’ergonomie encore modifiés (`QueueSheet.kt`, `EcranEnCours.kt`).
4. Seulement si demandé, chercher à réduire le jank résiduel (p90 ≈ 40 ms en navigation) en gardant les écrans composés en mémoire, en tenant compte des ~86 Mo de RAM libre.

Ne pas réinstaller une APK ni toucher aux données du ZTE sans accord explicite.
