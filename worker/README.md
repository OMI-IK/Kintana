# Proxy Groq de KINTANA (Cloudflare Worker)

L'APK de KINTANA ne contient **aucune clé Groq**. Sur le même modèle que Bazary,
les requêtes d'identification audio (Whisper `whisper-large-v3-turbo` et LLM
`llama-3.3-70b-versatile`) passent par ce Worker Cloudflare qui conserve la clé
dans le secret `GROQ_API_KEY`.

## Déploiement (offre gratuite Cloudflare)

1. Créer ou ouvrir votre compte sur <https://dash.cloudflare.com>.
2. Déployer le Worker depuis la racine du dépôt :
   ```powershell
   npx wrangler deploy worker/groq-proxy.js --name kintana-groq
   ```
3. Ajouter le secret avec la clé générée sur <https://console.groq.com> :
   ```powershell
   npx wrangler secret put GROQ_API_KEY --name kintana-groq
   ```
4. Variables facultatives du Worker :
   - `FIREBASE_PROJECT_ID=kintana-c2d21`
   - `MIN_CLIENT_VERSION=10415`
   - `RATE_LIMIT_PER_MIN=30`
   - quota partagé entre instances (recommandé) : créer un namespace KV et ajouter
     son binding `RATE_LIMIT_KV` dans `wrangler.jsonc` (sans binding, la limite
     reste en mémoire par isolate).
5. Noter l'URL du Worker, par exemple `https://kintana-groq.<sous-domaine>.workers.dev`.

## Configuration du build Android

L'URL du proxy est injectée dans `BuildConfig.GROQ_PROXY_URL` :

- localement : `groq.proxy.url=https://kintana-groq.<...>.workers.dev` dans
  `local.properties` (ignoré par Git), ou `.\gradlew.bat -PgroqProxyUrl=...` ;
- dans GitHub : variable de dépôt **`GROQ_PROXY_URL`** (Settings → Secrets and
  variables → Actions → Variables), lue automatiquement par
  `.github/workflows/release.yml` et `.github/workflows/build-test-signe.yml`.

## Sécurité

- Le Worker exige un **jeton Firebase ID** valide du projet `kintana-c2d21`
  (signature RS256 vérifiée via les clés publiques Google, `aud`/`iss` et `exp`),
  avec **e-mail vérifié** et claim **`famille: true`**, comme les règles Firestore.
- L'en-tête `X-Kintana-Version` est obligatoire et doit atteindre `MIN_CLIENT_VERSION`.
- Une limite par compte (`RATE_LIMIT_PER_MIN`, défaut `30/min`, via `RATE_LIMIT_KV`
  si configuré) et une taille maximale (`18 Mio`) protègent le quota Groq.
- Si un utilisateur saisit sa propre clé Groq dans Réglages, les appels restent
  directs vers `api.groq.com` sans passer par le Worker.
