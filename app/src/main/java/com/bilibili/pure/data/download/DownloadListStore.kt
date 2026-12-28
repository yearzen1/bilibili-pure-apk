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
    readAll: () -> List<DownloadInfo>,
    private val writeAll: (List<DownloadInfo>) -> Unit
) {
    private val lock = Any()
    // 每个应用进程只由一个下载管理器持有。进度回调和观察者共享只读快照。
    private var snapshot: List<DownloadInfo> = readAll().toList()

    private fun persist(items: List<DownloadInfo>) {
        val next = items.toList()
        writeAll(next)
        snapshot = next
    }

    fun all(): List<DownloadInfo> = synchronized(lock) { snapshot }

    fun recover(directory: File) = synchronized(lock) {
        val records = snapshot
        val restored = recoverDownloads(records, directory)
        if (restored != records) persist(restored)
    }

    fun enqueuePending(requests: List<DownloadInfo>): List<DownloadInfo> = synchronized(lock) {
        if (requests.isEmpty()) {
            return@synchronized emptyList()
        }
        val current = snapshot.associateBy { it.id }.toMutableMap()
        val queued = mutableListOf<DownloadInfo>()
        for (request in requests) {
            val existing = current[request.id]
            val pending = requestPending(existing, request) ?: continue
            current[request.id] = pending
            queued.add(pending)
        }
        if (queued.isNotEmpty()) {
            persist(current.values.toList())
        }
        queued
    }

    fun update(id: String, transform: (DownloadInfo) -> DownloadInfo): DownloadInfo? =
        synchronized(lock) {
            val downloads = snapshot.toMutableList()
            val index = downloads.indexOfFirst { it.id == id }
            if (index < 0) {
                return@synchronized null
            }
            val updated = transform(downloads[index])
            downloads[index] = updated
            persist(downloads)
            updated
        }

    fun remove(id: String): DownloadInfo? = synchronized(lock) {
        val downloads = snapshot.toMutableList()
        val removed = downloads.firstOrNull { it.id == id } ?: return@synchronized null
        downloads.removeAll { it.id == id }
        persist(downloads)
        removed
    }

    fun removeCompleted(): List<DownloadInfo> = synchronized(lock) {
        val downloads = snapshot
        val completed = downloads.filter { it.status == DownloadInfo.STATUS_COMPLETED }
        if (completed.isNotEmpty()) {
            persist(downloads.filter { it.status != DownloadInfo.STATUS_COMPLETED })
        }
        completed
    }
}
