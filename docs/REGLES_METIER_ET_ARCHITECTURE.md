# KINTANA — Spécifications Métier et Architecture de Lecture

Ce document formalise les règles métier définies par Odilon (règles 0bis) et détaille les solutions algorithmiques et techniques retenues pour leur implémentation dans le lecteur **KINTANA**.

---

## 1. Modèle de Notation

- **Échelle** : de 0,5 à 5,0 étoiles, par paliers de 0,5 (soit 10 niveaux discrets : 0.5, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5, 4.0, 4.5, 5.0).
- **Représentation interne** : entiers de 0 à 10 demi-étoiles ($n = \text{note} \times 2$) :
  - $n = 0$ : État initial **« non noté »**.
  - $n \in [1..10]$ : État **« noté »** ($n=1 \to 0,5\star$, ..., $n=10 \to 5,0\star$).

---

## 2. Lecture « Selon mes notes »

Le mode « Selon mes notes » effectue un **tirage pondéré par morceau**, et non plus par catégorie de note. Chaque titre éligible possède ainsi sa propre probabilité, ce qui évite qu'une catégorie peu représentée (par exemple une seule chanson 5★) revienne artificiellement en boucle.

### Moteur A — Poids individuel d'un morceau

Pour un morceau noté de niveau $n$ demi-étoiles ($n \in [1..10]$) :

$$w_{\text{base}}(n) = 1 + (n - 1) \times k$$

avec $k$ réglable dans les paramètres ($k = 1{,}0$ par défaut). On obtient donc :

| Note | Poids de base |
|---|---|
| 0,5★ | 1 |
| 1★ | 2 |
| … | … |
| 4,5★ | 9 |
| 5★ | 10 |

Les **morceaux non notés participent aussi** au tirage, avec un poids de base de $1$. Ils ne sont donc jamais exclus de la récurrence.

Des bonus facultatifs s'ajoutent au poids de base :

- **Nouveauté** : $+1$ pour un morceau jamais écouté et non noté (réglage « Favoriser les nouveautés ») ;
- **Insistance** : $+1{,}5$ pour un morceau non noté déjà entendu sans avoir reçu de note. L'insistance n'impose plus un cycle mécanique : elle augmente simplement la probabilité de réapparition, dans le respect de l'anti-répétition.

La probabilité d'un morceau est :

$$P(s) = \frac{w(s)}{\sum_{c \in \text{pool}} w(c)}$$

### Moteur B — Anti-répétition

1. **Fenêtre de morceaux** : un titre déjà entendu récemment est écarté pendant
   $H = \min(60,\ \lfloor\text{tailleBibliothèque}/3\rfloor)$ tirages.
2. **Fenêtre d'artistes** : on évite de réentendre le même artiste sur les 5 derniers tirages.
3. **Morceau en cours** : il est toujours exclu du tirage s'il existe au moins un autre candidat.
4. **Relâchement** : si l'anti-répétition vide entièrement le pool, on réintègre progressivement les morceaux récents plutôt que de renvoyer `null`. Un morceau seul dans toute la bibliothèque est donc toujours retourné.
5. **Répétition d'un seul morceau** : le mode « Répéter le morceau » est géré par le lecteur (`gererFinDeMorceau`) et non par le moteur : il rejoue la piste courante sans repasser par le tirage.

Le moteur ne rejoue donc **jamais immédiatement** le même titre lorsque d'autres morceaux sont éligibles, sauf si l'utilisateur a explicitement activé « Répéter le morceau ».

### Moteur C — Découverte

- Une nouveauté est un morceau dont `playCount == 0` et qui n'a pas encore de note.
- Elle reçoit un léger bonus de poids, sans garantie de passage forcé : la découverte reste équilibrée avec les titres notés.
- Dès qu'elle atteint 50 % d'écoute, son `playCount` passe à 1 et elle quitte le pool des nouveautés.

---

## 3. Révision des morceaux notés 0,5 étoile

- **Cible** : les chansons ayant la note minimale $0,5\star$ ($n = 1$).
- **Comportement actuellement implémenté** : l'écran de révision apparaît lorsque de tels morceaux existent; il n'attend pas une échéance de 30 jours.
- **Actions** :
  1. **Réévaluer** : changer la note; le morceau réintègre alors le mélange correspondant à sa nouvelle note.
  2. **Retirer de la liste** : remettre la note à 0 (non noté). Cette action ne supprime pas le fichier audio.
- **À terminer si la règle mensuelle est retenue** : mémoriser la date de la dernière révision et n'afficher le rappel qu'après 30 jours calendaires. Cette périodicité n'est pas encore appliquée par le code actuel.

---

## 4. Architecture Technique du Lecteur (KINTANA)

- **UI** : Jetpack Compose, Material 3. Thème sombre historique (noir `#000000` et or `#E2B34C`) ou thème clair, sélectionnable dans les réglages.
- **Audio & Lecture** : Jetpack Media3 (ExoPlayer + `MediaSessionService` en avant-plan pour la persistance de lecture écran éteint).
- **Base de données** : SQLite locale (`KintanaDb`, version 3) pour les notes, statistiques d'écoute (`playCount`, `lastPlayed`), historique anti-répétition, playlists, métadonnées modifiées et paroles manuelles.
- **Tirage & Algorithme** :
  - `MoteurTirageDeuxTemps` : poids individuel par morceau, prise en compte des non notés, fenêtres anti-répétition morceau/artiste et relâchement progressif.
  - `GestionnaireInsistance` : bonus de poids pour les morceaux non notés déjà entendus.
  - `OrchestrateurLecture` : choix de la piste suivante, enregistrement des écoutes à 50 % et alimentation de l'historique.

### Fonctionnalités de l'interface

- **Bibliothèque Musique** : onglets Titres, Albums, Artistes, Genres et Playlists ; chaque section affiche les informations et permet d'ouvrir le détail ou de lancer la lecture.
- **Menu ⋮ des morceaux** : lire ensuite, ajouter à la file, ajouter à une playlist, modifier les métadonnées (titre, artiste, album, genre), consulter/modifier les paroles, voir l'album ou l'artiste, retirer d'une playlist.
- **Métadonnées** : les modifications sont stockées dans `metadata_overrides` et appliquées au prochain scan, sans modifier les fichiers audio d'origine.
- **Lecture en cours** : notes par demi-étoiles dessinées au Canvas, progression, modes de lecture, répétition à trois états (désactivée / morceau / file), accès à la file d'attente et onglet Paroles.
- **Paroles** : fichier `.lrc` ou `.txt` placé à côté du morceau, saisie manuelle ou recherche LRCLIB à la demande. Le format LRC `[mm:ss.xx]` est synchronisé avec la lecture; les paroles trouvées en ligne ne sont enregistrées localement qu'après action explicite.
- **File d'attente** : feuille dédiée listant la file, permettant de sélectionner un titre, de réordonner les morceaux, d'en retirer un par balayage à gauche ou à droite avec annulation, ou de vider la file.
- **Vidéos** : lecture réelle via un `ExoPlayer` et un `PlayerView` séparés, mode plein écran, navigation précédent/suivant et message explicite en cas de format ou de fichier non pris en charge.
- **Réglages persistants** : préférences stockées localement pour le thème, le fondu enchaîné, l'identification et les paramètres du moteur de sélection. L'écran Réglages expose notamment le thème et le fondu; les paramètres de pondération, d'anti-répétition et de nouveauté ne sont pas actuellement réglables par l'utilisateur et sont présentés comme une règle fixe. Les statistiques affichées sont calculées à partir de la bibliothèque.

