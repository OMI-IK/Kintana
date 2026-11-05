# Recherche de faisabilité — playlists automatiques par IA

Date de vérification : 2026-11-04. Notes de travail internes, basées sur les pages officielles consultées.

## Constats utiles

- Le tarif Google Gemini Developer API présente un niveau gratuit pour certains modèles et indique que les modèles/limites changent. Il affiche actuellement Gemini 3.8 Flash et Gemini 2.5 Flash comme accessibles gratuitement; le niveau gratuit est explicitement soumis à des limites. Source : https://ai.google.dev/gemini-api/docs/pricing
- Les limites Gemini sont appliquées par projet, varient selon le modèle et le palier, s’expriment notamment en requêtes/minute, jetons/minute et requêtes/jour, et ne sont pas garanties. Source : https://ai.google.dev/gemini-api/docs/rate-limits
- Plusieurs modèles Gemini disposent d’un contexte d’un million de jetons ou plus. Cela rend l’envoi d’un inventaire court de 1 000 chansons techniquement faisable en capacité, mais ne justifie pas l’envoi de la bibliothèque complète et ne garantit ni qualité de classement ni quotas de production. Source : https://ai.google.dev/gemini-api/docs/long-context
- Les conditions officielles indiquent que le contenu transmis au quota gratuit peut servir à fournir, améliorer et développer les produits Google; des évaluateurs humains peuvent le lire/annoter. Elles disent de ne pas y transmettre d’informations sensibles, confidentielles ou personnelles. Ces conditions indiquent également que les services sont destinés aux développeurs pour des usages professionnels/commerciaux et non à un usage consommateur. Source : https://ai.google.dev/gemini-api/terms
- La documentation sur les clés API dit de ne jamais exposer une clé dans une application web ou mobile distribuée; un backend proxy est recommandé. Source : https://ai.google.dev/gemini-api/docs/api-key
- ML Kit GenAI/Gemini Nano traite localement les données, sans coût par appel et hors ligne, mais les API de génération personnalisée sont limitées à une liste précise de modèles de téléphones Android; la génération doit être en premier plan et AICore impose des quotas par app. Source : https://developers.google.com/ml-kit/genai
- Le sélecteur photo Android peut remettre une URI vers l’image choisie sans autoriser l’accès global à toute la médiathèque; un accès URI persistant est possible si le cas d’usage l’exige. Source : https://developer.android.com/training/data-storage/shared/photopicker
- Android documente la mise à jour des médias via MediaStore et la possibilité de demander le consentement utilisateur pour modifier les médias d’une autre app. Source : https://developer.android.com/training/data-storage/shared/media

## Recommandation à présenter

Commencer par un moteur local déterministe : présélection et classement O(N) à partir des notes, genres, playCount/lastPlayed et, si réellement disponibles, tempo/énergie; filtrer par créneau horaire selon des préférences simples; limiter les artistes consécutifs; puis sauvegarder le résultat comme playlist normale. À 1 000 titres, ce volume est trivial pour un téléphone et évite cloud, frais, réseau, clé API, dépendance aux quotas et transfert d’un profil d’écoute.

L’IA n’est pas nécessaire pour classer ces données structurées. En option future, un modèle pourrait traduire une demande libre en critères structurés; garder toute la bibliothèque locale et transmettre le minimum possible. Le quota gratuit cloud est inadapté au produit grand public tel que décrit sans vérifier les conditions d’usage et sans consentement de confidentialité explicite. Gemini Nano local peut être exploré seulement sur les appareils compatibles.
