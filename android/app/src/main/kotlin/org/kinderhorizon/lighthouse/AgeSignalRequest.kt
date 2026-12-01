package org.kinderhorizon.lighthouse

import android.app.Activity
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.android.play.agesignals.AgeSignalsAccessRequest
import com.google.android.play.agesignals.AgeSignalsException
import com.google.android.play.agesignals.AgeSignalsManager
import com.google.android.play.agesignals.AgeSignalsManagerFactory
import com.google.android.play.agesignals.AgeSignalsRequest
import com.google.android.play.agesignals.ApplicableAgeFeaturesRequest
import com.google.android.play.agesignals.model.AgeSignalsStatus
import com.google.android.play.agesignals.model.ApplicableAgeFeature
import java.lang.ref.WeakReference
import java.util.concurrent.Executor

/**
 * Asks Google Play for the user's age range once per fresh launch, where a law
 * requires the store to share it, and throws the answer away (ADR 0024).
 *
 * Laws such as California's Digital Age Assurance Act (AB 1043) ask every app
 * to request an age signal from the store when it is launched. Lighthouse works
 * the same for every age, so the request is the whole point: nothing reads the
 * answer.
 *
 * 1. [getApplicableAgeFeatures][AgeSignalsManager.getApplicableAgeFeatures]
 *    for everyone. Play returns MANDATORY_SHARING only where a law makes the
 *    store share the age; everyone else gets an empty set, and nothing more
 *    happens for them.
 * 2. Only with MANDATORY_SHARING,
 *    [requestAgeSignalsAccess][AgeSignalsManager.requestAgeSignalsAccess] with
 *    the activity. Where sharing is mandatory the user's Play setting is
 *    "Always share", so Play shows no prompt. Outside those regions the same
 *    call can show Play's "share your age" prompt, which is why step 1 gates it.
 * 3. Only when the status is SHARED,
 *    [checkAgeSignals][AgeSignalsManager.checkAgeSignals]. Its result is never
 *    read: no age value is stored, logged, sent, passed to Dart or acted on.
 *
 * Every failure is silent: one attempt per launch, no retry, no UI, and
 * nothing here can throw into the app. A debuggable build logs one line with
 * the status only (never an age value).
 */
internal class AgeSignalRequest(
    private val manager: AgeSignalsManager,
    /** Where task callbacks run: the main thread in the app. */
    private val callbacks: Executor,
    private val log: (String) -> Unit,
) {
    /**
     * Starts the request. [accessRequest] builds the step 2 request for the
     * live activity, or returns null once that activity is gone, in which case
     * nothing is requested.
     */
    fun start(accessRequest: () -> AgeSignalsAccessRequest?) {
        guarded {
            manager.getApplicableAgeFeatures(ApplicableAgeFeaturesRequest.builder().build())
                .onDone { task ->
                    if (!task.isSuccessful) {
                        report(errorOf(task))
                    } else if (task.result?.features()
                            ?.contains(ApplicableAgeFeature.MANDATORY_SHARING) != true
                    ) {
                        report("not_applicable")
                    } else {
                        requestAccess(accessRequest)
                    }
                }
        }
    }

    private fun requestAccess(accessRequest: () -> AgeSignalsAccessRequest?) {
        val request = accessRequest() ?: return report("activity_gone")
        manager.requestAgeSignalsAccess(request).onDone { task ->
            if (!task.isSuccessful) return@onDone report(errorOf(task))
            val status = task.result?.ageSignalsStatus()
            report(statusName(status))
            if (status == AgeSignalsStatus.SHARED) {
                // The answer is deliberately never read (ADR 0024).
                manager.checkAgeSignals(AgeSignalsRequest.builder().build()).onDone { }
            }
        }
    }

    /** Runs [block] when the task completes, on [callbacks], never throwing. */
    private fun <T> Task<T>.onDone(block: (Task<T>) -> Unit) {
        addOnCompleteListener(callbacks) { task -> guarded { block(task) } }
    }

    private inline fun guarded(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            report("failed(${e.javaClass.simpleName})")
        } catch (e: LinkageError) {
            report("failed(${e.javaClass.simpleName})")
        }
    }

    private fun report(status: String) {
        try {
            log("age signal requested: status=$status")
        } catch (e: Exception) {
        }
    }

    private fun errorOf(task: Task<*>): String =
        when (val e = task.exception) {
            is AgeSignalsException -> "error(${e.errorCode})"
            null -> "error"
            else -> "error(${e.javaClass.simpleName})"
        }

    private fun statusName(status: Int?): String =
        when (status) {
            AgeSignalsStatus.SHARED -> "SHARED"
            AgeSignalsStatus.NOT_SHARED -> "NOT_SHARED"
            AgeSignalsStatus.VERIFICATION_REQUIRED -> "VERIFICATION_REQUIRED"
            else -> "unknown($status)"
        }

    companion object {
        private const val TAG = "Lighthouse"

        /**
         * Called from MainActivity.onCreate on a fresh start. The work is
         * posted to run after the launch finishes, keeps only a weak reference
         * to [activity], and never throws.
         */
        fun startOnLaunch(activity: Activity) {
            try {
                val app = activity.applicationContext
                val debuggable =
                    app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
                val log: (String) -> Unit =
                    if (debuggable) { message -> Log.d(TAG, message) } else { _ -> }
                val main = Handler(Looper.getMainLooper())
                val callbacks = Executor { main.post(it) }
                val live = WeakReference(activity)
                main.post {
                    try {
                        AgeSignalRequest(AgeSignalsManagerFactory.create(app), callbacks, log)
                            .start {
                                live.get()
                                    ?.takeUnless { it.isFinishing || it.isDestroyed }
                                    ?.let { AgeSignalsAccessRequest.builder().setActivity(it).build() }
                            }
                    } catch (e: Exception) {
                    } catch (e: LinkageError) {
                    }
                }
            } catch (e: Exception) {
            } catch (e: LinkageError) {
            }
        }
    }
}
