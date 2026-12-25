package com.doghiplayer.demo.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.doghiplayer.data.AllChatsCursor
import com.doghiplayer.data.AllChatsPage
import com.doghiplayer.data.ChatBrief
import com.doghiplayer.data.ChatKind
import com.doghiplayer.data.Fuzzy
import com.doghiplayer.data.MediaItem
import com.doghiplayer.data.SearchChatType
import com.doghiplayer.promo.PromoCatalog
import com.doghiplayer.ui.browse.VideoSearchSource
import kotlinx.coroutines.delay

private const val SEARCH_WAIT_MS = 600L
private const val SEARCH_PAGE = 8

/**
 * Telegram's `searchMessages` across every chat, faked over [pool]: matched forgivingly against
 * the file name, eight to a page after a short wait, so "Searching every chat", the results and
 * paging can all be shown. The chat type filter is honoured, and each page names its chats, as
 * Telegram's does.
 */
@Composable
fun demoVideoSearch(
    pool: List<MediaItem>,
    chats: List<PromoCatalog.Chat>,
    pictures: PromoCatalog.Pictures,
): VideoSearchSource = remember {
    val byId = chats.associateBy { it.id }
    VideoSearchSource { query, cursor, filters ->
        delay(SEARCH_WAIT_MS)
        val kinds = when (filters.chatType) {
            SearchChatType.All -> null
            SearchChatType.Channels -> setOf(ChatKind.Channel)
            SearchChatType.Groups -> setOf(ChatKind.Group)
            SearchChatType.People -> setOf(ChatKind.Direct, ChatKind.Saved)
        }
        val hits = Fuzzy.rank(pool.filter { kinds == null || byId[it.chatId]?.kind in kinds }, query) { it.searchText }
        val start = cursor.videoOffset.toIntOrNull() ?: 0
        val page = hits.drop(start).take(SEARCH_PAGE)
        val next = start + page.size
        AllChatsPage(
            items = page,
            cursor = AllChatsCursor(videoOffset = next.toString(), videoDone = next >= hits.size, documentDone = true),
            chats = page.map { it.chatId }.distinct().mapNotNull { id ->
                byId[id]?.let { ChatBrief(it.id, it.title, it.kind, 0, it.avatar?.let(pictures::bytes)) }
            },
        )
    }
}
