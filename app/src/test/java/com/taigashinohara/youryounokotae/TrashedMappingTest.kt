package com.taigashinohara.youryounokotae

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * UX-02: the Freed screen's trash data must cover every kind omakase
 * can move — above all the downloaded installers, which used to land
 * in the OS trash invisibly because loadTrashed() never queried the
 * Downloads collection. The query wiring lives in loadTrashed(); the
 * mapping it feeds is verified here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrashedMappingTest {

    private fun raw(name: String, size: Long, id: Long, isVideo: Boolean = false) =
        MediaStoreRepository.RawItem(
            uri = Uri.parse("content://media/external/downloads/$id"),
            name = name, size = size, dateAddedSec = 0L, path = "Download/", isVideo = isVideo,
        )

    @Test
    fun trashedInstallerFromDownloadsIsVisible() {
        val installer = raw("app.apk", 50_000_000, 1)
        val photo = raw("photo.jpg", 30_000_000, 2)
        val video = raw("movie.mp4", 500_000_000, 3, isVideo = true)
        val trashed = MediaStoreRepository.trashedCandidates(
            images = listOf(photo), videos = listOf(video), downloads = listOf(installer),
        )
        // The installer omakase moved is in the Freed data, as INSTALLER.
        val found = trashed.firstOrNull { it.name == "app.apk" }
        assertTrue(found != null)
        assertEquals(CandidateCategory.INSTALLER, found!!.category)
        // …and it counts toward the trash total (count + size).
        assertEquals(3, trashed.size)
        assertEquals(580_000_000L, trashed.sumOf { it.sizeBytes })
    }

    @Test
    fun trashedNonInstallerDownloadIsOldDownload() {
        val zip = raw("old.zip", 10_000_000, 4)
        val trashed = MediaStoreRepository.trashedCandidates(
            images = emptyList(), videos = emptyList(), downloads = listOf(zip),
        )
        assertEquals(1, trashed.size)
        assertEquals(CandidateCategory.OLD_DOWNLOAD, trashed[0].category)
    }

    @Test
    fun trashedMediaKeepTheirKinds() {
        val photo = raw("photo.jpg", 30_000_000, 5)
        val video = raw("movie.mp4", 500_000_000, 6, isVideo = true)
        val trashed = MediaStoreRepository.trashedCandidates(
            images = listOf(photo), videos = listOf(video), downloads = emptyList(),
        )
        assertEquals(CandidateCategory.LARGE_PHOTO, trashed.first { it.name == "photo.jpg" }.category)
        assertEquals(CandidateCategory.LARGE_VIDEO, trashed.first { it.name == "movie.mp4" }.category)
    }

    @Test
    fun trashedCandidatesPreserveRelativePathAndExpiry() {
        val expires = 1_750_000_000L
        val photo = MediaStoreRepository.RawItem(
            uri = Uri.parse("content://media/external/images/media/10"),
            name = "trip.jpg",
            size = 25_000_000L,
            dateAddedSec = 1_740_000_000L,
            path = "DCIM/Camera/",
            isVideo = false,
            dateExpiresSec = expires,
        )
        val doc = MediaStoreRepository.RawItem(
            uri = Uri.parse("content://media/external/file/11"),
            name = "report.pdf",
            size = 15_000_000L,
            dateAddedSec = 1_740_000_000L,
            path = "Documents/",
            isVideo = false,
            mimeType = "application/pdf",
            dateExpiresSec = expires + 86_400L,
        )
        val mediaMapped = MediaStoreRepository.trashedCandidates(
            images = listOf(photo), videos = emptyList(), downloads = emptyList(),
        ).single()
        assertEquals("DCIM/Camera/", mediaMapped.relativePath)
        assertEquals(expires, mediaMapped.dateExpiresSec)

        val wideMapped = MediaStoreRepository.wideTrashedCandidates(listOf(doc)).single()
        assertEquals("Documents/", wideMapped.relativePath)
        assertEquals(expires + 86_400L, wideMapped.dateExpiresSec)
    }
}
