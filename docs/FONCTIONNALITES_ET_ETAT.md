# KINTANA — fonctionnalités et état du projet

Ce document décrit le code présent dans le dépôt. « Implémenté » signifie que le parcours ou sa logique est raccordé dans l’application; cela ne remplace pas un essai sur appareil ni la validation d’un service externe.

## Fonctions présentes

### Bibliothèque et lecture locale

KINTANA indexe les morceaux et vidéos accessibles sur l’appareil, affiche les sections musique (titres, albums, artistes, genres et playlists) et fournit recherche, notes par demi-étoiles, playlists et édition locale de métadonnées. Après une édition manuelle confirmée, titre, artiste, album, genre et pochette sont aussi écrits dans les tags du fichier lorsque son format est pris en charge et qu’Android autorise l’écriture; sinon les corrections restent dans KINTANA et le résultat est annoncé explicitement. L’identification automatique, elle, ne réécrit pas le fichier. Dans les listes Titres, Classique, Instrumental et Podcasts, l’utilisateur peut sélectionner un ou plusieurs morceaux, tout sélectionner dans la liste affichée, puis modifier manuellement leur classement. Les éléments classés comme Podcast, Classique ou Instrumental n’apparaissent plus dans l’onglet général Titres; Classique et Instrumental peuvent se chevaucher. Les étiquettes sont sauvegardées dans SQLite et restent disponibles hors ligne. Aucun fichier audio n’est envoyé pour choisir ces catégories. Sur Accueil, Musique et Vidéos, tirer vers le bas depuis le haut d’une liste relance une analyse MediaStore (une à la fois, plafond de temps) : les nouveautés, modifications et retraits sont détectés par identifiant (`LibraryDiff`), annoncés par un message, et les nouveaux titres portent un badge « NOUVEAU » dans Musique.

La file permet de choisir un titre, le lire ensuite, ajouter des morceaux, les réordonner, retirer un élément avec annulation ou vider la file. Ses identifiants, sa position courante et son libellé sont sauvegardés localement pour être restaurés au retour dans l’application. Les commandes de lecture et les modes de répétition sont raccordés à l’écran de lecture en cours.

### Fondu enchaîné

Le crossfade est implémenté avec deux lecteurs, un titre entrant préchargé et une durée réglable de 2 à 12 secondes. Le code protège les transitions contre les événements périmés et les changements de file; il prévoit un retour à la lecture normale si le préchargement échoue. Les tests vérifient les garde-fous et scénarios de logique, mais ne remplacent pas un test audio de bout en bout sur plusieurs appareils.

### Minuteur de sommeil et égaliseur

L’écran de lecture permet de programmer une pause après 15, 30, 45, 60 ou 90 minutes, d’afficher le temps restant et d’annuler le minuteur. À l’échéance, la lecture est mise en pause et le crossfade en cours est arrêté proprement. L’égaliseur Android comprend cinq bandes réglables; l’activation et les niveaux sont conservés localement et appliqués aux deux lecteurs afin de préserver le crossfade. La disponibilité de l’effet audio peut dépendre de l’appareil et doit être vérifiée sur téléphone.

### Notes et sélection intelligente

Le moteur de sélection pondère les titres selon leurs notes, garde les morceaux non notés dans le mélange, favorise éventuellement les nouveautés et réduit les répétitions rapprochées. L’onglet **Accueil** (calculé localement hors ligne, libellés FR/EN/MG) propose une grille de raccourcis, les carrousels « Pour vous », « Favoris » (titres notés 4★ et plus), « Conçus pour vous » (mixes par artiste et par genre), « À découvrir » et « Ajoutés récemment »; les filtres Tout / Favoris / Mixes / Découvrir restreignent l’affichage. Les Podcasts, contenus classiques, instrumentaux et catégories personnalisées sont exclus de l’accueil général. Avec le consentement distinct « Découvrir en ligne » (désactivé par défaut), une section « Découvrir en ligne » propose des chansons absentes du téléphone : idées Groq web le cas échéant, toujours vérifiées dans iTunes/Deezer, dédupliquées avec le local, avec extrait officiel d’environ 30 secondes lu en flux par un lecteur séparé quand le catalogue en fournit (aucun morceau complet téléchargé, file et statistiques locales inchangées).

L’écran Mes notes signale les titres restés à 0,5 étoile depuis au moins 31 jours (calculés depuis la dernière modification de la note, conservée dans la sauvegarde) et propose leur examen : « Passer à 1★ » conserve le fichier, « Supprimer » ouvre la confirmation Android (API 30+) et ne retire la note et le fichier qu’après acceptation. Annuler une modification de note restaure la note et son ancienneté d’origine. Les paramètres algorithmiques sont conservés dans les préférences et le format de sauvegarde, mais l’écran Réglages présente aujourd’hui la règle de sélection comme fixe et n’expose pas leur réglage. Le flux `examenMensuelActif` du ViewModel est calculé mais n’est pas encore consommé par l’interface : l’examen reste déclenché depuis la bannière de Mes notes.

### Paroles

