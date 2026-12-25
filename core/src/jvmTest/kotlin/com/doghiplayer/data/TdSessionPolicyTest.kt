package com.doghiplayer.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Which code may use the live Telegram client without its owner (HX88). A job that writes to
 * Telegram, or runs past a switch, takes its session through [Td.sessionFor], bound to its
 * profile; a session taken any other way, or a helper that acts on whatever client is live
 * (`Td.deleteFile`, `Td.cancelDownload...`, `Td.myId`, `Td.logOut`, `Td.localDownloadedBytes`,
 * `Td.currentFileId`, `Td.trimStorage`, `Td.dropStalledDownload`, `Td.clearPicturesAndPreviews`), could be the next profile's.
 * Every source set of :core, :ui and :app but the tests is scanned; each use left is
 * listed below with how many there are and why they are safe. A new one fails here until it
 * goes through [Td.sessionFor] or is listed with its reason.
 */
class TdSessionPolicyTest {

    private val uses = Regex("""awaitConnectedSessionOrNull\(|awaitConnectedSession\(\)|awaitAuthorizedSession\(\)|\b[Tt]d\.(deleteFile|cancelDownload\w*|myId|downloadFileInBackground|logOut|localDownloadedBytes|currentFileId|trimStorage|dropStalledDownload|clearPicturesAndPreviews)\(""")

    private val screenRead = "a read for the screen on screen, in the shell keyed on the open profile"

    /** File, how many uses it has, and why they are safe. */
    private val allowed = mapOf(
        "app/src/dev/java/com/doghiplayer/dev/ChatDumpReceiver.kt" to (1 to "the dev build's chat dump, a read of the signed in profile"),
        "app/src/dev/java/com/doghiplayer/dev/NameDumpReceiver.kt" to (1 to "the dev build's name dump, a read"),
        "app/src/catalog/java/com/doghiplayer/catalog/CatalogModel.kt" to (1 to "the catalog finding the post of the film just pressed, a read for the screen on screen"),
        "app/src/main/java/com/doghiplayer/App.kt" to (2 to "the storage trim after sign in, of the open profile's own cache, and the cache trim at start"),
        "app/src/main/java/com/doghiplayer/MainActivity.kt" to (1 to "a press in the shell, keyed on the open profile"),
        "app/src/main/java/com/doghiplayer/data/DownloadFinisher.kt" to (2 to "a finished download's move, in the download service as its owner, checked (OwnedSessions.ensure) before each delete"),
        "app/src/main/java/com/doghiplayer/data/DownloadService.kt" to (8 to "a download's cancels and bytes on the live client: the service stops every download of a profile on a switch, and each request carries its stamp"),
        "app/src/main/java/com/doghiplayer/data/FolderExport.kt" to (3 to "the removal of a saved copy, checked against its owner right before the delete"),
        "app/src/main/java/com/doghiplayer/data/LegacyDownloads.kt" to (3 to "the one-time move of old downloads after sign in, for the open profile, checked before the delete"),
        "app/src/main/java/com/doghiplayer/data/LocalDownloads.kt" to (4 to "deleteAnyKind runs in the background for Remove after watching, as the owner of the mark, and checks it (OwnedSessions.ensure) after the lookup and before the delete; the other uses are the Downloads screen's presses"),
        "app/src/main/java/com/doghiplayer/data/RoomOnDisk.kt" to (6 to "Free up space and its measuring, pressed on the screen of the open profile"),
        "app/src/main/java/com/doghiplayer/data/StorageSplit.kt" to (4 to "the storage figures of the open profile, a read for the screen on screen"),
        "app/src/main/java/com/doghiplayer/player/AndroidPlaybackTestEnv.kt" to (1 to "the Playback test, a read the viewer started and watches"),
        "app/src/main/java/com/doghiplayer/player/ExternalPlayRouter.kt" to (2 to "a local path's read for the video handed over"),
        "app/src/main/java/com/doghiplayer/player/ExternalPlayer.kt" to (1 to "a video handed to another player, a read; its stream stops on a switch"),
        "app/src/main/java/com/doghiplayer/player/ExternalStreams.kt" to (1 to "the stream's read; it stops on a switch"),
        "app/src/main/java/com/doghiplayer/player/PlayerActivity.kt" to (28 to "the player's reads and its own downloads' cancels; it closes before a switch (BeforeSwitch) and its writes carry its owner"),
        "app/src/main/java/com/doghiplayer/ui/browse/QueueDownloads.kt" to (5 to "a press on the screen of the open profile"),
        "app/src/main/java/com/doghiplayer/ui/downloads/DownloadsScreen.kt" to (8 to "presses on the Downloads screen of the open profile"),
        // The sign out moved from SettingsScreen to the shell host (WP-02); its one Td.logOut is the same
        // branch as before: no accounts file opened, so there is no other profile to mix up. With profiles
        // it goes through ProfileFlow.signOutOpen (AccountSwitcher.signOutProfile).
        "app/src/main/java/com/doghiplayer/ui/settings/SignOutHost.kt" to (1 to "the sign out without profiles (no accounts file opened); with them it goes through ProfileFlow.signOutOpen"),
        "core/src/commonMain/kotlin/com/doghiplayer/data/AccountSessions.kt" to (2 to "the Devices page's read, and its sign outs' wait, kept as before and then checked against the profile (ownSession)"),
        "core/src/commonMain/kotlin/com/doghiplayer/data/AccountSwitcher.kt" to (3 to "who signed in, checked against the client generation it came from; the log out of the profile being signed out, under the switcher's lock"),
        "core/src/commonMain/kotlin/com/doghiplayer/data/AnnouncementFeed.kt" to (1 to "the channel's messages to the people who have the app open: reads alone, begun again for every new client"),
        "core/src/commonMain/kotlin/com/doghiplayer/data/ChatRepository.kt" to (7 to "the chat list's reads and this account's own id, for the screen on screen"),
        "core/src/commonMain/kotlin/com/doghiplayer/data/ChatSubtitlesTd.kt" to (1 to "subtitles for the video on screen, a read; answers keyed by the switch counter"),
        "core/src/commonMain/kotlin/com/doghiplayer/data/OfflineDownloads.kt" to (1 to "a download row's bytes read for the open profile's rows, which a switch forgets"),
        "core/src/commonMain/kotlin/com/doghiplayer/data/PageQueries.kt" to (1 to "a chat grid's read; its cache is stamped and dropped on a switch"),
        "core/src/commonMain/kotlin/com/doghiplayer/data/ResumeSync.kt" to (2 to "this account's id, read on the owner's own session (sessionFor) inside the owned run"),
        "core/src/commonMain/kotlin/com/doghiplayer/data/StorageLedger.kt" to (1 to "Free up space's clear of pictures, pressed on the screen of the open profile"),
        "core/src/commonMain/kotlin/com/doghiplayer/data/SavedMessagesBackup.kt" to (1 to "this account's id, read on the owner's session (sessionFor)"),
        "core/src/commonMain/kotlin/com/doghiplayer/data/Td.kt" to (6 to "the waits themselves, and sessionFor over them"),
        "core/src/commonMain/kotlin/com/doghiplayer/data/WatchCacheRules.kt" to (4 to "the watch cache's claims, sweep and clear over the open profile's own folder; a sweep or clear stops when the open profile changes (stamp checked before the walk and each delete)"),
        "core/src/commonMain/kotlin/com/doghiplayer/player/TdByteWindow.kt" to (2 to "the player's byte window on its own client, a read and fresh-delete cancel that close with the player"),
        "ui/src/shared/kotlin/com/doghiplayer/data/Thumbnails.kt" to (5 to "pictures for the screen on screen, a read; full() keys its picture by the client it asks (HX97)"),
        "ui/src/shared/kotlin/com/doghiplayer/ui/browse/AddChatsViewModel.kt" to (1 to screenRead),
        "ui/src/shared/kotlin/com/doghiplayer/ui/browse/BrowseViewModel.kt" to (17 to "the chat browser's reads and the sponsored signals of the screen on screen; its view models are per profile"),
        "ui/src/shared/kotlin/com/doghiplayer/ui/browse/ChatInfoLoad.kt" to (1 to screenRead),
        "ui/src/shared/kotlin/com/doghiplayer/ui/browse/GlobalSearchViewModel.kt" to (4 to screenRead),
        "ui/src/shared/kotlin/com/doghiplayer/ui/browse/HomeViewModel.kt" to (3 to "Home's reads, its snapshot stamped"),
        "ui/src/shared/kotlin/com/doghiplayer/ui/browse/LinkFlow.kt" to (2 to "a link the viewer pressed, a read"),
        "ui/src/shared/kotlin/com/doghiplayer/ui/browse/MoreVideosUi.kt" to (2 to screenRead),
        "ui/src/shared/kotlin/com/doghiplayer/ui/browse/TopicFinder.kt" to (2 to screenRead),
        "ui/src/shared/kotlin/com/doghiplayer/ui/browse/WholeSeries.kt" to (1 to screenRead),
        "ui/src/shared/kotlin/com/doghiplayer/ui/settings/SyncChannelScreen.kt" to (2 to "this account's id on the page on screen; its writes take sessionFor and run as their owner"),
    )

