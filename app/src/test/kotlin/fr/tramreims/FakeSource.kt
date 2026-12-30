package fr.tramreims

import fr.tramreims.data.Download
import fr.tramreims.data.TransitSource
import fr.tramreims.data.Validators
import fr.tramreims.model.Favorite
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.concurrent.atomic.AtomicInteger

/** Source de données simulée : on peut la couper, la vider et compter les accès. */
class FakeSource(@Volatile var archive: File?) : TransitSource {
    @Volatile var online = true
    @Volatile var realtime: () -> ByteArray = { throw IOException("temps réel coupé") }
    private val timetableCount = AtomicInteger()
    private val realtimeCount = AtomicInteger()
    val timetableDownloads get() = timetableCount.get()
    val realtimeRequests get() = realtimeCount.get()

    /** Demandes faites au serveur du temps réel, y compris lorsqu'il répond que rien n'a changé. */
    override fun fetchRealtime(known: Validators?): Download? {
        if (!online) throw IOException("hors connexion")
        realtimeCount.incrementAndGet()
        val bytes = realtime()
        val validators = Validators("\"${bytes.contentHashCode()}\"", null)
        return if (validators == known) null else Download(bytes, validators)
    }

    override fun downloadTimetable(target: File, known: Validators?): Validators? {
        if (!online) throw IOException("hors connexion")
        timetableCount.incrementAndGet()
        if (known != null) return null
        (archive ?: throw IOException("Réponse HTTP 500")).copyTo(target, overwrite = true)
        return Validators("v1", null)
    }

    companion object {
        /** Trams circulant en ce moment même, pour les tests qui utilisent l'horloge du système. */
        fun runningNow(): FakeSource {
            val start = Instant.now().truncatedTo(ChronoUnit.MINUTES)
            // Peu après minuit, ces trams sont partis la veille : ils appartiennent à sa journée de service.
            val service = start.atZone(PARIS).minusHours(1).toLocalDate()
            val north = FakeGtfs.north("N1", departure(start, service, minutesFromNow = 6))
            val south = FakeGtfs.south("S1", departure(start, service, minutesFromNow = 9))
            fun day(offset: Long) = service.plusDays(offset).format(DateTimeFormatter.BASIC_ISO_DATE)
            val calendar = "service_id,monday,tuesday,wednesday,thursday,friday,saturday,sunday,start_date,end_date\n" +
                "WEEK,1,1,1,1,1,1,1,${day(-2)},${day(30)}\n"
            val source = FakeSource(
                FakeGtfs.archive(
                    north, south,
                    overrides = mapOf("calendar.txt" to calendar, "calendar_dates.txt" to "service_id,date,exception_type\n"),
                ),
            )
            source.realtime = {
                FakeFeed.bytes(
                    Instant.now(),
                    FakeFeed.trip("N1", FakeFeed.stop(sequence = 3, departure = start + Duration.ofMinutes(7)), date = service),
                )
            }
            return source
        }

        /** Heure de départ du terminus pour un passage à Danton-Rauseo dans [minutesFromNow] minutes. */
        private fun departure(now: Instant, service: LocalDate, minutesFromNow: Long): String {
            // Les heures GTFS se comptent depuis midi moins douze heures, même les jours de changement d'heure.
            val origin = service.atTime(12, 0).atZone(PARIS).toInstant() - Duration.ofHours(12)
            val atStop = Duration.between(origin, now).toMinutes() + minutesFromNow
            // Danton est le deuxième arrêt vers le sud (dix minutes) et le troisième vers le nord (vingt).
            val start = atStop - if (minutesFromNow == 6L) 20 else 10
            return "%02d:%02d".format(start / 60, start % 60)
        }
    }
}

/** L'application réelle, alimentée par des données simulées et déjà réglée sur deux favoris. */
open class TestTramApp : TramApp() {
    public override val source: FakeSource by lazy { FakeSource.runningNow() }
    protected open val favorites = Samples.favorites

    override fun onCreate() {
        super.onCreate()
        settings.favorites = favorites
    }
}

/** La même, à sa première ouverture. */
class NewTramApp : TestTramApp() {
    override val favorites = emptyList<Favorite>()
}
