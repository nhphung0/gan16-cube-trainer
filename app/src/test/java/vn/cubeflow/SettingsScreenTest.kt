package vn.cubeflow

import android.opengl.GLSurfaceView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

/** Keep the Activity and its actual Compose tree. Only the EGL thread needs a real device. */
@Implements(GLSurfaceView::class)
class HeadlessSurface : org.robolectric.shadows.ShadowSurfaceView() {
    @Implementation fun setRenderer(renderer: GLSurfaceView.Renderer) = Unit
    @Implementation fun onPause() = Unit
    @Implementation fun onResume() = Unit
    @Implementation fun queueEvent(event: Runnable) = event.run()
    @Implementation fun surfaceCreated(holder: android.view.SurfaceHolder) = Unit
    @Implementation fun surfaceDestroyed(holder: android.view.SurfaceHolder) = Unit
    @Implementation fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) = Unit
}
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34], qualifiers="w860dp-h400dp-land", shadows=[HeadlessSurface::class])
class SettingsScreenTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()

    private fun learnFromCurrentState() {
        val session=androidx.lifecycle.ViewModelProvider(ui.activity)[Session::class.java]
        ui.onNodeWithText("Cơ bản  ▾").performClick()
        ui.onNodeWithText("Full CFOP").performScrollTo().performClick()
        ui.onNodeWithText("Full CFOP  ▾").assertExists()
        ui.onNodeWithText("Xáo và học").performScrollTo().performClick()
        // Allow events posted from Dispatchers.Default to reach the paused Android looper.
        ui.waitForIdle()
        ui.waitUntil(10000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            !session.lessons.busy
        }
        check(session.lessons.active!=null) { "No lesson: ${session.lessons.invalid} / ${session.frame.state}" }
        ui.onNodeWithText("Nhận diện lúc đầu bước").assertExists()
        ui.onNodeWithContentDescription("Nhìn gợi ý").performClick()
        ui.onNodeWithContentDescription("Góc nhìn").performClick()
        ui.onNodeWithText("Bàn phím").performClick()
        ui.onNodeWithText("Thu gọn").performClick()
        val first=session.lessons.active!!
        ui.onNodeWithText("Xoay "+first.turns.first()).performScrollTo().performClick()
        ui.runOnIdle { check(session.frame.state==first.start.turn(first.turns.first())) }
        ui.runOnIdle { session.lessons.restart(0) }
        ui.runOnIdle { check(session.frame.state==first.start) }
        ui.onNodeWithText("Luyện công thức").performScrollTo().performClick()
        ui.onAllNodesWithText("Thư viện",substring=true)[0].assertExists()
    }
    private fun awaitUi(condition: ()->Boolean) {
        ui.waitUntil(15000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            condition()
        }
        ui.waitForIdle()
    }
    private fun back()=ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }

    private fun timerAndReplay(s: Session) {
        ui.runOnIdle {
            s.switch(1)
            s.race.stop()
            s.race.begin(moves("R U"))
            for((i,m) in moves("R U").withIndex())
                s.race.turn(CubeMoveEvent(m,i*100L,i),s.frame.state.turn(m))
        }
        ui.waitForIdle()
        back()
        ui.onNodeWithText("Dừng lượt giải?").assertExists()
        ui.onNodeWithText("Hủy").performClick()
        ui.runOnIdle {
            val m=Move('U',3)
            s.race.turn(CubeMoveEvent(m,500,2),s.frame.state.turn(m))
        }
        ui.waitForIdle()
        back()
        ui.onNodeWithText("Dừng lượt giải?").assertExists()
        ui.onNodeWithText("Hủy").performClick()
        ui.runOnIdle {
            val m=Move('R',3)
            s.race.turn(CubeMoveEvent(m,12840,3),s.frame.state.turn(m))
        }
        awaitUi { s.solves.value.any { it.id==s.race.resultId } }
        ui.onNodeWithText("+2").performScrollTo().performClick()
        awaitUi { s.solves.value.first().penalty==2 }
        ui.onNodeWithText("Xem lại 3D ›").performScrollTo().performClick()
        awaitUi { s.replayFrame!=null }
        ui.onNodeWithText("14.34+  ·  Xem lại 3D").assertExists()
        back()
        ui.onNodeWithText("14.34+").assertExists()
        ui.runOnIdle {
            val row=s.solves.value.first()
            s.data.scope.launch { s.data.history.editSolve(row.copy(penalty=-1)) }
        }
        awaitUi { s.solves.value.first().penalty==-1 }
        ui.onNodeWithText("DNF").performScrollTo().performClick()
        awaitUi { s.replayFrame!=null }
        ui.onNodeWithText("DNF  ·  Xem lại 3D").assertExists()
        back()
        ui.onNodeWithText("Nhập").assertExists()
    }

    private fun barsAndLanguage(s: Session) {
        val surface=ui.runOnIdle { requireNotNull(s.gl) }
        ui.onAllNodesWithText("Cài đặt")[0].performClick()
        ui.onNodeWithText("Tối").performScrollTo().performClick()
        awaitUi { s.data.settings.value.theme==2 }
        ui.runOnIdle {
            val w=ui.activity.window
            val bars=androidx.core.view.WindowCompat.getInsetsController(w,w.decorView)
            check(!bars.isAppearanceLightStatusBars && !bars.isAppearanceLightNavigationBars)
        }
        ui.onNodeWithText("English").performScrollTo().performClick()
        awaitUi { s.data.settings.value.language=="en" }
        ui.onNodeWithText("Algorithms").assertExists()
        ui.runOnIdle { check(s.gl===surface) }
    }

    private fun portraitStageAndExpiredInspection(s: Session) {
        ui.runOnIdle {
            s.data.edit { it.copy(portrait=true) }
            s.switch(0)
        }
        awaitUi { s.data.settings.value.portrait }
        ui.onNodeWithText("Bàn phím").performClick()
        ui.onNodeWithText("Thu gọn").assertIsDisplayed()
        org.robolectric.RuntimeEnvironment.setQualifiers("w400dp-h860dp-port")
        ui.activityRule.scenario.recreate()
        ui.waitForIdle()
        ui.runOnIdle { check(s===androidx.lifecycle.ViewModelProvider(ui.activity)[Session::class.java]) }
        ui.onNodeWithContentDescription("Nhìn gợi ý").assertIsDisplayed()
        ui.onNodeWithContentDescription("Góc nhìn").assertIsDisplayed()
        ui.onNodeWithText("Thu gọn").assertIsDisplayed()
        ui.runOnIdle {
            s.switch(1)
            s.race.stop()
            s.race.begin(moves("U"))
            val move=Move('U')
            s.race.turn(CubeMoveEvent(move,0,1),s.frame.state.turn(move))
            check(s.race.mode==StageMode.INSPECTION)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(17050,java.util.concurrent.TimeUnit.MILLISECONDS)
            check(s.race.mode==StageMode.EXPIRED)
            check(s.race.penalty==-1 && s.race.resultId==null)
        }
        ui.onNodeWithText("DNF").assertExists()
    }

    @Test fun learnThenOpenSettingsAndBluetooth() {
        // Exercise navigation on one Activity with one application-scoped Room/DataStore instance.
        ui.runOnIdle {
            check(ui.activity.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON!=0)
        }
        learnFromCurrentState()
        ui.onNodeWithText("Phân tích").performClick()
        ui.onNodeWithText("Nhập").assertExists()
        ui.onNodeWithText("Xuất").assertExists()
        ui.onAllNodesWithText("Cài đặt")[0].performClick()
        ui.onNodeWithText("English").assertExists()
        ui.onNodeWithText("Nhãn nước xoay").assertExists()
        ui.onNodeWithText("Giữ màn hình luôn sáng").assertExists()
        ui.onNodeWithText("Định tâm khi xoay U 4 lần liên tiếp").assertExists()
        ui.onNodeWithText("Học công thức").performClick()
        ui.onNodeWithText("Kết nối GAN").performClick()
        ui.onNodeWithText("Quét thiết bị").assertIsDisplayed()
        ui.onNodeWithText("Xong").performClick()
        ui.onNodeWithText("Cài đặt").performClick()
        ui.onNodeWithText("English").assertExists()
        ui.onNodeWithText("100%").assertDoesNotExist()
        ui.runOnIdle {
            val ble=androidx.lifecycle.ViewModelProvider(ui.activity)[Session::class.java].ble
            ble.name.value="GAN16ui"
            ble.generation.value=4
            ble.synced.value=true
            ble.gyroActive.value=true
            ble.battery.value=84
            ble.connectionState.value=ConnectionState.CONNECTED
        }
        ui.onNodeWithText("Pin 84%").assertIsDisplayed()
        ui.onNodeWithText("6 mặt ✓  ·  Gyro ✓").assertIsDisplayed()
        ui.onNodeWithText("GAN16ui").performClick()
        ui.onNodeWithText("Đọc lại 6 mặt").assertExists()
        ui.onNodeWithText("Giữ Trắng trên",substring=true).assertExists()
        ui.onNodeWithText("Góc nghiêng",substring=true).assertExists()
        ui.onNodeWithText("Xong").performClick()
        val session=androidx.lifecycle.ViewModelProvider(ui.activity)[Session::class.java]
        timerAndReplay(session)
        portraitStageAndExpiredInspection(session)
        barsAndLanguage(session)
    }
}
