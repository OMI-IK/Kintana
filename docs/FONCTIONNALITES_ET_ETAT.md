# KINTANA — fonctionnalités et état du projet

Ce document décrit le code présent dans le dépôt. « Implémenté » signifie que le parcours ou sa logique est raccordé dans l’application; cela ne remplace pas un essai sur appareil ni une validation d’un service externe.

## Fonctions présentes

### Bibliothèque et lecture locale

KINTANA indexe les morceaux et vidéos accessibles sur l’appareil, affiche les sections musique (titres, albums, artistes, genres et playlists) et fournit recherche, notes par demi-étoiles, playlists et édition locale de métadonnées. La lecture audio s’appuie sur Media3 et un service de session de lecture; les vidéos ont leur propre parcours de lecture. Les notes, réglages, playlists, métadonnées modifiées et paroles sont conservés localement.

La file permet de choisir un titre, le lire ensuite, ajouter des morceaux, les réordonner, retirer un élément avec annulation ou vider la file. Les commandes de lecture et les modes de répétition sont raccordés à l’écran de lecture en cours.

### Fondu enchaîné

Le crossfade est implémenté avec deux lecteurs, un titre entrant préchargé et une durée réglable de 2 à 12 secondes. Le code protège les transitions contre les événements périmés et les changements de file; il prévoit un retour à la lecture normale si le préchargement échoue. Le correctif est intégré. Les tests vérifient les garde-fous et scénarios de logique, mais ne remplacent pas un test audio de bout en bout sur plusieurs appareils.

### Notes et sélection intelligente

Le moteur de sélection pondère les titres selon leurs notes, garde les morceaux non notés dans le mélange, favorise éventuellement les nouveautés et réduit les répétitions rapprochées. L’écran de révision des titres notés 0,5 étoile permet de réévaluer ou d’annuler la note sans supprimer le fichier audio.

**Limite à connaître :** la bannière de révision apparaît dès qu’il existe des titres à 0,5 étoile; le déclenchement automatique tous les 30 jours décrit dans l’ancien document métier n’est pas implémenté. Les paramètres algorithmiques sont conservés dans les préférences et le format de sauvegarde, mais l’écran Réglages présente aujourd’hui la règle de sélection comme fixe et n’expose pas leur réglage.

### Paroles

L’application peut lire un fichier `.lrc` ou `.txt` voisin du morceau, afficher les paroles saisies localement et synchroniser les horodatages LRC. Une recherche LRCLIB est disponible à la demande; les paroles trouvées ne sont enregistrées localement qu’après action explicite. Un fichier de paroles voisin a priorité sur le contenu enregistré dans la base au chargement.

### Compte Google et sauvegarde Drive

La connexion Google et l’autorisation Drive sont deux étapes distinctes. La sauvegarde et la restauration sont manuelles et utilisent l’espace privé de données de l’application dans Drive; aucun synchronisme automatique n’est annoncé. Le jeton Drive est gardé en mémoire pendant son usage.

La sauvegarde contient les notes et préférences KINTANA. Elle ne contient pas les fichiers audio ou vidéo, les playlists, l’historique d’écoute, les paroles, les métadonnées modifiées, les consentements ni la clé Gemini. À la restauration, les morceaux sont rapprochés par titre, artiste, album et durée; les correspondances absentes ou ambiguës sont ignorées, et les notes locales existantes ne sont pas remplacées. Les préférences ne sont remplacées qu’après approbation explicite. Le transport limite une sauvegarde à 10 Mio. Le contenu n’est pas chiffré par KINTANA lui-même; il est placé dans l’espace Drive privé de l’application.

### Identification musicale

L’identification principale calcule une empreinte Chromaprint sur l’appareil à partir du morceau en cours lorsque des métadonnées sont incomplètes. Le décodeur traite au plus les deux premières minutes. Après consentement, AcoustID reçoit l’empreinte et la durée, jamais l’audio via ce parcours; les requêtes sont limitées à un Wi-Fi validé. Une proposition est montrée à l’utilisateur, qui choisit de compléter les champs manquants. L’application ne modifie pas le fichier audio.

### Gemini audio — facultatif et en cours de validation

Gemini est un secours optionnel, désactivé par défaut, derrière un consentement distinct. Il demande une clé personnelle conservée chiffrée sur l’appareil et exclue des sauvegardes. Contrairement à AcoustID, ce parcours peut envoyer le fichier audio au service Gemini; il exige un Wi-Fi validé et limite la taille du fichier à 12 Mio. Une proposition doit ensuite être vérifiée dans le catalogue et confirmée par l’utilisateur.

Le code du parcours est présent, mais aucune validation de bout en bout avec l’API réelle ni test d’intégration de cette chaîne n’est inclus dans la suite actuelle. Traitez donc Gemini comme expérimental/en cours de validation, et non comme une fonction garantie.

### Interface et identité visuelle

Les réglages proposent les thèmes sombre, clair et système, le crossfade, l’identification musicale, la connexion Google et la sauvegarde manuelle. L’icône adaptative et l’écran de lancement avec le slogan approuvé « L’aléatoire qui connaît tes goûts. » sont intégrés. Le manifeste affiche KINTANA comme nom de l’application; le nom du projet Gradle et une ressource inutilisée conservent encore la valeur générique `My Application`.

## Changements terminés dans le lot actuel

- Renforcement de la logique de file d’attente et des transitions de lecture.
- Correction et garde-fous du crossfade, avec tests de scénarios de file.
- Ajout des flux de connexion Google et de sauvegarde/restauration Drive manuelles.
- Ajout de l’empreinte locale Chromaprint et du parcours de recherche AcoustID sur Wi-Fi.
- Ajout du parcours Gemini audio facultatif, qui reste à valider avec le service réel.
- Ajout de l’icône adaptative, de l’écran de lancement et du slogan approuvé.
- Ajout de tests pour le crossfade, la file, la qualité de métadonnées, le format de sauvegarde et le parsing AcoustID.

La version déclarée dans Gradle est `1.3` (code `4`). Cette valeur et le présent bilan ne signifient pas qu’un paquet a été publié sur un magasin d’applications.

## Vérifications et limites

Pour ce lot, `bash ./gradlew clean testDebugUnitTest --no-daemon` a réussi : 46 tests unitaires, 0 échec et 0 erreur. Ils couvrent notamment les moteurs de file/crossfade, la sauvegarde versionnée, le parsing de réponses et les paroles. Ils ne couvrent pas une lecture audio complète sur appareil, l’autorisation ou les requêtes réseau Drive, l’API Gemini réelle ni toute la chaîne de reconnaissance native.

`bash ./gradlew assembleDebug --no-daemon` a également réussi, en compilant les bibliothèques natives pour `arm64-v8a`, `armeabi-v7a` et `x86_64`. Le code Chromaprint tiers émet un avertissement de conversion C++ non bloquant.

Les fonctions qui dépendent d’un décodeur Android, d’une configuration Google ou d’un service en ligne doivent encore être validées sur des appareils et comptes de test. Les résultats AcoustID et Gemini restent des suggestions dépendant des métadonnées et de la disponibilité des services.
