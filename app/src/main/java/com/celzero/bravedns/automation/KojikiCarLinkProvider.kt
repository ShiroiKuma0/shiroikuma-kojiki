/*
 * Fork (白い熊 考直): the control door of the car link (service/KojikiCarLink.kt).
 */
package com.celzero.bravedns.automation

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import com.celzero.bravedns.service.KojikiCarLink

/**
 * Authority `<applicationId>.carlink`, used only through `call()`: `status`, `join`, `release`.
 *
 * The caller is 白い熊 車 and nobody else — exact package name, the uid agrees, and its signing
 * certificate matches the pin (the three checks of [AutomationCallers]). There is no token and no
 * automation switch here: the pin is the gate, and `join` hands over a Wi-Fi password.
 *
 * A refusal is answered, never thrown.
 */
class KojikiCarLinkProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = context?.applicationContext ?: return KojikiCarLink.refused("not ready")
        return try {
            when (val verdict = AutomationCallers.verify(ctx, callingPackage, CALLERS)) {
                is AutomationCallers.Verdict.Refused -> return KojikiCarLink.refused(verdict.why)
                AutomationCallers.Verdict.Allowed -> Unit
            }
            KojikiCarLink.init(ctx)
            when (method) {
                "status" -> KojikiCarLink.status(Binder.getCallingUid())
                "join" -> KojikiCarLink.join(ctx, extras)
                "release" -> KojikiCarLink.release(extras)
                else -> KojikiCarLink.refused("unknown method: $method")
            }
        } catch (e: Exception) {
            KojikiCarLink.refused("${e.javaClass.simpleName}: ${e.message}")
        }
    }

    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?): Int = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?): Int = 0

    private companion object {
        // apksigner verify --print-certs <白い熊 車's signed APK> | grep 'SHA-256 digest'
        val CALLERS = mapOf(
            "shiroikuma.kuruma" to "210cd0c4622b038396dc3b3cb389a3cccd17bcf3c89d8d119da90bb888b5394f",
        )
    }
}
