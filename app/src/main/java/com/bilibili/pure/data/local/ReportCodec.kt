package com.bilibili.pure.data.local

import com.bilibili.pure.domain.progress.PendingReportEntry

/** 保留历史 pending_reports 文本格式。损坏的单条记录不影响其他分 P。 */
internal object ReportCodec {
    fun serialize(entries: List<PendingReportEntry>): String =
        entries.joinToString("\n") { "${it.aid}|${it.cid}|${it.progress}|${it.ts}" }

    fun deserialize(raw: String?): List<PendingReportEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val parts = line.split("|")
                if (parts.size != 4) return@mapNotNull null
                val aid = parts[0].toLongOrNull() ?: return@mapNotNull null
                val cid = parts[1].toLongOrNull() ?: return@mapNotNull null
                val progress = parts[2].toLongOrNull() ?: return@mapNotNull null
                val ts = parts[3].toLongOrNull() ?: return@mapNotNull null
                PendingReportEntry(aid, cid, progress, ts)
            }
            .toList()
    }
}
