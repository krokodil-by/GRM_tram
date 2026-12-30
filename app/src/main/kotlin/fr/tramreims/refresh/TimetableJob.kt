package fr.tramreims.refresh

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import fr.tramreims.tramApp
import java.time.Duration
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Vérifie régulièrement si de nouveaux horaires théoriques ont été publiés. */
class TimetableJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = tramApp.scope.launch {
            val done = tramApp.repository.updateTimetable()
            jobFinished(params, !done)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        private const val ID = 1
        private val PERIOD: Duration = Duration.ofHours(24)

        /** Sans effet si la vérification est déjà programmée ; elle survit aux redémarrages. */
        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.getPendingJob(ID) != null) return
            scheduler.schedule(
                JobInfo.Builder(ID, ComponentName(context, TimetableJob::class.java))
                    .setPeriodic(PERIOD.toMillis())
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                    .setRequiresBatteryNotLow(true)
                    .setPersisted(true)
                    .build(),
            )
        }
    }
}
