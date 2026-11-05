package com.omik.myapplication.engine

import com.omik.myapplication.data.db.KintanaDb

/**
 * Gère l'insistance des morceaux non notés.
 *
 * L'insistance n'impose plus un cycle mécanique A -> B -> C -> A. Un morceau
 * non noté déjà entendu sans recevoir de note gagne simplement un léger bonus
 * de poids au prochain tirage « Selon mes notes ». Il reste soumis à la même
 * fenêtre anti-répétition que les autres titres.
 */
class GestionnaireInsistance(private val db: KintanaDb) {

    suspend fun obtenirIdsInsistants(): Set<Long> = db.getToutesInsistances().toSet()

    /** Après écoute : un morceau toujours non noté entre dans la réserve d'insistance. */
    suspend fun evaluerFinEcoute(songId: Long) {
        val rating = db.getRating(songId)
        if (rating <= 0.0f) {
            db.ajouterInsistance(songId)
        } else {
            db.retirerInsistance(songId)
        }
    }

    suspend fun retirer(songId: Long) {
        db.retirerInsistance(songId)
    }
}
