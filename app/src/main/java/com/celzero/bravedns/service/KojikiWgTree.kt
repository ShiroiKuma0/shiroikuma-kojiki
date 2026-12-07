/*
 * Fork (白い熊 考直): the arrangement of the WireGuard profiles in groups and subgroups.
 */
package com.celzero.bravedns.service

import android.content.Context
import com.celzero.bravedns.database.WgConfigFiles
import org.json.JSONArray
import org.json.JSONObject

/**
 * The WireGuard page (Advanced) shows the profiles as a tree: groups, subgroups, profiles
 * (白い熊, 2026-12-08). The tree is display only — which profile an app uses first is KojikiWgOrder.
 *
 * Stored in prefs "kojiki_wg_tree" as one JSON text: every group with its name, its fold state and
 * its children in order ("g:<group id>" or "p:<profile id>"); the top level is the group with the
 * empty id. A profile that stands nowhere is shown at the end of the top level, so a new import
 * lands there. A child naming a profile that no longer exists is skipped, never pruned here: an
 * import deletes every profile before it adds them again.
 */
object KojikiWgTree {
    private const val PREFS = "kojiki_wg_tree"
    private const val KEY = "tree"
    const val ROOT = ""

    class Group(val id: String, var name: String, var folded: Boolean = true, val kids: MutableList<String> = ArrayList())

    sealed class Row {
        abstract val key: String
        abstract val depth: Int
    }

    data class GroupRow(
        val id: String, val name: String, override val depth: Int, val folded: Boolean,
        val on: Int, val total: Int
    ) : Row() {
        override val key get() = gKey(id)
    }

    data class ProfileRow(val cfg: WgConfigFiles, override val depth: Int) : Row() {
        override val key get() = pKey(cfg.id)
    }

    data class FooterRow(override val depth: Int = 0) : Row() {
        override val key get() = "footer"
    }

    private val groups = LinkedHashMap<String, Group>()
    private val aliases = HashMap<String, Int>() // a name a profile had before we renamed it → its id
    private var loaded = false

    fun gKey(id: String) = "g:$id"
    fun pKey(id: Int) = "p:$id"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    private fun load(context: Context) {
        if (loaded) return
        loaded = true
        groups.clear()
        aliases.clear()
        try {
            val text = prefs(context).getString(KEY, null)
            if (text != null) read(JSONObject(text))
        } catch (_: Exception) {
            groups.clear()
        }
        if (!groups.containsKey(ROOT)) groups[ROOT] = Group(ROOT, "", false)
    }

    private fun read(o: JSONObject) {
        val a = o.optJSONArray("groups") ?: JSONArray()
        for (i in 0 until a.length()) {
            val g = a.optJSONObject(i) ?: continue
            val kids = g.optJSONArray("kids") ?: JSONArray()
            groups[g.optString("id")] =
                Group(
                    g.optString("id"), g.optString("name"), g.optBoolean("folded", true),
                    (0 until kids.length()).map { kids.optString(it) }.filter { it.isNotBlank() }.toMutableList())
        }
        val al = o.optJSONObject("aliases")
        if (al != null) for (k in al.keys()) aliases[k] = al.optInt(k)
    }

    private fun write(): JSONObject {
        val a = JSONArray()
        for (g in groups.values) {
            a.put(JSONObject().put("id", g.id).put("name", g.name).put("folded", g.folded).put("kids", JSONArray(g.kids)))
        }
        val al = JSONObject()
        for ((k, v) in aliases) al.put(k, v)
        return JSONObject().put("groups", a).put("aliases", al)
    }

    private fun save(context: Context) {
        prefs(context).edit().putString(KEY, write().toString()).apply()
    }

    private fun root(): Group = groups.getOrPut(ROOT) { Group(ROOT, "", false) }

    private fun parentOfKey(key: String): Group? = groups.values.firstOrNull { it.kids.contains(key) }

    /** Every profile id under the group, subgroups included, in order. */
    @Synchronized
    fun profilesUnder(context: Context, groupId: String): List<Int> {
        load(context)
        val out = ArrayList<Int>()
        fun walk(g: Group, seen: HashSet<String>) {
            if (!seen.add(g.id)) return
            for (k in g.kids) {
                if (k.startsWith("p:")) k.substring(2).toIntOrNull()?.let { out.add(it) }
                else groups[k.substring(2)]?.let { walk(it, seen) }
            }
        }
        groups[groupId]?.let { walk(it, HashSet()) }
        return out
    }

