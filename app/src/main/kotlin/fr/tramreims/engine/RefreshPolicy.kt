package fr.tramreims.engine

import java.time.Duration
import java.time.Instant

/**
 * Âge au-delà duquel le temps réel est redemandé.
 *
 * Rapide sur l'écran de verrouillage, plus économe une fois le téléphone déverrouillé sur le réseau
 * mobile, et presque nul en dehors du service. Chaque version du flux pèse environ 170 Ko.
 */
object RefreshPolicy {
    /**
     * @param live vrai pour le suivi en direct, faux pour l'alarme ordinaire du widget.
     * @param metered vrai si la connexion est facturée au volume (réseau mobile).
     */
    fun maxAge(locked: Boolean, live: Boolean, metered: Boolean, nextPassage: Instant?, now: Instant): Duration = when {
        nextPassage != null && nextPassage > now + QUIET_HORIZON -> QUIET
        locked && live -> LIVE
        !locked && metered -> SPARING
        else -> ROUTINE
    }

    /** Service interrompu (nuit) : inutile d'interroger le réseau à chaque minute. */
    private val QUIET_HORIZON: Duration = Duration.ofMinutes(45)
    private val QUIET: Duration = Duration.ofMinutes(10)

    /** Juste assez court pour que le temps réel ne se périme pas entre deux demandes. */
    private val SPARING: Duration = Duration.ofMinutes(4)

    private val LIVE: Duration = Duration.ofSeconds(30)

    /** Légèrement sous la minute : l'alarme du widget est remise à chaque minute, à peu près. */
    private val ROUTINE: Duration = Duration.ofSeconds(50)
}
