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

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentDialog
import androidx.activity.addCallback
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.setFragmentResult
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.celzero.bravedns.R
import com.google.android.flexbox.FlexWrap
import com.google.android.flexbox.FlexboxLayout
import com.google.android.flexbox.JustifyContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Fork (白い熊 考直): **the one file dialog** — black-yellow skill, "File dialog — one for every disk
 * operation" (2026-12-31): saving a file, choosing a directory, opening one or several files. A screen
 * asks through [KojikiFileAsk], never by itself.
 *
 * Almost the whole screen: 10 dp inside the bars, the cutout and the keyboard, the app behind dimmed. From
 * the top: head (ring, title, what it is for) · tools (search, order, look, hidden ones) · the search,
 * while there is one · path · storage bar · the list in its own box · the name, when saving · Cancel and
 * the operation. With little room the head and the storage bar step aside, then the tools.
 *
 * The parts: [KojikiFiles] the disk and the settings, [KojikiFileList] the entries, [KojikiFileSearchBar] and
 * [KojikiFileSearch] the search. Colours are the roles `file_*`. The views are built in code under a plain
 * platform theme: the app's own gives every view `fitsSystemWindows`.
 */
class KojikiFileDialog : DialogFragment(), KojikiFileList.Host, KojikiFileSearchBar.Host {

    companion object {
        const val RESULT_PATHS = "paths"
        private const val TAG = "kojiki_file_dialog"
        private const val KEY = "key"
        private const val FORM = "form"
        private const val PURPOSE = "purpose"
        private const val MIMES = "mimes"
        private const val ENDINGS = "endings"
        private const val NAME = "name"
        private const val START = "start"
        private const val HERE = "here"
        private const val MARKED = "marked"
        private const val SEARCHING = "searching"
        private const val QUERY = "query"
        private const val REGEX = "regex"
        private const val CHIPS = "chips"
        private const val CHIPS_MOST = 80

        fun show(
            fm: FragmentManager, key: String, form: KojikiFiles.Form, purpose: String, mimes: List<String>,
            endings: List<String>, name: String, start: String
        ) {
            if (fm.isStateSaved || fm.findFragmentByTag(TAG) != null) return
            KojikiFileDialog().apply {
                arguments = bundleOf(
                    KEY to key, FORM to form.name, PURPOSE to purpose, MIMES to ArrayList(mimes),
                    ENDINGS to ArrayList(endings), NAME to name, START to start)
            }.show(fm, TAG)
        }
    }

    // ---- what is asked, and where it stands ----------------------------------------------------

    override val form: KojikiFiles.Form by lazy { KojikiFiles.Form.valueOf(requireArguments().getString(FORM)!!) }
    private val opening get() = form == KojikiFiles.Form.OPEN || form == KojikiFiles.Form.OPEN_SEVERAL
    private val mimes by lazy { requireArguments().getStringArrayList(MIMES).orEmpty() }
    private val endings by lazy { requireArguments().getStringArrayList(ENDINGS).orEmpty() }
    private val group by lazy { KojikiFiles.group(form, KojikiFiles.onlyPictures(mimes)) }

    private lateinit var here: File
    private var entries: List<KojikiFiles.Entry>? = null
    private var readable = true
    private var storage: KojikiFiles.Storage? = null
    private var places: List<KojikiFiles.Place> = emptyList()
    private val marked = LinkedHashSet<String>()
    private var hidden = false
    private var order = KojikiFiles.Order.NAME
    private var look = KojikiFiles.Look.COLUMNS
    private var searching = false
    private var search: KojikiFileSearch? = null
    private var found: KojikiFileSearch.Found? = null
    private var chips: Set<String> = emptySet()
    private var reading: Job? = null

    // ---- views ---------------------------------------------------------------------------------

    private lateinit var ctx: Context
    private lateinit var root: FrameLayout
    private lateinit var panel: LinearLayout
    private lateinit var head: View
    private lateinit var headLine: View
    private lateinit var body: FrameLayout
    private lateinit var tools: LinearLayout
    private lateinit var searchTool: ImageView
    private lateinit var orderTool: ImageView
    private lateinit var lookTool: ImageView
    private lateinit var hiddenTool: ImageView
    private lateinit var searchBar: KojikiFileSearchBar
    private lateinit var pathBox: LinearLayout
    private lateinit var storageBox: LinearLayout
    private lateinit var filterHost: FrameLayout
    private lateinit var filterScroll: ScrollView
    private var filters: KojikiFilterHead? = null
    private lateinit var listBox: LinearLayout
    private lateinit var count: TextView
    private lateinit var headPill: TextView
    private lateinit var says: TextView
    private lateinit var listFrame: FrameLayout
    private lateinit var list: RecyclerView
    private lateinit var grid: GridLayoutManager
    private lateinit var adapter: KojikiFileList
    private lateinit var overlay: FrameLayout
    private var nameLabel: View? = null
    private var nameEdit: EditText? = null
    private lateinit var main: TextView
    private var keyboard = false

    private enum class Layer { NONE, MENU, INFO, TAGS }
    private var layer = Layer.NONE

    private fun dp(v: Float) = KojikiLook.dp(ctx, v)
    private fun color(role: String) = KojikiRoles.color(ctx, role)
    private fun text(s: CharSequence, sp: Float, role: String, bold: Boolean = false) = KojikiLook.text(ctx, s, sp, color(role), bold)

