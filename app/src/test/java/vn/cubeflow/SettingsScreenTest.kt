package vn.cubeflow

import android.opengl.GLSurfaceView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

    @Test fun openSettingsAndBluetooth() {
        ui.onAllNodesWithText("Cài đặt")[0].performClick()
        ui.onNodeWithText("English").assertExists()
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
        ui.onNodeWithText("Xong").performClick()
    }
}
