package yoglow.yogaassistant.domain.pose

import yoglow.yogaassistant.domain.yoga.YogaPose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PoseRuleEngineTest {

    private val engine = PoseRuleEngine()

    private fun baseFullBody(): MutableMap<Int, PoseLandmark> = mutableMapOf(
        LandmarkIndex.NOSE to pt(LandmarkIndex.NOSE, 0.50f, 0.14f),
        LandmarkIndex.LEFT_SHOULDER to pt(LandmarkIndex.LEFT_SHOULDER, 0.42f, 0.24f),
        LandmarkIndex.RIGHT_SHOULDER to pt(LandmarkIndex.RIGHT_SHOULDER, 0.58f, 0.24f),
        LandmarkIndex.LEFT_ELBOW to pt(LandmarkIndex.LEFT_ELBOW, 0.40f, 0.36f),
        LandmarkIndex.RIGHT_ELBOW to pt(LandmarkIndex.RIGHT_ELBOW, 0.60f, 0.36f),
        LandmarkIndex.LEFT_WRIST to pt(LandmarkIndex.LEFT_WRIST, 0.40f, 0.48f),
        LandmarkIndex.RIGHT_WRIST to pt(LandmarkIndex.RIGHT_WRIST, 0.60f, 0.48f),
        LandmarkIndex.LEFT_HIP to pt(LandmarkIndex.LEFT_HIP, 0.44f, 0.50f),
        LandmarkIndex.RIGHT_HIP to pt(LandmarkIndex.RIGHT_HIP, 0.56f, 0.50f),
        LandmarkIndex.LEFT_KNEE to pt(LandmarkIndex.LEFT_KNEE, 0.44f, 0.70f),
        LandmarkIndex.RIGHT_KNEE to pt(LandmarkIndex.RIGHT_KNEE, 0.56f, 0.70f),
        LandmarkIndex.LEFT_ANKLE to pt(LandmarkIndex.LEFT_ANKLE, 0.44f, 0.88f),
        LandmarkIndex.RIGHT_ANKLE to pt(LandmarkIndex.RIGHT_ANKLE, 0.56f, 0.88f),
        LandmarkIndex.LEFT_FOOT_INDEX to pt(LandmarkIndex.LEFT_FOOT_INDEX, 0.44f, 0.91f),
        LandmarkIndex.RIGHT_FOOT_INDEX to pt(LandmarkIndex.RIGHT_FOOT_INDEX, 0.56f, 0.91f),
    )

    private fun toFrame(map: Map<Int, PoseLandmark>): PoseFrame {
        val list = (0..32).map { idx ->
            map[idx] ?: PoseLandmark(idx, 0f, 0f, 0f, 0f, 0f)
        }
        return PoseFrame(list, 1080, 1920, 100L, 12L, mirrored = false)
    }

    private fun pt(idx: Int, x: Float, y: Float, vis: Float = 0.95f) =
        PoseLandmark(idx, x, y, 0f, vis, vis)

    @Test
    fun `tadasana upright full body passes`() {
        val result = engine.assess(YogaPose.TADASANA, toFrame(baseFullBody()))
        assertTrue(result.detectedMatch)
        assertEquals(CueStatus.GOOD_VISIBILITY, result.cueStatus)
    }

    @Test
    fun `low visibility ankles suppress pose feedback and report cannot assess`() {
        val map = baseFullBody()
        map[LandmarkIndex.LEFT_ANKLE] = pt(LandmarkIndex.LEFT_ANKLE, 0.44f, 0.88f, vis = 0.1f)
        val result = engine.assess(YogaPose.TADASANA, toFrame(map))
        assertFalse(result.detectedMatch)
        assertEquals(CueStatus.CANNOT_ASSESS, result.cueStatus)
        assertTrue(result.primaryCue.contains("can't assess", ignoreCase = true))
    }

    @Test
    fun `vrikshasana detects lifted foot and standing alignment`() {
        val map = baseFullBody()
        map[LandmarkIndex.RIGHT_ANKLE] = pt(LandmarkIndex.RIGHT_ANKLE, 0.47f, 0.72f)
        map[LandmarkIndex.RIGHT_KNEE] = pt(LandmarkIndex.RIGHT_KNEE, 0.63f, 0.67f)
        val result = engine.assess(YogaPose.VRIKSASANA, toFrame(map))
        assertTrue(result.detectedMatch)
        assertEquals(CueStatus.GOOD_VISIBILITY, result.cueStatus)
    }

    @Test
    fun `warrior II passes with wide stance bent front knee and extended arms`() {
        val map = baseFullBody()
        map[LandmarkIndex.LEFT_ELBOW] = pt(LandmarkIndex.LEFT_ELBOW, 0.28f, 0.24f)
        map[LandmarkIndex.LEFT_WRIST] = pt(LandmarkIndex.LEFT_WRIST, 0.14f, 0.24f)
        map[LandmarkIndex.RIGHT_ELBOW] = pt(LandmarkIndex.RIGHT_ELBOW, 0.72f, 0.24f)
        map[LandmarkIndex.RIGHT_WRIST] = pt(LandmarkIndex.RIGHT_WRIST, 0.86f, 0.24f)
        // Front (left) knee bent ~105 deg in 1080x1920 aspect ratio; back (right) leg extended
        map[LandmarkIndex.LEFT_KNEE] = pt(LandmarkIndex.LEFT_KNEE, 0.16f, 0.60f)
        map[LandmarkIndex.LEFT_ANKLE] = pt(LandmarkIndex.LEFT_ANKLE, 0.16f, 0.86f)
        map[LandmarkIndex.RIGHT_KNEE] = pt(LandmarkIndex.RIGHT_KNEE, 0.68f, 0.70f)
        map[LandmarkIndex.RIGHT_ANKLE] = pt(LandmarkIndex.RIGHT_ANKLE, 0.80f, 0.88f)

        val result = engine.assess(YogaPose.VIRABHADRASANA_II, toFrame(map))
        assertTrue("Expected match, got: ${result.primaryCue}", result.detectedMatch)
        assertEquals(CueStatus.GOOD_VISIBILITY, result.cueStatus)
    }

    @Test
    fun `bhujangasana passes gentle cobra without prescribing depth`() {
        val map = baseFullBody()
        map[LandmarkIndex.LEFT_SHOULDER] = pt(LandmarkIndex.LEFT_SHOULDER, 0.35f, 0.56f)
        map[LandmarkIndex.RIGHT_SHOULDER] = pt(LandmarkIndex.RIGHT_SHOULDER, 0.39f, 0.56f)
        map[LandmarkIndex.LEFT_ELBOW] = pt(LandmarkIndex.LEFT_ELBOW, 0.36f, 0.66f)
        map[LandmarkIndex.RIGHT_ELBOW] = pt(LandmarkIndex.RIGHT_ELBOW, 0.40f, 0.66f)
        map[LandmarkIndex.LEFT_WRIST] = pt(LandmarkIndex.LEFT_WRIST, 0.36f, 0.76f)
        map[LandmarkIndex.RIGHT_WRIST] = pt(LandmarkIndex.RIGHT_WRIST, 0.40f, 0.76f)
        map[LandmarkIndex.LEFT_HIP] = pt(LandmarkIndex.LEFT_HIP, 0.64f, 0.74f)
        map[LandmarkIndex.RIGHT_HIP] = pt(LandmarkIndex.RIGHT_HIP, 0.68f, 0.74f)

        val result = engine.assess(YogaPose.BHUJANGASANA, toFrame(map))
        assertTrue(result.detectedMatch)
        assertFalse(result.primaryCue.contains("deeper", ignoreCase = true))
    }

    @Test
    fun `trikonasana passes wide stance lateral hinge and extended arms`() {
        val map = baseFullBody()
        // Torso hinged laterally to the left (~45 deg in 1080x1920), arms aligned vertically
        map[LandmarkIndex.LEFT_SHOULDER] = pt(LandmarkIndex.LEFT_SHOULDER, 0.22f, 0.42f)
        map[LandmarkIndex.RIGHT_SHOULDER] = pt(LandmarkIndex.RIGHT_SHOULDER, 0.30f, 0.32f)
        map[LandmarkIndex.LEFT_WRIST] = pt(LandmarkIndex.LEFT_WRIST, 0.24f, 0.68f)
        map[LandmarkIndex.RIGHT_WRIST] = pt(LandmarkIndex.RIGHT_WRIST, 0.28f, 0.12f)
        map[LandmarkIndex.LEFT_KNEE] = pt(LandmarkIndex.LEFT_KNEE, 0.34f, 0.70f)
        map[LandmarkIndex.LEFT_ANKLE] = pt(LandmarkIndex.LEFT_ANKLE, 0.22f, 0.88f)
        map[LandmarkIndex.RIGHT_KNEE] = pt(LandmarkIndex.RIGHT_KNEE, 0.66f, 0.70f)
        map[LandmarkIndex.RIGHT_ANKLE] = pt(LandmarkIndex.RIGHT_ANKLE, 0.78f, 0.88f)

        val result = engine.assess(YogaPose.TRIKONASANA, toFrame(map))
        assertTrue("Expected match, got: ${result.primaryCue}", result.detectedMatch)
        assertEquals(CueStatus.GOOD_VISIBILITY, result.cueStatus)
    }

    @Test
    fun `temporal smoother does not smooth away cannot assess frames`() {
        val smoother = TemporalCueSmoother(requiredStableSamples = 3)
        val good = PoseAssessment(YogaPose.TADASANA, true, CueStatus.GOOD_VISIBILITY, "Good")
        val missing = PoseAssessment(YogaPose.TADASANA, false, CueStatus.CANNOT_ASSESS, "Can't assess")

        assertEquals(CueStatus.GOOD_VISIBILITY, smoother.update(good).cueStatus)
        assertEquals(CueStatus.CANNOT_ASSESS, smoother.update(missing).cueStatus)
    }

    private fun baseSeatedChestVisible(): MutableMap<Int, PoseLandmark> = mutableMapOf(
        LandmarkIndex.NOSE to pt(LandmarkIndex.NOSE, 0.50f, 0.24f),
        LandmarkIndex.LEFT_SHOULDER to pt(LandmarkIndex.LEFT_SHOULDER, 0.36f, 0.42f),
        LandmarkIndex.RIGHT_SHOULDER to pt(LandmarkIndex.RIGHT_SHOULDER, 0.64f, 0.42f),
        LandmarkIndex.LEFT_ELBOW to pt(LandmarkIndex.LEFT_ELBOW, 0.30f, 0.62f),
        LandmarkIndex.RIGHT_ELBOW to pt(LandmarkIndex.RIGHT_ELBOW, 0.70f, 0.62f),
        LandmarkIndex.LEFT_WRIST to pt(LandmarkIndex.LEFT_WRIST, 0.34f, 0.78f),
        LandmarkIndex.RIGHT_WRIST to pt(LandmarkIndex.RIGHT_WRIST, 0.66f, 0.78f),
        LandmarkIndex.LEFT_HIP to pt(LandmarkIndex.LEFT_HIP, 0.40f, 0.80f),
        LandmarkIndex.RIGHT_HIP to pt(LandmarkIndex.RIGHT_HIP, 0.60f, 0.80f),
    )

    @Test
    fun `seated meditation, sama vritti, kapalbhati, bhramari, vajrasana pass with clear chest`() {
        val frame = toFrame(baseSeatedChestVisible())
        listOf(
            YogaPose.SUKHASANA_MEDITATION,
            YogaPose.SAMA_VRITTI,
            YogaPose.KAPALBHATI,
            YogaPose.BHRAMARI,
            YogaPose.VAJRASANA_STILLNESS,
        ).forEach { pose ->
            val result = engine.assess(pose, frame)
            assertTrue("Expected match for $pose, got: ${result.primaryCue}", result.detectedMatch)
            assertEquals(CueStatus.GOOD_VISIBILITY, result.cueStatus)
        }
    }

    @Test
    fun `anulom vilom passes with upright seated spine`() {
        val map = baseSeatedChestVisible()
        map[LandmarkIndex.RIGHT_WRIST] = pt(LandmarkIndex.RIGHT_WRIST, 0.52f, 0.28f)
        val result = engine.assess(YogaPose.ANULOM_VILOM, toFrame(map))
        assertTrue(result.detectedMatch)
        assertEquals(CueStatus.GOOD_VISIBILITY, result.cueStatus)
    }

    @Test
    fun `seated meditation warns when hands block upper chest`() {
        val map = baseSeatedChestVisible()
        map[LandmarkIndex.LEFT_WRIST] = pt(LandmarkIndex.LEFT_WRIST, 0.48f, 0.46f)
        val result = engine.assess(YogaPose.SUKHASANA_MEDITATION, toFrame(map))
        assertFalse(result.detectedMatch)
        assertEquals(CueStatus.ADJUST_GENTLY, result.cueStatus)
    }

    @Test
    fun `seated upper-body framing succeeds without feet visible`() {
        val framing = FramingEvaluator.evaluate(toFrame(baseSeatedChestVisible()), FramingMode.SEATED_UPPER_BODY)
        assertTrue("Expected seated framing ready: ${framing.statusMessage}", framing.allRequiredVisible)
    }
}
