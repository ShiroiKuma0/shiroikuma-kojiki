package com.celzero.bravedns.service

import android.content.Context
import com.celzero.bravedns.customui.KojikiDiag
import com.celzero.bravedns.database.ConnectionTrackerDAO
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Writes the connection log of one app and one time window to a tab-separated file in the
 * diagnostics directory (`conns_<package>_<stamp>.txt`), so it can be read with adb — the Logs
 * screens have no export and the database is private (a release build refuses `run-as`).
 * Started by the intent `KOJIKI_CONN_EXPORT` (`KojikiGuardReceiver`, the automation gate).
 * Read-only: nothing is changed. 白い熊, 2026-12-14 (Jami's delivery fault).
 */
object KojikiConnExport {

    /** @return the file written, or an error text beginning with "error:". */
    suspend fun export(
        context: Context, dao: ConnectionTrackerDAO, pkg: String, fromMs: Long, toMs: Long, limit: Int
    ): String {
        val uid = try {
            context.packageManager.getPackageUid(pkg, 0)
        } catch (e: Exception) {
            return "error: unknown package $pkg"
        }
        val dir = KojikiDiag.directory() ?: return "error: no diagnostics directory"
        val rows = dao.getConnectionsInWindowForUid(fromMs, toMs, uid, limit).sortedBy { it.timeStamp }
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS XXX", Locale.US)
            .apply { timeZone = TimeZone.getDefault() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val out = File(dir, "conns_${pkg}_$stamp.txt")
        out.bufferedWriter().use { w ->
            w.write("# uid $uid, ${fmt.format(Date(fromMs))} – ${fmt.format(Date(toMs))}, ${rows.size} row(s)\n")
            w.write("time\tblocked\trule\tip\tport\tproto\tdns\tproxy\trpid\tmessage\tconnType\tdownB\tupB\tdurS\tsynackMs\tconnId\n")
            for (c in rows) {
                w.write(
                    listOf(
                        fmt.format(Date(c.timeStamp)), c.isBlocked, c.blockedByRule, c.ipAddress,
                        c.port, c.protocol, c.dnsQuery ?: "", c.proxyDetails, c.rpid, c.message,
                        c.connType, c.downloadBytes, c.uploadBytes, c.duration, c.synack, c.connId
                    ).joinToString("\t") { it.toString().replace('\t', ' ').replace('\n', ' ') } + "\n"
                )
            }
        }
        return out.absolutePath
    }
}
