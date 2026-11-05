# Contribuer à KINTANA

Merci de contribuer au lecteur. KINTANA est conçu pour rester utilisable hors ligne : les fonctions réseau doivent être séparées de la lecture locale, annoncées clairement et déclenchées avec le consentement nécessaire.

## Préparer l’environnement

Utilisez Android Studio ou un environnement Android équivalent avec :

- Android SDK/API 37;
- NDK `27.2.12479018` et CMake `3.22.1` pour le code natif Chromaprint;
- le wrapper Gradle du dépôt (Gradle 9.6.0) et le toolchain Java configuré par le dépôt (version 25).

Le module Android vise API 37 et prend en charge au minimum API 26. Le namespace et l’identifiant d’application actuels sont `com.omik.myapplication`.

Dans cette copie, `gradlew` n’est pas marqué exécutable. Utilisez `bash ./gradlew` plutôt que `./gradlew` directement :

```bash
bash ./gradlew :app:testDebugUnitTest --no-daemon
bash ./gradlew :app:assembleDebug --no-daemon
```

Avec un appareil ou un émulateur connecté, vous pouvez aussi lancer les tests instrumentés :

```bash
bash ./gradlew :app:connectedDebugAndroidTest --no-daemon
```

Avant de proposer une modification, vérifiez également la mise en forme du diff :

```bash
git diff --check -- . ':(exclude)app/src/main/cpp/third_party/chromaprint/**'
```

L'exclusion évite de réécrire les espaces de fin présents dans les sources tierces importées; ne reformatez pas ces sources en bloc.

## Repères dans le code

- `app/src/main/java/com/omik/myapplication/MainActivity.kt` : activité Compose et raccordement de la navigation.
- `ui/` : écrans, composants et état d’interface; `ui/MainViewModel.kt` coordonne les actions de l’interface avec les services et les données.
- `data/db/` : base SQLite locale et migrations; `data/settings/` : préférences locales.
- `engine/` : règles de file et protections de transition; `player/PlaybackService.kt` : lecture Media3 en service.
- `data/backup/` et `data/cloud/` : format de sauvegarde local et transport Google Drive.
- `data/recognition/` et `audio/` : empreintes, services de recherche et interface Kotlin/JNI.
- `data/lyrics/` : paroles locales et recherche en ligne à la demande.
- `app/src/main/cpp/` : pont JNI et sources Chromaprint tierces.
- `app/src/test/` et `app/src/androidTest/` : tests unitaires et instrumentés.
- `docs/` : documentation des règles métier et état des fonctionnalités.

Consultez d’abord [les règles métier](docs/REGLES_METIER_ET_ARCHITECTURE.md) et [l’état des fonctionnalités](docs/FONCTIONNALITES_ET_ETAT.md) avant de modifier un comportement d’écoute ou une sauvegarde.

## Règles de développement

1. **Préserver l’état existant.** Commencez par `git status --short --branch`; n’écrasez pas les changements déjà présents dans l’arbre de travail.
2. **Garder les fonctions locales indépendantes du réseau.** La lecture et les données locales ne doivent pas attendre Google Drive, AcoustID, Gemini ou LRCLIB.
3. **Traiter les sauvegardes avec prudence.** Une modification de schéma doit inclure une migration SQLite et, si nécessaire, une évolution versionnée et testée du format de sauvegarde. Ne remplacez pas silencieusement une note locale lors d’une restauration.
4. **Ne pas envoyer l’audio par défaut.** Le chemin AcoustID transmet une empreinte et une durée, non le fichier audio, et demande une action autorisée sur Wi-Fi. L’envoi audio à Gemini est une option distincte, facultative et encore à valider; gardez son consentement séparé et la restriction Wi-Fi.
5. **Ne jamais intégrer de secret.** Ne committez ni clé API, jeton, mot de passe, fichier de signature, `local.properties` ni donnée personnelle. Utilisez des valeurs locales de développement et documentez la procédure, jamais la valeur. Les clés Gemini sont destinées au stockage local protégé par Android Keystore.
6. **Respecter les licences tierces.** Chromaprint est fourni sous LGPL-2.1; conservez ses avis et consultez `app/src/main/cpp/third_party/chromaprint/LICENSE.md` et `NOTICE-KINTANA.md` avant de modifier ou redistribuer ces sources.
7. **Tester le comportement réel.** Les tests unitaires couvrent des règles et parsers, mais pas toute la lecture Android, les services réseau ou les parcours Google. Pour le son, la file, le crossfade et les autorisations, complétez les tests automatisés par un essai sur appareil/émulateur quand c’est possible.

## Flux de contribution suggéré

- Créez une branche courte et ciblée à partir de `main`, par exemple `feat/sauvegarde-drive` ou `fix/crossfade`.
- Faites des changements limités, ajoutez ou adaptez les tests, puis lancez au minimum `bash ./gradlew :app:testDebugUnitTest --no-daemon` et `git diff --check -- . ':(exclude)app/src/main/cpp/third_party/chromaprint/**'`.
- Dans la demande de fusion, expliquez le comportement modifié, les vérifications exécutées, les limites connues et si un essai sur appareil a été fait.
- Ne considérez pas les tests de logique comme une validation de bout en bout d’un service externe ou d’un appareil audio.

## Liste de vérification avant fusion

- [ ] Le changement respecte le fonctionnement hors ligne et les consentements existants.
- [ ] Les migrations ou formats de sauvegarde concernés restent compatibles et ont des tests.
- [ ] Aucun secret, fichier local ou artefact de build n’est ajouté.
- [ ] Les tests pertinents et le contrôle du diff hors sources tierces importées ont été exécutés.
- [ ] Les limites nécessitant un test réel sont indiquées dans la demande de fusion.