L’application peut lire un fichier `.lrc` ou `.txt` voisin du morceau, afficher les paroles saisies localement et synchroniser les horodatages LRC. Une recherche LRCLIB est disponible à la demande; les paroles trouvées ne sont enregistrées localement qu’après action explicite. Un fichier de paroles voisin a priorité sur le contenu enregistré dans la base au chargement.

### Compte Google et sauvegarde Drive

La connexion Google et l’autorisation Drive sont deux étapes distinctes. La sauvegarde et la restauration sont manuelles et utilisent l’espace privé de données de l’application dans Drive; aucun synchronisme automatique n’est annoncé. Le jeton Drive est gardé en mémoire pendant son usage.

La sauvegarde contient les notes et préférences KINTANA. Elle ne contient pas les fichiers audio ou vidéo, les playlists, l’historique d’écoute, les paroles, les métadonnées modifiées, les consentements ni la clé Gemini. À la restauration, les morceaux sont rapprochés par titre, artiste, album et durée; les correspondances absentes ou ambiguës sont ignorées, et les notes locales existantes ne sont pas remplacées. Les préférences ne sont remplacées qu’après approbation explicite. Le transport limite une sauvegarde à 10 Mio. Le contenu n’est pas chiffré par KINTANA lui-même; il est placé dans l’espace Drive privé de l’application.

### Compte KINTANA (facultatif)

L’entrée **Compte KINTANA** permet une connexion e-mail/mot de passe ou Google via Firebase Authentication : inscription, vérification de l’adresse, réinitialisation du mot de passe, actualisation et déconnexion. Le panneau reste refermable sans réseau et pendant une requête.

Ce compte est distinct du profil local et de la connexion Google Drive : il n’accède ni à la bibliothèque, ni aux notes, ni aux préférences, ni aux fichiers audio. Aucun SDK Firestore, Analytics, Crashlytics ou Storage n’est utilisé. Les mots de passe ne sont pas conservés dans l’état du ViewModel, et la déconnexion ne supprime aucune donnée locale.

Sans `app/google-services.json`, les builds debug et les tests restent possibles et le panneau indique que le compte n’est pas configuré ; une build release refuse l’absence de configuration. Un conflit de certificat Google est encore ouvert : le JSON reçu ne contient qu’un client OAuth Web, donc la connexion Google n’a pas été prouvée sur appareil (voir `docs/PRODUCTION_AUTH_SIGNATURE.md`).

### Identification musicale

L’identification principale calcule une empreinte Chromaprint sur l’appareil à partir du morceau en cours lorsque des métadonnées sont incomplètes. Le décodeur traite au plus les deux premières minutes. Après consentement, AcoustID reçoit l’empreinte et la durée, jamais l’audio via ce parcours; les requêtes sont limitées à un Wi-Fi validé. Après confirmation d’une proposition, KINTANA enregistre localement uniquement les champs manquants et non protégés par une correction locale non vide, met à jour la bibliothèque et indique les champs modifiés. Si la pochette est absente et qu’un identifiant de groupe MusicBrainz est fourni, KINTANA tente de récupérer sa couverture avant sur Wi-Fi validé et la stocke dans son espace privé. Les informations déjà renseignées et les tags du fichier audio ne sont pas remplacés. Le **genre inconnu** fait désormais partie des champs complétables : cherché d’abord dans iTunes/Deezer après identification, sinon proposé par la recherche web Groq, toujours à confirmer et jamais appliqué sur une valeur explicite.

### Groq audio via proxy Cloudflare — facultatif

Groq est prioritaire sur Gemini lorsqu’il est activé avec consentement : clé personnelle directe ou compte KINTANA connecté via le proxy Cloudflare `worker/groq-proxy.js` (vérification du jeton Firebase, limite de débit, requêtes limitées à 18 Mio). Le Worker n’autorise que Whisper Turbo en transcription et, en chat, `llama-3.3-70b-versatile` (sans outil) ou les modèles GPT-OSS avec le seul outil `browser_search` (plafond de 4096 tokens de complétion). La recherche web Groq (Browser Search/Exa, côté serveur) sert à proposer des découvertes et un genre estimé, ensuite vérifiés dans les catalogues. La transcription et le catalogue MusicBrainz restent des suggestions à confirmer par l’utilisateur; aucun test d’inférence de bout en bout n’a encore été confirmé sur appareil.

### Gemini audio — facultatif et en cours de validation

Gemini est un secours optionnel, désactivé par défaut, derrière un consentement distinct. Il demande une clé personnelle conservée chiffrée sur l’appareil et exclue des sauvegardes. Contrairement à AcoustID, ce parcours peut envoyer le fichier audio au service Gemini; il exige un Wi-Fi validé et limite la taille du fichier à 12 Mio. Une proposition doit ensuite être vérifiée dans le catalogue et confirmée par l’utilisateur.

Le code du parcours est présent, mais aucune validation de bout en bout avec l’API réelle ni test d’intégration de cette chaîne n’est inclus dans la suite actuelle. Traitez donc Gemini comme expérimental/en cours de validation, et non comme une fonction garantie. Ce parcours reste distinct du classement manuel des catégories.

