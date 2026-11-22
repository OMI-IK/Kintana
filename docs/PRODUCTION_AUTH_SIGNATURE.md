# Préparer la version publique de KINTANA

## Ce que prépare cette branche

La branche locale `work/build17-production-auth` part de la référence `main` connue (`fd86bab`), puis reprend la chaîne build17 jusqu’à `d0841d2492ae2526bd5d34313af3271451c3d246`. Les modifications de production et de compte restent dans cette branche pour revue. Aucune fusion, aucun push et aucune publication ne sont autorisés avant nouvelle approbation du diff.

La base utilisée est la référence locale `origin/main`, pas une nouvelle vérification du serveur GitHub. La chaîne héritée comprend `4587742` puis `d0841d2` : les fonctions vidéo, langue, file et notes déjà présentes dans cette chaîne ne sont pas des ajouts du présent travail d’authentification. La revue est séparée en un patch « main connu → build17 » et un patch « build17 → production/auth ». Avant fusion, revalider la tête de main distante et traiter un éventuel écart, sans écraser de travail.

Le candidat utilise `versionName=1.4.8`, `versionCode=18`, pour succéder à l’APK diagnostique de code 17. L’`applicationId` reste `com.omik.myapplication`. La variante diagnostique, ses loggers et ses calculs de métriques ont été retirés; les commandes du lecteur, le crossfade et le seek sont conservés.

La validation release a aussi demandé trois corrections ciblées : rendre les gardes API 30 explicites devant les demandes d’écriture MediaStore, utiliser `LocalActivity` au lieu d’un cast de `LocalContext`, et déclarer correctement les opt-ins AndroidX Media3 du service, du ViewModel et du fond vidéo du splash. Les vérifications lint restent actives : aucun baseline ni suppression de règle n’est ajouté. Les gardes conservent la politique d’écriture déjà présente dans le helper et les annotations ne changent pas la lecture.

## Un compte facultatif, pas une synchronisation

L’entrée **Compte KINTANA** permet une connexion e-mail/mot de passe ou Google via Firebase Authentication. L’inscription e-mail, la vérification de l’adresse, la réinitialisation du mot de passe et la déconnexion sont disponibles. Le panneau reste refermable même sans réseau ou pendant une requête.

Le compte est séparé du profil local, de la connexion de sauvegarde Google Drive et de la lecture. Il n’accède à aucune base musicale, note, préférence, piste audio ou empreinte acoustique. Aucun SDK Firestore, Analytics, Crashlytics ou Storage n’est ajouté. Les services réseau préexistants ne sont pas modifiés.

La session Firebase est relue depuis le cache du SDK, sans `reload()` réseau au lancement. Les mots de passe ne sont ni conservés dans l’état du ViewModel, ni sauvegardés dans un bundle Compose, ni journalisés. Les jetons restent gérés par le SDK. La déconnexion ne supprime pas les données locales et ne révoque pas la sauvegarde Drive. Les collisions de comptes ne déclenchent aucune fusion automatique dans le code KINTANA.

## Configuration Firebase locale

