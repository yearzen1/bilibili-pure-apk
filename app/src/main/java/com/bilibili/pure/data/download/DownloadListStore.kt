package com.bilibili.pure.data.download

import android.content.Context
import android.util.Log
import com.bilibili.pure.domain.download.requestPending
import com.bilibili.pure.domain.model.DownloadInfo
import com.google.gson.GsonBuilder
import com.google.gson.InstanceCreator
import com.google.gson.JsonParseException
import com.google.gson.reflect.TypeToken
import java.io.File

/** 旧版任务列表使用固定键和 JSON 字段，保留原有序列化格式。 */
internal class DownloadMetadataCodec {
    // Gson 绕过 Kotlin 构造器时，缺少 part 的旧记录会在搜索和 copy 时触发空指针。
    private val gson = GsonBuilder()
        .registerTypeAdapter(DownloadInfo::class.java, InstanceCreator<DownloadInfo> {
            DownloadInfo(
                id = "", bvid = "", cid = 0, title = "", cover = "",
                quality = 0, qualityDesc = "", filePath = "", createTime = 0
            )
        })
        .create()
    private val type = object : TypeToken<List<DownloadInfo>>() {}.type

    fun decode(json: String?): List<DownloadInfo> = gson.fromJson<List<DownloadInfo>>(json, type) ?: emptyList()
    fun encode(items: List<DownloadInfo>): String = gson.toJson(items)
}

private const val DOWNLOAD_LIST_KEY = "downloads_list"

internal fun downloadListStore(context: Context): DownloadListStore {
    val prefs = context.getSharedPreferences("bili_downloads", Context.MODE_PRIVATE)
    val codec = DownloadMetadataCodec()
    return DownloadListStore(
        readAll = {
            try {
                codec.decode(prefs.getString(DOWNLOAD_LIST_KEY, null))
            } catch (e: JsonParseException) {
                Log.e("BiliPure", "Cannot decode download metadata", e)
                emptyList()
            }
        },
        writeAll = { prefs.edit().putString(DOWNLOAD_LIST_KEY, codec.encode(it)).apply() }
    )
}

internal class DownloadListStore(
    private val readAll: () -> List<DownloadInfo>,
    private val writeAll: (List<DownloadInfo>) -> Unit
) {
    private val lock = Any()

    fun all(): List<DownloadInfo> = synchronized(lock) { readAll() }

    fun recover(directory: File) = synchronized(lock) {
        val records = readAll()
        val restored = recoverDownloads(records, directory)
        if (restored != records) writeAll(restored)
    }

    fun enqueuePending(requests: List<DownloadInfo>): List<DownloadInfo> = synchronized(lock) {
        if (requests.isEmpty()) {
            return@synchronized emptyList()
        }
        val current = readAll().associateBy { it.id }.toMutableMap()
        val queued = mutableListOf<DownloadInfo>()
        for (request in requests) {
            val existing = current[request.id]
            val pending = requestPending(existing, request) ?: continue
            current[request.id] = pending
            queued.add(pending)
        }
        if (queued.isNotEmpty()) {
            writeAll(current.values.toList())
        }
        queued
    }

    fun update(id: String, transform: (DownloadInfo) -> DownloadInfo): DownloadInfo? =
        synchronized(lock) {
            val downloads = readAll().toMutableList()
            val index = downloads.indexOfFirst { it.id == id }
            if (index < 0) {
                return@synchronized null
            }
            val updated = transform(downloads[index])
            downloads[index] = updated
            writeAll(downloads)
            updated
        }

    fun remove(id: String): DownloadInfo? = synchronized(lock) {
        val downloads = readAll().toMutableList()
        val removed = downloads.firstOrNull { it.id == id } ?: return@synchronized null
        downloads.removeAll { it.id == id }
        writeAll(downloads)
        removed
    }

    fun removeCompleted(): List<DownloadInfo> = synchronized(lock) {
        val downloads = readAll()
        val completed = downloads.filter { it.status == DownloadInfo.STATUS_COMPLETED }
        if (completed.isNotEmpty()) {
            writeAll(downloads.filter { it.status != DownloadInfo.STATUS_COMPLETED })
        }
        completed
    }
}