    /** The rows of the page for these profiles: folded groups hide what is under them. */
    @Synchronized
    fun rows(context: Context, configs: List<WgConfigFiles>): List<Row> {
        load(context)
        val byId = configs.associateBy { it.id }
        val placed = HashSet<Int>()
        for (g in groups.values) for (k in g.kids) if (k.startsWith("p:")) k.substring(2).toIntOrNull()?.let { placed.add(it) }
        // a profile that stands nowhere: the end of the top level, in the order of its name
        val fresh = configs.filter { !placed.contains(it.id) }.sortedBy { it.name.lowercase() }
        if (fresh.isNotEmpty()) {
            for (c in fresh) root().kids.add(pKey(c.id))
            save(context)
        }
        val out = ArrayList<Row>()
        fun count(g: Group, seen: HashSet<String>): Pair<Int, Int> {
            if (!seen.add(g.id)) return 0 to 0
            var on = 0
            var total = 0
            for (k in g.kids) {
                if (k.startsWith("p:")) {
                    val c = byId[k.substring(2).toIntOrNull()] ?: continue
                    total++
                    if (c.isActive) on++
                } else {
                    val (a, b) = count(groups[k.substring(2)] ?: continue, seen)
                    on += a
                    total += b
                }
            }
            return on to total
        }
        fun walk(g: Group, depth: Int, seen: HashSet<String>) {
            if (!seen.add(g.id)) return
            for (k in g.kids) {
                if (k.startsWith("p:")) {
                    val c = byId[k.substring(2).toIntOrNull()] ?: continue
                    out.add(ProfileRow(c, depth))
                } else {
                    val sub = groups[k.substring(2)] ?: continue
                    val (on, total) = count(sub, HashSet())
                    out.add(GroupRow(sub.id, sub.name, depth, sub.folded, on, total))
                    if (!sub.folded) walk(sub, depth + 1, seen)
                }
            }
        }
        walk(root(), 0, HashSet())
        out.add(FooterRow())
        return out
    }

    @Synchronized
    fun setFolded(context: Context, groupId: String, folded: Boolean) {
        load(context)
        val g = groups[groupId] ?: return
        if (g.folded == folded) return
        g.folded = folded
        save(context)
    }

    @Synchronized
    fun newGroup(context: Context, parentId: String, name: String, folded: Boolean = true): String {
        load(context)
        var n = groups.size
        var id: String
        do { id = "g${n++}" } while (groups.containsKey(id))
        groups[id] = Group(id, name.trim(), folded)
        (groups[parentId] ?: root()).kids.add(gKey(id))
        save(context)
        return id
    }

    @Synchronized
    fun rename(context: Context, groupId: String, name: String) {
        load(context)
        groups[groupId]?.name = name.trim()
        save(context)
    }

    fun nameOf(context: Context, groupId: String): String {
        load(context)
        return groups[groupId]?.name.orEmpty()
    }

    /** The group goes; what was in it takes its place one level up. */
    @Synchronized
    fun deleteGroup(context: Context, groupId: String) {
        load(context)
        if (groupId == ROOT) return
        val g = groups[groupId] ?: return
        val parent = parentOfKey(gKey(groupId)) ?: root()
        val at = parent.kids.indexOf(gKey(groupId)).let { if (it < 0) parent.kids.size else it }
        parent.kids.remove(gKey(groupId))
        parent.kids.addAll(at.coerceAtMost(parent.kids.size), g.kids)
        groups.remove(groupId)
        save(context)
    }

    private fun inside(groupId: String, maybeAncestor: String): Boolean {
        var cur: String? = groupId
        var guard = 0
        while (cur != null && cur != ROOT && guard++ < 64) {
            if (cur == maybeAncestor) return true
            cur = parentOfKey(gKey(cur))?.id
        }
        return false
    }

    /**
     * Put [key] into [parentId], right after [afterKey] (null = first). A group is never put into
     * itself or into something under it.
     */
    @Synchronized
    fun place(context: Context, key: String, parentId: String, afterKey: String?): Boolean {
        load(context)
        val target = groups[parentId] ?: return false
        if (key.startsWith("g:")) {
            val gid = key.substring(2)
            if (gid == parentId || (parentId != ROOT && inside(parentId, gid))) return false
        }
        for (g in groups.values) g.kids.remove(key)
        val at = if (afterKey == null) 0 else target.kids.indexOf(afterKey) + 1
        target.kids.add(at.coerceIn(0, target.kids.size), key)
        save(context)
        return true
    }

    /** The id of the group [key] stands in; the top level when it stands nowhere. */
    @Synchronized
    fun parentIdOf(context: Context, key: String): String {
        load(context)
        return parentOfKey(key)?.id ?: ROOT
    }