    private fun box(frame: String, width: Float, radius: Float) = GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat()
        setColor(color("file_ground"))
        setStroke(dp(width), color(frame))
    }

    // ---- the fragment --------------------------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c = requireContext()
        val start = savedInstanceState?.getString(HERE) ?: requireArguments().getString(START).orEmpty().ifBlank { KojikiFiles.last(c) }
        here = KojikiFiles.startIn(start)
        hidden = KojikiFiles.hidden(c)
        order = KojikiFiles.order(c)
        look = KojikiFiles.look(c, group)
        savedInstanceState?.let {
            marked += it.getStringArrayList(MARKED).orEmpty()
            searching = it.getBoolean(SEARCHING)
            chips = it.getStringArrayList(CHIPS).orEmpty().toSet()
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        ComponentDialog(requireContext(), android.R.style.Theme_Material_NoActionBar).apply {
            setCanceledOnTouchOutside(false)
            // an open menu or panel is closed first, then the dialog
            onBackPressedDispatcher.addCallback(this) { if (!closeLayer()) dismissAllowingStateLoss() }
            window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                setDimAmount(0f)
                WindowCompat.setDecorFitsSystemWindows(this, false)
                addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                @Suppress("DEPRECATION")
                statusBarColor = Color.TRANSPARENT
                @Suppress("DEPRECATION")
                navigationBarColor = Color.TRANSPARENT
                @Suppress("DEPRECATION")
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    attributes = attributes.apply {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
            }
        }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(MATCH_PARENT, MATCH_PARENT)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        ctx = ContextThemeWrapper(requireContext(), android.R.style.Theme_Material_NoActionBar)
        root = FrameLayout(ctx)
        root.setBackgroundColor(KojikiRoles.al(color("file_surround"), 0.7f))
        root.isClickable = true // a tap beside the panel does nothing
        panel = KojikiLook.column(ctx)
        panel.background = box("file_frame", 3f, 24f)
        panel.setPaddingRelative(dp(3f), dp(3f), dp(3f), dp(3f))
        root.addView(panel, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { setMargins(dp(10f), dp(10f), dp(10f), dp(10f)) })
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val i = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            keyboard = insets.isVisible(WindowInsetsCompat.Type.ime())
            v.setPadding(i.left, i.top, i.right, i.bottom)
            v.post { room() }
            WindowInsetsCompat.CONSUMED
        }

        buildHead()
        body = FrameLayout(ctx)
        val column = KojikiLook.column(ctx)
        buildTools(column)
        searchBar = KojikiFileSearchBar(ctx, this)
        searchBar.visibility = View.GONE
        column.addView(searchBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        pathBox = KojikiLook.line(ctx).apply {
            background = box("file_box_frame", 1.25f, 14f)
            setOnLongClickListener { askPath(); true }
        }
        column.addView(pathBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { marginStart = dp(14f); marginEnd = dp(14f) })
        storageBox = KojikiLook.column(ctx).apply { setPaddingRelative(dp(18f), dp(8f), dp(18f), 0) }
        column.addView(storageBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        buildFilters(column)
        buildList(column)
        if (form == KojikiFiles.Form.SAVE) buildName(column, savedInstanceState?.getString(NAME) ?: requireArguments().getString(NAME).orEmpty())
        buildFoot(column)
        body.addView(column, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        overlay = FrameLayout(ctx).apply { visibility = View.GONE }
        body.addView(overlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        panel.addView(body, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        panel.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) panel.post { room() }
        }
        // what is open keeps to its place when the lines above it change
        column.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> if (layer == Layer.INFO || layer == Layer.TAGS) overlay.post { placePanel() } }

        updateTools()
        if (searching) {
            searchBar.visibility = View.VISIBLE
            searchBar.begin(savedInstanceState?.getString(QUERY).orEmpty(), savedInstanceState?.getBoolean(REGEX) ?: false)
            openSearch()
        }
        read()
        return root
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(HERE, here.path)
        outState.putStringArrayList(MARKED, ArrayList(marked))
        outState.putBoolean(SEARCHING, searching)
        outState.putStringArrayList(CHIPS, ArrayList(chips))
        if (::searchBar.isInitialized) {
            outState.putString(QUERY, searchBar.query)
            outState.putBoolean(REGEX, searchBar.regex)
            nameEdit?.let { outState.putString(NAME, it.text.toString()) }
        }
    }

    override fun onDestroyView() {
        search?.close()
        search = null
        super.onDestroyView()
    }

    // ---- building ------------------------------------------------------------------------------

    private fun iconOfForm(): Pair<Int, String> = when (form) {
        KojikiFiles.Form.DIRECTORY -> R.drawable.ic_kojiki_fd_directory to "file_icon_directory"
        KojikiFiles.Form.SAVE -> R.drawable.ic_kojiki_fd_save to "file_icon_save"
        else -> R.drawable.ic_kojiki_fd_file to "file_icon_file"
    }

    private fun image(icon: Int, role: String, size: Float) = ImageView(ctx).apply { setImageDrawable(KojikiPills.icon(ctx, icon, role, size.toInt())) }

    private fun square(size: Float) = LinearLayout.LayoutParams(dp(size), dp(size))

    private fun line(role: String) = View(ctx).apply { setBackgroundColor(color(role)) }

    private fun buildHead() {
        val (icon, role) = iconOfForm()
        val row = KojikiLook.line(ctx).apply { setPaddingRelative(dp(16f), dp(12f), dp(16f), dp(12f)) }
        val ring = FrameLayout(ctx).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setStroke(dp(2.5f), color(role)) }
        }
        ring.addView(image(icon, role, 28f), FrameLayout.LayoutParams(dp(28f), dp(28f), Gravity.CENTER))
        row.addView(ring, square(50f))
        val texts = KojikiLook.column(ctx)
        val title = when (form) {
            KojikiFiles.Form.DIRECTORY -> R.string.kojiki_fd_title_directory
            KojikiFiles.Form.SAVE -> R.string.kojiki_fd_title_save
            else -> R.string.kojiki_fd_title_open
        }
        texts.addView(text(getString(title), 22f, "file_title", bold = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        val purpose = requireArguments().getString(PURPOSE).orEmpty()
        if (purpose.isNotEmpty()) {
            texts.addView(
                text(purpose, 14f, "file_info").apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END },
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(2f) })
        }
        row.addView(texts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(14f) })
        head = row
        headLine = line("file_divider")
        panel.addView(head, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        panel.addView(headLine, LinearLayout.LayoutParams(MATCH_PARENT, dp(1f)))
    }

    private fun buildTools(column: LinearLayout) {
        tools = KojikiLook.line(ctx).apply { setPaddingRelative(dp(18f), 0, dp(8f), 0) }
        val where = if (form == KojikiFiles.Form.SAVE) R.string.kojiki_fd_save_in else R.string.kojiki_fd_location
        tools.addView(text(getString(where), 20f, "file_title").apply { maxLines = 1 }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        fun tool(says: Int, onTap: () -> Unit): ImageView =
            KojikiFileViews.tool(ctx, R.drawable.ic_kojiki_ff_search, "file_tool", 24, says, onTap).also { tools.addView(it, square(44f)) }
        searchTool = tool(R.string.kojiki_fd_search_begin) { if (searching) endSearch() else beginSearch() }
        orderTool = tool(R.string.kojiki_fd_order) { orderMenu() }
        lookTool = tool(R.string.kojiki_fd_look) { lookMenu() }
        hiddenTool = tool(R.string.kojiki_fd_hidden_off) {
            closeLayer()
            hidden = !hidden
            KojikiFiles.keepHidden(ctx, hidden)
            updateTools()
            if (searching) openSearch()
            showEntries()
        }
        column.addView(tools, LinearLayout.LayoutParams(MATCH_PARENT, dp(52f)))
    }

    // a tool says by its icon how it stands
    private fun updateTools() {
        fun set(v: ImageView, icon: Int, says: Int) {
            v.setImageDrawable(KojikiFileViews.sized(ctx, icon, "file_tool", 24))
            v.contentDescription = getString(says)
        }
        set(searchTool, if (searching) R.drawable.ic_kojiki_ff_cross else R.drawable.ic_kojiki_ff_search,
            if (searching) R.string.kojiki_fd_search_end else R.string.kojiki_fd_search_begin)
        set(orderTool, order.icon, R.string.kojiki_fd_order)
        set(lookTool, look.icon, R.string.kojiki_fd_look)
        set(hiddenTool, if (hidden) R.drawable.ic_kojiki_fd_eye else R.drawable.ic_kojiki_fd_eye_off,
            if (hidden) R.string.kojiki_fd_hidden_on else R.string.kojiki_fd_hidden_off)
    }

    /** Above the results: the filters in the house look. Open, they take at most a third of the panel. */
    private fun buildFilters(column: LinearLayout) {
        filterHost = FrameLayout(ctx)
        filterScroll = object : ScrollView(ctx) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxOf(panel.height / 3, dp(96f)), MeasureSpec.AT_MOST))
        }.apply { visibility = View.GONE; addView(filterHost) }
        column.addView(filterScroll, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { marginStart = dp(8f); marginEnd = dp(8f) })
    }

    private fun buildList(column: LinearLayout) {
        listBox = KojikiLook.column(ctx).apply {
            background = box("file_box_frame", 1.25f, 16f)
            setPaddingRelative(dp(1.25f), dp(1.25f), dp(1.25f), dp(1.25f))
            clipToOutline = true
        }
        val top = KojikiLook.line(ctx).apply { setPaddingRelative(dp(16f), 0, dp(8f), 0) }
        count = text("", 14f, "file_info").apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }
        top.addView(count, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) })
        headPill = KojikiLook.text(ctx, "", 14f, color("button_label")).apply {
            maxLines = 1
            gravity = Gravity.CENTER_VERTICAL
            background = KojikiPills.pill(ctx, main = false)
            setPaddingRelative(dp(12f), dp(6f), dp(14f), dp(6f))
            visibility = View.GONE
        }
        top.addView(headPill, KojikiLook.wrap())
        listBox.addView(top, LinearLayout.LayoutParams(MATCH_PARENT, dp(48f)))
        listBox.addView(line("file_divider"), LinearLayout.LayoutParams(MATCH_PARENT, dp(1f)))
        says = text("", 15f, "file_info").apply { setPaddingRelative(dp(16f), dp(16f), dp(16f), dp(16f)); visibility = View.GONE }
        listBox.addView(says, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        adapter = KojikiFileList(ctx, viewLifecycleOwnerScope(), this)
        list = RecyclerView(ctx).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            itemAnimator = null
            clipToPadding = false
            setPaddingRelative(0, 0, 0, dp(8f))
        }
        grid = GridLayoutManager(ctx, 1)
        grid.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int = if (adapter.isHeading(position)) grid.spanCount else 1
        }
        list.layoutManager = grid
        list.adapter = adapter
        list.addItemDecoration(adapter.Lines(grid))
        listFrame = FrameLayout(ctx)
        listFrame.addView(list, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        listFrame.addView(KojikiFileGrip(ctx, list), FrameLayout.LayoutParams(dp(20f), MATCH_PARENT, Gravity.END))
        listBox.addView(listFrame, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        column.addView(listBox, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply {
            marginStart = dp(14f); marginEnd = dp(14f); topMargin = dp(10f); bottomMargin = dp(4f)
        })
    }

    // the pictures are made for as long as the fragment lives; its view goes with it
    private fun viewLifecycleOwnerScope() = lifecycleScope

    private fun buildName(column: LinearLayout, initial: String) {
        val block = KojikiLook.column(ctx).apply { setPaddingRelative(dp(14f), dp(6f), dp(14f), 0) }
        val label = text(getString(R.string.kojiki_fd_file_name), 14f, "file_label", bold = true).apply {
            gravity = Gravity.CENTER_VERTICAL
            KojikiLook.startIcon(this, R.drawable.ic_kojiki_fd_edit, "file_icon_name", 16, gap = 6f)
            setPaddingRelative(dp(4f), 0, 0, dp(4f))
        }
        nameLabel = label
        block.addView(label, KojikiLook.wrap())
        val field = KojikiLook.line(ctx)
        fun frame(written: Boolean) {
            field.background = box("file_field_frame", if (written) 2f else 1.25f, 14f)
            field.setPaddingRelative(dp(12f), dp(2f), dp(12f), dp(2f))
        }
        frame(false)
        val icon = image(KojikiFiles.iconOf(initial), "file_icon_name", 24f)
        field.addView(icon, square(24f))
        val e = EditText(ctx)
        KojikiFileViews.edit(e, 17f)
        e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        e.imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        e.typeface = KojikiLook.face(ctx, false)
        e.setPaddingRelative(0, dp(11f), 0, dp(11f))
        e.setText(initial)
        e.contentDescription = getString(R.string.kojiki_fd_file_name)
        e.setOnFocusChangeListener { _, f -> frame(f) }
        e.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable) {
                icon.setImageDrawable(KojikiPills.icon(ctx, KojikiFiles.iconOf(s.toString()), "file_icon_name", 24))
                updateMain()
            }
        })
        nameEdit = e
        field.addView(e, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(10f) })
        block.addView(field, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        column.addView(block, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    /** Cancel and the operation at the right; where both do not fit on a line, one under the other. */
    private fun buildFoot(column: LinearLayout) {
        val foot = FlexboxLayout(ctx).apply {
            fitsSystemWindows = false
            flexWrap = FlexWrap.WRAP
            justifyContent = JustifyContent.FLEX_END
            // 8 dp between two lines of pills
            setDividerDrawableHorizontal(GradientDrawable().apply { setColor(Color.TRANSPARENT); setSize(1, dp(8f)) })
            showDividerHorizontal = FlexboxLayout.SHOW_DIVIDER_MIDDLE
            setPaddingRelative(dp(14f), dp(6f), dp(14f), dp(14f))
        }
        fun pill(isMain: Boolean): TextView =
            KojikiLook.text(ctx, "", 16f, KojikiPills.labelColor(ctx, isMain, false), bold = isMain).apply {
                maxLines = 1
                gravity = Gravity.CENTER_VERTICAL
                minHeight = dp(40f)
                background = KojikiPills.pill(ctx, isMain)
                setPaddingRelative(dp(16f), 0, dp(18f), 0)
            }
        val cancel = pill(false)
        cancel.text = getString(R.string.lbl_cancel)
        KojikiLook.startIcon(cancel, R.drawable.ic_kojiki_ff_cross, "button_label", 20)
        cancel.setOnClickListener { dismiss() }
        main = pill(true)
        val (icon, role) = iconOfForm()
        KojikiLook.startIcon(main, icon, role, 20)
        main.setOnClickListener { done() }
        foot.addView(cancel, FlexboxLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        foot.addView(main, FlexboxLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(12f) })
        column.addView(foot, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        updateMain()
    }

    private fun updateMain() {
        if (!::main.isInitialized) return
        val ready = when (form) {
            KojikiFiles.Form.DIRECTORY -> true
            KojikiFiles.Form.SAVE -> KojikiFiles.isName(nameEdit?.text?.toString().orEmpty())
            else -> marked.isNotEmpty()
        }
        main.text = when {
            form == KojikiFiles.Form.DIRECTORY -> getString(R.string.kojiki_fd_use_directory)
            form == KojikiFiles.Form.SAVE -> getString(R.string.kojiki_fd_save)
            form == KojikiFiles.Form.OPEN_SEVERAL && marked.isNotEmpty() -> getString(R.string.kojiki_fd_open_count, marked.size)
            else -> getString(R.string.kojiki_fd_open)
        }
        main.isEnabled = ready
        main.alpha = if (ready) 1f else 0.38f
    }

    /**
     * With little room the list keeps its own: first the head and the storage bar go, then the tools.
     * While the filters are open below the height of the fully unfolded screen, the head, the path and
     * the storage bar step aside, and come back when the filters are closed (白い熊, 2026-12-31).
     */
    private fun room() {
        if (view == null || panel.height == 0) return
        val density = resources.displayMetrics.density
        val high = panel.height / density
        val low = high < 560 || keyboard
        val veryLow = high < 330
        val filtering = searching && filterScroll.visibility == View.VISIBLE && filters?.isOpen == true && layer != Layer.INFO && layer != Layer.TAGS && high < 1100
        fun show(v: View?, on: Boolean) { v?.visibility = if (on) View.VISIBLE else View.GONE }
        show(head, !low && !filtering)
        show(headLine, !low && !filtering)
        show(pathBox, !filtering)
        show(storageBox, !low && !filtering && storage != null)
        // the tools hold the way out of a search, so they stay while there is one
        show(tools, !veryLow || searching)
        show(nameLabel, !veryLow)
        val inside = panel.width / density - 6 - 28 - 2.5f
        val columns = when (look) {
            KojikiFiles.Look.COLUMNS -> (inside / 300).toInt()
            KojikiFiles.Look.TILES -> (inside / 104).toInt()
            KojikiFiles.Look.LARGE_TILES -> (inside / 168).toInt()
            else -> 1
        }.coerceAtLeast(1)
        if (grid.spanCount != columns) grid.spanCount = columns
        adapter.setLook(look, wide = panel.width / density >= 560)
    }

    // ---- the directory -------------------------------------------------------------------------

    /** Another directory: what was marked in the last one is let go, and so is the search. */
    private fun go(to: File) {
        closeLayer()
        if (searching) endSearch()
        here = to
        marked.clear()
        updateMain()
        read()
    }

    private fun read() {
        reading?.cancel()
        entries = null
        showPath()
        showEntries()
        val at = here
        reading = lifecycleScope.launch {
            val app = requireContext().applicationContext
            val listed = withContext(Dispatchers.IO) { KojikiFiles.read(at) }
            val volume = withContext(Dispatchers.IO) { KojikiFiles.storage(at) }
            val jump = withContext(Dispatchers.IO) { KojikiFiles.places(app, at.path) }
            if (view == null || at != here) return@launch
            readable = listed != null
            entries = listed.orEmpty()
            storage = volume
            places = jump
            showStorage()
            showEntries()
            list.scrollToPosition(0)
            room()
        }
    }

    private fun shown(): List<KojikiFiles.Entry> =
        entries.orEmpty().filter { hidden || !it.name.startsWith(".") }.sortedWith(KojikiFiles.comparator(order))

    /** The open directory, or what the search has found. */
    private fun showEntries() {
        val f = found
        val results = searching && f != null
        filterScroll.visibility = if (results) View.VISIBLE else View.GONE
        if (results) {
            adapter.showResults(f.groups)
            count.text = getString(R.string.kojiki_fd_results)
            says.text = if (f.found == 0) getString(if (f.done) R.string.kojiki_fd_nothing_fits else R.string.kojiki_fd_reading) else ""
        } else {
            val all = entries
            val now = shown()
            adapter.showDirectory(now)
            count.text = when {
                all == null -> getString(R.string.kojiki_fd_reading)
                !readable -> ""
                else -> getString(R.string.kojiki_fd_count, now.count { it.isDirectory }, now.count { !it.isDirectory })
            }
            says.text = when {
                all == null || now.isNotEmpty() -> ""
                !readable -> getString(R.string.kojiki_fd_unreadable)
                all.isEmpty() -> getString(R.string.kojiki_fd_empty)
                else -> getString(R.string.kojiki_fd_nothing_fits)
            }
        }
        says.visibility = if (says.text.isEmpty()) View.GONE else View.VISIBLE
        updateHeadPill(results)
        if (searching) room()
    }

    private fun takable() = adapter.entries().filter { !it.isDirectory && fits(it) }

    private fun updateHeadPill(results: Boolean) {
        when {
            form == KojikiFiles.Form.OPEN_SEVERAL -> {
                val all = takable()
                headPill.visibility = if (all.isEmpty()) View.GONE else View.VISIBLE
                val none = all.isNotEmpty() && all.all { it.path in marked }
                headPill.text = getString(if (none) R.string.kojiki_fd_mark_none else R.string.kojiki_fd_mark_all)
                KojikiLook.startIcon(headPill, if (none) R.drawable.ic_kojiki_fd_mark_none else R.drawable.ic_kojiki_fd_mark_all, "button_label", 18, gap = 6f)
                headPill.setOnClickListener {
                    if (none) marked.clear() else marked += all.map { it.path }
                    marksChanged()
                }
            }
            opening || results -> headPill.visibility = View.GONE
            else -> {
                headPill.visibility = View.VISIBLE
                headPill.text = getString(R.string.kojiki_fd_new_directory)
                KojikiLook.startIcon(headPill, R.drawable.ic_kojiki_fd_directory_new, "file_icon_directory", 18, gap = 6f)
                headPill.setOnClickListener { askDirectory("", null) }
            }
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun marksChanged() {
        adapter.notifyDataSetChanged()
        updateHeadPill(searching && found != null)
        updateMain()
    }

    /**
     * The path as steps, each of which leads there when tapped. The first one, the storage, opens the
     * places; a long press anywhere asks for a path to be typed.
     */
    private fun showPath() {
        pathBox.removeAllViews()
        val top = KojikiFiles.rootOf(here.path)
        val steps = KojikiFiles.steps(here.path)
        val first = KojikiLook.line(ctx).apply {
            setPaddingRelative(dp(12f), 0, 0, 0)
            contentDescription = getString(R.string.kojiki_fd_places)
            setOnClickListener { placesMenu() }
            setOnLongClickListener { askPath(); true }
        }
        first.addView(image(R.drawable.ic_kojiki_fd_directory, "file_icon_directory", 22f), square(22f))
        first.addView(
            text(if (KojikiFiles.isInternal(top)) getString(R.string.kojiki_fd_internal) else top, 15f, if (steps.isEmpty()) "file_text" else "file_info").apply {
                maxLines = 1
                setPaddingRelative(dp(8f), dp(11f), 0, dp(11f))
            }, KojikiLook.wrap())
        first.addView(image(R.drawable.ic_kojiki_fd_drop_down, "file_info", 20f), square(20f))
        pathBox.addView(first, KojikiLook.wrap())
        val row = KojikiLook.line(ctx).apply { setPaddingRelative(0, 0, dp(8f), 0) }
        steps.forEachIndexed { i, (name, path) ->
            val last = i == steps.lastIndex
            row.addView(image(R.drawable.ic_kojiki_fd_chevron, "file_info", 18f), square(18f))
            row.addView(text(name, 15f, if (last) "file_text" else "file_info").apply {
                maxLines = 1
                setPaddingRelative(dp(8f), dp(11f), dp(8f), dp(11f))
                setOnClickListener { if (!last) go(File(path)) }
                setOnLongClickListener { askPath(); true }
            }, KojikiLook.wrap())
        }
        val scroll = HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false; addView(row); KojikiLook.clipSideways(this) }
        pathBox.addView(scroll, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        // the end of a long path is what matters: where one is
        scroll.viewTreeObserver.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                scroll.viewTreeObserver.removeOnGlobalLayoutListener(this)
                scroll.scrollTo(row.width, 0)
            }
        })
    }

    private fun showStorage() {
        storageBox.removeAllViews()
        val s = storage ?: return
        val used = (s.total - s.free).coerceAtLeast(0)
        // less than a tenth free: the bar and the figure say so in the warning colour
        val low = s.free < s.total / 10
        val bar = if (low) "file_storage_low" else "file_storage"
        val row = KojikiLook.line(ctx)
        row.addView(
            text(getString(R.string.kojiki_fd_storage_used, KojikiFiles.size(used), KojikiFiles.size(s.total)), 12f, "file_info").apply { maxLines = 1 },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        row.addView(text(getString(R.string.kojiki_fd_storage_free, KojikiFiles.size(s.free)), 12f, if (low) bar else "file_info").apply { maxLines = 1 })
        storageBox.addView(row)
        fun round(role: String) = GradientDrawable().apply { cornerRadius = dp(2f).toFloat(); setColor(color(role)) }
        val track = KojikiLook.line(ctx).apply { background = round("file_divider") }
        val part = used.toFloat() / s.total
        track.addView(View(ctx).apply { background = round(bar) }, LinearLayout.LayoutParams(0, dp(3f), part))
        track.addView(View(ctx), LinearLayout.LayoutParams(0, dp(3f), 1f - part))
        storageBox.addView(track, LinearLayout.LayoutParams(MATCH_PARENT, dp(3f)).apply { topMargin = dp(3f) })
    }

    // ---- the list's host -----------------------------------------------------------------------

    override fun fits(entry: KojikiFiles.Entry): Boolean = KojikiFiles.fits(entry.name, mimes, endings)
    override fun isMarked(entry: KojikiFiles.Entry): Boolean = entry.path in marked
    override fun enter(directory: String) = go(File(directory))

    override fun tap(entry: KojikiFiles.Entry) {
        when {
            entry.isDirectory -> go(File(entry.path))
            form == KojikiFiles.Form.SAVE -> nameEdit?.let { it.setText(entry.name); it.setSelection(it.length()) }
            form == KojikiFiles.Form.OPEN -> { marked.clear(); marked += entry.path; marksChanged() }
            form == KojikiFiles.Form.OPEN_SEVERAL -> { if (!marked.remove(entry.path)) marked += entry.path; marksChanged() }
        }
    }

    // ---- the end -------------------------------------------------------------------------------

    private fun done() {
        when (form) {
            KojikiFiles.Form.DIRECTORY -> finish(listOf(here.path), here.path)
            KojikiFiles.Form.SAVE -> {
                val file = File(here, nameEdit?.text?.toString().orEmpty().trim())
                when {
                    file.isDirectory -> tell(R.string.kojiki_fd_name_is_directory)
                    file.exists() -> askReplace(file)
                    else -> finish(listOf(file.path), here.path)
                }
            }
            else -> marked.firstOrNull()?.let { finish(marked.toList(), File(it).parent ?: here.path) }
        }
    }

    private fun finish(paths: List<String>, directory: String) {
        KojikiFiles.keep(requireContext(), directory)
        setFragmentResult(requireArguments().getString(KEY)!!, bundleOf(RESULT_PATHS to ArrayList(paths)))
        dismissAllowingStateLoss()
    }

    // ---- questions -----------------------------------------------------------------------------

    private fun cancel() = KojikiDialog.Action(getString(R.string.lbl_cancel))

    private fun tell(what: Int) {
        KojikiDialog.show(requireContext(), null, listOf(KojikiDialog.Action(getString(R.string.kojiki_fd_close), main = true))) { box, _ ->
            box.addView(KojikiLook.text(requireContext(), getString(what), 15f, KojikiDialog.textOf(requireContext())))
        }
    }

    /** A file that is there already is replaced only on a second word. */
    private fun askReplace(file: File) {
        val c = requireContext()
        KojikiDialog.show(
            c, getString(R.string.kojiki_fd_replace_title),
            listOf(cancel(), KojikiDialog.Action(getString(R.string.kojiki_fd_replace), main = true, danger = true) { finish(listOf(file.path), here.path) })
        ) { box, _ -> box.addView(KojikiLook.text(c, getString(R.string.kojiki_fd_replace_message, file.name), 15f, KojikiDialog.textOf(c))) }
    }

    /** A field with, below it, what was wrong with the last try. */
    private fun ask(title: Int, field: Int, initial: String, fault: String?, action: Int, onText: (String) -> Unit) {
        val c = requireContext()
        val input = KojikiDialog.input(c, initial, getString(field))
        KojikiDialog.show(c, getString(title), listOf(cancel(), KojikiDialog.Action(getString(action), main = true) { onText(input.text.toString()) })) { box, _ ->
            box.addView(input)
            if (fault != null) box.addView(KojikiLook.text(c, fault, 14f, color("file_error")).apply { setPaddingRelative(0, dp(6f), 0, 0) })
        }
    }

    private fun askDirectory(initial: String, fault: String?) {
        ask(R.string.kojiki_fd_new_directory, R.string.kojiki_fd_way_name, initial, fault, R.string.kojiki_fd_create) { typed ->
            val name = typed.trim()
            val made = File(here, name)
            val wrong = when {
                !KojikiFiles.isName(name) -> getString(R.string.kojiki_fd_bad_name)
                made.exists() -> getString(R.string.kojiki_fd_exists, name)
                !made.mkdir() -> getString(R.string.kojiki_fd_not_made)
                else -> null
            }
            if (wrong == null) go(made) else askDirectory(typed, wrong)
        }
    }

    private fun askPath(initial: String = here.path, fault: String? = null) {
        closeLayer()
        ask(R.string.kojiki_fd_go_to_path, R.string.kojiki_fd_path, initial, fault, R.string.kojiki_fd_go) { typed ->
            val wanted = File(KojikiFiles.typed(typed))
            val to = if (wanted.isDirectory) wanted else wanted.parentFile?.takeIf { wanted.isFile }
            if (to != null) go(to) else askPath(typed, getString(R.string.kojiki_fd_nothing_at_path))
        }
    }

    // ---- what opens inside the panel -----------------------------------------------------------

    private fun closeLayer(): Boolean {
        if (layer == Layer.NONE) return false
        layer = Layer.NONE
        overlay.removeAllViews()
        overlay.visibility = View.GONE
        overlay.isClickable = false
        searchBar.infoOpen = false
        searchBar.tagsOpen = false
        if (searching) room()
        return true
    }

    private fun bottomOf(v: View): Int {
        val r = Rect(0, 0, v.width, v.height)
        body.offsetDescendantRectToMyCoords(v, r)
        return r.bottom
    }

    /** Drawn inside the panel, not as a popup, so that it stays within it in every size; it scrolls. */
    private fun menu(under: Int, places: Boolean, fill: (LinearLayout) -> Unit) {
        closeLayer()
        searchBar.stopTyping()
        layer = Layer.MENU
        val rows = KojikiLook.column(ctx).apply { setPaddingRelative(dp(8.5f), dp(8.5f), dp(8.5f), dp(8.5f)) }
        fill(rows)
        val scroll = ScrollView(ctx).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(18f).toFloat()
                setColor(color("menu_ground"))
                setStroke(dp(1.5f), color("menu_label"))
            }
            setPaddingRelative(dp(1.5f), dp(1.5f), dp(1.5f), dp(1.5f))
            clipToOutline = true
            isClickable = true
            addView(rows, ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        val wide = minOf(dp(if (places) 360f else 250f), body.width - 2 * dp(14f))
        overlay.addView(scroll, FrameLayout.LayoutParams(wide, WRAP_CONTENT, Gravity.TOP or if (places) Gravity.START else Gravity.END).apply {
            setMargins(dp(14f), under, dp(14f), dp(14f))
        })
        overlay.setOnClickListener { closeLayer() }
        overlay.visibility = View.VISIBLE
    }

    private fun menuWord(rows: LinearLayout, word: Int) =
        rows.addView(text(getString(word), 13f, "file_info"), KojikiLook.wrap().apply {
            marginStart = dp(6f)
            topMargin = if (rows.childCount == 0) dp(2f) else dp(10f)
        })

    /** A pill as wide as the menu; the one in use has the thick frame, bold words and a tick. */
    private fun menuRow(rows: LinearLayout, icon: Int, role: String, name: String, chosen: Boolean = false, below: String? = null, onTap: () -> Unit) {
        val row = KojikiLook.line(ctx).apply {
            background = KojikiLook.frame(ctx, color("menu_label"), chosen)
            setPaddingRelative(dp(14f), dp(6f), dp(14f), dp(6f))
            minimumHeight = dp(42f)
            isSelected = chosen
            setOnClickListener { onTap() }
        }
        row.addView(image(icon, role, 22f), square(22f))
        val texts = KojikiLook.column(ctx)
        texts.addView(text(name, 16f, "menu_label", bold = chosen).apply { isSingleLine = true; ellipsize = TextUtils.TruncateAt.MIDDLE })
        if (below != null) texts.addView(text(below, 12f, "file_info").apply { isSingleLine = true; ellipsize = TextUtils.TruncateAt.START })
        row.addView(texts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(12f) })
        if (chosen) row.addView(image(R.drawable.ic_kojiki_fd_check, "menu_label", 20f), square(20f).apply { marginStart = dp(8f) })
        rows.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { if (rows.childCount > 0) topMargin = dp(8f) })
    }

    // the line of the tools is 52 dp high, a tool in it 44: the menu begins under the tool
    private fun underTools() = bottomOf(tools) - dp(4f)

    private fun orderMenu() = menu(underTools(), places = false) { rows ->
        for (o in KojikiFiles.Order.entries) menuRow(rows, o.icon, "file_tool", getString(o.label), chosen = o == order) {
            closeLayer()
            order = o
            KojikiFiles.keepOrder(ctx, o)
            updateTools()
            if (searching) ask()
            showEntries()
        }
    }

    private fun lookMenu() = menu(underTools(), places = false) { rows ->
        for (l in KojikiFiles.Look.entries) menuRow(rows, l.icon, "file_tool", getString(l.label), chosen = l == look) {
            closeLayer()
            look = l
            KojikiFiles.keepLook(ctx, group, l)
            updateTools()
            room()
        }
    }

    private fun placesMenu() = menu(bottomOf(pathBox) + dp(2f), places = true) { rows ->
        menuWord(rows, R.string.kojiki_fd_storages)
        val at = KojikiFiles.rootOf(here.path)
        for (p in places.filter { it.storage }) {
            val of = KojikiFiles.rootOf(p.path)
            val chosen = of == at || (KojikiFiles.isInternal(of) && KojikiFiles.isInternal(at))
            menuRow(rows, R.drawable.ic_kojiki_fd_storage, "file_icon_directory", p.name.ifEmpty { getString(R.string.kojiki_fd_internal) }, chosen) { go(File(p.path)) }
        }
        val lately = KojikiFiles.shownPlaces(places)
        if (lately.isNotEmpty()) menuWord(rows, R.string.kojiki_fd_used_last)
        for (p in lately) menuRow(rows, R.drawable.ic_kojiki_fd_history, "file_icon_directory", p.name, below = p.path) { go(File(p.path)) }
        menuRow(rows, R.drawable.ic_kojiki_fd_keyboard, "file_tool", getString(R.string.kojiki_fd_type_path)) { askPath() }
    }

    /** The info and the tags take the place of the path and the list, down to the list's lower edge. */
    private fun openPanel(what: Layer, card: KojikiFileSearchBar.Panel) {
        closeLayer()
        layer = what
        overlay.isClickable = false
        overlay.setOnClickListener(null)
        overlay.isClickable = false
        overlay.addView(card, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        overlay.visibility = View.VISIBLE
        if (what == Layer.INFO) searchBar.infoOpen = true else searchBar.tagsOpen = true
        room()
        placePanel()
    }

    private fun placePanel() {
        if (view == null) return
        val card = overlay.getChildAt(0) as? KojikiFileSearchBar.Panel ?: return
        val lp = card.layoutParams as FrameLayout.LayoutParams
        val top = bottomOf(searchBar)
        val bottom = body.height - bottomOf(listBox)
        if (lp.topMargin == top && lp.bottomMargin == bottom && lp.leftMargin == dp(14f)) return
        lp.setMargins(dp(14f), top, dp(14f), bottom)
        card.layoutParams = lp
    }

    // ---- the search ----------------------------------------------------------------------------

    private fun beginSearch() {
        closeLayer()
        searching = true
        chips = emptySet()
        found = null
        searchBar.visibility = View.VISIBLE
        searchBar.begin("", false)
        updateTools()
        openSearch()
        searchBar.startTyping()
    }

    private fun endSearch() {
        closeLayer()
        searchBar.stopTyping()
        searching = false
        search?.close()
        search = null
        found = null
        chips = emptySet()
        // marks are not carried from the results into the directory
        marked.retainAll(entries.orEmpty().map { it.path }.toSet())
        searchBar.visibility = View.GONE
        searchBar.found = null
        updateTools()
        updateMain()
        showEntries()
        room()
    }

    /** Walk the open directory and all below it; the names are kept while the search is open. */
    private fun openSearch() {
        search?.close()
        found = null
        val app = requireContext().applicationContext
        lateinit var mine: KojikiFileSearch
        mine = KojikiFileSearch(
            here, hidden, { KojikiFiles.tags(app) },
            onTags = { t -> root.post { if (search === mine) searchBar.found = t } },
            onFound = { f -> root.post { if (search === mine && searchBar.query.isNotBlank()) showFound(f) } })
        search = mine
        ask()
    }

    private fun ask() {
        val q = searchBar.query
        search?.look(if (q.isBlank()) null else KojikiFileSearch.Spec(q, searchBar.regex, chips, order))
        if (q.isBlank()) {
            found = null
            searchBar.setError(null)
            showEntries()
        }
    }

    private fun showFound(f: KojikiFileSearch.Found) {
        val another = found?.spec != f.spec
        found = f
        searchBar.setError(f.error?.let { getString(R.string.kojiki_fd_regex_error, it) })
        if (filters == null) filters = KojikiFilterHead.install(ctx, FilterSpec(), filterHost, null).also { it.onFold = { room() } } else filters?.refresh()
        showEntries()
        if (another) list.scrollToPosition(0)
    }

    override fun onQuery(query: String, regex: Boolean) = ask()
    override fun onEnd() = endSearch()

    override fun onInfo() {
        if (layer == Layer.INFO) { closeLayer(); return }
        searchBar.stopTyping()
        openPanel(Layer.INFO, searchBar.infoPanel(panel.width / resources.displayMetrics.density >= 560) { closeLayer() })
    }

    override fun onAllTags() {
        if (layer == Layer.TAGS) { closeLayer(); return }
        searchBar.stopTyping()
        openTags(0)
    }

    private fun openTags(scrollTo: Int) {
        lateinit var card: KojikiFileSearchBar.Panel
        card = searchBar.tagPanel({ closeLayer() }) { openTags(card.scroll.scrollY) }
        openPanel(Layer.TAGS, card)
        if (scrollTo > 0) card.scroll.post { card.scroll.scrollTo(0, scrollTo) }
    }

    override fun onWayChanged() {
        if (!::overlay.isInitialized) return
        when (layer) {
            Layer.INFO -> { closeLayer(); onInfo() }
            Layer.TAGS -> if (searchBar.way != KojikiFileSearchBar.Way.TAGS) closeLayer()
            else -> {}
        }
    }

    /** What the search found, counted, for the house filter head: kinds, then codes, years and tags. */
    private inner class FilterSpec : KojikiFilterHead.Spec {
        private val all = "all"
        override val screen = "files"
        override val searchHint: String? = null
        override fun counts() = KojikiFilterHead.Counts(found?.found, found?.total)

        override fun states(): List<KojikiFilterHead.Chip> {
            val kinds = found?.kinds.orEmpty()
            val chosen = chosenState()
            return listOf(KojikiFilterHead.Chip(all, getString(R.string.kojiki_fd_kind_all), R.drawable.ic_kojiki_fd_layers, "filter_base", kinds.values.sum())) +
                KojikiFiles.Kind.entries.filter { (kinds[it] ?: 0) > 0 || KojikiFileSearch.KIND + it.name == chosen }.map {
                    KojikiFilterHead.Chip(KojikiFileSearch.KIND + it.name, getString(it.label), it.icon, it.role, kinds[it] ?: 0)
                }
        }

        override fun chosenState(): String = chips.firstOrNull { it.startsWith(KojikiFileSearch.KIND) } ?: all

        override fun chooseState(key: String) {
            val rest = chips.filter { !it.startsWith(KojikiFileSearch.KIND) }.toSet()
            set(if (key == all) rest else rest + key)
        }

        override fun groups(): List<KojikiFilterHead.Group> {
            val f = found ?: return emptyList()
            val on = chips.filter { it.startsWith(KojikiFileSearch.TAG) }.map { it.substring(KojikiFileSearch.TAG.length) }
            fun group(key: String, label: Int, icon: Int, role: String, counted: List<Pair<String, Int>>, untagged: Boolean, belongs: (String) -> Boolean): KojikiFilterHead.Group? {
                val counts = counted.toMap()
                val names = (counted.take(CHIPS_MOST).map { it.first } + on.filter(belongs)).distinct()
                val made = names.map { KojikiFilterHead.Chip(KojikiFileSearch.TAG + it, it, icon, role, counts[it] ?: 0) }
                val none =
                    if (untagged && (f.untagged > 0 || KojikiFileSearch.UNTAGGED in chips)) {
                        listOf(KojikiFilterHead.Chip(KojikiFileSearch.UNTAGGED, getString(R.string.kojiki_fd_untagged), icon, role, f.untagged))
                    } else emptyList()
                return if (made.isEmpty() && none.isEmpty()) null
                else KojikiFilterHead.Group(key, getString(label), icon, role, KojikiFilterHead.Mode.MULTI, none + made)
            }
            return listOfNotNull(
                group("codes", R.string.kojiki_fd_codes, R.drawable.ic_kojiki_fd_code, "file_code", f.codes, false) { SkTags.isCode(it) },
                group("years", R.string.kojiki_fd_years, R.drawable.ic_kojiki_fd_year, "file_year", f.years, false) { !SkTags.isCode(it) && SkTags.isYear(it) },
                group("tags", R.string.kojiki_fd_way_tags, R.drawable.ic_kojiki_fd_tag, "file_tag", f.tags, true) { !SkTags.isCode(it) && !SkTags.isYear(it) })
        }

        override fun isOn(key: String): Boolean = key in chips
        override fun tap(group: KojikiFilterHead.Group, chip: KojikiFilterHead.Chip) = set(if (chip.key in chips) chips - chip.key else chips + chip.key)
        override fun off(group: KojikiFilterHead.Group, chip: KojikiFilterHead.Chip) = set(chips - chip.key)
        override fun clearAll() = set(emptySet())

        private fun set(to: Set<String>) {
            chips = to
            ask()
        }
    }
}
