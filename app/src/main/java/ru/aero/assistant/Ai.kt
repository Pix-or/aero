package ru.aero.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Ai {
    private const val BASE = "https://anymodel.org/v1"

    /** history: пары (роль "user"/"model", текст). Вызывать не из главного потока. */
    fun ask(key: String, model: String, history: List<Pair<String, String>>, search: Boolean): String {
        val msgs = JSONArray().put(JSONObject().put("role", "system")
            .put("content", "Ты AERO, голосовой ассистент. Отвечай кратко, по-русски, без разметки."))
        history.takeLast(10).forEach { (role, text) ->
            msgs.put(JSONObject().put("role", if (role == "user") "user" else "assistant").put("content", text))
        }
        val body = JSONObject().put("model", model)
        if (search) body.put("input", msgs).put("tools", JSONArray().put(JSONObject().put("type", "web_search")))
        else body.put("messages", msgs)

        val con = URL(BASE + if (search) "/responses" else "/chat/completions").openConnection() as HttpURLConnection
        con.requestMethod = "POST"
        con.connectTimeout = 15000
        con.readTimeout = 90000
        con.doOutput = true
        con.setRequestProperty("Content-Type", "application/json")
        con.setRequestProperty("Authorization", "Bearer $key")
        con.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = con.responseCode
        if (search && code in listOf(400, 404, 422, 501))
            return "Поиск не сработал (код $code). Ответ без поиска:\n" + ask(key, model, history, false)
        if (code != 200) return "Ошибка $code. Проверьте ключ, баланс и название модели."

        val json = JSONObject(con.inputStream.bufferedReader().readText())
        if (!search) return json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")

        val out = StringBuilder()
        val links = linkedSetOf<String>()
        val output = json.getJSONArray("output")
        for (i in 0 until output.length()) {
            val content = output.getJSONObject(i).optJSONArray("content") ?: continue
            for (j in 0 until content.length()) {
                val part = content.getJSONObject(j)
                out.append(part.optString("text"))
                val notes = part.optJSONArray("annotations") ?: continue
                for (k in 0 until notes.length()) {
                    val url = notes.getJSONObject(k).optString("url")
                    if (url.isNotEmpty()) links.add(url)
                }
            }
        }
        if (links.isEmpty()) out.append("\n\n(Источников нет: возможно, ответ без поиска в интернете.)")
        links.take(4).forEach { out.append("\n\n").append(it) }
        return out.toString()
    }
}
