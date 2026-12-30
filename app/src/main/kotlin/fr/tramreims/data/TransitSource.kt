package fr.tramreims.data

import java.io.File
import java.io.IOException

/** Origine des données ; remplacée par une source factice dans les tests. */
interface TransitSource {
    /** Télécharge le flux temps réel, ou renvoie null s'il n'a pas changé depuis [known]. */
    @Throws(IOException::class)
    fun fetchRealtime(known: Validators?): Download?

    /** Télécharge l'archive GTFS dans [target], ou renvoie null si elle n'a pas changé. */
    @Throws(IOException::class)
    fun downloadTimetable(target: File, known: Validators?): Validators?
}

/** Données publiques de Grand Reims Mobilités (transport.data.gouv.fr). */
class OfficialTransitSource(private val http: HttpClient) : TransitSource {
    override fun fetchRealtime(known: Validators?): Download? = http.fetch(REALTIME_URL, known, MAX_REALTIME_BYTES)

    override fun downloadTimetable(target: File, known: Validators?): Validators? =
        http.download(TIMETABLE_URL, target, known, MAX_TIMETABLE_BYTES)

    private companion object {
        const val REALTIME_URL = "https://proxy.transport.data.gouv.fr/resource/fluo-citura-reims-gtfs-rt"
        const val TIMETABLE_URL = "https://api.grandest2.cityway.fr/exs/GTFS?Key=OPENDATA&OperatorCode=REI"
        const val MAX_REALTIME_BYTES = 8 shl 20
        const val MAX_TIMETABLE_BYTES = 200L shl 20
    }
}
