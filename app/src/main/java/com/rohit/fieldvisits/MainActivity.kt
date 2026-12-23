package com.rohit.fieldvisits

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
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
    private val background = Color.parseColor("#F4F6F2")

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
        val page = page()
        page.addView(label("Field Visits", 30, ink, true))
        page.addView(label(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), 15, muted))
        space(page, 22)
        val connection = panel()
        connection.addView(label("Demo connection", 15, ink, true))
        val toggle = Switch(this).apply {
            text = if (online) "Online (local stub)" else "Offline (simulated)"
            isChecked = online
            setTextColor(muted)
            setOnCheckedChangeListener { _, checked ->
                online = checked
                prefs.edit().putBoolean("online", checked).commit()
                if (online) retryWithMessage() else showToday()
            }
        }
        connection.addView(toggle)
        connection.addView(label("Visits are saved on this device first. Toggle offline to test a failed sync.", 13, muted))
        page.addView(connection)
        space(page, 12)
        val all = db.today()
        val waiting = db.unsynced().size
        val summary = panel()
        summary.addView(label("Today  ·  ${all.size} visits", 21, ink, true))
        summary.addView(label("${all.count { it.state == SyncState.SYNCED }} synced  •  $waiting waiting across all days", 14, muted))
        space(summary, 10)
        summary.addView(button("Retry unsynced", false) { retryWithMessage() }.apply { isEnabled = waiting > 0 })
        page.addView(summary)
        space(page, 12)
        page.addView(button("+ Log a visit") { showForm() })
        space(page, 18)
        if (all.isEmpty()) {
            val empty = panel()
            empty.addView(label("No visits today", 19, ink, true))
            empty.addView(label("Log your first shop visit. You can do it without signal.", 15, muted))
            page.addView(empty)
        }
        for (visit in all) {
            val card = panel()
            card.addView(label(visit.shop, 19, ink, true))
            card.addView(label(visit.outcome, 15, muted))
            if (visit.note.isNotBlank()) card.addView(label(visit.note, 15, ink))
            space(card, 8)
            val time = Instant.ofEpochMilli(visit.createdAt).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("h:mm a"))
            val status = when (visit.state) {
                SyncState.SYNCED -> "Synced"
                SyncState.PENDING -> "Pending"
                SyncState.FAILED -> "Sync failed · retry"
            }
            card.addView(label("$time  •  $status", 13, if (visit.state == SyncState.SYNCED) green else Color.parseColor("#974B16"), true))
            page.addView(card)
            space(page, 10)
        }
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
        val page = page()
        page.addView(button("‹ Today’s visits", false) { showToday() })
        space(page, 12)
        page.addView(label("Log a visit", 30, ink, true))
        page.addView(label("Works even when you’re offline.", 15, muted))
        space(page, 20)
        val form = panel()
        form.addView(label("Shop name", 15, ink, true))
        shop = input("e.g. Corner Market", savedShop, 100)
        form.addView(shop)
        space(form, 14)
        form.addView(label("Outcome", 15, ink, true))
        outcome = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, outcomes)
            setSelection(savedOutcome)
            contentDescription = "Visit outcome"
            minimumHeight = dp(48)
        }
        form.addView(outcome)
        space(form, 14)
        form.addView(label("Note (optional)", 15, ink, true))
        note = input("What happened?", savedNote, 500, true)
        form.addView(note)
        space(form, 20)
        form.addView(button("Save visit") { saveVisit() })
        page.addView(form)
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

    private fun page(): LinearLayout {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(this@MainActivity.background)
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        scroll.addView(root)
        setContentView(scroll)
        return root
    }

    private fun panel() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = shape(Color.WHITE, 16, Color.parseColor("#DEE5DF"))
        setPadding(dp(16), dp(16), dp(16), dp(16))
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setLineSpacing(dp(3).toFloat(), 1f)
    }

    private fun button(text: String, primary: Boolean = true, action: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 16f
        setTextColor(if (primary) Color.WHITE else green)
        background = shape(if (primary) green else Color.parseColor("#E5F2EC"), 10)
        minHeight = dp(48)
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
