# KINTANA 1.4.20 — Compte Firebase, synchronisation Firestore et recommandations famille

État : code prêt et testé en JVM (149 tests). La base Cloud Firestore est créée dans la région
`eur3 (Europe)`, mode production (voir « Constat console »). Actions console accomplies (2026-12-29) :
claim `famille: true` posé sur chaque compte famille (3 comptes), résolution du conflit OAuth Google
(option a : client externe autorisé), `google-services.json` re-téléchargé dans `app/` et secret
GitHub `GOOGLE_SERVICES_JSON_BASE64` mis à jour, règles Firestore testées (emulateur, 10/10 PASS) puis
déployées via l'éditeur console ; clé de service temporaire révoquée. Reste sans action de ma part :
test de réception réelle des e-mails de vérification sur les adresses famille (les 3 comptes sont
étaient actuellement `email_verified: false` ; `lahiniriko10@gmail.com` a été vérifié ensuite) — chaque titulaire clique son lien depuis l'app
(voir « Accords demandées » en fin de document).

## Ce qui a changé dans l'app

- **Google Drive supprimé** : `data/cloud/*`, `data/backup/*` (dont `KintanaLocalBackup`, utilisé
  uniquement par Drive), la dépendance `play-services-auth`, et toutes les entrées d'UI Drive
  (Réglages, tiroir Profil, dialogues) ont été retirés.
- **Compte KINTANA = Firebase Auth** (e-mail/mot de passe ou Google). Sans compte, l'app fonctionne
  intégralement en local hors ligne.
- **Vérification d'e-mail** (`FirebaseAccountAuthRepository`) : `sendEmailVerification()` est appelé
  après l'inscription et son erreur n'est plus avalée — elle est affichée à l'écran avec sa cause
  (trops de tentatives, adresse invalide, envoi non autorisé…). Bouton « Renvoyer » qui recharge
  d'abord le profil ; « Actualiser le compte » fait `reload()` **et** force un jeton frais
  (`getIdToken(true)`) pour que le claim `email_verified` soit à jour.
- **Assistant de démarrage** (`ui/components/OnboardingAssistant.kt`) : affiché une seule fois après
  la mise à jour, à tous les utilisateurs (`ONBOARDING_VERSION = 2` dans `PreferencesKintana`),
  jamais au lancement depuis une notification ; la popup Nouveautés attend qu'il soit terminé.
  Il présente le compte, les données envoyées et les deux accords (synchro, partage). Réouvrable
  depuis Réglages → « Revoir l'assistant de démarrage » et depuis le tiroir Profil.
- **Version** : `1.4.20` / `10420` (défauts dans `app/build.gradle.kts`, `whats_new.json`).

## Synchronisation Firestore (`data/sync/`)

SQLite/Room reste la source locale et le cache hors ligne (persistance Firestore activée en plus).
La synchro part uniquement si : compte connecté **et** accord « Synchronisation cloud » actif
(consentement local à l'appareil). Elle est déclenchée à la connexion, à l'activation de l'accord,
à chaque nouvelle note, et manuellement depuis Réglages → « Synchroniser maintenant ».

Structure Firestore :

```
users/{uid}                                   profil (langue, version d'app)          [privé]
users/{uid}/prefs/main                        préférences                             [privé]
users/{uid}/ratings/{trackKey}                note + titre/artiste/album/durée        [privé]
users/{uid}/stats/{trackKey}                  playCount, lastPlayedAt                 [privé]
users/{uid}/lyrics/{trackKey}                 paroles                                 [privé, jamais partagées]
users/{uid}/overrides/{trackKey}              métadonnées corrigées (sans coverPath)  [privé]
users/{uid}/playlists/{hashNom}               nom + trackKeys                         [privé]
users/{uid}/categories/{hashNom}              nom + trackKeys                         [privé]
tracks/{trackKey}/communityRatings/{uid}      note + titre/artiste/album/durée        [famille, si accord partage]
```

- **Jamais envoyés** : fichiers audio/vidéo, chemins et URIs locales (y compris `coverPath`),
  clés API Groq/Gemini, consentements.
- **Identité de morceau** (`TrackKeys`) : SHA-256 de `titre|artiste|album|durée(s)` normalisés.
  L'id MediaStore ne quitte jamais l'appareil. Les morceaux aux métadonnées génériques
  (« inconnu »…) n'ont pas de clé et ne sont ni synchronisés ni partagés.
- **Fusion** : la synchro **lit d'abord le cloud, fusionne localement, puis envoie**. Notes, paroles
  et métadonnées : la date la plus récente gagne, suppressions comprises (tombstones locales
  `sync_tombstones` et distantes via `deleted = true`). Statistiques : maximum dans les deux sens.
  Playlists/catégories : par nom avec union des titres. Préférences : date `updatedAt` la plus
  récente, restaurées avant envoi sur un nouvel appareil. Les paroles et métadonnées distantes
  conservent leur date d'origine ; la pochette locale n'est pas écrasée par le pull.

## Recommandations entre utilisateurs (sur l'appareil, sans Blaze)

`CommunityRecommender` (fonction pure, testée) : pour chaque autre compte famille ayant aimé (≥ 4★)
des titres que j'aime aussi, ses autres titres aimés sont scorés et proposés sur l'Accueil
(« Aimé par la famille »), uniquement s'ils existent dans ma bibliothèque locale. Le calcul lit les
`communityRatings` des autres comptes (limite 2000) — les données ne repartent pas vers un serveur.
Le partage communautaire est un accord séparé ; sans lui, rien n'est écrit dans `tracks/`.

## Constat console (2026-12-29, navigateur Chrome avec session réelle)

- Base Cloud Firestore **créée** dans la région eur3 (Europe), mode production (les sauvegardes planifiées non activées, sans Blaze).
- Fournisseurs E-mail/Mot de passe et Google déjà activés dans kintana-c2d21.
- Conflit OAuth résolu par l'option (a) : le client externe `378254663730-sri9al6vgviitlr35k7fn32cco5u3rv3.apps.googleusercontent.com`
  (projet lecteur-513415) a été ajouté à la liste d'autorisation dans kintana-c2d21 (Authentication → Google → « Ajoutez à la liste d'autorisation les ID client de projets externes »). Aucune nouvelle clé de release, aucune suppression de client dans lecteur-513415.
