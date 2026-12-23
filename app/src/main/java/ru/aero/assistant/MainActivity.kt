package ru.aero.assistant

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.text.util.Linkify
import android.view.Gravity
import android.view.View
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val themes = listOf(
        "AERO (основная)" to intArrayOf(c("#F2A960"), c("#8A6070"), c("#2E2460")),
        "Cosmic Cyan" to intArrayOf(c("#00F2FE"), c("#0072FF"), c("#4A00E0")),
        "Event Horizon" to intArrayOf(c("#FFD200"), c("#FF6A00"), c("#8A2387")),
        "Nebula Violet" to intArrayOf(c("#F80759"), c("#B800FF"), c("#3E006B")),
        "Aurora Teal" to intArrayOf(c("#00F5A0"), c("#00D2FF"), c("#005C53")))
    private val prefs by lazy { getSharedPreferences("aero", MODE_PRIVATE) }
    private val history = mutableListOf<Pair<String, String>>()
    private lateinit var colors: IntArray
    private lateinit var page: FrameLayout
    private lateinit var sphere: Sphere
    private lateinit var status: TextView
    private var tts: TextToSpeech? = null
    private var tab = 0
    private var busy = false

    private fun c(s: String) = Color.parseColor(s)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun label(t: String, size: Float = 16f) = TextView(this).apply {
        text = t; textSize = size; setTextColor(Color.WHITE); setPadding(dp(8), dp(6), dp(8), dp(6))
    }
    private fun button(t: String, action: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; setTextColor(Color.WHITE)
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply { cornerRadius = dp(24).toFloat() }
        setOnClickListener { action() }
    }
    private fun field(hintText: String, value: String = "") = EditText(this).apply {
        hint = hintText; setText(value); setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        tts = TextToSpeech(this) { if (it == TextToSpeech.SUCCESS) tts?.language = Locale("ru", "RU") }
        tab = state?.getInt("tab") ?: 0
        build()
    }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("tab", tab) }
    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }

    private fun build() {
        colors = themes[prefs.getInt("theme", 0)].second
        window.statusBarColor = c("#0F1014")
        window.navigationBarColor = c("#0F1014")
        val root = column().apply { setBackgroundColor(c("#0F1014")); fitsSystemWindows = true; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(Logo(this, colors), dp(48), dp(48))
        head.addView(label("A E R O", 24f))
        root.addView(head)
        page = FrameLayout(this)
        root.addView(page, LinearLayout.LayoutParams(-1, 0, 1f))
        val nav = LinearLayout(this)
        listOf("Главная", "Диалог", "Настройки").forEachIndexed { i, name ->
            nav.addView(button(name) { show(i) }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        root.addView(nav)
        setContentView(root)
        show(tab)
    }

    private fun show(i: Int) {
        tab = i
        page.removeAllViews()
        page.addView(when (i) { 0 -> home(); 1 -> chat(); else -> settings() })
    }

    private fun home(): View = column().apply {
        gravity = Gravity.CENTER_HORIZONTAL
        sphere = Sphere(context, colors).apply { active = busy; setOnClickListener { listen() } }
        addView(sphere, LinearLayout.LayoutParams(-1, 0, 1f))
        status = label(if (busy) "Думаю…" else "Коснитесь сферы и говорите", 18f).apply { gravity = Gravity.CENTER }
        addView(status)
        addView(button("Говорить") { listen() }, -1, dp(52))
    }

    private fun chat(): View = column().apply {
        val list = column()
        history.forEach { (role, t) ->
            list.addView(label((if (role == "user") "Вы: " else "AERO: ") + t).apply {
                autoLinkMask = Linkify.WEB_URLS; text = text.toString()
                setLinkTextColor(colors[0])
            })
        }
        val scroll = ScrollView(context).apply { addView(list); post { fullScroll(View.FOCUS_DOWN) } }
        addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val input = field("Спросите или найдите…")
        addView(input, -1, -2)
        val row = LinearLayout(context)
        fun add(t: String, a: () -> Unit) = row.addView(button(t, a), LinearLayout.LayoutParams(0, dp(52), 1f))
        fun send(search: Boolean) { val t = input.text.toString().trim(); if (t.isNotEmpty()) { input.setText(""); handle(t, search) } }
        add("Отправить") { send(false) }
        add("Умный поиск") { send(true) }
        add("Голос") { listen() }
        addView(row)
    }

    private fun settings(): View = ScrollView(this).apply {
        val box = column()
        box.addView(label("Тема", 20f))
        themes.forEachIndexed { i, t ->
            val mark = if (i == prefs.getInt("theme", 0)) "✓ " else ""
            box.addView(button(mark + t.first) { prefs.edit().putInt("theme", i).apply(); build() }.apply {
                background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, t.second).apply { cornerRadius = dp(24).toFloat() }
            }, LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(6) })
        }
        box.addView(label("Ключ AnyModel (anymodel.org)"))
        val key = field("Вставьте ключ", prefs.getString("key", "")!!).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        box.addView(key)
        box.addView(label("Модель"))
        val model = field("Модель", prefs.getString("am_model", "gpt-6.2-sol")!!)
        box.addView(model)
        box.addView(button("Сохранить") {
            prefs.edit().putString("key", key.text.toString().trim()).putString("am_model", model.text.toString().trim()).apply()
            Toast.makeText(context, "Сохранено", Toast.LENGTH_SHORT).show()
        })
        addView(box)
    }

    private fun listen() {
        tts?.stop()
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
        try { startActivityForResult(i, 1) }
        catch (e: Exception) { Toast.makeText(this, "Нет службы распознавания речи", Toast.LENGTH_LONG).show() }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        val t = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (req == 1 && res == RESULT_OK && t != null) handle(t, t.lowercase().startsWith("найди"))
    }

    /** Команды телефона; null, если это не команда. */
    private fun command(t: String): String? {
        val s = t.lowercase()
        fun open(i: Intent, ok: String) = try { startActivity(i); ok } catch (e: Exception) { "Не получилось открыть" }
        val timer = Regex("таймер на (\\d+) мин").find(s)
        return when {
            timer != null -> open(Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, timer.groupValues[1].toInt() * 60), "Ставлю таймер")
            s.contains("который час") -> "Сейчас " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            s.startsWith("открой камеру") -> open(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Открываю камеру")
            s.startsWith("открой настройки") -> open(Intent(Settings.ACTION_SETTINGS), "Открываю настройки")
            s.startsWith("открой ") -> {
                val name = s.removePrefix("открой ").trim()
                val apps = packageManager.queryIntentActivities(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                val app = apps.firstOrNull { it.loadLabel(packageManager).toString().lowercase().contains(name) }
                if (app == null) "Не нашёл приложение «$name». Назовите его как под значком."
                else open(packageManager.getLaunchIntentForPackage(app.activityInfo.packageName)!!, "Открываю")
            }
            else -> null
        }
    }

    private fun handle(t: String, search: Boolean) {
        if (busy) return
        history.add("user" to t)
        command(t)?.let { answer(it); return }
        val key = prefs.getString("key", "")!!
        if (key.isEmpty()) { answer("Добавьте ключ API в настройках."); return }
        busy = true
        show(tab)
        val snapshot = history.toList()
        val model = prefs.getString("am_model", "gpt-6.2-sol")!!
        thread {
            val r = try { Ai.ask(key, model, snapshot, search) } catch (e: Exception) { "Нет связи или неверный ответ сервера." }
            runOnUiThread { busy = false; answer(r) }
        }
    }

    private fun answer(r: String) {
        history.add("model" to r)
        show(1)
        tts?.speak(r.substringBefore("http").take(600), TextToSpeech.QUEUE_FLUSH, null, "a")
    }
}
