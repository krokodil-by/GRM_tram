package fr.tramreims.engine

import android.content.res.Resources
import fr.tramreims.R
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus
import java.time.Instant
import java.time.ZoneId

/**
 * Textes communs au widget, à la notification et à l'application.
 *
 * [countdown] vaut faux quand l'affichage ne sera plus mis à jour (écran éteint) : on montre alors
 * des heures de passage, qui restent exactes, plutôt que des minutes qui deviendraient fausses.
 */
class Wording(
    private val resources: Resources,
    private val now: Instant,
    private val zone: ZoneId,
    private val countdown: Boolean = true,
) {
    fun wait(passage: Passage): WaitTime =
        if (countdown) WaitTime.until(passage.expected, now, zone) else WaitTime.atClock(passage.expected, zone)

    /**
     * Deuxième ligne d'une destination : « puis 11 min », avec les mentions nécessaires pour ne
     * jamais laisser passer un horaire théorique pour du temps réel.
     *
     * [announceTheoretical] vaut faux lorsque l'en-tête annonce déjà des horaires théoriques.
     * [short] réduit la ligne à l'essentiel : faute de place pour préciser l'origine du deuxième
     * passage, celui-ci est omis plutôt que laissé ambigu.
     */
    fun detail(row: SummaryRow, announceTheoretical: Boolean, short: Boolean = false): String = buildList {
        val firstIsLive = row.first.status == PassageStatus.REALTIME
        val announced = !firstIsLive && announceTheoretical
        val tomorrow = isTomorrow(row.first)
        if (tomorrow) add(resources.getString(R.string.tomorrow))
        if (announced && !(short && tomorrow)) add(resources.getString(R.string.theoretical))
        row.second?.let { second ->
            val secondIsLive = second.status == PassageStatus.REALTIME
            if (short && (announced || firstIsLive != secondIsLive)) return@let
            val template = when {
                firstIsLive && !secondIsLive -> R.string.then_theoretical
                !firstIsLive && secondIsLive -> R.string.then_realtime
                else -> R.string.then
            }
            add(resources.getString(template, wait(second).toString()))
        }
    }.joinToString(" · ")

    /** Phrase complète pour les lecteurs d'écran. */
    fun spoken(row: SummaryRow): String {
        val passages = listOfNotNull(row.first, row.second).joinToString(", ") { passage ->
            val source = if (passage.status == PassageStatus.REALTIME) R.string.realtime else R.string.theoretical_long
            "${wait(passage)} (${resources.getString(source)})"
        }
        return resources.getString(R.string.spoken_row, row.destination, passages)
    }

    /** Vrai pour une heure de passage du lendemain, qui serait ambiguë sans précision. */
    fun isTomorrow(passage: Passage): Boolean =
        wait(passage).unit == null &&
            passage.expected.atZone(zone).toLocalDate() > now.atZone(zone).toLocalDate()
}
