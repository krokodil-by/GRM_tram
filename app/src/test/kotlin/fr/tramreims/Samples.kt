package fr.tramreims

import fr.tramreims.data.Issue
import fr.tramreims.data.TramState
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.DestinationPassages
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus
import fr.tramreims.model.PassageStatus.REALTIME
import fr.tramreims.model.PassageStatus.SCHEDULED
import fr.tramreims.model.TramStop
import java.time.Instant

/** États d'affichage types, communs aux tests du widget, de la notification et de l'écran. */
object Samples {
    val now: Instant = at(TUESDAY, "14:32:10")

    fun passage(
        destination: String,
        minutes: Int,
        status: PassageStatus = REALTIME,
        delay: Int = 0,
    ): Passage {
        val expected = now.plusSeconds(minutes * 60L + 20)
        return Passage("$destination-$minutes", destination, expected.minusSeconds(delay * 60L), expected, status)
    }

    private fun destination(name: String, vararg passages: Passage) = DestinationPassages(name, passages.toList())

    private fun state(
        stop: TramStop,
        vararg destinations: DestinationPassages,
        realtime: Boolean = true,
        refreshing: Boolean = false,
        issue: Issue? = null,
    ) = TramState(
        stop = stop,
        automatic = true,
        board = DepartureBoard(stop, now, destinations.toList(), realtime),
        zone = PARIS,
        realtimeAt = now.minusSeconds(12),
        refreshing = refreshing,
        issue = issue,
    )

    /** Danton-Rauseo en pleine journée, deux destinations suivies en temps réel. */
    val danton = state(
        TramStop.DANTON_RAUSEO,
        destination("Neufchâtel", passage("Neufchâtel", 4), passage("Neufchâtel", 11)),
        destination(
            "Gare Champagne TGV",
            passage("Gare Champagne TGV", 7, delay = 2),
            passage("Gare Champagne TGV", 19, SCHEDULED),
        ),
    )

    /** Services partiels : quatre destinations, dont une théorique et une imminente. */
    val dantonPartialServices = state(
        TramStop.DANTON_RAUSEO,
        destination("Neufchâtel", passage("Neufchâtel", 0), passage("Neufchâtel", 9)),
        destination("Gare Champagne TGV", passage("Gare Champagne TGV", 12), passage("Gare Champagne TGV", 27)),
        destination("Hôpital Debré", passage("Hôpital Debré", 5, SCHEDULED), passage("Hôpital Debré", 20)),
        destination("Léon Blum", passage("Léon Blum", 41, SCHEDULED)),
        refreshing = true,
    )

    /** Premier passage non suivi alors que le temps réel fonctionne. */
    val dantonTheoreticalFirst = state(
        TramStop.DANTON_RAUSEO,
        destination("Neufchâtel", passage("Neufchâtel", 4, SCHEDULED), passage("Neufchâtel", 11)),
        destination("Gare Champagne TGV", passage("Gare Champagne TGV", 7), passage("Gare Champagne TGV", 19)),
    )

    val gareTgv = state(
        TramStop.GARE_CHAMPAGNE_TGV,
        destination("Neufchâtel", passage("Neufchâtel", 3), passage("Neufchâtel", 11), passage("Neufchâtel", 19)),
    )

    /** Temps réel interrompu : tout est théorique. */
    val theoretical = state(
        TramStop.DANTON_RAUSEO,
        destination("Neufchâtel", passage("Neufchâtel", 4, SCHEDULED), passage("Neufchâtel", 11, SCHEDULED)),
        destination(
            "Gare Champagne TGV",
            passage("Gare Champagne TGV", 7, SCHEDULED),
            passage("Gare Champagne TGV", 19, SCHEDULED),
        ),
        realtime = false,
        issue = Issue.REALTIME_UNAVAILABLE,
    )

    /** Fin de service : prochains trams le lendemain matin. */
    val night = state(
        TramStop.DANTON_RAUSEO,
        destination("Neufchâtel", passage("Neufchâtel", 880, SCHEDULED), passage("Neufchâtel", 895, SCHEDULED)),
        destination("Gare Champagne TGV", passage("Gare Champagne TGV", 884, SCHEDULED)),
        realtime = false,
    )

    val noTimetable = TramState(TramStop.DANTON_RAUSEO, automatic = true, zone = PARIS, issue = Issue.NO_TIMETABLE)
}