    private fun root(): File {
        val here = File("").absoluteFile
        return if (File(here, "settings.gradle.kts").isFile) here else here.parentFile
    }

    /** Every source set of the three modules but the tests. */
    private fun sourceSets(root: File): List<File> = listOf("core", "ui", "app").flatMap { module ->
        File(root, "$module/src").listFiles().orEmpty().filter {
            it.isDirectory && !it.name.lowercase().contains("test")
        }
    }

    private fun counted(line: String): Boolean {
        val t = line.trim()
        if (t.startsWith("//") || t.startsWith("*")) return false
        if (listOf("fun await", "fun deleteFile", "fun cancelDownload", "fun myId", "fun logOut", "fun localDownloadedBytes", "fun currentFileId", "fun trimStorage", "fun dropStalledDownload", "fun clearPicturesAndPreviews").any { it in t }) return false
        return uses.containsMatchIn(t)
    }

    @Test
    fun `no live client is used around Td sessionFor but the listed ones`() {
        val root = root()
        val counts = HashMap<String, Int>()
        for (set in sourceSets(root)) {
            set.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
                val n = file.readLines().count(::counted)
                if (n > 0) counts[file.relativeTo(root).invariantSeparatorsPath] = n
            }
        }
        val unexpected = counts.filter { (path, n) -> allowed[path]?.first != n }
            .map { (path, n) -> "$path: $n (allowed ${allowed[path]?.first ?: 0})" }
        val gone = allowed.keys.filter { it !in counts }
        assertEquals("route these through Td.sessionFor, or list them with their reason (HX88)", emptyList<String>(), unexpected)
        assertEquals("listed but gone: take them off the list", emptyList<String>(), gone)
    }

    @Test
    fun `the scan reaches every source set`() {
        val sets = sourceSets(root()).map { "${it.parentFile.parentFile.name}/${it.name}" }
        assertEquals(true, "app/main" in sets)
        assertEquals(true, "app/catalog" in sets)
        assertEquals(true, "app/cast" in sets)
        assertEquals(true, "ui/shared" in sets)
    }
}
