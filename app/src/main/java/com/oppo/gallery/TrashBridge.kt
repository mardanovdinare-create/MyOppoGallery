package com.oppo.gallery

import android.content.Context
import android.net.Uri
import android.webkit.JavascriptInterface
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class TrashBridge(private val context: Context) {

    private val trashDir = File(context.filesDir, "trash").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("gallery_trash", Context.MODE_PRIVATE)

    private fun readList(): JSONArray {
        val raw = prefs.getString("items", "[]") ?: "[]"
        return JSONArray(raw)
    }

    private fun writeList(list: JSONArray) {
        prefs.edit().putString("items", list.toString()).apply()
    }

    @JavascriptInterface
    fun getTrashItems(): String = readList().toString()

    @JavascriptInterface
    fun moveToTrash(uriString: String, displayName: String, isVideo: Boolean): Boolean {
        return try {
            val id = UUID.randomUUID().toString()
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val target = File(trashDir, "${id}_$safeName")

            context.contentResolver.openInputStream(Uri.parse(uriString))?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return false

            val list = readList()
            val entry = JSONObject().apply {
                put("id", id)
                put("originalUri", uriString)
                put("trashPath", target.absolutePath)
                put("name", displayName)
                put("isVideo", isVideo)
                put("deletedAt", System.currentTimeMillis())
            }
            list.put(entry)
            writeList(list)
            true
        } catch (_: Exception) {
            false
        }
    }

    @JavascriptInterface
    fun restoreItem(id: String): Boolean {
        val list = readList()
        val updated = JSONArray()
        var restored = false

        for (i in 0 until list.length()) {
            val item = list.getJSONObject(i)
            if (item.getString("id") == id) {
                val trashFile = File(item.getString("trashPath"))
                val originalUri = Uri.parse(item.getString("originalUri"))
                try {
                    context.contentResolver.openOutputStream(originalUri)?.use { out ->
                        trashFile.inputStream().use { input -> input.copyTo(out) }
                    }
                    trashFile.delete()
                    restored = true
                } catch (_: Exception) {
                    updated.put(item)
                }
            } else {
                updated.put(item)
            }
        }
        writeList(updated)
        return restored
    }

    @JavascriptInterface
    fun deleteForever(id: String): Boolean {
        val list = readList()
        val updated = JSONArray()
        var removed = false

        for (i in 0 until list.length()) {
            val item = list.getJSONObject(i)
            if (item.getString("id") == id) {
                File(item.getString("trashPath")).delete()
                removed = true
            } else {
                updated.put(item)
            }
        }
        writeList(updated)
        return removed
    }

    @JavascriptInterface
    fun emptyTrash() {
        val list = readList()
        for (i in 0 until list.length()) {
            File(list.getJSONObject(i).getString("trashPath")).delete()
        }
        writeList(JSONArray())
    }
}