- google-services.json re-téléchargé depuis Paramètres du projet → « Télécharger google-services.json » ; déposé dans `app/` (ignoré par Git) et secret GitHub `GOOGLE_SERVICES_JSON_BASE64` mis à jour. Le fichier duplique celui de l'APK 1.4.17 (même project_id, même app_id Android `1:818509928801:android:59add4f9d27a2a5d210d20`).
- Modèles d'e-mails (Authentication → Modèles) : langue du modèle de vérification passée à français ; nom d'expéditeur du modèle de vérification défini sur « KINTANA » (De reste `noreply@kintana-c2d21.firebaseapp.com`). Le domaine d'action de vérification `kintana-c2d21.firebaseapp.com` est déjà autorisé.

## Règles Firestore (`firestore.rules`, racine du dépôt)

- `users/{uid}/**` : lecture/écriture uniquement par ce compte **famille**.
- `tracks/{trackKey}/communityRatings/{uid}` : lecture famille ; écriture limitée à son uid et aux
  seuls champs `rating, title, artist, album, durationMs, updatedAt` (validation des clés dans la règle).
- `/{path=**}/communityRatings/{uid}` : lecture famille pour la requête `collectionGroup("communityRatings")`
  des recommandations.
- Tout le reste fermé. « Famille » = authentifié + `email_verified` + claim custom **`famille: true`**.
  Le proxy Groq (`worker/groq-proxy.js`) applique exactement les mêmes conditions sur le jeton Firebase.

Test prévu avec deux comptes (avant déploiement, ou en émulateur) :

1. Compte A (claim famille) écrit ses données et son `communityRatings` : OK.
2. Compte B (claim famille) lit le `communityRatings` de A : OK ; lit `users/A/**` : refusé.
3. Compte famille tente d'écrire un champ `email` dans son `communityRatings` : refusé par la règle.
4. Compte sans claim famille ou non vérifié : tout refusé.

## État des étapes console (2026-12-29)

Projet `kintana-c2d21`, forfait Spark (Cloud Functions/Blaze **non** requis par cette version).

1. **Créer Firestore** — **déjà fait** : base créée dans la région `eur3 (Europe)`, mode production.
2. **Poser le claim `famille: true`** — **fait** : posé sur les 3 comptes
   (`lahiniriko10@gmail.com`, `djahvrinatolotriavo@gmail.com`, `michelenatolotriavo@gmail.com`),
   via une clé de service Admin SDK temporaire (copie supprimée).
3. **Déployer les règles** — **fait** : testé en émulateur avec les 4 cas prévus (10/10 PASS),
   puis déployé via l'éditeur Firestore (page Règles) le 2026-12-29 ; **redéployé par CLI le
   2026-12-31** (`firebase deploy --only firestore:rules --project kintana-c2d21`) avec la règle
   `collectionGroup` ajoutée pour les recommandations ; contenu identique au `firestore.rules` du dépôt.
4. **Google / conflit OAuth** — **résolu par l'option (a)** : client externe autorisé ; `google-services.json`
   téléchargé dans `app/` et secret GitHub `GOOGLE_SERVICES_JSON_BASE64` mis à jour ; tâche
   `:app:processDebugGoogleServices` vérifiée (BUILD SUCCESSFUL).
5. **Domaines autorisés / modèles d'e-mails** — domaines autorisés OK (défauts) ; modèle de
   vérification en français avec nom d'expéditeur « KINTANA ». **Restant : test de réception réelle
   des e-mails** sur les adresses famille (les 3 comptes sont actuellement `email_verified: false`).
6. **App Check** (optionnel, recommandé ensuite) pour limiter les abus.

## Accords demandés avant toute action

- [x] Pose des claims `famille` et déploiement des règles (test à deux comptes d'abord, puis émulateur ; déploiement fait).
- [x] Résolution du conflit OAuth Google (option a : client externe autorisé ; aucune suppression de client/app d'un autre projet).
- [x] Mise à jour du nouveau `google-services.json` (déposé dans `app/`, ignoré par Git) et du secret GitHub `GOOGLE_SERVICES_JSON_BASE64`.
- [ ] Test de réception réelle des e-mails de vérification sur les adresses famille : `lahiniriko10@gmail.com` vérifié (confirmé par le titulaire, 2026-12-29) ; `djahvrinatolotriavo@gmail.com` et `michelenatolotriavo@gmail.com` restaient non vérifiés à cette date.
- [x] Révocation de la clé de service Admin SDK temporaire (supprimée dans Google Cloud, vérifiée après rechargement).
- [ ] Aucun paiement (pas de Blaze dans cette version), aucune installation sur le ZTE sans accord.