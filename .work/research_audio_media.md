# Notes techniques — writeback audio et crossfade KINTANA

Date : 2026-11-04. Notes de travail pour les corrections issues du test fonctionnel fourni.

## Écriture de métadonnées et de pochettes

- Android peut restreindre l’écriture de médias partagés qui n’ont pas été créés par l’application. Les options Android documentées incluent une demande explicite de consentement via MediaStore pour les médias existants : https://developer.android.com/training/data-storage/shared/media
- L’implémentation KINTANA ne contourne pas cette protection et ne remplace jamais un original après échec : copie temporaire dans le même dossier, édition, relecture de validation, puis `ATOMIC_MOVE` avec `REPLACE_EXISTING`; aucun remplacement non atomique de repli. Si l’accès est refusé, les surcharges demeurent stockées dans la base KINTANA et le message UI explique le repli local.
- Sélection de pochette par le Photo Picker et copie vers le stockage privé de KINTANA : https://developer.android.com/training/data-storage/shared/photopicker
- Bibliothèque d’écriture des tags du projet : https://github.com/AdrienPoupa/jaudiotagger. La liste d’extensions reste volontairement explicite dans `AudioTagWriter`; la validation réelle d’un format dépend du parseur, du contenu et des droits Android, avec repli sûr si l’écriture échoue.

## Crossfade

- Le fondu a été remplacé par deux lecteurs ExoPlayer simultanés : le lecteur du service reste la piste sortante; un lecteur secondaire précharge le titre suivant, sans demander une seconde gestion du focus audio. Les volumes évoluent en sens inverse.
- Le fondu est sauté avec un motif UI lorsqu’il n’y a pas de suivant distinct, si « Répéter le morceau » est activé, si l’URI est absente, si le préchargement dépasse 8 s, si le décodage échoue, ou s’il ne reste pas assez de temps. Le statut de lecture en arrière-plan dépend de la survie du processus Android; un appareil réel reste nécessaire pour vérifier les codecs, l’accès aux fichiers et le comportement OEM.
