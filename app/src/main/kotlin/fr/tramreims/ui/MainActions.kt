package fr.tramreims.ui

import fr.tramreims.model.Display
import fr.tramreims.model.Favorite

/** Gestes de l'utilisateur, mis en œuvre par [MainActivity]. */
interface MainActions {
    fun refresh()

    /** Null : favori le plus proche, choisi automatiquement. */
    fun choose(favorite: Favorite?)

    /** Ajoute un favori ou enregistre ses modifications. */
    fun save(favorite: Favorite)
    fun delete(favorite: Favorite)
    fun setDisplay(display: Display)
    fun updateTimetable()
    fun setLive(enabled: Boolean)

    /** Renvoie faux si le lanceur ne sait pas ajouter un widget à la demande. */
    fun addWidget(): Boolean
    fun allowLocation()
    fun allowPreciseLocation()
    fun allowBackgroundLocation()
    fun allowNotifications()
    fun openLocationSettings()
    fun openLockScreenSettings()
}
