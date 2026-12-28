package com.bilibili.pure.data.model

import com.bilibili.pure.domain.model.SubtitleCue as DomainSubtitleCue
import com.bilibili.pure.domain.model.VideoPage as DomainVideoPage
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DomainMappingTest {
    private val gson = Gson()

    @Test
    fun searchResponseKeepsPaginationCountsAndUploaderIdentity() {
        val type = object : TypeToken<ApiResponse<SearchResult>>() {}.type
        val response = gson.fromJson<ApiResponse<SearchResult>>(
            """
            {"code":0,"message":"0","data":{"numResults":42,"numPages":3,"result":[{
                "bvid":"BV1test","aid":114375683741573,"title":"测试","author":"作者",
                "play":301,"video_review":17,"upic":"//img/avatar","mid":456,"duration":"01:23"
            }]}}
            """, type
        )
        val data = requireNotNull(response.data)
        val item = requireNotNull(data.result).single().toDomain()
        assertEquals(3, data.totalPages)
        assertEquals(42, data.totalResults)
        assertEquals(114375683741573L, item.aid)
        assertEquals(301L, item.playCount)
        assertEquals(17L, item.danmakuCount)
        assertEquals(456L, item.authorId)
        assertEquals("//img/avatar", item.authorAvatar)
        assertEquals("01:23", item.duration)
    }

    @Test
    fun missingOrNullTextDoesNotLeakIntoRequiredDomainFields() {
        val item = gson.fromJson(
            """{"bvid":"BV1test","title":null,"author":null}""", SearchVideoItem::class.java
        ).toDomain()
        assertEquals("BV1test", item.bvid)
        assertEquals("", item.title)
        assertEquals("", item.author)
        assertEquals("", item.description)
        assertEquals("", item.pic)
        assertNull(item.authorAvatar)
    }

    @Test
    fun videoPagesStayDistinctFromNestedSeasonEpisodePages() {
        val video = gson.fromJson(
            """
            {"bvid":"BV1test","owner":{"mid":7,"name":"作者"},"stat":{"view":23},"videos":2,
             "cid":101,"pages":[{"cid":101,"page":1,"part":"上","duration":36},
                                {"cid":102,"page":2,"part":"下","duration":42}],
             "ugc_season":{"id":11,"sections":[{"episodes":[{
                "bvid":"BV2test","cid":201,"page":{"cid":202,"part":"番外","page":2},
                "arc":{"title":"花絮","stat":{"like":15}}
             }]}]}}
            """, VideoInfo::class.java
        ).toDomain()
        assertEquals(101L, video.cid)
        assertEquals(
            listOf(DomainVideoPage(101, 1, "上", 36), DomainVideoPage(102, 2, "下", 42)),
            video.pages
        )
        val section = requireNotNull(video.ugcSeason?.sections).single()
        val episode = requireNotNull(section.episodes).single()
        assertEquals(201L, episode.cid)
        assertEquals(202L, requireNotNull(episode.page).cid)
        assertEquals(15L, requireNotNull(episode.arc?.stat).like)
    }

    @Test
    fun pinnedCommentKeepsNoteFlagsAndLinksWhenRegularRepliesAreAbsent() {
        val comments = gson.fromJson(
            """
            {"replies":null,"cursor":{"is_end":false,"next":2},"top_replies":[{
                "rpid":77,"member":{"mid":"42","uname":"作者"},"note_cvid_str":"18",
                "reply_control":{"is_note_v2":true},"content":{"message":"链接",
                "jump_url":{"链接":{"pc_url":"https://example.org","app_url_schema":"app://test"}}}
            }]}
            """, CommentList::class.java
        ).toDomain()
        assertNull(comments.replies)
        assertEquals(false, comments.cursor?.isEnd)
        val pinned = requireNotNull(comments.topReplies).single()
        assertEquals("18", pinned.noteCvidStr)
        assertEquals(true, pinned.replyControl?.isNoteV2)
        assertEquals(42L, pinned.member.mid)
        assertEquals("app://test", pinned.content.jumpUrl?.get("链接")?.appSchema)
    }

    @Test
    fun subtitleKeepsFractionalTimingsAndSidecarFields() {
        val subtitle = gson.fromJson(
            """
            {"font_color":"#ffff00","body":[
                {"from":1.25,"to":2.75,"content":"字幕","sid":7,"location":1}
            ]}
            """, SubtitleBody::class.java
        ).toDomain()
        assertEquals("#ffff00", subtitle.font_color)
        assertEquals(DomainSubtitleCue(1.25, 2.75, "字幕", 7, 1), subtitle.body.single())
        val sidecar = gson.fromJson(gson.toJson(subtitle), SubtitleBody::class.java)
        assertEquals(subtitle, sidecar.toDomain())
    }

    @Test
    fun dashStreamsSupportBothWireSpellingsForPrimaryAndBackupUrls() {
        val play = gson.fromJson(
            """
            {"quality":80,"dash":{
                "video":[{"id":80,"base_url":"video","backup_url":["v2"]}],
                "audio":[{"id":30280,"baseUrl":"audio","backupUrl":["a2"]}]
            }}
            """, PlayUrlInfo::class.java
        ).toDomain()
        val video = requireNotNull(play.dash?.video).single()
        val audio = requireNotNull(play.dash?.audio).single()
        assertEquals("video", video.getUrl())
        assertEquals(listOf("v2"), video.getBackupUrls())
        assertEquals("audio", audio.getUrl())
        assertEquals(listOf("a2"), audio.getBackupUrls())
    }

    @Test
    fun omittedNestedDetailsDoNotDiscardTheWholePage() {
        val history = gson.fromJson("""{"aid":7}""", HistoryItem::class.java).toDomain()
        assertEquals(0L, history.owner.mid)
        assertEquals(0L, history.stat.view)
        val video = gson.fromJson("""{"aid":8}""", VideoInfo::class.java).toDomain()
        assertEquals("", video.owner.name)
        assertEquals(0L, video.stat.view)
        val comment = gson.fromJson("""{"rpid":9}""", CommentItem::class.java).toDomain()
        assertEquals("", comment.content.message)
        assertEquals("", comment.member.uname)
        val resource = gson.fromJson("""{"id":10}""", FavResourceItem::class.java).toDomain()
        assertEquals(0L, resource.upper.mid)
    }

    @Test fun incompleteQrResponsesCannotStartPolling() {
        for (json in listOf("""{"url":"qr"}""", """{"qrcode_key":"key"}""", """{"url":" ","qrcode_key":"key"}""")) {
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
                gson.fromJson(json, QRLoginData::class.java).toDomain()
            }
        }
        val qr = gson.fromJson("""{"url":"qr","qrcode_key":"key"}""", QRLoginData::class.java).toDomain()
        assertEquals("key", qr.qrcodeKey)
    }
}
