// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

object LanguageSettings {
    fun wrap(context: Context): Context {
        val tag = context.getSharedPreferences("lux_configuration", Context.MODE_PRIVATE)
            .getString("language", "").orEmpty()
        val locale = if (tag.isEmpty()) Resources.getSystem().configuration.locales[0]
            else Locale.forLanguageTag(tag)
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(locale)
        return context.createConfigurationContext(configuration)
    }
}
