package com.doghiplayer.data

import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.ChatListMain
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageContent
import dev.g000sha256.tdl.dto.MessagePhoto
import dev.g000sha256.tdl.dto.MessageText
import dev.g000sha256.tdl.dto.OptionValueInteger
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * The posts of one channel that are messages to the people who have the app open
 * ([AnnouncementRules]), as they are posted, edited and deleted. Reads only: nothing is marked read,
 * and nothing is written to Telegram.
 */
class AnnouncementFeed(
    private val chatId: Long,
    /** The channel's public name, for an account it is not listed in yet. */
    private val username: String,
    /** Whether the app is in front: the channel is not looked through for a screen nobody sees. */
    private val inFront: () -> Boolean = { true },
) {
    sealed interface Change {
        /** Posted, or edited: what the post says now. */
        data class Said(val message: Announcement) : Change

        /** Deleted, or edited into something else. */
        data class Gone(val messageIds: Set<Long>) : Change
    }

    /** Follows the signed in account, over every new sign in, until cancelled. */
    fun changes(): Flow<Change> = channelFlow {
        Td.sessions.collectLatest { live ->
            if (live == null) return@collectLatest
            val td = Td.awaitAuthorizedSession().client
            // Children of this block, not of the flow: a new sign in ends the old one's.
            coroutineScope {
                launch {
                    td.newMessageUpdates.collect { update ->
                        if (update.message.chatId == chatId) fresh(td, listOf(update.message)).forEach { send(Change.Said(it)) }
                    }
                }
                launch {
                    td.messageContentUpdates.collect { update ->
                        if (update.chatId != chatId) return@collect
                        val now = if (wordsOf(update.newContent) == null) null else td.getMessage(chatId, update.messageId).valueOrNull
                        if (now?.let(::read) == null) send(Change.Gone(setOf(update.messageId))) else fresh(td, listOf(now)).forEach { send(Change.Said(it)) }
                    }
                }
                launch {
                    td.deleteMessagesUpdates.collect { update ->
                        // fromCache is TDLib tidying its own storage, not anything the channel did.
                        if (update.chatId == chatId && update.isPermanent && !update.fromCache) send(Change.Gone(update.messageIds.toSet()))
                    }
                }
                // What was posted while the app was closed, and again every now and then: Telegram does
                // not promise to push every post of a large channel to somebody who is not looking at it.
                while (true) {
                    if (inFront()) recent(td).forEach { send(Change.Said(it)) }
                    delay(LOOK_AGAIN_MS)
                }
            }
        }
    }

    private suspend fun recent(td: TdlClient): List<Announcement> {
        if (!known(td)) return emptyList()
        val found = AnnouncementRules.TAGS.flatMap { tag ->
            td.searchChatMessages(chatId, null, tag, null, 0, 0, RECENT, null).valueOrNull?.messages.orEmpty().toList()
        }
        return fresh(td, found.distinctBy { it.id }).sortedBy { it.date }
    }

    /** TDLib answers only for a chat it has loaded: from the account's own list, or by the channel's name. */
    private suspend fun known(td: TdlClient): Boolean {
        if (td.getChat(chatId).valueOrNull != null) return true
        val _ = td.loadChats(ChatListMain(), CHATS)
        if (td.getChat(chatId).valueOrNull != null) return true
        return td.searchPublicChat(username).valueOrNull?.id == chatId
    }

    /** The messages among [posts] that are still news, by Telegram's own clock: a television's can be years off. */
    private suspend fun fresh(td: TdlClient, posts: List<Message>): List<Announcement> {
        val said = posts.mapNotNull(::read)
        if (said.isEmpty()) return emptyList()
        val now = (td.getOption("unix_time").valueOrNull as? OptionValueInteger)?.value ?: (System.currentTimeMillis() / 1000)
        return said.filter { AnnouncementRules.isFresh(it.date, now) }
    }

    /** Only what the channel itself posted: in a group anybody could write the tag. */
    private fun read(message: Message): Announcement? =
        if (message.isChannelPost) AnnouncementRules.of(message.id, message.date.toLong(), wordsOf(message.content)) else null

    private fun wordsOf(content: MessageContent): String? = when (content) {
        is MessageText -> content.text.text
        is MessagePhoto -> content.caption?.text
        else -> null
    }

    private companion object {
        const val LOOK_AGAIN_MS = 10 * 60_000L
        const val RECENT = 10
        const val CHATS = 100
    }
}