### Interface et identité visuelle

Les réglages proposent les thèmes sombre, clair, système et vinyle, le crossfade, l’égaliseur, l’identification musicale, la connexion Google et la sauvegarde manuelle. La barre de navigation basse comporte Accueil, Musique, Vidéos, Mes notes (et Paramètres); dans l’écran En cours, un bouton unique Boucle + Aléatoire cycle entre Aléatoire intelligent, Aléatoire simple, Dans l’ordre, Répéter la file et Répéter le morceau. Le menu de l’écran En cours donne accès directement à un dialogue d’égaliseur; l’entrée Paroles y est retirée car les paroles ont déjà leur onglet. Le mini-lecteur reprend maintenant une teinte discrète issue de la couleur dominante de la pochette. Une icône de profil placée à gauche ouvre un tiroir latéral qui indique le compte Drive de sauvegarde et mène aux Réglages, ainsi qu’à À propos. Le compte Google n’est pas encore un compte KINTANA complet. Un bouton flottant sans libellé lance un titre choisi au hasard dans la section générale Titres. Les listes longues (bibliothèque, vidéos, Mes notes, file d’attente et paroles) — y compris la file ouverte depuis En cours — ainsi que les réglages affichent une poignée latérale temporaire qui permet le défilement rapide. Les titres trop longs défilent vers la gauche après deux secondes dans les listes, le mini-lecteur et l’écran En cours. L’icône adaptative et l’écran de lancement avec le slogan approuvé « L’aléatoire qui connaît tes goûts. » sont intégrés. Le manifeste affiche KINTANA comme nom de l’application; le nom du projet Gradle et une ressource inutilisée conservent encore la valeur générique `My Application`.

## Changements terminés dans le lot actuel

- Renforcement de la logique de file d’attente et des transitions de lecture.
- Correction et garde-fous du crossfade, avec tests de scénarios de file.
- Ajout des flux de connexion Google et de sauvegarde/restauration Drive manuelles.
- Ajout de l’empreinte locale Chromaprint et du parcours de recherche AcoustID sur Wi-Fi.
- Ajout du parcours Gemini audio facultatif, qui reste à valider avec le service réel.
- Ajout du classement manuel multi-sélection, des onglets Classique/Instrumental/Podcasts et du stockage local hors ligne, sans envoi audio.
- Ajout du minuteur de sommeil, de l’égaliseur cinq bandes et du défilement des titres longs après deux secondes.
- Ajout du profil et du tiroir latéral gauche, du lancement aléatoire depuis Titres et des poignées de défilement rapide.
- Application effective des métadonnées identifiées dans la bibliothèque et récupération facultative des pochettes manquantes sur Wi-Fi.
- Ajout de l’icône adaptative, de l’écran de lancement et du slogan approuvé.
- Ajout des tests pour le crossfade, la file, la qualité de métadonnées, le format de sauvegarde et le parsing AcoustID.
- Ajout du compte KINTANA facultatif (Firebase Authentication) séparé du profil local et de Drive.
- Retrait de la variante diagnostique et de ses journaux (`PlaybackDiagnosticLog`, `ShuffleDiagnosticLogger`) après la campagne de diagnostic.
- Correction du démarrage de la release minifiée : conservation du paquet `kotlin.text` (`app/src/release/keepRules/kotlin-text-package.keep`).
- Conservation du drawable de secours de la notification dans l’APK minifié (`tools:keep` sur `ic_notification_default_disc`), contrôlée par `scripts/verify_release_notification_fallback.py`.
- Signature de release lue uniquement depuis l’environnement, sans matériel de signature dans Git.

La version déclarée dans Gradle est `1.4.17` (code `10417`), publiée sous le tag `v1.4.17`. Cette valeur et le présent bilan ne signifient pas qu’un paquet a été publié sur un magasin d’applications.

## Vérifications et limites

Sur la copie de travail locale (Windows, JDK 25, SDK 37, NDK `27.2.12479018`), `:app:testDebugUnitTest` passe (35 suites, 149 tests, 0 échec). La release publiée `1.4.17`/`10417` est un APK minifié R8 contenant `drawable/ic_notification_default_disc` et conservant `kotlin.text.StringsKt__IndentKt` dans le paquet `kotlin.text`. Ces tests ne remplacent pas les essais sur téléphone de la migration de base de données, de l’indexation MediaStore, des contrôles de l’égaliseur, du minuteur, de l’affichage réel de la notification, de l’accueil localisé et du parcours d’examen des 0,5★ (suppression confirmée par Android). Le parcours Groq via proxy et le parcours Gemini doivent encore être vérifiés avec de vrais comptes et une connexion réelle.

Les fonctions qui dépendent d’un décodeur Android, d’une configuration Google ou d’un service en ligne doivent encore être validées sur des appareils et comptes de test. Les résultats AcoustID et Gemini restent des suggestions dépendant des métadonnées et de la disponibilité des services.