Projet créé : **KINTANA**, ID `kintana-c2d21`, [console Firebase](https://console.firebase.google.com/project/kintana-c2d21/overview). Gemini dans Firebase et Google Analytics ont été désactivés à la création. Le périmètre demandé est Authentication avec **Adresse e-mail/Mot de passe** et **Google** seulement; ni lien de connexion sans mot de passe, ni téléphone, ni compte anonyme.

L’application Android est enregistrée sous `com.omik.myapplication`, pseudo KINTANA Android, ID Firebase `1:818509928801:android:59add4f9d27a2a5d210d20`. Les fournisseurs e-mail/mot de passe et Google sont activés dans la console. Le fichier `google-services.json` fourni par le propriétaire a été vérifié puis placé dans `app/`, uniquement en local avec accès restreint. Il reste ignoré par Git. Ce fichier contient des identifiants de projet non secrets au sens de Firebase, mais sa clé API ne doit pas être versionnée ici. Aucune clé de compte de service n’est nécessaire.

**Blocage Google Android restant :** Firebase signale que la combinaison package/SHA-1 de build17 est déjà utilisée. Le SHA-1 et le SHA-256 publics sont enregistrés, mais le JSON reçu ne contient qu’un client OAuth Web (type 3), aucun client Android (type 1). Le code Google est préparé; cela ne prouve donc pas que la connexion fonctionne avec le certificat actuel. Le projet/client à l’origine du conflit n’est pas confirmé. Aucun certificat ni client OAuth existant n’a été supprimé, déplacé ou remplacé, et la configuration Drive préexistante reste inchangée.

D’après la [FAQ officielle Firebase Android](https://firebase.google.com/docs/android/troubleshooting-faq), ce conflit indique qu’un autre projet Firebase ou Google Cloud contient déjà un client OAuth 2.0 pour ce package et ce SHA-1. Il ne signifie pas que plusieurs copies de musique ou de notes ont été créées sur le téléphone.

Avant de résoudre le conflit, identifier le propriétaire du client existant. Si sa réutilisation est retenue, la liste des clients externes autorisés du fournisseur Google peut accueillir une audience Web externe connue et contrôlée; Credential Manager doit alors demander cette même audience via une configuration dédiée. Ne pas appliquer cette voie avec un identifiant dont la propriété n’est pas confirmée, ni remplacer les identifiants serveur du fournisseur. Une autre voie est d’enregistrer le futur certificat de production réellement retenu. Dans tous les cas, refaire le JSON si nécessaire et tester le parcours Google avec l’APK effectivement signé. Voir [les clients externes Google Identity Platform](https://docs.cloud.google.com/identity-platform/docs/web/google).

Le catalogue retient le BoM `34.19.0` (Authentication `24.2.0`). Auth `25.0.0`, proposé par le BoM `35.1.0`, utilise des métadonnées Kotlin `2.4.0` incompatibles avec le compilateur actuel du dépôt. Le choix conserve donc l’outillage existant; il ne contourne pas la vérification de version du compilateur. Voir les [notes officielles des SDK Android](https://firebase.google.com/support/release-notes/android).

Le code lit `default_web_client_id` généré par le plugin Google Services : il s’agit du client OAuth **Web**, pas du client Android. Le client Google Drive préexistant reste inchangé et ses scopes ne sont pas demandés par la connexion KINTANA.

Sans fichier de configuration, les builds debug/tests restent possibles et le compte affiche qu’il n’est pas configuré. Une build release refuse une configuration Firebase absente. Voir les procédures officielles [installation Android](https://firebase.google.com/docs/android/setup), [e-mail/mot de passe](https://firebase.google.com/docs/auth/android/start) et [Google avec Credential Manager](https://firebase.google.com/docs/auth/android/google-signin).

## Préparer une release sans exposer la clé

Le fichier Gradle accepte uniquement une signature fournie par l’environnement externe :

- `KINTANA_RELEASE_STORE_FILE` : chemin du keystore privé sur la machine de son détenteur;
- `KINTANA_RELEASE_STORE_PASSWORD` : mot de passe du keystore;
- `KINTANA_RELEASE_KEY_ALIAS` : alias choisi après vérification du certificat;
- `KINTANA_RELEASE_KEY_PASSWORD` : mot de passe de la clé.

Les quatre valeurs doivent être fournies ensemble; une configuration partielle est refusée. Ne pas mettre leurs valeurs dans Git, une commande partagée, un log ou la documentation. Les caches Gradle locaux restent privés et ne doivent pas être partagés. Sans ces variables, `assembleRelease` produit volontairement un APK **non signé**, utile à la compilation et à la revue uniquement, pas à l’installation ou à la distribution.

```bash
ANDROID_HOME="$HOME/Android/Sdk" bash ./gradlew :app:testDebugUnitTest --no-daemon
ANDROID_HOME="$HOME/Android/Sdk" bash ./gradlew :app:assembleRelease --no-daemon
```

Aucun keystore n’est créé, copié ou utilisé dans cette préparation. La clé debug historique reste à son emplacement privé actuel. Il faut d’abord comparer son certificat public, dans l’environnement autorisé de son détenteur, à celui de l’APK existant; ne pas présumer qu’elle correspond.

## Signature actuelle et continuité des mises à jour

Les deux APK build17 examinés portent le certificat public `C=US, O=Android, CN=Android Debug`, RSA 2048 bits. Ils vérifient avec le schéma v2, sans preuve de rotation v3/v3.1 :

```text
SHA-256 : 8f09fe973cf744e05c03b541989ccc1b4b8b1e8ace3843801e44e13901adbeb2
SHA-1   : c3b8df54519f215c9d41077db037ab1d52913358
```

Ces empreintes proviennent des APK disponibles, pas d’une extraction du Pixel cassé. Le certificat réellement installé sur ce téléphone n’a donc pas été confirmé pendant cette préparation.

**Voie à privilégier pour les mises à jour existantes :** même `applicationId`, code de version supérieur à 17 et clé privée correspondant exactement au certificat installé. Cela préserve l’identité Android et les données. Un certificat debug n’est toutefois pas une identité de production à adopter durablement pour une diffusion publique.

**Rotation vers une clé de production :** possible seulement avec la clé d’origine et une preuve de rotation signée. Pour le minimum API 26 de KINTANA, prévoir l’ancien signataire pour les anciens Android et le signataire tourné pour Android 13/API 33+ avec v3.1. La rotation n’est pas un simple remplacement de fichier keystore; elle exige une décision explicite, des signatures compatibles et des essais sur les versions Android visées. Aucune rotation n’est effectuée ici.

**Si la clé d’origine est perdue :** une nouvelle clé seule ne peut pas mettre à jour l’ancienne installation. Une nouvelle `applicationId` permettrait une application coexistante, sans transfert automatique des données : c’est une décision produit distincte, pas la solution appliquée. Ne pas désinstaller l’ancienne application.

Pour une distribution future sur Google Play, Play App Signing sépare la clé de signature et la clé d’importation. Il ne rend pas automatiquement compatibles les installations hors Play signées autrement. Les autres boutiques et APK directs doivent conserver une stratégie de certificat cohérente.

Sources : [mises à jour Android](https://developer.android.com/google/play/app-updates), [signature v3](https://source.android.com/docs/security/features/apksigning/v3), [signature v3.1](https://source.android.com/docs/security/features/apksigning/v3-1), [Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756?hl=fr).

## Validation obtenue, sans installation

La commande finale réussit avec les tâches `:app:assembleRelease`, `:app:testDebugUnitTest`, `:app:compileDebugAndroidTestKotlin` et `:app:lintRelease`. La suite JVM compte **117 tests réussis**, dont **11 tests de compte**, sans échec ni test ignoré. Les tests instrumentés sont seulement compilés : ils ne sont pas exécutés. Le projet ne fournit pas de tâche `testReleaseUnitTest`; ne pas présenter la suite debug comme un test d’exécution de l’APK release.

Le lint final donne **0 erreur, 92 avertissements et 1 indication**. Les 59 erreurs du premier contrôle relevaient des trois causes corrigées ci-dessus. Les avertissements restent visibles : ce résultat n’est pas un audit complet des parcours Android ni une validation réseau. Le garde-fou de configuration a également été vérifié : sans le JSON local, la tâche de validation release refuse la préparation avec le message prévu.

L’APK local est `app/build/outputs/apk/release/app-release-unsigned.apk`, **non signé et non distribuable en l’état**, de 9 749 181 octets. Son package est inchangé, sa version est `1.4.8` / code `18`, son minimum est API 26 et sa cible API 37; les ABI sont `arm64-v8a`, `armeabi-v7a` et `x86_64`. L’inspection du manifeste confirme l’absence du flag débogable (valeur Android par défaut : false), et tous les DEX sont exempts des noms des deux loggers temporaires retirés. La vérification `apksigner` échoue comme attendu pour cet artefact volontairement non signé; ce n’est pas un test de signature finale.

Empreinte SHA-256 du candidat local : `cdec178b2446767a3b97c473cd8847de39cb9470bb3f41ec57a6700c6717c7f0`.

Les deux patchs de revue sont vérifiés séquentiellement depuis la référence main connue avec un index temporaire; l’index réel, les références existantes et le serveur GitHub ne sont pas modifiés par cette vérification. Aucun APK installé n’est remplacé. La finalisation de Google Android et le choix du certificat restent ouverts.

## Ce qui exige encore un appareil de test

Avant toute diffusion, tester une mise à jour signée par-dessus build17 sans désinstallation, puis vérifier la conservation des données, les permissions, la lecture, le seek, le crossfade, les notifications et la reprise. Un émulateur peut couvrir une partie des API, pas remplacer l’essai audio réel sur les appareils visés.

Tester aussi l’inscription/connexion e-mail, la réception et la validation de l’e-mail, le reset, Google avec le certificat final, l’annulation et la rotation pendant le sélecteur Google, le retour dans l’app, la session en mode avion et la déconnexion hors ligne. Vérifier que le lecteur reste utilisable sans compte, après échec réseau et après fermeture du panneau. Lint recommande notamment un contexte mutable pour mieux gérer les changements d’Activity pendant Credential Manager; ce point reste à éprouver sur appareil, pas à considérer comme validé par les tests JVM.

Ajouter à Firebase les SHA-1/SHA-256 de chaque certificat de distribution réellement retenu et télécharger à nouveau la configuration si nécessaire. En cas de rotation, enregistrer aussi le nouveau certificat; l’empreinte debug seule ne valide pas la future signature de production.

Aucun appareil n’est disponible pour ces essais actuellement. Une compilation ou des tests JVM réussis ne valent ni test d’installation, ni validation du parcours Google Android. Avant une éventuelle publication Play, compléter également les exigences de confidentialité et de suppression de compte applicables à cette boutique.
