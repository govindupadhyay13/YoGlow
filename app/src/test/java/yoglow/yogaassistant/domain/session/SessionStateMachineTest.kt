package yoglow.yogaassistant.domain.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import yoglow.yogaassistant.domain.yoga.SessionFocusMode
import yoglow.yogaassistant.domain.yoga.YogaCatalog

class SessionStateMachineTest {

    @Test
    fun `standing happy path flows through briefing, 5 poses, recovery, and summary`() {
        val sm = SessionStateMachine()
        val plan = YogaCatalog.buildSessionPlan(10, SessionFocusMode.STANDING_AND_MAT_FLOW)
        assertEquals(SessionState.CAMERA_SETUP, sm.dispatch(SessionEvent.StartFlow(hasConsent = true, hasCameraPermission = true, plan = plan)).state)
        assertEquals(SessionState.READY, sm.dispatch(SessionEvent.FramingReady).state)
        assertEquals(SessionState.SESSION_BRIEFING, sm.dispatch(SessionEvent.BeginBriefing).state)
        assertEquals(SessionState.TRANSITIONING, sm.dispatch(SessionEvent.StartPractice).state)

        repeat(5) { idx ->
            assertEquals(SessionState.POSE_HOLD, sm.dispatch(SessionEvent.TransitionComplete).state)
            val after = sm.dispatch(SessionEvent.PoseHoldComplete)
            if (idx < 4) {
                assertEquals(SessionState.TRANSITIONING, after.state)
            } else {
                assertEquals(SessionState.RECOVERY, after.state)
            }
        }
        assertEquals(SessionState.SUMMARY, sm.dispatch(SessionEvent.FinishRecovery).state)
    }

    @Test
    fun `seated stillness happy path flows through 6 poses directly to summary`() {
        val sm = SessionStateMachine()
        val plan = YogaCatalog.buildSessionPlan(10, SessionFocusMode.SEATED_BREATH_AND_STILLNESS)
        assertEquals(6, plan.steps.size)
        sm.dispatch(SessionEvent.StartFlow(hasConsent = true, hasCameraPermission = true, plan = plan))
        sm.dispatch(SessionEvent.BeginBriefing)
        sm.dispatch(SessionEvent.StartPractice)

        repeat(6) { idx ->
            assertEquals(SessionState.POSE_HOLD, sm.dispatch(SessionEvent.TransitionComplete).state)
            val after = sm.dispatch(SessionEvent.PoseHoldComplete)
            if (idx < 5) {
                assertEquals(SessionState.TRANSITIONING, after.state)
            } else {
                assertEquals(SessionState.SUMMARY, after.state)
            }
        }
    }

    @Test
    fun `presage failure does not freeze pose coaching`() {
        val sm = SessionStateMachine()
        sm.dispatch(SessionEvent.StartFlow(hasConsent = true, hasCameraPermission = true))
        sm.dispatch(SessionEvent.BeginBriefing)
        sm.dispatch(SessionEvent.StartPractice)
        sm.dispatch(SessionEvent.TransitionComplete)

        val afterSdkFail = sm.dispatch(SessionEvent.PresageSdkFailed("FACE_TOO_FAR"))
        assertEquals(SessionState.POSE_HOLD, afterSdkFail.state)
        assertFalse(afterSdkFail.presageAvailableDuringSession)
    }

    @Test
    fun `backgrounding active session requires explicit resume`() {
        val sm = SessionStateMachine()
        sm.dispatch(SessionEvent.StartFlow(hasConsent = true, hasCameraPermission = true))
        sm.dispatch(SessionEvent.BeginBriefing)
        sm.dispatch(SessionEvent.StartPractice)
        sm.dispatch(SessionEvent.TransitionComplete)

        val bg = sm.dispatch(SessionEvent.AppBackgrounded)
        assertEquals(SessionState.APP_BACKGROUND, bg.state)

        val resumed = sm.dispatch(SessionEvent.Resume)
        assertEquals(SessionState.POSE_HOLD, resumed.state)
    }
}
