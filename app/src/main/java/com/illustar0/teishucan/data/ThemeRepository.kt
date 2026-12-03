package com.illustar0.teishucan.data

import co.touchlab.kermit.Logger
import com.illustar0.teishucan.domain.ThemeSettings
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.io.IOException
import kotlinx.coroutines.flow.Flow

private val log = Logger.withTag("TeishuCan.Theme")

@SingleIn(AppScope::class)
@Inject
class ThemeRepository(stores: JsonDataStoreFactory) {
    private val store = stores.create(
        name = "theme_settings.json",
        defaultValue = ThemeSettings(),
        serializer = ThemeSettings.serializer(),
    )

    val settings: Flow<ThemeSettings> = store.data

    /** 写入失败时保持原样，主题设置不值得让应用崩溃。 */
    suspend fun update(transform: (ThemeSettings) -> ThemeSettings) {
        try {
            store.update(transform)
        } catch (cause: IOException) {
            log.e(cause) { "Could not save theme settings: $cause" }
        }
    }
}
