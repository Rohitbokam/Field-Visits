package com.rohit.fieldvisits

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

class MainActivity : Activity() {
    private lateinit var db: VisitDatabase
    private val prefs by lazy { getSharedPreferences("demo", Context.MODE_PRIVATE) }
    private var online = true
    private var formOpen = false
    private lateinit var shop: EditText
    private lateinit var note: EditText
    private lateinit var outcome: Spinner
    private val outcomes = arrayOf(
        "Select outcome", "Order placed", "Follow-up needed",
        "Not interested", "Shop closed"
    )
    private val green = Color.parseColor("#176B55")
    private val ink = Color.parseColor("#172B25")
    private val muted = Color.parseColor("#52655D")
    private var currentScreen: String? = null
    private val deepGreen = Color.parseColor("#123E32")
    private val paleGreen = Color.parseColor("#E5F2EC")
    private val amber = Color.parseColor("#974B16")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = VisitDatabase(this)
        online = prefs.getBoolean("online", true)
        if (online) runCatching { sync() }
        if (savedInstanceState?.getBoolean("formOpen") == true) {
            showForm(savedInstanceState.getString("shop", ""), savedInstanceState.getString("note", ""),
                savedInstanceState.getInt("outcome"))
        } else showToday()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("formOpen", formOpen)
        if (formOpen) {
            outState.putString("shop", shop.text.toString())
            outState.putString("note", note.text.toString())
            outState.putInt("outcome", outcome.selectedItemPosition)
        }
        super.onSaveInstanceState(outState)
    }

    override fun onBackPressed() {
        if (formOpen) showToday() else super.onBackPressed()
    }

    override fun onDestroy() {
        db.close()
        super.onDestroy()
    }

    private fun sync() = VisitSync(db, VisitEndpoint { visit ->
        online && db.acceptLocally(visit)
    }).retry()

    private fun showToday() {
        formOpen = false
        val page = page("today")
        val visits = db.today()
        val synced = visits.count { it.state == SyncState.SYNCED }
        val waiting = db.unsynced().size

        page.addView(label("FIELD VISITS  /  WORKSPACE", 12, green, true))
        space(page, 6)
        page.addView(label("Today’s activity", 30, ink, true))
        page.addView(label(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")), 15, muted))
        space(page, 20)

        val overview = panel().apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(deepGreen, green)
            ).apply { cornerRadius = dp(20).toFloat() }
            setPadding(dp(18), dp(20), dp(18), dp(20))
        }
        overview.addView(label("TODAY'S VISITS", 12, Color.parseColor("#BCE3D4"), true))
        space(overview, 10)
        val metrics = LinearLayout(this)
        metric(metrics, visits.size, "Total")
        metric(metrics, synced, "Synced")
        metric(metrics, visits.size - synced, "Waiting")
        overview.addView(metrics)
        space(overview, 18)
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = visits.size.coerceAtLeast(1)
            this.progress = synced
            progressTintList = ColorStateList.valueOf(Color.parseColor("#A2E6C0"))
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#487E6C"))
            contentDescription = "$synced of ${visits.size} visits synced"
        }
        overview.addView(progress, LinearLayout.LayoutParams(-1, dp(8)))
        space(overview, 8)
        overview.addView(label("$synced of ${visits.size} visits synced", 13, Color.WHITE))
        page.addView(overview)
        space(page, 14)
        page.addView(button("+  Log a visit") { showForm() })
        space(page, 18)

        val connection = panel()
        connection.addView(label("Sync & connection", 19, ink, true))
        space(connection, 6)
        connection.addView(chip(if (online) "●  Demo online" else "●  Demo offline",
            if (online) green else amber, if (online) paleGreen else Color.parseColor("#FFF0DF")))
        space(connection, 8)
        val toggle = Switch(this).apply {
            text = "Demo connection"
            isChecked = online
            setTextColor(ink)
            minHeight = dp(48)
            setOnCheckedChangeListener { _, checked ->
                online = checked
                prefs.edit().putBoolean("online", checked).commit()
                if (online) retryWithMessage() else showToday()
            }
        }
        connection.addView(toggle)
        connection.addView(label("Local stub · $waiting waiting across all days", 13, muted))
        space(connection, 10)
        connection.addView(button("Retry unsynced", false) { retryWithMessage() }.apply {
            isEnabled = waiting > 0
            if (!isEnabled) alpha = .55f
        })
        page.addView(connection)
        space(page, 24)
        page.addView(label("Visit history", 21, ink, true))
        page.addView(label("Today · ${visits.size} recorded", 14, muted))
        space(page, 12)

        if (visits.isEmpty()) {
            val empty = panel()
            empty.addView(chip("READY", green, paleGreen))
            space(empty, 10)
            empty.addView(label("No visits yet", 19, ink, true))
            empty.addView(label("Your first visit will appear here, even without signal.", 15, muted))
            page.addView(empty)
        }
        for (visit in visits) {
            page.addView(visitCard(visit))
            space(page, 12)
        }
    }

    private fun metric(row: LinearLayout, count: Int, title: String) {
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(label(count.toString(), 27, Color.WHITE, true))
        column.addView(label(title, 13, Color.parseColor("#D5ECE3")))
        row.addView(column, LinearLayout.LayoutParams(0, -2, 1f))
    }

    private fun visitCard(visit: Visit): LinearLayout {
        val card = panel()
        card.addView(label(visit.shop, 20, ink, true))
        card.addView(label(visit.outcome, 15, muted))
        if (visit.note.isNotBlank()) {
            space(card, 8)
            card.addView(label(visit.note, 15, ink))
        }
        space(card, 12)
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val time = Instant.ofEpochMilli(visit.createdAt).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("h:mm a"))
        row.addView(label(time, 13, muted), LinearLayout.LayoutParams(0, -2, 1f))
        val status = when (visit.state) {
            SyncState.SYNCED -> chip("✓ Synced", green, paleGreen)
            SyncState.PENDING -> chip("Pending", amber, Color.parseColor("#FFF0DF"))
            SyncState.FAILED -> chip("Retry needed", Color.parseColor("#A12E32"), Color.parseColor("#FCE7E7"))
        }
        row.addView(status)
        card.addView(row)
        return card
    }

    private fun retryWithMessage() {
        try {
            val count = sync()
            Toast.makeText(this, if (online) "$count visit(s) synced" else "Offline. Visits remain saved.", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Sync could not finish. Try again.", Toast.LENGTH_SHORT).show()
        }
        showToday()
    }

    private fun showForm(savedShop: String = "", savedNote: String = "", savedOutcome: Int = 0) {
        formOpen = true
        val page = page("form")
        page.addView(button("‹ Today’s visits", false) { showToday() })
        space(page, 12)
        page.addView(label("Log a visit", 30, ink, true))
        page.addView(label("Capture the details of your shop visit.", 15, muted))
        space(page, 12)
        page.addView(chip("●  Saved on this device first", green, paleGreen))
        space(page, 20)
        val form = panel()
        form.addView(label("Visit details", 20, ink, true))
        space(form, 16)
        form.addView(label("Shop name *", 15, ink, true))
        space(form, 6)
        shop = input("e.g. Corner Market", savedShop, 100)
        form.addView(shop)
        space(form, 14)
        form.addView(label("Outcome *", 15, ink, true))
        space(form, 6)
        outcome = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, outcomes)
            setSelection(savedOutcome)
            contentDescription = "Visit outcome"
            minimumHeight = dp(48)
        }
        form.addView(outcome)
        space(form, 14)
        form.addView(label("Note (optional)", 15, ink, true))
        space(form, 6)
        note = input("What happened?", savedNote, 500, true)
        form.addView(note)
        space(form, 20)
        form.addView(button("Save visit") { saveVisit() })
        page.addView(form)
        space(page, 14)
        page.addView(label("No signal? Your visit stays saved until the next retry.", 13, muted))
    }

    private fun saveVisit() {
        val name = shop.text.toString().trim()
        if (name.isBlank()) {
            shop.error = "Enter a shop name"
            shop.requestFocus()
            return
        }
        val selectedOutcome = outcome.selectedItemPosition
        if (selectedOutcome == 0) {
            Toast.makeText(this, "Choose an outcome", Toast.LENGTH_SHORT).show()
            return
        }

        val visit = Visit(
            id = UUID.randomUUID().toString(),
            shop = name,
            outcome = outcomes[selectedOutcome],
            note = note.text.toString().trim(),
            createdAt = System.currentTimeMillis()
        )
        try {
            db.save(visit)
        } catch (_: Exception) {
            Toast.makeText(this, "Not saved. Please retry.", Toast.LENGTH_LONG).show()
            return
        }

        val keyboard = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        keyboard.hideSoftInputFromWindow(shop.windowToken, 0)
        if (online) runCatching { sync() }
        Toast.makeText(this, "Visit saved on device.", Toast.LENGTH_SHORT).show()
        showToday()
    }

    private fun page(screen: String): LinearLayout {
        val animate = currentScreen != screen
        currentScreen = screen
        val scroll = ScrollView(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#E3F2EA"), Color.parseColor("#F6F8F4"), Color.parseColor("#EEF3EC"))
            )
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(28))
        }
        scroll.addView(root)
        setContentView(scroll)
        if (animate) {
            root.alpha = 0f
            root.translationY = dp(12).toFloat()
            root.animate().alpha(1f).translationY(0f)
                .setDuration(260).setInterpolator(DecelerateInterpolator()).start()
        }
        return root
    }

    private fun panel() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = shape(Color.WHITE, 18, Color.parseColor("#DBE8E0"))
        elevation = dp(2).toFloat()
        setPadding(dp(16), dp(16), dp(16), dp(16))
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setLineSpacing(dp(3).toFloat(), 1f)
    }

    private fun chip(text: String, color: Int, fill: Int) = label(text, 13, color, true).apply {
        background = shape(fill, 20)
        setPadding(dp(10), dp(5), dp(10), dp(5))
        layoutParams = LinearLayout.LayoutParams(-2, -2)
    }

    private fun button(text: String, primary: Boolean = true, action: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 16f
        setTextColor(if (primary) Color.WHITE else green)
        val surface = if (primary) GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(deepGreen, green)
        ).apply { cornerRadius = dp(14).toFloat() }
        else shape(paleGreen, 14, Color.parseColor("#D3E5DB"))
        val feedback = if (primary) Color.parseColor("#33FFFFFF") else Color.parseColor("#22176B55")
        background = RippleDrawable(ColorStateList.valueOf(feedback), surface, null)
        minHeight = dp(54)
        setTypeface(typeface, Typeface.BOLD)
        setOnClickListener { action() }
    }

    private fun input(hint: String, value: String, max: Int, multiline: Boolean = false) = EditText(this).apply {
        this.hint = hint
        setText(value)
        filters = arrayOf(InputFilter.LengthFilter(max))
        textSize = 16f
        setTextColor(ink)
        if (multiline) {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
            gravity = Gravity.TOP
        } else {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
            isSingleLine = true
        }
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = shape(Color.parseColor("#F8FAF7"), 8, Color.parseColor("#C8D5CB"))
    }

    private fun shape(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }
    private fun space(parent: LinearLayout, height: Int) =
        parent.addView(View(this), LinearLayout.LayoutParams(1, dp(height)))
    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
}
