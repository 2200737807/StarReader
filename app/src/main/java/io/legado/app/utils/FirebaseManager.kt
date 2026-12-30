package io.legado.app.utils

import android.content.Context
import io.legado.app.domain.gateway.OtherSettingsGateway
import org.koin.core.context.GlobalContext

object FirebaseManager {

    private val otherSettingsGateway
        get() = GlobalContext.get().get<OtherSettingsGateway>()

    val isEnabled: Boolean
        get() = otherSettingsGateway.currentSettings.firebaseEnable

    fun init(context: Context) {
        applyState(context, isEnabled)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        applyState(context, enabled)
    }

    private fun applyState(context: Context, enabled: Boolean) {
        // Star Reader 不接入上游 Firebase 遥测，也不上传阅读与设备数据。
    }
}
