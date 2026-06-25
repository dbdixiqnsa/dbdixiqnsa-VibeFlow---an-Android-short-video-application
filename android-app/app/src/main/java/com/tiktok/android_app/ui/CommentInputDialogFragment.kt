package com.tiktok.android_app.ui

import android.content.Context
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.shape.CornerFamily
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel
import com.tiktok.android_app.R
import com.tiktok.android_app.adapter.EmojiPickerAdapter
import com.tiktok.android_app.adapter.RecentEmojiAdapter
import com.tiktok.android_app.util.EmojiStorage

/**
 * 独立的评论输入弹窗，避免原底部评论列表受软键盘影响
 */
class CommentInputDialogFragment : BottomSheetDialogFragment() {

    private lateinit var commentEditText: EditText
    private lateinit var sendButton: TextView
    private lateinit var emojiToggleButton: ImageView
    private lateinit var emojiPickerContainer: View
    private lateinit var emojiRecyclerView: RecyclerView
    private lateinit var recentEmojiRecyclerView: RecyclerView
    private lateinit var emojiPickerAdapter: EmojiPickerAdapter
    private lateinit var recentEmojiAdapter: RecentEmojiAdapter

    private var onSendListener: ((String) -> Unit)? = null
    private var onDraftChangedListener: ((String) -> Unit)? = null
    private var onDialogDismissListener: (() -> Unit)? = null
    private var behavior: BottomSheetBehavior<FrameLayout>? = null
    private val emojiStorage by lazy { EmojiStorage(requireContext()) }
    private val emojiPalette = listOf(
        "😀","😁","😂","🤣","😊","😇","🙂","🙃","😉","😍","🥰","😘","😗","😚","😋","😜",
        "🤪","😎","🤩","🥳","🤗","🤔","🤨","😐","😑","😶","🙄","😏","😣","😥","😮","🤐",
        "😯","😪","😴","😌","😛","😝","🤤","😓","😔","😕","🙁","☹️","😖","😫","😩","🥺",
        "😢","😭","😤","😠","😡","🤬","🤯","😳","🥵","🥶","😱","😨","😰","😓","🤢","🤮",
        "🤧","😇","🤠","🥸","😺","😸","😹","😻","😼","😾","🙈","🙉","🙊","💀","☠️","👻",
        "👽","🤖","💩","❤️","🧡","💛","💚","💙","💜","🖤","🤍","🤎","💔","❣️","💕","💞",
        "💓","💗","💖","💘","💝","💟","💌","👍","👏","🙏","💪","🌹","🌸","🌼","🌻","🌺","🌷",
        "🍀","🍃","🔥","✨","⭐","🌟","💫","⚡","☄️","🌈","❄️","☀️","🌙","⭐","🎉","🎊",
        "🎈","🎁","💡","📌","📎","✏️","📚","🎵","🎧","🎮","⚽","🏀","🏈","⚾","🎾","🥎","🏐"
    )
    private val textWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            updateSendButtonState()
        }

        override fun afterTextChanged(s: Editable?) {}
    }

    companion object {
        private const val ARG_HINT = "arg_hint"
        private const val ARG_INITIAL_TEXT = "arg_initial_text"

        fun newInstance(hint: String?, initialText: String? = null): CommentInputDialogFragment {
            val fragment = CommentInputDialogFragment()
            fragment.arguments = Bundle().apply {
                putString(ARG_HINT, hint)
                putString(ARG_INITIAL_TEXT, initialText)
            }
            return fragment
        }
    }

    fun setOnSendListener(listener: (String) -> Unit) {
        onSendListener = listener
    }

    fun setOnDraftChangedListener(listener: (String) -> Unit) {
        onDraftChangedListener = listener
    }

    fun setOnDialogDismissListener(listener: () -> Unit) {
        onDialogDismissListener = listener
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): BottomSheetDialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.window?.clearFlags(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
        )
        dialog.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
        dialog.setOnShowListener {
            setupBottomSheetBehavior(dialog)
            focusAndShowKeyboard()
        }
        return dialog
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_comment_input_dialog, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        commentEditText = view.findViewById(R.id.dialogCommentEditText)
        sendButton = view.findViewById(R.id.dialogSendButton)
        emojiToggleButton = view.findViewById(R.id.dialogEmojiToggleButton)
        emojiPickerContainer = view.findViewById(R.id.dialogEmojiPickerContainer)
        emojiRecyclerView = view.findViewById(R.id.dialogEmojiRecyclerView)
        recentEmojiRecyclerView = view.findViewById(R.id.dialogRecentEmojiRecyclerView)

        val providedHint = arguments?.getString(ARG_HINT)
        val initialText = arguments?.getString(ARG_INITIAL_TEXT)
        commentEditText.hint = providedHint ?: getString(R.string.comment_input_hint)
        if (!initialText.isNullOrBlank()) {
            commentEditText.setText(initialText)
            commentEditText.setSelection(initialText.length)
        }

        sendButton.setOnClickListener { handleSendAction() }
        view.setOnClickListener { /* consume */ }
        setupActionButtons()

        commentEditText.addTextChangedListener(textWatcher)
        updateSendButtonState()
        focusAndShowKeyboard()
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        hideKeyboard()
        val currentDraft = if (this::commentEditText.isInitialized) {
            commentEditText.text?.toString().orEmpty()
        } else {
            ""
        }
        onDraftChangedListener?.invoke(currentDraft)
        onDialogDismissListener?.invoke()
    }

    override fun onDestroyView() {
        commentEditText.removeTextChangedListener(textWatcher)
        super.onDestroyView()
    }

    private fun handleSendAction() {
        val rawText = commentEditText.text?.toString()?.trim().orEmpty()
        if (rawText.isEmpty()) {
            context?.let { UnifiedToast.showCenter(it, it.getString(R.string.comment_input_hint), ColorTheme.DARK_TRANSPARENT) }
            updateSendButtonState()
            return
        }
        onSendListener?.invoke(rawText)
        commentEditText.text?.clear()
        updateSendButtonState()
        hideEmojiPicker()
        dismiss()
    }

    private fun updateSendButtonState() {
        val hasInput = !commentEditText.text.isNullOrBlank()
        sendButton.isEnabled = hasInput
        sendButton.alpha = if (hasInput) 1f else 0.4f
    }

    private fun ensureSoftInputMode() {
        dialog?.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
    }

    private fun showKeyboard() {
        if (!isAdded || !this::commentEditText.isInitialized) return
        val imm = context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val wasShown = imm?.showSoftInput(commentEditText, InputMethodManager.SHOW_IMPLICIT) ?: false
        if (!wasShown) {
            imm?.toggleSoftInput(InputMethodManager.SHOW_FORCED, InputMethodManager.HIDE_IMPLICIT_ONLY)
        }
    }

    private fun hideKeyboard() {
        val imm = context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        view?.windowToken?.let { token ->
            imm?.hideSoftInputFromWindow(token, 0)
        }
    }

    override fun onResume() {
        super.onResume()
        focusAndShowKeyboard()
    }

    private fun focusAndShowKeyboard() {
        if (!this::commentEditText.isInitialized) {
            return
        }
        commentEditText.post {
            commentEditText.requestFocus()
            ensureSoftInputMode()
            showKeyboard()
        }
    }

    private fun setupBottomSheetBehavior(bottomSheetDialog: BottomSheetDialog) {
        val bottomSheet =
            bottomSheetDialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
        bottomSheet?.let { sheet ->
            val cornerRadius = resources.getDimension(R.dimen.comment_sheet_corner_radius)
            val backgroundColor = requireContext().getColor(R.color.comment_sheet_background)
            val shapeAppearanceModel = ShapeAppearanceModel.Builder()
                .setTopLeftCorner(CornerFamily.ROUNDED, cornerRadius)
                .setTopRightCorner(CornerFamily.ROUNDED, cornerRadius)
                .build()
            val materialShapeDrawable = MaterialShapeDrawable(shapeAppearanceModel).apply {
                fillColor = ColorStateList.valueOf(backgroundColor)
                elevation = sheet.elevation
            }
            sheet.background = materialShapeDrawable

            val sheetBehavior = bottomSheetDialog.behavior
            sheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED
            sheetBehavior.skipCollapsed = true
            sheetBehavior.isDraggable = true
            behavior = sheetBehavior
        }
    }

    private fun setupActionButtons() {
        emojiToggleButton.setOnClickListener {
            toggleEmojiPicker()
        }
        setupEmojiLists()
    }

    private fun setupEmojiLists() {
        emojiPickerAdapter = EmojiPickerAdapter { emoji ->
            handleEmojiSelected(emoji)
        }
        emojiRecyclerView.apply {
            layoutManager = GridLayoutManager(requireContext(), 6)
            adapter = emojiPickerAdapter
            setHasFixedSize(true)
            ViewCompat.setNestedScrollingEnabled(this, true)
        }
        emojiPickerAdapter.submitList(emojiPalette)

        recentEmojiAdapter = RecentEmojiAdapter { emoji ->
            handleEmojiSelected(emoji)
        }
        recentEmojiRecyclerView.apply {
            layoutManager = GridLayoutManager(requireContext(), EmojiStorage.MAX_RECENT_EMOJIS)
            adapter = recentEmojiAdapter
            setHasFixedSize(true)
            ViewCompat.setNestedScrollingEnabled(this, false)
        }
        refreshRecentEmojis()
    }

    private fun refreshRecentEmojis() {
        val storedRecent = emojiStorage.loadRecentEmojis()
        val recentToDisplay = if (storedRecent.isEmpty()) {
            emojiPalette.take(EmojiStorage.MAX_RECENT_EMOJIS)
        } else {
            val fallbackEmojis = emojiPalette.filterNot { storedRecent.contains(it) }
            (storedRecent + fallbackEmojis).take(EmojiStorage.MAX_RECENT_EMOJIS)
        }
        recentEmojiRecyclerView.isVisible = recentToDisplay.isNotEmpty()
        recentEmojiAdapter.submitList(recentToDisplay)
    }

    private fun handleEmojiSelected(emoji: String) {
        appendEmojiToInput(emoji)
        emojiStorage.recordEmojiUsage(emoji)
        refreshRecentEmojis()
    }

    private fun appendEmojiToInput(emoji: String) {
        val text = commentEditText.text ?: return
        val start = commentEditText.selectionStart.coerceAtLeast(0)
        val end = commentEditText.selectionEnd.coerceAtLeast(0)
        val min = kotlin.math.min(start, end)
        val max = kotlin.math.max(start, end)
        text.replace(min, max, emoji)
        val cursor = min + emoji.length
        commentEditText.setSelection(cursor.coerceAtMost(text.length))
    }

    private fun toggleEmojiPicker() {
        if (emojiPickerContainer.isVisible) {
            hideEmojiPicker()
        } else {
            showEmojiPicker()
        }
    }

    private fun showEmojiPicker() {
        hideKeyboard()
        emojiPickerContainer.visibility = View.VISIBLE
        emojiToggleButton.setImageResource(R.drawable.ic_keyboard_new)
    }

    private fun hideEmojiPicker() {
        emojiPickerContainer.visibility = View.GONE
        emojiToggleButton.setImageResource(R.drawable.ic_emoji)
        commentEditText.post {
            commentEditText.requestFocus()
            ensureSoftInputMode()
            showKeyboard()
        }
    }
}

