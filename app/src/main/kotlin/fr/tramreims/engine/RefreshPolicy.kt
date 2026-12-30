package fr.tramreims.engine

import java.time.Duration
import java.time.Instant

/**
 * Âge au-delà duquel le temps réel est redemandé.
 *
 * Rapide lorsque l'écran de verrouillage est sous les yeux, plus lent une fois le téléphone
 * déverrouillé (le widget est alors rarement visible), et presque nul en dehors du service.
 */
object RefreshPolicy {
    fun maxAge(locked: Boolean, live: Boolean, nextPassage: Instant?, now: Instant): Duration = when {
        nextPassage != null && nextPassage > now + QUIET_HORIZON -> QUIET
        live -> if (locked) LIVE_LOCKED else LIVE_UNLOCKED
        else -> if (locked) WIDGET_LOCKED else WIDGET_UNLOCKED
    }

    /** Service interrompu (nuit) : inutile d'interroger le réseau à chaque minute. */
    private val QUIET_HORIZON: Duration = Duration.ofMinutes(45)
    private val QUIET: Duration = Duration.ofMinutes(10)

    private val LIVE_LOCKED: Duration = Duration.ofSeconds(30)
    private val LIVE_UNLOCKED: Duration = Duration.ofSeconds(60)

    /** Légèrement sous la minute : l'alarme du widget est remise à chaque minute, à peu près. */
    private val WIDGET_LOCKED: Duration = Duration.ofSeconds(50)
    private val WIDGET_UNLOCKED: Duration = Duration.ofSeconds(110)
}
