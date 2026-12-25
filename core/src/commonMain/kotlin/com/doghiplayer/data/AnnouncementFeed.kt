package com.doghiplayer.data

import com.doghiplayer.online.HttpRequest
import com.doghiplayer.online.HttpTransport
import com.doghiplayer.online.UrlConnectionTransport
import java.io.IOException

/**
 * Asks DoghiPlayer's own page (message/worker.js) which messages its owner has for the people who have
 * the app open. Nothing about the device or its account is sent.
 */
class AnnouncementFeed(
    private val address: String = ADDRESS,
    private val web: HttpTransport = UrlConnectionTransport,
) {
    /** The messages there are now; null when the page did not answer, which says nothing about them. */
    suspend fun now(): List<Announcement>? = try {
        val answer = web.send(HttpRequest("GET", address, mapOf("Accept" to "application/json", "User-Agent" to "DoghiPlayer")))
        if (answer.code in 200..299) AnnouncementRules.read(answer.body.decodeToString()) else null
    } catch (_: IOException) {
        null
    }

    companion object {
        const val ADDRESS = "https://doghi-message.somitv.workers.dev/now"
    }
}
