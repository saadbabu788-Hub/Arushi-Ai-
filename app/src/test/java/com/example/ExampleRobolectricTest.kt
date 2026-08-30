package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.bridge.AppActionController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Arushi AI", appName)
  }

  @Test
  fun `test app action controller initialization and action handling`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val controller = AppActionController(context)
    val bridge = controller.JavaScriptBridge()
    assertTrue(bridge.isNativeBridgeAvailable())

    val urlResult = controller.openUrl("https://google.com")
    assertNotNull(urlResult)
    assertEquals("openUrl", urlResult.toolName)

    val callResult = controller.makeCall("9876543210")
    assertNotNull(callResult)
    assertEquals("makeCall", callResult.toolName)
  }
}
