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

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.result.ActivityResultCaller
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.LifecycleOwner
import com.celzero.bravedns.R
import com.celzero.bravedns.util.Utilities
import java.io.File

/**
 * Fork (白い熊 考直): how a screen asks for a file or a directory — the one file dialog
 * ([KojikiFileDialog]), and Android's own picker only where the access to all files is missing, so
 * that the action never fails.
 *
 * Made like an activity-result launcher: in a field of an activity, or in `onCreate` of a fragment.
 * The answer is an address: `file:` from the dialog, `content:` from the picker. It arrives also
 * when the screen was rebuilt in between (a fold, a turn). Nothing arrives after a Cancel.
 */
class KojikiFileAsk private constructor(
    private val host: Host,
    private val key: String,
    private val form: KojikiFiles.Form,
    private val purpose: Int,
    private val mimes: List<String>,
    private val endings: List<String>,
    onResult: (Uri) -> Unit
) {
    private class Host(
        val caller: ActivityResultCaller,
        val owner: LifecycleOwner,
        val context: () -> Context,
        val fragments: () -> FragmentManager
    )

    private val tree: ActivityResultLauncher<Uri?>?
    private val open: ActivityResultLauncher<Array<String>>?
    private val create: ActivityResultLauncher<String>?

    init {
        val answer: (Uri?) -> Unit = { if (it != null) onResult(it) }
        val c = host.caller
        tree = if (form == KojikiFiles.Form.DIRECTORY) c.registerForActivityResult(ActivityResultContracts.OpenDocumentTree(), answer) else null
        open = if (form == KojikiFiles.Form.OPEN) c.registerForActivityResult(ActivityResultContracts.OpenDocument(), answer) else null
        create =
            if (form == KojikiFiles.Form.SAVE) {
                c.registerForActivityResult(ActivityResultContracts.CreateDocument(mimes.firstOrNull() ?: "application/octet-stream"), answer)
            } else null
        host.fragments().setFragmentResultListener(key, host.owner) { _, b ->
            b.getStringArrayList(KojikiFileDialog.RESULT_PATHS)?.firstOrNull()?.let { onResult(Uri.fromFile(File(it))) }
        }
    }

    /** Ask. [name] is the name offered when saving; [start] a path, or empty for the directory used last. */
    fun launch(name: String = "", start: String = "") {
        if (KojikiFiles.allFiles()) {
            KojikiFileDialog.show(host.fragments(), key, form, host.context().getString(purpose), mimes, endings, name, start)
            return
        }
        try {
            tree?.launch(null)
            open?.launch(if (mimes.isEmpty()) arrayOf("*/*") else mimes.toTypedArray())
            create?.launch(name)
        } catch (_: Exception) {
            val c = host.context()
            Utilities.showToastUiCentered(c, c.getString(R.string.kojiki_fd_no_picker), Toast.LENGTH_LONG)
        }
    }

    companion object {
        private fun host(a: FragmentActivity) = Host(a, a, { a }, { a.supportFragmentManager })
        private fun host(f: Fragment) = Host(f, f, { f.requireContext() }, { f.childFragmentManager })

        fun directory(a: FragmentActivity, key: String, purpose: Int, onResult: (Uri) -> Unit) =
            KojikiFileAsk(host(a), key, KojikiFiles.Form.DIRECTORY, purpose, emptyList(), emptyList(), onResult)

        fun directory(f: Fragment, key: String, purpose: Int, onResult: (Uri) -> Unit) =
            KojikiFileAsk(host(f), key, KojikiFiles.Form.DIRECTORY, purpose, emptyList(), emptyList(), onResult)

        /** [endings] decide in the dialog which files can be taken; without them, [mimes] do. */
        fun open(a: FragmentActivity, key: String, purpose: Int, mimes: List<String>, endings: List<String>, onResult: (Uri) -> Unit) =
            KojikiFileAsk(host(a), key, KojikiFiles.Form.OPEN, purpose, mimes, endings, onResult)

        fun open(f: Fragment, key: String, purpose: Int, mimes: List<String>, endings: List<String>, onResult: (Uri) -> Unit) =
            KojikiFileAsk(host(f), key, KojikiFiles.Form.OPEN, purpose, mimes, endings, onResult)

        fun save(a: FragmentActivity, key: String, purpose: Int, mime: String, onResult: (Uri) -> Unit) =
            KojikiFileAsk(host(a), key, KojikiFiles.Form.SAVE, purpose, listOf(mime), emptyList(), onResult)

        fun save(f: Fragment, key: String, purpose: Int, mime: String, onResult: (Uri) -> Unit) =
            KojikiFileAsk(host(f), key, KojikiFiles.Form.SAVE, purpose, listOf(mime), emptyList(), onResult)
    }
}
