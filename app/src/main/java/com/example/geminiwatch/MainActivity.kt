package com.example.geminiwatch

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val prefsName = "gemini_watch_prefs"
    private val keyApi = "api_key"
    private val keyModel = "model"
    private val defaultModel = "gemini-4-hydrogen"

    private val networkExecutor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(prefsName, MODE_PRIVATE)
        var apiKey = prefs.getString(keyApi, "") ?: ""
        var selectedModel = prefs.getString(keyModel, defaultModel) ?: defaultModel

        val metrics = resources.displayMetrics
        val pad = (minOf(metrics.widthPixels, metrics.heightPixels) * 0.14f).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(pad, pad, pad, pad)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val titleView = TextView(this).apply {
            text = "Gemini "
            setTextColor(Color.parseColor("#9CA3AF"))
            textSize = 12f
        }

        val keyButton = Button(this).apply {
            text = "Ключ"
            setTextColor(Color.parseColor("#60A5FA"))
            setBackgroundColor(Color.TRANSPARENT)
            textSize = 12f
            setPadding(8, 0, 8, 0)
        }

        topBar.addView(titleView)
        topBar.addView(keyButton)

        val settingsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeCardBackground("#141418", "#27272A", 14f)
            setPadding(16, 12, 16, 12)
            visibility = if (apiKey.isEmpty()) View.VISIBLE else View.GONE
        }

        val keyInput = EditText(this).apply {
            hint = "Вставьте API-ключ"
            setText(apiKey)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#6B7280"))
            textSize = 13f
        }

        val modelInput = EditText(this).apply {
            hint = "Модель (напр. gemini-4-hydrogen)"
            setText(selectedModel)
            inputType = InputType.TYPE_CLASS_TEXT
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#6B7280"))
            textSize = 13f
        }

        val saveButton = Button(this).apply {
            text = "Сохранить"
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.parseColor("#60A5FA"))
            textSize = 13f
        }

        settingsBox.addView(keyInput)
        settingsBox.addView(modelInput)
        settingsBox.addView(saveButton)

        val chatView = TextView(this).apply {
            text = if (apiKey.isEmpty()) {
                "Введите API-ключ и нажмите «Сохранить»."
            } else {
                "Готово. Модель: $selectedModel"
            }
            setTextColor(Color.parseColor("#F3F4F6"))
            textSize = 14f
            setPadding(16, 14, 16, 14)
        }

        val scrollView = ScrollView(this).apply {
            background = makeCardBackground("#141418", "#27272A", 18f)
            addView(chatView)
        }

        val scrollParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
            1f
        ).apply {
            topMargin = 8
            bottomMargin = 8
        }

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val promptInput = EditText(this).apply {
            hint = "Вопрос..."
            inputType = InputType.TYPE_CLASS_TEXT
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#6B7280"))
            background = makeCardBackground("#141418", "#27272A", 14f)
            setPadding(14, 10, 14, 10)
            textSize = 14f
        }

        val promptParams = LinearLayout.LayoutParams(
            0,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            1f
        ).apply {
            marginEnd = 8
        }

        val sendButton = Button(this).apply {
            text = "Ок"
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.parseColor("#60A5FA"))
            textSize = 14f
        }

        inputRow.addView(promptInput, promptParams)
        inputRow.addView(sendButton)

        root.addView(topBar)
        root.addView(settingsBox)
        root.addView(scrollView, scrollParams)
        root.addView(inputRow)
        setContentView(root)

        keyButton.setOnClickListener {
            settingsBox.visibility =
                if (settingsBox.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        saveButton.setOnClickListener {
            apiKey = keyInput.text.toString().trim()
            selectedModel = modelInput.text.toString().trim().ifEmpty { defaultModel }
            prefs.edit()
                .putString(keyApi, apiKey)
                .putString(keyModel, selectedModel)
                .apply()
            settingsBox.visibility = View.GONE
            chatView.text = "Сохранено. Модель: $selectedModel"
        }

        sendButton.setOnClickListener {
            val question = promptInput.text.toString().trim()
            if (question.isEmpty()) return@setOnClickListener

            if (apiKey.isEmpty()) {
                settingsBox.visibility = View.VISIBLE
                chatView.text = "Сначала укажите API-ключ."
                return@setOnClickListener
            }

            promptInput.setText("")
            sendButton.isEnabled = false
            chatView.text = "Вы: $question\n\nДумаю..."

            val currentKey = apiKey
            val currentModel = selectedModel

            networkExecutor.execute {
                val resultText = try {
                    requestGemini(currentKey, currentModel, question)
                } catch (e: Exception) {
                    "Ошибка: ${e.message ?: "сбой сети"}"
                }

                runOnUiThread {
                    chatView.text = "Вы: $question\n\nGemini: $resultText"
                    scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
                    sendButton.isEnabled = true
                }
            }
        }
    }

    private fun requestGemini(apiKey: String, model: String, prompt: String): String {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }

        val payload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(
                        JSONObject().put("text", "Отвечай кратко и по делу, для маленького экрана часов.")
                    )
                )
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
        }

        OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
            writer.write(payload.toString())
            writer.flush()
        }

        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val rawResponse = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        connection.disconnect()

        val json = JSONObject(rawResponse)
        if (code !in 200..299) {
            val errMsg = json.optJSONObject("error")?.optString("message") ?: "HTTP $code"
            throw IllegalStateException(errMsg)
        }

        val candidates = json.optJSONArray("candidates") ?: return "Пустой ответ"
        val firstCandidate = candidates.optJSONObject(0) ?: return "Пустой ответ"
        val parts = firstCandidate.optJSONObject("content")?.optJSONArray("parts") ?: return "Пустой ответ"

        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i)
            val text = part?.optString("text", "") ?: ""
            sb.append(text)
        }

        return sb.toString().trim().ifEmpty { "Пустой ответ" }
    }

    private fun makeCardBackground(fillHex: String, strokeHex: String, radiusPx: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.parseColor(fillHex))
            setStroke(2, Color.parseColor(strokeHex))
            cornerRadius = radiusPx
        }
    }

    override fun onDestroy() {
        networkExecutor.shutdownNow()
        super.onDestroy()
    }
}