    /** Put [key] at the end of [parentId]. */
    @Synchronized
    fun placeLast(context: Context, key: String, parentId: String): Boolean {
        load(context)
        val target = groups[parentId] ?: return false
        return place(context, key, parentId, target.kids.lastOrNull { it != key })
    }

    /** True when [groupId] is [maybeAncestor] or stands somewhere under it. */
    @Synchronized
    fun isUnder(context: Context, groupId: String, maybeAncestor: String): Boolean {
        load(context)
        return inside(groupId, maybeAncestor)
    }

    /** Put the profiles at the end of the group, in the order given. */
    @Synchronized
    fun moveProfiles(context: Context, ids: List<Int>, parentId: String) {
        load(context)
        val target = groups[parentId] ?: return
        for (id in ids) {
            for (g in groups.values) g.kids.remove(pKey(id))
            target.kids.add(pKey(id))
        }
        save(context)
    }

    /** Every group as (id, "IVPN › 欧州"), the top level first, for a "move to" list. */
    @Synchronized
    fun groupPaths(context: Context): List<Pair<String, String>> {
        load(context)
        val out = ArrayList<Pair<String, String>>()
        fun walk(g: Group, path: String, seen: HashSet<String>) {
            if (!seen.add(g.id)) return
            for (k in g.kids) {
                if (!k.startsWith("g:")) continue
                val sub = groups[k.substring(2)] ?: continue
                val p = if (path.isEmpty()) sub.name else "$path › ${sub.name}"
                out.add(sub.id to p)
                walk(sub, p, seen)
            }
        }
        walk(root(), "", HashSet())
        return out
    }

    /** The names of the groups a profile stands in, outermost first. */
    @Synchronized
    fun pathOf(context: Context, profileId: Int): List<String> {
        load(context)
        val out = ArrayList<String>()
        var g = parentOfKey(pKey(profileId))
        var guard = 0
        while (g != null && g.id != ROOT && guard++ < 64) {
            out.add(0, g.name)
            g = parentOfKey(gKey(g.id))
        }
        return out
    }

    /** The profile's place when the whole tree is read from the top; Int.MAX_VALUE = it stands nowhere yet. */
    @Synchronized
    fun placeOf(context: Context, profileId: Int): Int {
        load(context)
        var n = 0
        var found = Int.MAX_VALUE
        fun walk(g: Group, seen: HashSet<String>) {
            if (!seen.add(g.id)) return
            for (k in g.kids) {
                if (found != Int.MAX_VALUE) return
                if (k.startsWith("p:")) {
                    if (k == pKey(profileId)) { found = n; return }
                    n++
                } else groups[k.substring(2)]?.let { walk(it, seen) }
            }
        }
        walk(root(), HashSet())
        return found
    }

    @Synchronized
    fun forget(context: Context, profileId: Int) {
        load(context)
        var changed = false
        for (g in groups.values) if (g.kids.remove(pKey(profileId))) changed = true
        if (aliases.values.remove(profileId)) changed = true
        if (changed) save(context)
    }

    // ---- an old name of a renamed profile ---------------------------------------------------------

    @Synchronized
    fun addAlias(context: Context, oldName: String, profileId: Int) {
        load(context)
        aliases[oldName.lowercase()] = profileId
        save(context)
    }

    /** The profile that used to carry this name, for an intent that still says the old one. */
    @Synchronized
    fun aliasId(context: Context, name: String): Int? {
        load(context)
        return aliases[name.lowercase()]
    }

    // ---- export / import --------------------------------------------------------------------------

    /** The tree as it is stored; the profile ids in it are this phone's ([import] maps them). */
    @Synchronized
    fun export(context: Context): JSONObject {
        load(context)
        return write()
    }

    /** Take an exported tree; [idMap] says which id a profile of the export has here. */
    @Synchronized
    fun import(context: Context, o: JSONObject?, idMap: Map<Int, Int>) {
        if (o == null) return
        load(context)
        groups.clear()
        aliases.clear()
        try {
            read(o)
        } catch (_: Exception) {
            groups.clear()
        }
        if (!groups.containsKey(ROOT)) groups[ROOT] = Group(ROOT, "", false)
        for (g in groups.values) {
            val mapped = g.kids.mapNotNull { k ->
                if (!k.startsWith("p:")) k
                else idMap[k.substring(2).toIntOrNull()]?.let { pKey(it) }
            }
            g.kids.clear()
            g.kids.addAll(mapped)
        }
        val al = aliases.mapNotNull { (k, v) -> idMap[v]?.let { k to it } }
        aliases.clear()
        aliases.putAll(al)
        save(context)
    }

    @Synchronized
    fun isEmpty(context: Context): Boolean {
        load(context)
        return groups.size <= 1
    }
}
