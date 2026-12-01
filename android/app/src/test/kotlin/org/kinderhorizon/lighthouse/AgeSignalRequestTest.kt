package org.kinderhorizon.lighthouse

import android.app.Activity
import com.google.android.gms.tasks.Task
import com.google.android.play.agesignals.AgeSignalsAccessRequest
import com.google.android.play.agesignals.AgeSignalsAccessResult
import com.google.android.play.agesignals.AgeSignalsException
import com.google.android.play.agesignals.AgeSignalsManager
import com.google.android.play.agesignals.AgeSignalsRequest
import com.google.android.play.agesignals.AgeSignalsResult
import com.google.android.play.agesignals.ApplicableAgeFeaturesRequest
import com.google.android.play.agesignals.ApplicableAgeFeaturesResult
import com.google.android.play.agesignals.model.AgeRangeSource
import com.google.android.play.agesignals.model.AgeSignalsErrorCode
import com.google.android.play.agesignals.model.AgeSignalsStatus
import com.google.android.play.agesignals.model.ApplicableAgeFeature
import com.google.android.play.agesignals.testing.FakeAgeSignalsManager
import java.util.concurrent.Executor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * The gating in [AgeSignalRequest] (ADR 0024), against Play's own fake: the
 * access request (the only call that could ever show a prompt) happens only
 * with MANDATORY_SHARING, the age check only after SHARED, and every failure
 * is swallowed.
 */
class AgeSignalRequestTest {
    /** Play's fake, counting how often each call is made. */
    private class Counting : AgeSignalsManager {
        val fake = FakeAgeSignalsManager()
        var features = 0
        var access = 0
        var checks = 0
        var throwOnFeatures = false

        override fun getApplicableAgeFeatures(
            request: ApplicableAgeFeaturesRequest,
        ): Task<ApplicableAgeFeaturesResult> {
            features++
            if (throwOnFeatures) throw IllegalStateException("no Play Store")
            return fake.getApplicableAgeFeatures(request)
        }

        override fun requestAgeSignalsAccess(
            request: AgeSignalsAccessRequest,
        ): Task<AgeSignalsAccessResult> {
            access++
            return fake.requestAgeSignalsAccess(request)
        }

        override fun checkAgeSignals(request: AgeSignalsRequest): Task<AgeSignalsResult> {
            checks++
            return fake.checkAgeSignals(request)
        }
    }

    private val direct = Executor { it.run() }
    private val logs = mutableListOf<String>()
    private val activity = object : Activity() {}
    private val liveActivity: () -> AgeSignalsAccessRequest? =
        { AgeSignalsAccessRequest.builder().setActivity(activity).build() }

    private fun features(vararg f: Int) =
        ApplicableAgeFeaturesResult.builder().setFeatures(f.toSet()).build()

    private fun access(status: Int) =
        AgeSignalsAccessResult.builder().setAgeSignalsStatus(status).build()

    private fun run(
        manager: Counting,
        accessRequest: () -> AgeSignalsAccessRequest? = liveActivity,
    ) = AgeSignalRequest(manager, direct) { logs.add(it) }.start(accessRequest)

    @Test
    fun noMandatorySharingMeansNoAccessRequest() {
        val m = Counting()
        m.fake.setNextApplicableAgeFeaturesResult(features())
        m.fake.setNextAgeSignalsAccessResult(access(AgeSignalsStatus.SHARED))
        run(m)
        assertEquals(listOf(1, 0, 0), listOf(m.features, m.access, m.checks))
        assertEquals(listOf("age signal requested: status=not_applicable"), logs)
    }

    @Test
    fun mandatorySharingNotSharedMeansNoCheck() {
        val m = Counting()
        m.fake.setNextApplicableAgeFeaturesResult(features(ApplicableAgeFeature.MANDATORY_SHARING))
        m.fake.setNextAgeSignalsAccessResult(access(AgeSignalsStatus.NOT_SHARED))
        run(m)
        assertEquals(listOf(1, 1, 0), listOf(m.features, m.access, m.checks))
        assertEquals(listOf("age signal requested: status=NOT_SHARED"), logs)
    }

