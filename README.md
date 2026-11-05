# KINTANA

KINTANA est un lecteur musical Android orienté écoute locale et fonctionnement hors ligne. Le dépôt contient l’application sous `app/`, les règles métier sous `docs/` et le pont natif Chromaprint utilisé par l’identification musicale.

## Documentation

- [Fonctionnalités et état d’implémentation](docs/FONCTIONNALITES_ET_ETAT.md) — ce qui est présent, ce qui demande encore une validation sur appareil et les limites connues.
- [Guide des contributeurs](CONTRIBUTING.md) — configuration, architecture, tests et règles de collaboration.
- [Règles métier et architecture](docs/REGLES_METIER_ET_ARCHITECTURE.md) — notation, sélection des morceaux et architecture générale.

## Construire et tester

Le projet utilise le wrapper Gradle, Android SDK/API 37, NDK `27.2.12479018` et CMake `3.22.1`. Dans cette copie, le script `gradlew` n’a pas le bit d’exécution; lancez-le avec Bash :

```bash
bash ./gradlew :app:testDebugUnitTest --no-daemon
bash ./gradlew :app:assembleDebug --no-daemon
```

Pour les tests instrumentés, configurez un appareil ou un émulateur Android puis lancez :

```bash
bash ./gradlew :app:connectedDebugAndroidTest --no-daemon
```

Les valeurs de version déclarées actuellement dans `app/build.gradle.kts` sont `versionName = "1.3"` et `versionCode = 4`. Elles ne signifient pas, à elles seules, qu’une version a été publiée.
