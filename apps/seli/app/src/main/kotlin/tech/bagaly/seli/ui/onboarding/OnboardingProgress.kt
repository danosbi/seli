package tech.bagaly.seli.ui.onboarding

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import tech.bagaly.seli.core.settings.SeliSettings

/** Étapes de l'accueil où l'on peut reprendre. Les noms sont enregistrés : ne pas les changer. */
enum class OnboardingStep { WELCOME, LOCATING, LOCATED, CITY, PHONE, METHOD, ASR, REMINDERS, EXACT }

/**
 * Où en est l'accueil (demande du 16/12) : après une mise en veille, un retour au cadran ou un arrêt de l'appli, il
 * reprend à la même étape. Les choix eux-mêmes (ville, méthode, Asr, rappels) sont déjà enregistrés au fil des écrans.
 * Réglage local de la montre, jamais envoyé au téléphone.
 */
object OnboardingProgress {
    private const val PREFS = "onboarding"
    private const val STEP = "step"
    private const val PHONE_DONE = "phone_done"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun step(context: Context): OnboardingStep? =
        prefs(context).getString(STEP, null)?.let { name -> OnboardingStep.entries.firstOrNull { it.name == name } }

    fun save(context: Context, step: OnboardingStep) = prefs(context).edit { putString(STEP, step.name) }

    private val done = MutableStateFlow(false)

    /** Le téléphone a terminé « Configurer Seli pour votre montre » : l'accueil passe à la suite. */
    fun phoneDone(context: Context): StateFlow<Boolean> {
        // Message reçu pendant que l'appli était fermée : retrouvé à l'ouverture.
        if (prefs(context).getBoolean(PHONE_DONE, false)) done.value = true
        return done
    }

    fun setPhoneDone(context: Context, value: Boolean) {
        prefs(context).edit { putBoolean(PHONE_DONE, value) }
        done.value = value
    }

    /** Accueil terminé : plus rien à reprendre. */
    fun clear(context: Context) {
        prefs(context).edit { clear() }
        done.value = false
    }

    /**
     * Écrans à rouvrir par-dessus « Bienvenue » pour reprendre à [saved], dans l'ordre (le balayage retour marche comme si
     * l'on n'était pas parti). Une étape qui demande un lieu n'est pas reprise sans lieu.
     */
    fun resume(saved: OnboardingStep?, settings: SeliSettings): List<OnboardingStep> {
        if (saved == null) return emptyList()
        val calc = listOf(OnboardingStep.METHOD, OnboardingStep.ASR, OnboardingStep.REMINDERS, OnboardingStep.EXACT)
        return when (saved) {
            OnboardingStep.WELCOME -> emptyList()
            OnboardingStep.LOCATING, OnboardingStep.CITY, OnboardingStep.PHONE -> listOf(saved)
            OnboardingStep.LOCATED -> if (settings.place != null) listOf(saved) else emptyList()
            else -> if (settings.place != null) calc.take(calc.indexOf(saved) + 1) else emptyList()
        }
    }

    /** « Configurer sur la montre » depuis l'attente du téléphone : la première étape que le téléphone n'a pas remplie. */
    fun nextOnWatch(settings: SeliSettings): OnboardingStep = when {
        settings.place == null -> OnboardingStep.WELCOME
        !settings.methodConfirmed -> OnboardingStep.METHOD
        else -> OnboardingStep.ASR
    }
}