    @Test
    fun verificationRequiredMeansNoCheck() {
        val m = Counting()
        m.fake.setNextApplicableAgeFeaturesResult(features(ApplicableAgeFeature.MANDATORY_SHARING))
        m.fake.setNextAgeSignalsAccessResult(access(AgeSignalsStatus.VERIFICATION_REQUIRED))
        run(m)
        assertEquals(listOf(1, 1, 0), listOf(m.features, m.access, m.checks))
    }

    @Test
    fun mandatorySharingSharedChecksAndLogsNoAge() {
        val m = Counting()
        m.fake.setNextApplicableAgeFeaturesResult(features(ApplicableAgeFeature.MANDATORY_SHARING))
        m.fake.setNextAgeSignalsAccessResult(access(AgeSignalsStatus.SHARED))
        m.fake.setNextAgeSignalsResult(
            AgeSignalsResult.builder()
                .setAgeRangeSource(AgeRangeSource.TIER_B)
                .setAgeLower(13)
                .setAgeUpper(15)
                .build(),
        )
        run(m)
        assertEquals(listOf(1, 1, 1), listOf(m.features, m.access, m.checks))
        assertEquals(listOf("age signal requested: status=SHARED"), logs)
        assertFalse(logs.any { it.contains("13") || it.contains("15") })
    }

    @Test
    fun activityGoneMeansNoAccessRequest() {
        val m = Counting()
        m.fake.setNextApplicableAgeFeaturesResult(features(ApplicableAgeFeature.MANDATORY_SHARING))
        m.fake.setNextAgeSignalsAccessResult(access(AgeSignalsStatus.SHARED))
        run(m, accessRequest = { null })
        assertEquals(listOf(1, 0, 0), listOf(m.features, m.access, m.checks))
    }

    @Test
    fun featuresErrorIsSwallowed() {
        val m = Counting()
        m.fake.setNextApplicableAgeFeaturesException(
            AgeSignalsException(AgeSignalsErrorCode.APP_NOT_OWNED),
        )
        run(m)
        assertEquals(listOf(1, 0, 0), listOf(m.features, m.access, m.checks))
        assertEquals(
            listOf("age signal requested: status=error(${AgeSignalsErrorCode.APP_NOT_OWNED})"),
            logs,
        )
    }

    @Test
    fun accessErrorIsSwallowed() {
        val m = Counting()
        m.fake.setNextApplicableAgeFeaturesResult(features(ApplicableAgeFeature.MANDATORY_SHARING))
        m.fake.setNextRequestAgeSignalsAccessException(
            AgeSignalsException(AgeSignalsErrorCode.NETWORK_ERROR),
        )
        run(m)
        assertEquals(listOf(1, 1, 0), listOf(m.features, m.access, m.checks))
    }

    @Test
    fun checkErrorIsSwallowed() {
        val m = Counting()
        m.fake.setNextApplicableAgeFeaturesResult(features(ApplicableAgeFeature.MANDATORY_SHARING))
        m.fake.setNextAgeSignalsAccessResult(access(AgeSignalsStatus.SHARED))
        m.fake.setNextAgeSignalsException(AgeSignalsException(AgeSignalsErrorCode.INTERNAL_ERROR))
        run(m)
        assertEquals(listOf(1, 1, 1), listOf(m.features, m.access, m.checks))
    }

    @Test
    fun aThrowingManagerNeverReachesTheApp() {
        val m = Counting().apply { throwOnFeatures = true }
        run(m)
        assertEquals(listOf(1, 0, 0), listOf(m.features, m.access, m.checks))
        assertEquals(listOf("age signal requested: status=failed(IllegalStateException)"), logs)
    }

    @Test
    fun aThrowingLoggerNeverReachesTheApp() {
        val m = Counting()
        m.fake.setNextApplicableAgeFeaturesResult(features())
        AgeSignalRequest(m, direct) { throw IllegalStateException("log") }.start(liveActivity)
        assertEquals(1, m.features)
    }
}
