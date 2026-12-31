package fr.tramreims

import fr.tramreims.data.Issue
import fr.tramreims.data.TramState
import fr.tramreims.gtfs.LineColors
import fr.tramreims.gtfs.Names
import fr.tramreims.model.DepartureBoard
import fr.tramreims.model.Direction
import fr.tramreims.model.DirectionPassages
import fr.tramreims.model.Favorite
import fr.tramreims.model.Line
import fr.tramreims.model.Mode
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus
import fr.tramreims.model.PassageStatus.REALTIME
import fr.tramreims.model.PassageStatus.SCHEDULED
import java.time.Instant

/** États d'affichage types, communs aux tests du widget, de la notification et des écrans. */
object Samples {
    val now: Instant = at(TUESDAY, "14:32:10")

    val dantonFavorite = Favorite("208401", "Danton-Rauseo", 49.2709263, 4.0214951, lineIds = setOf("TRAM"))
    val gareFavorite = Favorite(
        "151784", "Gare de Champagne-Ardenne TGV", 49.2163152, 3.9963321,
        customName = "Gare Champagne TGV", lineIds = setOf("TRAM"),
    )
    val favorites = listOf(dantonFavorite, gareFavorite)

    /** Lignes réelles, avec leurs couleurs officielles. */
    val tram = line("TRAM", Mode.TRAM, "E0001B")
    val busC = line("C", Mode.BUS, "004077")
    val busE2 = line("E2", Mode.BUS, "FFDD00")
    val busU5 = line("U5", Mode.BUS, "8F4895")
    val bus25 = line("25", Mode.BUS, "F9EC92")

    private fun line(name: String, mode: Mode, hex: String): Line {
        val color = LineColors.parse(hex)!!
        return Line(name, name, mode, color, LineColors.readable(LineColors.parse("FFFFFF"), color))
    }

    val neufchatel = Direction(tram, "Neufchâtel")
    val gareTgvDirection = Direction(tram, "Gare Champagne TGV")
    val debre = Direction(tram, "Hôpital Debré")
    val blum = Direction(tram, "Léon Blum")

    fun passage(
        direction: Direction,
        minutes: Int,
        status: PassageStatus = REALTIME,
        delay: Int = 0,
    ): Passage {
        val expected = now.plusSeconds(minutes * 60L + 20)
        return Passage(
            "${direction.line.id}-${direction.destination}-$minutes",
            direction,
            expected.minusSeconds(delay * 60L),
            expected,
            status,
        )
    }

    fun passages(direction: Direction, vararg minutes: Int, status: PassageStatus = REALTIME) =
        DirectionPassages(direction, minutes.map { passage(direction, it, status) })

    private fun state(
        favorite: Favorite,
        vararg directions: DirectionPassages,
        realtime: Boolean = true,
        refreshing: Boolean = false,
        issue: Issue? = null,
    ) = TramState(
        favorites = favorites,
        favorite = favorite,
        board = DepartureBoard(now, directions.toList(), realtime),
        refreshedAt = now.minusSeconds(12),
        refreshing = refreshing,
        issue = issue,
    )

    /** Danton-Rauseo en pleine journée, deux destinations suivies en temps réel. */
    val danton = state(
        dantonFavorite,
        passages(neufchatel, 4, 11),
        DirectionPassages(
            gareTgvDirection,
            listOf(passage(gareTgvDirection, 7, delay = 2), passage(gareTgvDirection, 19, SCHEDULED)),
        ),
    )

    /** Services partiels : quatre destinations, dont une théorique et une imminente. */
    val dantonPartialServices = state(
        dantonFavorite,
        passages(neufchatel, 0, 9),
        DirectionPassages(debre, listOf(passage(debre, 5, SCHEDULED), passage(debre, 20))),
        passages(gareTgvDirection, 12, 27),
        passages(blum, 41, status = SCHEDULED),
        refreshing = true,
    )

    /** Premier passage non suivi alors que le temps réel fonctionne. */
    val dantonTheoreticalFirst = state(
        dantonFavorite,
        DirectionPassages(neufchatel, listOf(passage(neufchatel, 4, SCHEDULED), passage(neufchatel, 11))),
        passages(gareTgvDirection, 7, 19),
    )

    val gareTgv = state(gareFavorite, passages(neufchatel, 3, 11, 19)).copy(automatic = false)

    /** Temps réel interrompu : tout est théorique. */
    val theoretical = state(
        dantonFavorite,
        passages(neufchatel, 4, 11, status = SCHEDULED),
        passages(gareTgvDirection, 7, 19, status = SCHEDULED),
        realtime = false,
        issue = Issue.REALTIME_UNAVAILABLE,
    )

    /** Fin de service : prochains départs le lendemain matin. */
    val night = state(
        dantonFavorite,
        passages(neufchatel, 880, 895, status = SCHEDULED),
        passages(gareTgvDirection, 884, status = SCHEDULED),
        realtime = false,
    )

    /** Fin de service : le flux temps réel est là, mais les prochains passages sont ceux du lendemain. */
    val nightWithRealtime = night.copy(board = night.board!!.copy(realtimeAvailable = true))

    /** Pôle d'échanges : tram et bus, avec des couleurs claires et foncées. */
    val hub = state(
        Favorite("1", "Opéra-Cathédrale", 49.2538, 4.0317, customName = "Opéra"),
        passages(neufchatel, 2, 8),
        passages(gareTgvDirection, 6, 21),
        passages(Direction(busC, "Saint-Remi"), 1, 13),
        passages(Direction(busE2, "Val de Murigny"), 9, 24),
        DirectionPassages(
            Direction(busU5, "Hôpital Robert Debré"),
            listOf(passage(Direction(busU5, "Hôpital Robert Debré"), 15, SCHEDULED)),
        ),
        passages(Direction(bus25, "Z.I. Pompelle"), 28, 58, status = SCHEDULED),
    )

    /** Les plus longs noms du réseau, et les attentes les plus larges. */
    val longNames = state(
        Favorite("2", "Gare de Champagne-Ardenne TGV", 49.2147, 3.9942),
        passages(Direction(tram, Names.tidy("SAINT-SYMPHORIEN")), 0, 58),
        passages(Direction(busC, Names.tidy("C.C. CORMONTREUIL")), 48, 59),
        passages(Direction(busE2, Names.tidy("PARC EXPOSITIONS")), 38, 95, status = SCHEDULED),
        passages(Direction(bus25, Names.tidy("GARE CLAIRMARAIS")), 75, 135, status = SCHEDULED),
    )

    val noTimetable = TramState(favorites = favorites, issue = Issue.NO_TIMETABLE)
    val noFavorite = TramState(issue = Issue.NO_FAVORITE)
}
