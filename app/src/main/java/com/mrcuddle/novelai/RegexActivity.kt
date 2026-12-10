package com.mrcuddle.novelai

import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextWatcher
import android.text.Editable
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

class RegexActivity : ComponentActivity() {
    // A single worker, no queue: a pathological pattern cannot spawn unbounded workers.
    companion object {
        private val worker = ThreadPoolExecutor(0, 1, 30, TimeUnit.SECONDS, SynchronousQueue<Runnable>())
    }

    private val handler = Handler(Looper.getMainLooper())
    private var revision = 0
    private var result: RegexTools.Result? = null
    private lateinit var status: TextView
    private lateinit var preview: TextView
    private lateinit var apply: Button
    private lateinit var copy: Button
    private lateinit var run: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Regex find & replace"
        val processText = intent.action == Intent.ACTION_PROCESS_TEXT
        val canReplace = processText && !intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
        val selected = if (processText) intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty() else ""
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (16 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding, padding, padding)
        }
        fun label(text: String) = TextView(this).apply { this.text = text; panel.addView(this) }
        fun field(hint: String, multiline: Boolean = false) = EditText(this).apply {
            this.hint = hint
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                (if (multiline) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            if (multiline) minLines = 4 else setSingleLine(true)
            panel.addView(this)
        }
        fun check(text: String) = CheckBox(this).apply { this.text = text; panel.addView(this) }
        fun button(text: String) = Button(this).apply { this.text = text; panel.addView(this) }

        label("Regex find & replace")
        label("Enter or paste text, then preview the replacement. No story text is uploaded.")
        val source = field("Text to process", true)
        source.setText(selected)
        val pattern = field("Regex pattern, e.g. \\s+")
        val replacement = field("Replacement (empty deletes matches)")
        label("Use \$1, \$2 for capture groups. Preview before replacing.")
        val ignoreCase = check("Ignore case (i)")
        val multiline = check("Multiline anchors (m)")
        val dotAll = check("Dot matches newline (s)")
        val firstOnly = check("Replace first match only")
        run = button("Preview replacement")
        status = label("")
        preview = label("").apply { setTextIsSelectable(true) }
        apply = button("Replace selected text").apply { visibility = if (canReplace) View.VISIBLE else View.GONE }
        copy = button("Copy result")
        button("Close").setOnClickListener { finish() }
        apply.isEnabled = false
        copy.isEnabled = false

        fun invalidate() {
            revision++
            result = null
            status.text = ""
            preview.text = ""
            apply.isEnabled = false
            copy.isEnabled = false
            run.isEnabled = true
        }
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { invalidate() }
            override fun afterTextChanged(s: Editable?) {}
        }
        listOf(source, pattern, replacement).forEach { it.addTextChangedListener(watcher) }
        listOf(ignoreCase, multiline, dotAll, firstOnly).forEach { it.setOnCheckedChangeListener { _, _ -> invalidate() } }

        run.setOnClickListener {
            invalidate()
            val ticket = revision
            val input = source.text.toString()
            val expression = pattern.text.toString()
            val replace = replacement.text.toString()
            val flags = mutableSetOf<RegexOption>()
            if (ignoreCase.isChecked) flags.add(RegexOption.IGNORE_CASE)
            if (multiline.isChecked) flags.add(RegexOption.MULTILINE)
            if (dotAll.isChecked) flags.add(RegexOption.DOT_MATCHES_ALL)
            val first = firstOnly.isChecked
            run.isEnabled = false
            status.text = "Processing…"
            try {
                worker.execute {
                    val computed = try {
                        RegexTools.run(input, expression, replace, flags, first)
                    } catch (_: IllegalArgumentException) {
                        null
                    } catch (_: IndexOutOfBoundsException) {
                        null
                    } catch (_: StackOverflowError) {
                        null
                    }
                    handler.post {
                        if (isFinishing || isDestroyed || ticket != revision) return@post
                        revision++
                        run.isEnabled = true
                        result = computed
                        if (computed == null) {
                            status.text = "Invalid pattern, replacement, or size limit exceeded."
                        } else {
                            status.text = "${computed.matches} replacement(s)"
                            preview.text = computed.text
                            apply.isEnabled = computed.matches > 0
                            copy.isEnabled = true
                        }
                    }
                }
                handler.postDelayed({
                    if (ticket == revision && !isFinishing && !isDestroyed) {
                        revision++
                        run.isEnabled = true
                        status.text = "Pattern took too long. Try a simpler pattern. A busy worker must finish before retrying."
                    }
                }, 2000)
            } catch (_: RejectedExecutionException) {
                run.isEnabled = true
                status.text = "Previous pattern is still running. Try again later."
            }
        }
        apply.setOnClickListener {
            val text = result?.text ?: return@setOnClickListener
            if (canReplace) {
                setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, text))
                finish()
            }
        }
        copy.setOnClickListener {
            val text = result?.text ?: return@setOnClickListener
            getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Regex result", text))
            status.text = "Result copied"
        }
        val scroll = ScrollView(this).apply { addView(panel) }
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val padding = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom)
            insets
        }
        setContentView(scroll)
    }
}
