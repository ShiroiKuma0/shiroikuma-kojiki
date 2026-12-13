/*
 * Fork (白い熊 考直): external automation for global WireGuard (KojikiWgGlobal).
 */
package com.celzero.bravedns.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.celzero.bravedns.service.KojikiNetDiag
import com.celzero.bravedns.service.KojikiWgGlobal
import com.celzero.bravedns.service.KojikiWgTree
import com.celzero.bravedns.service.PersistentState
import com.celzero.bravedns.service.WireguardManager
import com.celzero.bravedns.util.Logger
import com.celzero.bravedns.util.Logger.LOG_TAG_PROXY
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Turns global WireGuard on or off, sends everything direct, or holds a profile — what the home
 * screen's WireGuard card does.
 *
 * Action: [ACTION_SET_WG_GLOBAL]. All extras are read AS STRINGS (Tasker and `am --es` send strings):
 *   - state  (optional): on | off | toggle | direct | back
 *   - hold   (optional): a profile's numeric id or its name (case-insensitive), or `none`
 *   - token  the shared automation secret, checked only while "require token" is on
 * With both, the hold is set first. With neither, nothing changes and the state is answered.
 *
 * The result data of an ordered broadcast is `OK:<state>:<profile>` — the state one of off,
 * protected, blocked, direct — or `ERROR:<reason>`.
 *
 *   adb shell am broadcast \
 *     -n shiroikuma.kojiki/com.celzero.bravedns.receiver.SetWgGlobalReceiver \
 *     -a com.celzero.bravedns.intent.action.SET_WG_GLOBAL \
 *     --es state on --es hold sg-sin-sg1
 *
 * Exported with no permission for the same reason as its siblings (Tasker cannot hold one);
 * gated by `PersistentState.refuseAutomation`, like every automation entry point.
 */
class SetWgGlobalReceiver : BroadcastReceiver(), KoinComponent {

    private val persistentState by inject<PersistentState>()

    companion object {
        const val ACTION_SET_WG_GLOBAL = "com.celzero.bravedns.intent.action.SET_WG_GLOBAL"
        private const val TAG = "SetWgGlobalReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SET_WG_GLOBAL) return
        val appCtx = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val result =
                try {
                    handle(appCtx, intent)
                } catch (e: Exception) {
                    Logger.e(LOG_TAG_PROXY, "$TAG: error: ${e.message}", e)
                    "ERROR:${e.message}"
                }
            try {
                KojikiNetDiag.onEvent("SET_WG_GLOBAL → $result")
                pending.resultData = result
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(context: Context, intent: Intent): String {
        val refused = persistentState.refuseAutomation(intent.getStringExtra("token"))
        if (refused != null) {
            Logger.w(LOG_TAG_PROXY, "$TAG: refused: $refused")
            return refused
        }
        // cold start: the profiles may not be loaded when the process was started by this broadcast
        WireguardManager.load(forceRefresh = false)

        val holdArg = intent.getStringExtra("hold")?.trim()
        if (!holdArg.isNullOrEmpty()) {
            val id =
                if (holdArg.equals("none", ignoreCase = true)) null
                else resolve(context, holdArg) ?: return fail(context, "WG not found: $holdArg")
            KojikiWgGlobal.setHold(context, id, "by intent")?.let { return fail(context, it) }
        }

        val enabled = KojikiWgGlobal.enabled()
        when (val s = intent.getStringExtra("state")?.trim()?.lowercase()) {
            null, "" -> {}
            "on", "enable", "true", "1" -> turnOn(context)?.let { return fail(context, it) }
            "off", "disable", "false", "0" -> KojikiWgGlobal.turnOff(context, "by intent")
            "toggle" ->
                if (enabled) KojikiWgGlobal.turnOff(context, "by intent")
                else turnOn(context)?.let { return fail(context, it) }
            "direct" -> {
                if (!enabled) return fail(context, "global WireGuard is off")
                KojikiWgGlobal.goDirect(context, "by intent")
            }
            "back" -> KojikiWgGlobal.back(context, "by intent")?.let { return fail(context, it) }
            else -> return fail(context, "bad state '$s' (on|off|toggle|direct|back)")
        }
        val state = KojikiWgGlobal.state().name.lowercase()
        val name = KojikiWgGlobal.currentName()
        toast(context, "Global WireGuard: ${state.uppercase()}" + if (name.isEmpty()) "" else " · $name")
        return "OK:$state:$name"
    }

    // already on: only come back from "direct", never pick another profile
    private suspend fun turnOn(context: Context): String? =
        if (KojikiWgGlobal.enabled()) KojikiWgGlobal.back(context, "by intent")
        else KojikiWgGlobal.turnOn(context, "by intent")

    private fun resolve(context: Context, arg: String): Int? {
        arg.toIntOrNull()?.let { id -> WireguardManager.getConfigFilesById(id)?.let { return it.id } }
        return WireguardManager.getAllMappings().firstOrNull { it.name.equals(arg, ignoreCase = true) }?.id
            ?: KojikiWgTree.aliasId(context, arg)
    }

    private suspend fun fail(context: Context, why: String): String {
        Logger.w(LOG_TAG_PROXY, "$TAG: $why")
        toast(context, "SET_WG_GLOBAL: $why")
        return "ERROR:$why"
    }

    private suspend fun toast(context: Context, msg: String) {
        withContext(Dispatchers.Main) { Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
    }
}
