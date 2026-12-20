// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget

import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.FrameLayout
import android.widget.Spinner
import android.widget.TextView
import com.luxwatch.gadget.config.ProxyProfile
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "en")
class ConfigurationActivityTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Before fun resetProfile() {
        app.getSharedPreferences("lux_configuration", Context.MODE_PRIVATE).edit().clear().commit()
        File(app.noBackupFilesDir, "socks.json").delete()
        (app as LuxApplication).reloadConfiguration()
    }

    private fun views(view: View): List<View> = listOf(view) +
        if (view is ViewGroup) (0 until view.childCount).flatMap { views(view.getChildAt(it)) } else emptyList()

    @Test fun setupQrFitsInsideTheRoundScreen() {
        val controller = Robolectric.buildActivity(ConfigurationActivity::class.java).setup()
        val activity = controller.get()
        activity.resources.displayMetrics.apply { widthPixels = 466; heightPixels = 466 }
        views(activity.window.decorView).filterIsInstance<Button>()
            .single { it.text.toString() == activity.getString(R.string.phone_setup_page) }.performClick()
        val dialog = ShadowDialog.getLatestDialog()
        val image = views(dialog.window!!.decorView).filterIsInstance<ImageView>().single()
        val frame = image.parent as FrameLayout
        val exact = View.MeasureSpec.makeMeasureSpec(466, View.MeasureSpec.EXACTLY)
        frame.measure(exact, exact)
        frame.layout(0, 0, 466, 466)
        assertTrue(image.width > 0)
        assertEquals(image.width, image.height)
        for (x in listOf(image.left, image.right)) for (y in listOf(image.top, image.bottom)) {
            val dx = x - 233
            val dy = y - 233
            assertTrue("QR corner is outside the round display", dx * dx + dy * dy <= 233 * 233)
        }
        dialog.dismiss()
        controller.pause().stop().destroy()
    }

    @Test fun explicitChineseAppliesToTheWholeConfigurationScreen() {
        app.getSharedPreferences("lux_configuration", Context.MODE_PRIVATE).edit().putString("language", "zh-CN").commit()
        val controller = Robolectric.buildActivity(ConfigurationActivity::class.java).setup()
        val activity = controller.get()
        val labels = views(activity.window.decorView).filterIsInstance<TextView>().map { it.text.toString() }
        assertTrue(labels.contains("语言"))
        assertTrue(labels.contains("从手机接收"))
        assertTrue(labels.contains("保存配置"))
        controller.pause().stop().destroy()
    }

    @Test fun systemChoiceRestoresTheSystemLanguage() {
        val prefs = app.getSharedPreferences("lux_configuration", Context.MODE_PRIVATE)
        prefs.edit().putString("language", "zh-CN").commit()
        assertEquals("语言", LanguageSettings.wrap(app).getString(R.string.language))
        prefs.edit().putString("language", "").commit()
        assertEquals("Language", LanguageSettings.wrap(app).getString(R.string.language))
    }

    @Test fun invalidInputCannotReplaceTheExistingProfile() {
        val original = ProxyProfile("socks5", "proxy.example.com", 1080)
        val file = File(app.noBackupFilesDir, "socks.json")
        file.writeText(original.toJson())
        val controller = Robolectric.buildActivity(ConfigurationActivity::class.java).setup()
        val activity = controller.get()
        val all = views(activity.window.decorView)
        all.filterIsInstance<EditText>()[1].setText("0")
        all.filterIsInstance<Button>().single { it.text.toString() == activity.getString(R.string.save_configuration) }.performClick()
        assertEquals(original.toJson(), file.readText())
        assertFalse(activity.isFinishing)
        controller.pause().stop().destroy()
    }

    @Test fun savePersistsProxyAndLanguageWithoutKillingTheProcess() {
        val controller = Robolectric.buildActivity(ConfigurationActivity::class.java).setup()
        val activity = controller.get()
        val all = views(activity.window.decorView)
        val spinners = all.filterIsInstance<Spinner>()
        spinners[0].setSelection(2)
        spinners[1].setSelection(1)
        val inputs = all.filterIsInstance<EditText>()
        inputs[0].setText("proxy.example.com")
        inputs[1].setText("7890")
        inputs[2].setText("test-user")
        inputs[3].setText("test-password")
        all.filterIsInstance<Button>().single { it.text.toString() == activity.getString(R.string.save_configuration) }.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val stored = ProxyProfile.parse(File(app.noBackupFilesDir, "socks.json").readText())
        assertEquals("http", stored.type)
        assertEquals(7890, stored.port)
        assertEquals("test-password", stored.password)
        val prefs = app.getSharedPreferences("lux_configuration", Context.MODE_PRIVATE)
        assertEquals("zh-CN", prefs.getString("language", ""))
        assertEquals(1L, prefs.getLong("revision", 0))
        assertTrue(activity.isFinishing)
        controller.pause().stop().destroy()
    }
}
