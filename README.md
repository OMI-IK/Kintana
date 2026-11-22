# KINTANA

KINTANA est un lecteur musical Android orienté écoute locale et fonctionnement hors ligne. Le dépôt contient l’application sous `app/`, les règles métier sous `docs/` et le pont natif Chromaprint utilisé par l’identification musicale.

## Documentation

- [Fonctionnalités et état d’implémentation](docs/FONCTIONNALITES_ET_ETAT.md) — ce qui est présent, ce qui demande encore une validation sur appareil et les limites connues.
- [Guide des contributeurs](CONTRIBUTING.md) — configuration, architecture, tests et règles de collaboration.
- [Règles métier et architecture](docs/REGLES_METIER_ET_ARCHITECTURE.md) — notation, sélection des morceaux et architecture générale.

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

Les valeurs de version déclarées actuellement dans `app/build.gradle.kts` sont `versionName = "1.4.12"` et `versionCode = 22`. Elles ne signifient pas, à elles seules, qu’une version a été publiée sur un magasin d’applications.
