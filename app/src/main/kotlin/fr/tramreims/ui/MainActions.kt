package fr.tramreims.ui

import fr.tramreims.model.Display
import fr.tramreims.model.Favorite
import kotlinx.coroutines.Job

/** Gestes de l'utilisateur, mis en œuvre par [MainActivity]. */
interface MainActions {
    /** La tâche renvoyée se termine avec l'actualisation. */
    fun refresh(): Job

    /** Arrêt consulté, ou null quand on le quitte. */
    fun visit(stationId: String?)

    /** Null : favori le plus proche, choisi automatiquement. */
    fun choose(favorite: Favorite?)

    /** Ajoute un favori, à la place [index] s'il faut l'y remettre, ou enregistre ses modifications. */
    fun save(favorite: Favorite, index: Int? = null)
    fun delete(favorite: Favorite)
    fun setDisplay(display: Display)
    fun updateTimetable()
    fun setLive(enabled: Boolean)

    /** Renvoie faux si le lanceur ne sait pas ajouter un widget à la demande. */
    fun addWidget(): Boolean
    fun declineWidget()

    /** Cherche les arrêts alentour, après avoir demandé l'autorisation s'il le faut. */
    fun lookAround()
    fun allowLocation()
    fun allowPreciseLocation()
    fun allowBackgroundLocation()
    fun allowNotifications()
    fun openLocationSettings()
    fun openLockScreenSettings()
    fun openWeb(address: String)
}
