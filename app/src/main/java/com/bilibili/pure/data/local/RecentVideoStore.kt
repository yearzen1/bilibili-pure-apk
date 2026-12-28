package com.bilibili.pure.data.local

import android.content.SharedPreferences
import com.bilibili.pure.domain.player.RecentVideo
import com.bilibili.pure.domain.player.afterPlayback
import org.json.JSONArray
import org.json.JSONException

/** 仅在本机保存当前账户的最近条目，访客和已登录账户使用独立键。 */
class RecentVideoStore(private val prefs: SharedPreferences, private val uid: () -> String?) {
    private val key get() = "recent_videos_" + (uid() ?: "guest")

    fun read(): List<RecentVideo> = try {
        val array = JSONArray(prefs.getString(key, "[]"))
        (0 until array.length()).map { index ->
            val item = array.getJSONArray(index)
            RecentVideo(item.getString(0), item.getString(1), item.getString(2), item.getString(3),
                item.getLong(4), item.getLong(5), item.getLong(6))
        }
    } catch (_: JSONException) { emptyList() }

    fun record(video: RecentVideo) {
        val array = JSONArray()
        for (v in read().afterPlayback(video)) {
            array.put(JSONArray().put(v.bvid).put(v.title).put(v.cover).put(v.author)
                .put(v.progress).put(v.duration).put(v.watchedAt))
        }
        prefs.edit().putString(key, array.toString()).apply()
    }

    fun clear() { prefs.edit().remove(key).apply() }
}
