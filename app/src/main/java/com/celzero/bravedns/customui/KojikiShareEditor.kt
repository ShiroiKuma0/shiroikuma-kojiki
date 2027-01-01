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
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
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
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentDialog
import androidx.activity.result.ActivityResultLauncher
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import com.celzero.bravedns.R
import com.celzero.bravedns.util.Utilities
import com.google.android.flexbox.FlexWrap
import com.google.android.flexbox.FlexboxLayout
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Fork (白い熊 考直): **the editor of a share pill** — black-yellow skill, "The editor of a share pill"
 * (chosen by 白い熊 on 2026-12-31: everything open, nothing behind a further tap). Ported from 書類管理's
 * SkShareEditor; there it is an alert, here a [DialogFragment] on [KojikiShareDialog], so that what was
 * changed survives a fold of the phone.
 *
 * It opens by itself, on a target not saved yet, when the app that was asked for a destination says that
 * it is a protected one: Cancel then keeps nothing of it. Nothing is written before Save. "Reset" puts
 * the form back to how the pill is by itself; its place in the order stays.
 */
class KojikiShareEditor : DialogFragment() {

    companion object {
        private const val TAG = "kojiki_share_editor"
        private const val KEY = "key"
        private const val LINK = "link"
        private const val NOTE = "note"
        private const val NAME = "name"
        private const val ICON = "icon"
        private const val COLOR = "color"
        private const val FRAME = "frame"
        private const val TEXT = "text"
        private const val PICTURE = "picture"
        private const val OF_APP = "of_app"

        /** The pill with this [key], as it stands in the dialog. */
        fun edit(fm: FragmentManager, key: String) = show(fm, bundleOf(KEY to key))

        /** A protected destination, not in the dialog yet. */
        fun add(fm: FragmentManager, link: KojikiShare.Link) = show(fm, bundleOf(LINK to link.json().toString()))

        private fun show(fm: FragmentManager, args: Bundle) {
            if (fm.isStateSaved || fm.findFragmentByTag(TAG) != null) return
            KojikiShareEditor().apply { arguments = args }.show(fm, TAG)
        }

        // the window, the box and the pill frame, shared with [KojikiAppIconPicker]

        /** A dialog as large as the screen that shows only what is laid into it. */
        fun clearDialog(context: Context): Dialog =
            ComponentDialog(context, android.R.style.Theme_Material_NoActionBar).apply {
                window?.apply {
                    setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                    setDimAmount(0f)
                    WindowCompat.setDecorFitsSystemWindows(this, false)
                    addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                    setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                    @Suppress("DEPRECATION")
                    statusBarColor = Color.TRANSPARENT
                    @Suppress("DEPRECATION")
                    navigationBarColor = Color.TRANSPARENT
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        attributes = attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
                    }
                }
            }

        fun box(context: Context): LinearLayout =
            KojikiLook.column(context).apply {
                background = GradientDrawable().apply {
                    cornerRadius = KojikiLook.dp(context, KojikiShareList.RADIUS_DP).toFloat()
                    setColor(KojikiRoles.color(context, "share_ground"))
                    setStroke(KojikiLook.dp(context, KojikiShareList.FRAME_DP), KojikiRoles.color(context, "share_frame"))
                }
            }

        /** [box] inside the bars, the cutout and the keyboard. A tap beside it does nothing: it would throw away what was changed. */
        fun frame(context: Context, box: View, height: Int): View =
            FrameLayout(context).apply {
                isClickable = true
                ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
                    val i = insets.getInsets(
                        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
                    v.setPadding(i.left, i.top, i.right, i.bottom)
                    WindowInsetsCompat.CONSUMED
                }
                val gap = KojikiLook.dp(context, 16f)
                addView(box, FrameLayout.LayoutParams(MATCH_PARENT, height, Gravity.CENTER).apply { setMargins(gap, gap, gap, gap) })
            }

