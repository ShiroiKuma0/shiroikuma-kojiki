/*
 * Copyright 2026 RethinkDNS and its authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.celzero.bravedns.customui

import android.system.Os
import android.system.OsConstants
import java.io.Closeable
import java.io.File
import java.util.BitSet
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * Fork (白い熊 考直): one search of a directory and all directories below it — walked once, filtered
 * many times (after 白い熊 書類管理's `SkSearchSession`). The names are kept in memory while the search is
 * open; every further key and every filter goes over that list, and results come while the walk is
 * still running. The query is read by [SkTagQuery].
 *
 * [onFound] and [onTags] are called on the filter thread.
 */
class KojikiFileSearch(
    private val root: File,
    private val hidden: Boolean,
    private val tagList: () -> List<SkTag>,
    private val onTags: (AllTags) -> Unit,
    private val onFound: (Found) -> Unit
) : Closeable {

    /** What is looked for: the text, how it is read, the filters that are on, the order of the results. */
    data class Spec(val query: String, val regex: Boolean, val chips: Set<String>, val order: KojikiFiles.Order)

    /** The results, by directory, and what was found, counted. */
    class Found(
        val spec: Spec,
        val groups: List<Pair<String, List<KojikiFiles.Entry>>>,
        val found: Int,
        val total: Int,
        val done: Boolean,
        /** Why nothing can be found: a regular expression that cannot be read. */
        val error: String?,
        /** Counted before a kind narrows the results: the shares of the bar. */
        val kinds: Map<KojikiFiles.Kind, Int>,
        val codes: List<Pair<String, Int>>,
        val years: List<Pair<String, Int>>,
        val tags: List<Pair<String, Int>>,
        val untagged: Int
    )

    /** The tags of all names walked, whatever is looked for: the most used first. */
    class AllTags(
        val list: List<SkTag>,
        val codes: List<Pair<String, Int>>,
        val years: List<Pair<String, Int>>,
        val words: List<Pair<String, Int>>
    )

    companion object {
        const val KIND = "k:"
        const val TAG = "t:"
        const val UNTAGGED = "u"
        private const val WAKE_MS = 400L
        private val NEVER = setOf("/proc", "/sys", "/dev")
    }

    private val lock = Any()

    // the walked tree, appended to by the walk under the lock
    private val directories = ArrayList<String>()
    private val names = ArrayList<String>()
    private var parents = IntArray(1024)
    private val isDirectory = BitSet()
    private var walked = false

    @Volatile private var closed = false
    @Volatile private var wanted = 0

    // everything below belongs to the filter thread
    private val filter = Executors.newSingleThreadExecutor()
    private var running = -1
    private var spec: Spec? = null
    private var query: SkTagQuery? = null
    private var tagChips = emptyList<String>()
    private var kindChips = emptySet<String>()
    private var untaggedChip = false
    private var scanned = 0
    private val found = LinkedHashMap<Int, ArrayList<KojikiFiles.Entry>>()
    private var foundCount = 0
    private var counts = SkTagCounts()
    private val kindCounts = IntArray(KojikiFiles.Kind.entries.size)
    private var allCounts = SkTagCounts()
    private var counted = 0
    private var countDone = false

    init {
        Thread({ walk() }, "kojiki-file-walk").start()
    }

    /** Look for [spec] from now on; null = nothing is looked for, only the tags are counted. */
    fun look(spec: Spec?) {
        val id = ++wanted
        run {
            this.spec = spec
            query = spec?.let { SkTagQuery.parse(it.query, it.regex, tagList()) }
            tagChips = spec?.chips.orEmpty().filter { it.startsWith(TAG) }.map { SkTags.fold(it.substring(TAG.length)) }
            kindChips = spec?.chips.orEmpty().filter { it.startsWith(KIND) }.toSet()
            untaggedChip = UNTAGGED in spec?.chips.orEmpty()
            running = id
            scanned = 0
            found.clear()
            foundCount = 0
            counts = SkTagCounts()
            kindCounts.fill(0)
            advance()
        }
    }

    override fun close() {
        closed = true
        filter.shutdownNow()
    }

    private fun run(block: () -> Unit) {
        if (closed) return
        try {
            filter.execute { if (!closed) block() }
        } catch (_: RejectedExecutionException) {
            // closed in between
        }
    }

    private fun walk() {
        val todo = ArrayDeque<File>()
        todo.addLast(root)
        var last = System.currentTimeMillis()
        while (!closed) {
            val at = todo.removeLastOrNull() ?: break
            val files = at.listFiles() ?: continue
            files.sortWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            val inside = files.filter { hidden || !it.name.startsWith(".") }.map { it to it.isDirectory }
            synchronized(lock) {
                directories.add(at.path)
                val number = directories.size - 1
                for ((f, isDir) in inside) {
                    if (names.size == parents.size) parents = parents.copyOf(parents.size * 2)
                    parents[names.size] = number
                    if (isDir) isDirectory.set(names.size)
                    names.add(f.name)
                }
            }
            // the last one first onto the stack, so that the first is walked first
            for ((f, isDir) in inside.asReversed()) if (isDir && f.path !in NEVER && !isLink(f)) todo.addLast(f)
            val now = System.currentTimeMillis()
            if (now - last > WAKE_MS) {
                last = now
                run { advance() }
            }
        }
        synchronized(lock) { walked = true }
        run { advance() }
    }

    /** A link may lead back up and make the walk endless; it is found by its name and not entered. */
    private fun isLink(f: File): Boolean =
        try { OsConstants.S_ISLNK(Os.lstat(f.path).st_mode) } catch (_: Exception) { false }

    /** Filter the names that came since the last time, and hand over what there is. */
    private fun advance() {
        countTags()
        val spec = spec ?: return
        val query = query ?: return
        // a newer search is waiting: it starts over anyway
        if (running != wanted) return
        val newNames: List<String>
        val newParents: IntArray
        val newDirs: BitSet
        val dirs: List<String>
        val done: Boolean
        synchronized(lock) {
            newNames = names.subList(scanned, names.size).toList()
            newParents = parents.copyOfRange(scanned, names.size)
            newDirs = isDirectory.get(scanned, maxOf(scanned, names.size))
            dirs = directories.toList()
            done = walked
        }
        for (i in newNames.indices) {
            if (i and 0x3FF == 0 && (running != wanted || closed)) return
            val name = newNames[i]
            if (!query.matchesName(name)) continue
            val facts = SkNameFacts(name)
            if (untaggedChip && facts.parts.tags.isNotEmpty()) continue
            if (!tagChips.all { facts.hasTag(it) }) continue
            val parent = newParents[i]
            val entry = KojikiFiles.Entry(dirs[parent].trimEnd('/') + "/" + name, name, newDirs.get(i))
            val kind = entry.kind
            ++kindCounts[kind.ordinal]
            if (kindChips.isNotEmpty() && KIND + kind.name !in kindChips) continue
            found.getOrPut(parent) { ArrayList() } += entry
            ++foundCount
            counts.add(facts.parts, true)
        }
        scanned += newNames.size
        val sorter = KojikiFiles.comparator(spec.order)
        val groups = found.entries.sortedBy { it.key }.map { (d, list) -> dirs[d] to list.sortedWith(sorter) }
        if (closed || running != wanted) return
        onFound(
            Found(
                spec, groups, foundCount, scanned, done, query.error,
                KojikiFiles.Kind.entries.associateWith { kindCounts[it.ordinal] }.filterValues { it > 0 },
                SkTagCounts.sorted(counts.codes), SkTagCounts.sorted(counts.years), SkTagCounts.sorted(counts.words),
                counts.untagged))
    }

    private fun countTags() {
        if (countDone) return
        val newNames: List<String>
        synchronized(lock) {
            newNames = names.subList(counted, names.size).toList()
            countDone = walked
        }
        counted += newNames.size
        for (name in newNames) if (name.contains(SkTags.SEPARATOR)) allCounts.add(SkTagName.split(name), true)
        onTags(
            AllTags(
                tagList(), SkTagCounts.sorted(allCounts.codes), SkTagCounts.sorted(allCounts.years),
                SkTagCounts.sorted(allCounts.words)))
    }
}
