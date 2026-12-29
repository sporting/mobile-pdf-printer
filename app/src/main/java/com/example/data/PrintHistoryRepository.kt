package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Context.printHistoryDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pdf_printer_history"
)

class PrintHistoryRepository(private val context: Context) {

    private val historyKey = stringPreferencesKey("history_items_json")

    val historyItems: Flow<List<PrintHistoryItem>> = context.printHistoryDataStore.data.map { prefs ->
        val raw = prefs[historyKey].orEmpty()
        parseItems(raw).filter { File(it.localFilePath).exists() }
    }

    suspend fun addItem(item: PrintHistoryItem) {
        context.printHistoryDataStore.edit { prefs ->
            val current = parseItems(prefs[historyKey].orEmpty())
                .filter { File(it.localFilePath).exists() && it.id != item.id }
            val updated = (listOf(item) + current).take(30)
            prefs[historyKey] = serializeItems(updated)
        }
    }

    suspend fun removeItem(id: String) {
        var fileToDelete: File? = null
        context.printHistoryDataStore.edit { prefs ->
            val current = parseItems(prefs[historyKey].orEmpty())
            fileToDelete = current.firstOrNull { it.id == id }?.let { File(it.localFilePath) }
            val updated = current.filterNot { it.id == id }
            prefs[historyKey] = serializeItems(updated)
        }
        try {
            fileToDelete?.delete()
        } catch (_: Exception) {
        }
    }

    suspend fun clearAll() {
        var filesToDelete: List<File> = emptyList()
        context.printHistoryDataStore.edit { prefs ->
            filesToDelete = parseItems(prefs[historyKey].orEmpty()).map { File(it.localFilePath) }
            prefs[historyKey] = "[]"
        }
        filesToDelete.forEach { file ->
            try {
                file.delete()
            } catch (_: Exception) {
            }
        }
    }

    private fun parseItems(raw: String): List<PrintHistoryItem> {
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val mode = runCatching {
                        PrintMode.valueOf(obj.optString("printMode", PrintMode.LOSSLESS.name))
                    }.getOrDefault(PrintMode.LOSSLESS)
                    add(
                        PrintHistoryItem(
                            id = obj.getString("id"),
                            outputFileName = obj.getString("outputFileName"),
                            localFilePath = obj.getString("localFilePath"),
                            pageCount = obj.optInt("pageCount", 1),
                            fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
                            createdAtMillis = obj.optLong("createdAtMillis", 0L),
                            printMode = mode,
                            wasPasswordProtected = obj.optBoolean("wasPasswordProtected", true)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeItems(items: List<PrintHistoryItem>): String {
        val array = JSONArray()
        items.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("outputFileName", item.outputFileName)
                put("localFilePath", item.localFilePath)
                put("pageCount", item.pageCount)
                put("fileSizeBytes", item.fileSizeBytes)
                put("createdAtMillis", item.createdAtMillis)
                put("printMode", item.printMode.name)
                put("wasPasswordProtected", item.wasPasswordProtected)
            }
            array.put(obj)
        }
        return array.toString()
    }
}
