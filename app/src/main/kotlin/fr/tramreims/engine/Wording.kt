package fr.tramreims.engine

import android.content.res.Resources
import androidx.annotation.StringRes
import fr.tramreims.R
import fr.tramreims.data.Issue
import fr.tramreims.data.TramState
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.Line
import fr.tramreims.model.Mode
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
     * Deuxième ligne d'une destination : « puis 11 min », avec la mention « théorique » dès que l'un
     * des passages l'est, pour ne jamais le laisser passer pour du temps réel.
     *
     * [announceTheoretical] vaut faux lorsque l'en-tête annonce déjà des horaires théoriques.
     * [short] réduit la ligne à l'essentiel : faute de place pour préciser l'origine ou le jour du
     * deuxième passage, celui-ci est omis plutôt que laissé ambigu. [all] énumère au contraire tous
     * les passages suivants.
     */
    fun detail(
        row: SummaryRow,
        announceTheoretical: Boolean,
        short: Boolean = false,
        all: Boolean = false,
    ): String = buildList {
        val firstIsLive = row.first.status == PassageStatus.REALTIME
        val announced = !firstIsLive && announceTheoretical
        val tomorrow = isTomorrow(row.first)
        if (tomorrow) add(resources.getString(R.string.tomorrow))
        if (announced && !(short && tomorrow)) add(resources.getString(R.string.theoretical))
        row.second?.let { second ->
            val onlySecondIsTheoretical = firstIsLive && second.status != PassageStatus.REALTIME
            if (short && (tomorrow || announced || onlySecondIsTheoretical)) return@let
            add(following(if (all) row.following else listOf(second), announceTheoretical = firstIsLive))
        }
    }.joinToString(" · ")

    /**
     * « puis 11 min, 18 min (théorique) » : la mention, si elle est utile, suit chaque passage
     * concerné. Quand elle vaut pour tous, elle n'est écrite qu'une fois, au pluriel.
     */
    fun following(passages: List<Passage>, announceTheoretical: Boolean): String {
        fun announced(passage: Passage) = announceTheoretical && passage.status != PassageStatus.REALTIME
        val together = passages.size > 1 && passages.all(::announced)
        val waits = passages.joinToString(", ") { passage ->
            if (announced(passage) && !together) {
                "${wait(passage)} (${resources.getString(R.string.theoretical)})"
            } else {
                wait(passage).toString()
            }
        }
        return resources.getString(if (together) R.string.then_theoretical else R.string.then, waits)
    }

    /** Phrase complète pour les lecteurs d'écran. */
    fun spoken(row: SummaryRow): String {
        val passages = (listOf(row.first) + row.following).joinToString(", ") { passage ->
            val source = if (passage.status == PassageStatus.REALTIME) R.string.realtime else R.string.theoretical_long
            "${wait(passage)} (${resources.getString(source)})"
        }
        return resources.getString(R.string.spoken_row, resources.spokenLine(row.direction.line), row.direction.destination, passages)
    }

    /** Vrai pour une heure de passage du lendemain, qui serait ambiguë sans précision. */
    fun isTomorrow(passage: Passage): Boolean =
        wait(passage).unit == null &&
            passage.expected.atZone(zone).toLocalDate() > now.atZone(zone).toLocalDate()
}

/** Explication à afficher lorsque [board] ne contient aucun passage à montrer ; null s'il y en a. */
@StringRes
fun TramState.emptyMessage(empty: Boolean, board: DepartureBoard? = this.board): Int? = when {
    !empty -> null
    issue == Issue.TIMETABLE_EXPIRED -> R.string.timetable_expired
    // Les passages d'un arrêt sont connus, même si le favori affiché ailleurs pose un problème.
    board != null -> if (board.restricted) R.string.no_departure_chosen else R.string.no_departure
    issue == Issue.NO_FAVORITE -> R.string.no_favorite
    issue == Issue.NO_TIMETABLE && !refreshing && !updatingTimetable -> R.string.no_timetable
    issue == Issue.STOP_REMOVED -> R.string.stop_removed
    else -> R.string.loading
}

/** « Bus U5 », ou simplement « Tram » pour la ligne qui porte ce nom. */
fun Resources.spokenLine(line: Line): String {
    val mode = getString(if (line.mode == Mode.TRAM) R.string.tram else R.string.bus)
    return if (line.name.equals(mode, ignoreCase = true)) mode else "$mode ${line.name}"
}