        fun round(context: Context, frame: Int, main: Boolean) = GradientDrawable().apply {
            cornerRadius = KojikiLook.dp(context, 100f).toFloat()
            setColor(Color.TRANSPARENT)
            setStroke(KojikiLook.dp(context, if (main) 3f else 1.25f), frame)
        }
    }

    private lateinit var ctx: Context
    private lateinit var picker: ActivityResultLauncher<KojikiShare.Request>
    private lateinit var pictureAsk: KojikiFileAsk
    private var colorPicker: Dialog? = null
    private lateinit var pill: KojikiSharePill
    /** The key the pill is kept under; null for one that is not in the dialog yet. */
    private val oldKey: String? by lazy { requireArguments().getString(KEY) }

    private var icon: String? = null
    private var tint: Int? = null
    /** In the place of [icon]: the icon of some app ([ofApp]) or a picture of one's own. */
    private var picture: String? = null
    private var ofApp = false

    private lateinit var note: TextView
    private lateinit var preview: FrameLayout
    private lateinit var sendTo: FrameLayout
    private lateinit var nameEdit: EditText
    private lateinit var icons: FlexboxLayout
    private lateinit var otherIcons: FlexboxLayout
    private lateinit var colors: LinearLayout
    private lateinit var frameSwitch: MaterialSwitch
    private lateinit var textSwitch: MaterialSwitch
    private lateinit var reset: TextView
    private var noteShown = false
    private var ready = false

    private fun dp(v: Float) = KojikiLook.dp(ctx, v)
    private fun color(role: String) = KojikiRoles.color(ctx, role)
    private fun toast(what: Int) = Utilities.showToastUiCentered(requireContext(), getString(what), Toast.LENGTH_LONG)
    private fun dialogOfPills() = parentFragment as? KojikiShareDialog

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        picker = registerForActivityResult(KojikiShare.Pick()) { picked -> if (picked != null && ready) sendElsewhere(picked) }
        pictureAsk = KojikiFileAsk.open(this, "share_icon", R.string.kojiki_fd_for_share_icon, listOf("image/*"), emptyList()) { readPicture(it) }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog = clearDialog(requireContext())

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(MATCH_PARENT, MATCH_PARENT)
        // the app was removed meanwhile
        if (!ready) dismissAllowingStateLoss()
    }

    /** The pill to edit: a direct target as it was last chosen, an app as the dialog behind lists it. */
    private fun pillToEdit(saved: Bundle?): KojikiSharePill? {
        val c = requireContext()
        val kept = saved?.getString(LINK) ?: requireArguments().getString(LINK)
        val link = kept?.let { KojikiShare.Link.of(JSONObject(it)) } ?: KojikiShare.links(c).firstOrNull { it.key == oldKey }
        return if (link != null) KojikiSharePill.of(c, link) else oldKey?.let { dialogOfPills()?.pill(it) }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        ctx = ContextThemeWrapper(requireContext(), android.R.style.Theme_Material_NoActionBar)
        pill = pillToEdit(savedInstanceState) ?: return FrameLayout(ctx)
        val edit = if (savedInstanceState == null) oldKey?.let { KojikiShare.edits(requireContext())[it] } else null
        val s = savedInstanceState
        icon = if (s != null) s.getString(ICON) else edit?.icon
        tint = if (s != null) (if (s.containsKey(COLOR)) s.getInt(COLOR) else null) else edit?.color
        picture = if (s != null) s.getString(PICTURE) else edit?.picture
        ofApp = if (s != null) s.getBoolean(OF_APP) else edit?.ofApp == true
        noteShown = s?.getBoolean(NOTE) ?: (oldKey == null)

        val box = KojikiShareEditor.box(ctx)
        val title = KojikiLook.text(ctx, getString(R.string.kojiki_share_editor_title), 18f, color("share_title"), bold = true)
        KojikiLook.startIcon(title, R.drawable.ic_kojiki_fd_edit, "icon_contact", 22, gap = 10f)
        title.gravity = Gravity.CENTER_VERTICAL
        title.setPaddingRelative(dp(20f), dp(16f), dp(20f), dp(10f))
        box.addView(title, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        // what does not fit scrolls, the foot stays
        box.addView(
            ScrollView(ctx).apply { addView(form(s?.getString(NAME) ?: pill.shownName(edit), s?.getBoolean(FRAME) ?: (edit?.frame == true), s?.getBoolean(TEXT) ?: (edit?.text == true))) },
            LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        box.addView(foot(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        ready = true
        fillSendTo()
        fillIcons()
        fillColors()
        refresh()
        return frame(ctx, box, WRAP_CONTENT)
    }

    override fun onDestroyView() {
        ready = false
        // it belongs to these views
        colorPicker?.dismiss()
        colorPicker = null
        super.onDestroyView()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (!ready) return
        pill.link?.let { outState.putString(LINK, it.json().toString()) }
        outState.putBoolean(NOTE, noteShown)
        outState.putString(NAME, nameEdit.text.toString())
        outState.putString(ICON, icon)
        outState.putString(PICTURE, picture)
        outState.putBoolean(OF_APP, ofApp)
        tint?.let { outState.putInt(COLOR, it) }
        outState.putBoolean(FRAME, frameSwitch.isChecked)
        outState.putBoolean(TEXT, textSwitch.isChecked)
    }

    // ---- the parts -----------------------------------------------------------------------------

    private fun form(name: String, frameToo: Boolean, textToo: Boolean): View {
        val form = KojikiLook.column(ctx).apply {
            setPaddingRelative(dp(20f), dp(4f), dp(20f), dp(8f))
            // the name is not to open the keyboard by itself
            isFocusableInTouchMode = true
        }
        note = KojikiLook.text(ctx, getString(R.string.kojiki_share_protected), 14f, color("share_caution")).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = field(color("share_caution"), 1.25f)
            setPaddingRelative(dp(12f), dp(8f), dp(12f), dp(8f))
        }
        KojikiLook.startIcon(note, R.drawable.ic_kojiki_sg_lock, "share_caution", 20)
        form.addView(note, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        preview = FrameLayout(ctx)
        form.addView(preview, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        sendTo = FrameLayout(ctx)
        if (pill.link != null) {
            form.addView(caption(R.string.kojiki_share_send_to))
            form.addView(sendTo, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        form.addView(caption(R.string.kojiki_share_name))
        nameEdit = EditText(ctx).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            isSingleLine = true
            textSize = 17f
            typeface = KojikiLook.face(ctx, false)
            setTextColor(color("share_pill_text"))
            setHintTextColor(color("share_label"))
            fun frame(on: Boolean) {
                background = field(color("share_pill_frame"), if (on) 2f else 1.25f)
                setPaddingRelative(dp(12f), dp(9f), dp(12f), dp(9f))
            }
            frame(false)
            setOnFocusChangeListener { _, on -> frame(on) }
            // kept by us, with everything else of the form
            isSaveEnabled = false
            setText(name)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) = refresh()
            })
        }
        form.addView(nameEdit, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        form.addView(caption(R.string.kojiki_share_icon))
        icons = FlexboxLayout(ctx).apply {
            fitsSystemWindows = false
            flexWrap = FlexWrap.WRAP
            // 6 dp between the tiles and none after the last, so that as many fit as the width takes
            setDividerDrawable(GradientDrawable().apply { setColor(Color.TRANSPARENT); setSize(dp(6f), dp(6f)) })
            setShowDivider(FlexboxLayout.SHOW_DIVIDER_MIDDLE)
        }
        form.addView(icons, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        otherIcons = FlexboxLayout(ctx).apply {
            fitsSystemWindows = false
            flexWrap = FlexWrap.WRAP
            setDividerDrawable(GradientDrawable().apply { setColor(Color.TRANSPARENT); setSize(dp(8f), dp(8f)) })
            setShowDivider(FlexboxLayout.SHOW_DIVIDER_MIDDLE)
        }
        form.addView(otherIcons, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8f) })
        form.addView(caption(R.string.kojiki_share_color))
        colors = KojikiLook.line(ctx)
        form.addView(
            HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false; addView(colors); KojikiLook.clipSideways(this) },
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        frameSwitch = switch(frameToo)
        textSwitch = switch(textToo)
        form.addView(switchRow(frameSwitch, R.string.kojiki_share_color_frame), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        form.addView(switchRow(textSwitch, R.string.kojiki_share_color_text), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return form
    }

    private fun field(frame: Int, width: Float) = GradientDrawable().apply {
        cornerRadius = dp(14f).toFloat()
        setColor(Color.TRANSPARENT)
        setStroke(dp(width).coerceAtLeast(1), frame)
    }

    private fun round(frame: Int, main: Boolean) = round(ctx, frame, main)

    private fun caption(what: Int): TextView =
        KojikiLook.text(ctx, getString(what), 13f, color("share_label")).apply { setPaddingRelative(0, dp(12f), 0, dp(4f)) }

    // Material's switch needs the app's own theme
    private fun switch(on: Boolean): MaterialSwitch =
        MaterialSwitch(requireContext()).apply {
            fitsSystemWindows = false
            isSaveEnabled = false
            minHeight = 0
            minimumHeight = 0
            KojikiPills.switch(this)
            isChecked = on
            setOnCheckedChangeListener { _, _ -> refresh() }
        }

    private fun switchRow(switch: MaterialSwitch, says: Int): View =
        KojikiLook.line(ctx).apply {
            setPaddingRelative(0, dp(4f), 0, dp(4f))
            addView(switch, KojikiLook.wrap())
            addView(
                KojikiLook.text(ctx, getString(says), 16f, color("share_pill_text")).apply { setPaddingRelative(dp(12f), 0, 0, 0) },
                LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            setOnClickListener { if (switch.isEnabled) switch.toggle() }
        }

    private fun foot(): View {
        fun footPill(label: String, main: Boolean, onTap: () -> Unit): TextView =
            KojikiLook.text(ctx, label, 14f, KojikiPills.labelColor(ctx, main, false), bold = main).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                background = KojikiPills.pill(ctx, main)
                setPaddingRelative(dp(22f), dp(8f), dp(22f), dp(8f))
                setOnClickListener { onTap() }
            }
        reset = footPill(getString(R.string.kojiki_share_reset), false) { reset() }
        val cancel = footPill(getString(R.string.lbl_cancel), false) { dismiss() }
        val save = footPill(getString(if (oldKey == null) R.string.kojiki_share_editor_add else R.string.lbl_save), true) { save() }
        return Foot(ctx, reset, cancel, save).apply { setPaddingRelative(dp(20f), dp(8f), dp(20f), dp(16f)) }
    }

    /** Where a direct target leads: a tap opens that app's own chooser again. */
    private fun fillSendTo() {
        val link = pill.link ?: return
        sendTo.removeAllViews()
        sendTo.addView(
            KojikiLook.line(ctx).apply {
                background = round(color("share_pill_frame"), false)
                setPaddingRelative(dp(12f), dp(7f), dp(14f), dp(7f))
                addView(
                    ImageView(ctx).apply { setImageDrawable(pill.appIcon() ?: KojikiSharePill.glyph(ctx, R.drawable.ic_share, null)) },
                    LinearLayout.LayoutParams(dp(22f), dp(22f)).apply { marginEnd = dp(8f) })
                addView(
                    KojikiLook.text(ctx, link.name, 15f, color("share_pill_text")).apply { isSingleLine = true; ellipsize = TextUtils.TruncateAt.END },
                    LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(
                    ImageView(ctx).apply { setImageDrawable(KojikiSharePill.glyph(ctx, R.drawable.ic_kojiki_fd_chevron, null)) },
                    LinearLayout.LayoutParams(dp(20f), dp(20f)))
                setOnClickListener {
                    try {
                        picker.launch(KojikiShare.Request(link.app, link.destination))
                    } catch (_: Exception) {
                        // the app went away, or does not let us in
                        toast(R.string.kojiki_share_app_missing)
                    }
                }
            },
            FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun fillIcons() {
        icons.removeAllViews()
        for (key in listOf(null) + KojikiSharePill.GLYPHS.map { it.first }) {
            val chosen = picture == null && key == icon
            icons.addView(
                ImageView(ctx).apply {
                    setImageDrawable(if (key == null) pill.ownIcon(ctx) else KojikiSharePill.glyph(ctx, KojikiSharePill.glyphRes(key), tint))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    background = GradientDrawable().apply {
                        cornerRadius = dp(10f).toFloat()
                        setColor(Color.TRANSPARENT)
                        setStroke(dp(if (chosen) 3f else 1f), color(if (chosen) "share_chosen" else "share_tile"))
                    }
                    setPaddingRelative(dp(9f), dp(9f), dp(9f), dp(9f))
                    isSelected = chosen
                    setOnClickListener {
                        icon = key
                        picture = null
                        fillIcons()
                        fillColors()
                        refresh()
                    }
                },
                FlexboxLayout.LayoutParams(dp(44f), dp(44f)))
        }
        otherIcons.removeAllViews()
        otherIcons.addView(otherIcon(R.string.kojiki_share_app_icon, R.drawable.ic_kojiki_fd_package, ofApp) { KojikiAppIconPicker.show(childFragmentManager) })
        otherIcons.addView(otherIcon(R.string.kojiki_share_picture, R.drawable.ic_kojiki_sg_image, !ofApp) { pictureAsk.launch() })
    }

    /** "App icon…" and "Picture…": the one in use wears what was chosen. */
    private fun otherIcon(says: Int, glyph: Int, itsKind: Boolean, onTap: () -> Unit): View {
        val chosen = picture?.takeIf { itsKind }?.let { KojikiSharePicture.decode(ctx, it) }
        return KojikiLook.line(ctx).apply {
            background = round(color(if (chosen != null) "share_chosen" else "share_pill_frame"), chosen != null)
            setPaddingRelative(dp(12f), dp(7f), dp(14f), dp(7f))
            addView(
                ImageView(ctx).apply { setImageDrawable(chosen ?: KojikiSharePill.glyph(ctx, glyph, null)) },
                LinearLayout.LayoutParams(dp(22f), dp(22f)).apply { marginEnd = dp(8f) })
            addView(KojikiLook.text(ctx, getString(says), 15f, color("share_pill_text"), bold = chosen != null).apply { maxLines = 1 }, KojikiLook.wrap())
            addView(
                ImageView(ctx).apply { setImageDrawable(KojikiSharePill.glyph(ctx, R.drawable.ic_kojiki_fd_chevron, null)) },
                LinearLayout.LayoutParams(dp(20f), dp(20f)))
            isSelected = chosen != null
            setOnClickListener { onTap() }
            layoutParams = FlexboxLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
        }
    }

    /** The icon chosen in [KojikiAppIconPicker]. */
    fun takeIcon(icon: Drawable) {
        if (ready) takePicture(KojikiSharePicture.ofIcon(icon), true)
    }

    private fun readPicture(uri: Uri) {
        val app = requireContext().applicationContext
        // it may be a large one
        lifecycleScope.launch {
            val read = withContext(Dispatchers.IO) { KojikiSharePicture.ofFile(app, uri) }
            if (!ready) return@launch
            if (read != null) takePicture(read, false) else toast(R.string.kojiki_share_picture_unreadable)
        }
    }

    private fun takePicture(new: String, isOfApp: Boolean) {
        picture = new
        ofApp = isOfApp
        icon = null
        fillIcons()
        fillColors()
        refresh()
    }

    private fun disc(fill: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fill)
        setStroke(dp(1f).coerceAtLeast(1), color("share_tile"))
    }

    /** The chosen colour has a ring around it with the ground between, so that it shows on yellow too. */
    private fun swatch(fill: Drawable, chosen: Boolean): Drawable {
        if (!chosen) return fill
        val ring = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setStroke(dp(3f), color("share_chosen"))
        }
        return LayerDrawable(arrayOf(ring, InsetDrawable(fill, dp(5f))))
    }

    private fun fillColors() {
        colors.removeAllViews()
        val now = tint
        // first the colours the icon has by itself
        val own: Drawable =
            if (icon != null) disc(color("share_pill_text"))
            else GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(color("icon_delete"), color("icon_block"), color("icon_message"), color("icon_connect"))
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(1f).coerceAtLeast(1), color("share_tile"))
            }
        colors.addView(
            KojikiLook.line(ctx).apply {
                background = round(color(if (now == null) "share_chosen" else "share_pill_frame"), now == null)
                setPaddingRelative(dp(4f), dp(4f), dp(12f), dp(4f))
                addView(View(ctx).apply { background = own }, LinearLayout.LayoutParams(dp(34f), dp(34f)).apply { marginEnd = dp(6f) })
                addView(KojikiLook.text(ctx, getString(R.string.kojiki_share_own_colors), 14f, color("share_pill_text"), bold = now == null), KojikiLook.wrap())
                setOnClickListener { pick(null) }
            },
            KojikiLook.wrap().apply { marginEnd = dp(8f) })
        for (c in KojikiSharePill.COLORS) {
            colors.addView(
                View(ctx).apply {
                    background = swatch(disc(c), now == c)
                    contentDescription = String.format("#%06X", c and 0xFFFFFF)
                    setOnClickListener { pick(c) }
                },
                LinearLayout.LayoutParams(dp(34f), dp(34f)).apply { marginEnd = dp(6f) })
        }
        // last any other colour; it shows the one in use when that is none of the swatches
        val other = now?.takeIf { it !in KojikiSharePill.COLORS }
        colors.addView(
            KojikiLook.text(ctx, "…", 16f, color("share_pill_text")).apply {
                gravity = Gravity.CENTER
                background = swatch(disc(other ?: Color.TRANSPARENT), other != null)
                contentDescription = getString(R.string.kojiki_share_color_other)
                setOnClickListener {
                    colorPicker = ColorPickerDialog.show(
                        requireContext(), now ?: color("share_pill_text"), R.string.kojiki_share_color, alpha = false,
                        previewOf = { pillView(changes(it)) }) { if (ready) pick(it) }
                }
            },
            LinearLayout.LayoutParams(dp(34f), dp(34f)))
    }

    private fun pick(c: Int?) {
        tint = c
        fillColors()
        fillIcons()
        refresh()
    }

    // ---- the state -----------------------------------------------------------------------------

    /** What differs from the pill as it is by itself; null for nothing. */
    private fun changes(tint: Int? = this.tint): KojikiShare.Edit? =
        KojikiShare.Edit(
            nameEdit.text.toString().trim().takeIf { it.isNotEmpty() && it != pill.name },
            icon, tint, tint != null && frameSwitch.isChecked, tint != null && textSwitch.isChecked,
            picture, picture != null && ofApp
        ).takeIf { it.isChanged }

    private fun refresh() {
        if (!ready) return
        val edit = changes()
        note.visibility = if (noteShown) View.VISIBLE else View.GONE
        nameEdit.hint = pill.name
        reset.visibility = if (edit != null) View.VISIBLE else View.GONE
        for (s in listOf(frameSwitch, textSwitch)) {
            s.isEnabled = tint != null
            // the switch dims itself; its words go with it
            (s.parent as? ViewGroup)?.getChildAt(1)?.alpha = if (tint != null) 1f else 0.38f
        }
        preview.removeAllViews()
        preview.addView(pillView(edit), FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(8f) })
    }

    /** The pill as it looks with [edit]. */
    private fun pillView(edit: KojikiShare.Edit?): View =
        KojikiLook.line(ctx).apply {
            background = round(pill.frameColor(ctx, edit), true)
            setPaddingRelative(dp(12f), dp(7f), dp(14f), dp(7f))
            addView(
                ImageView(ctx).apply { setImageDrawable(pill.icon(ctx, edit)) },
                LinearLayout.LayoutParams(dp(28f), dp(28f)).apply { marginEnd = dp(10f) })
            addView(
                KojikiLook.text(ctx, pill.shownName(edit), 16f, pill.textColor(ctx, edit)).apply {
                    typeface = Typeface.create(typeface, Typeface.BOLD)
                    isSingleLine = true
                    ellipsize = TextUtils.TruncateAt.END
                }, KojikiLook.wrap())
        }

    private fun reset() {
        icon = null
        picture = null
        tint = null
        frameSwitch.isChecked = false
        textSwitch.isChecked = false
        nameEdit.setText(pill.name)
        nameEdit.setSelection(nameEdit.length())
        fillIcons()
        fillColors()
        refresh()
    }

    /** Another destination in the same app; what was changed on the pill stays with it. */
    private fun sendElsewhere(picked: KojikiShare.Picked) {
        val c = requireContext()
        val link = KojikiShare.Link.of(c, pill.link?.app ?: return, picked)
        if (link.key != oldKey && KojikiShare.links(c).any { it.key == link.key }) {
            toast(R.string.kojiki_share_link_exists)
            return
        }
        // a name of one's own stays, the name of the old destination does not
        val named = changes()?.name != null
        pill = KojikiSharePill.of(c, link)
        noteShown = picked.guarded
        if (!named) nameEdit.setText(link.name)
        fillSendTo()
        fillIcons()
        refresh()
    }

    private fun save() {
        val c = requireContext()
        val link = pill.link
        if (link == null) KojikiShare.setEdit(c, pill.key, changes())
        else if (!KojikiShare.saveLink(c, oldKey, link, changes())) {
            toast(R.string.kojiki_share_link_exists)
            return
        }
        dismiss()
        dialogOfPills()?.takeIf { it.view != null }?.fill()
    }

    /** Reset at the left, the others at the right; Reset on a line of its own when that is too narrow. */
    @SuppressLint("ViewConstructor")
    private class Foot(context: Context, private val reset: View, private val cancel: View, private val save: View) : ViewGroup(context) {
        private val gap = KojikiLook.dp(context, 8f)
        private var stacked = false

        init {
            fitsSystemWindows = false
            addView(reset)
            addView(cancel)
            addView(save)
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val inside = (width - paddingLeft - paddingRight).coerceAtLeast(0)
            for (v in listOf(reset, cancel, save)) {
                v.measure(MeasureSpec.makeMeasureSpec(inside, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            }
            val right = cancel.measuredWidth + gap + save.measuredWidth
            stacked = reset.visibility == VISIBLE && reset.measuredWidth + gap + right > inside
            val above = if (stacked) reset.measuredHeight + gap else 0
            setMeasuredDimension(width, paddingTop + above + maxOf(cancel.measuredHeight, save.measuredHeight) + paddingBottom)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
            fun place(v: View, x: Int, y: Int) {
                val left = if (rtl) width - x - v.measuredWidth else x
                v.layout(left, y, left + v.measuredWidth, y + v.measuredHeight)
            }
            val y = paddingTop + if (stacked) reset.measuredHeight + gap else 0
            if (reset.visibility == VISIBLE) place(reset, paddingLeft, paddingTop)
            val x = width - paddingRight - save.measuredWidth
            place(save, x, y)
            place(cancel, x - gap - cancel.measuredWidth, y)
        }
    }
}
