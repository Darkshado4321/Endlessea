package dev.endlesssea.app.tracking

import dev.endlesssea.data.db.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class TrackerRepositoryTest {
    private class MemoryDao : TrackerDao {
        val stored = mutableMapOf<String, TrackerLinkEntity>()
        override fun observeAccounts(): Flow<List<TrackerAccountEntity>> = flowOf(emptyList())
        var connected: TrackerAccountEntity? = null
        override suspend fun account(service: String): TrackerAccountEntity? = connected?.takeIf { it.service == service }
        override suspend fun upsertAccount(account: TrackerAccountEntity) = Unit
        override suspend fun setEnabled(service: String, enabled: Boolean) = Unit
        override suspend fun setLastError(service: String, error: String?) = Unit
        override suspend fun updateTokens(service: String, token: String, refresh: String?, expiresAt: Long) = Unit
        override suspend fun deleteAccount(service: String) = Unit
        override fun observeLinks(): Flow<List<TrackerLinkEntity>> = flowOf(stored.values.toList())
        override suspend fun link(mediaId: String): TrackerLinkEntity? = stored[mediaId]
        override suspend fun upsertLink(link: TrackerLinkEntity) { stored[link.mediaId] = link }
        override suspend fun deleteLink(mediaId: String) { stored.remove(mediaId) }
        override suspend fun acknowledge(mediaId: String, remoteId: String, service: String, progress: Int, status: String, updatedAt: Long) {
            val link = stored[mediaId] ?: return
            if (link.remoteId == remoteId && link.service == service && link.progress == progress && link.status == status && link.updatedAt == updatedAt) stored[mediaId] = link.copy(pendingSync = false)
        }
        override suspend fun pendingLinks(): List<TrackerLinkEntity> = stored.values.filter { it.pendingSync }
        override fun observeLinkCount(service: String): Flow<Int> = flowOf(stored.values.count { it.service == service })
        override suspend fun allLinks(): List<TrackerLinkEntity> = stored.values.toList()
        override suspend fun upsertLinks(links: List<TrackerLinkEntity>) {
            links.forEach { stored[it.mediaId] = it }
        }
        override suspend fun deleteAllLinks() { stored.clear() }
    }
    private fun seed(dao: MemoryDao, auto: Boolean = true) {
        dao.stored["local:folder"] = TrackerLinkEntity("local:folder", "ANILIST", "42", totalEpisodes = 12, autoMatchEpisodes = auto, autoMatchSeason = 1)
    }
    private fun mockContext() = org.mockito.Mockito.mock(android.content.Context::class.java).apply {
        org.mockito.Mockito.`when`(applicationContext).thenReturn(this)
    }
    private fun mockPrefs() = org.mockito.Mockito.mock(dev.endlesssea.app.di.AppPrefs::class.java)

    @Test fun neverCreatesAnUnmatchedRemoteLinkAutomatically() = runBlocking {
        val dao = MemoryDao()
        val repo = TrackerRepository(dao, OkHttpClient(), mockPrefs(), mockContext())
        assertFalse(repo.markEpisodeWatched("new", "ep1", 1f, 1))
        assertNull(dao.link("new"))
    }
    @Test fun changingTitleDoesNotCopyUnrelatedProgress() = runBlocking {
        val dao = MemoryDao(); seed(dao)
        dao.stored["local:folder"] = dao.stored.getValue("local:folder").copy(progress = 10)
        val repo = TrackerRepository(dao, OkHttpClient(), mockPrefs(), mockContext())
        assertTrue(repo.link("local:folder", "MAL", TrackerSearchHit("99", "Other", 1000)))
        assertEquals(0, dao.link("local:folder")!!.progress)
    }
    @Test fun bulkProgressUsesOneOperationForLongSeries() = runBlocking {
        val dao = MemoryDao(); seed(dao)
        dao.stored["local:folder"] = dao.stored.getValue("local:folder").copy(totalEpisodes = 1000)
        val repo = TrackerRepository(dao, OkHttpClient(), mockPrefs(), mockContext())
        repo.setProgress("local:folder", 850)
        assertEquals(850, dao.link("local:folder")!!.progress)
        assertTrue(dao.link("local:folder")!!.pendingSync)
    }

    @Test fun offlineProgressIsNumberBasedAndRewatchSafe() = runBlocking {
        val dao = MemoryDao(); seed(dao)
        val repo = TrackerRepository(dao, OkHttpClient(), mockPrefs(), mockContext())
        assertFalse(repo.markEpisodeWatched("local:folder", "ep3", 3f, 1))
        assertEquals(3, dao.link("local:folder")!!.progress)
        assertTrue(dao.link("local:folder")!!.pendingSync)
        repo.markEpisodeWatched("local:folder", "ep2", 2f, 1)
        repo.markEpisodeWatched("local:folder", "ep3", 3f, 1)
        assertEquals(3, dao.link("local:folder")!!.progress)
        repo.markEpisodeWatched("local:folder", "ep12", 12f, 1)
        assertEquals("COMPLETED", dao.link("local:folder")!!.status)
        assertEquals(0, repo.syncPending())
        assertTrue(dao.link("local:folder")!!.pendingSync)
    }
    @Test fun disablingMatchingStillAllowsManualProgress() = runBlocking {
        val dao = MemoryDao(); seed(dao)
        val repo = TrackerRepository(dao, OkHttpClient(), mockPrefs(), mockContext())
        repo.setEpisodeMatching("local:folder", false, 1)
        repo.markEpisodeWatched("local:folder", "ep3", 3f, 1)
        assertEquals(0, dao.link("local:folder")!!.progress)
        repo.setProgress("local:folder", 1)
        assertEquals(1, dao.link("local:folder")!!.progress)
        repo.setProgress("local:folder", -1)
        repo.setProgress("local:folder", 13)
        assertEquals(1, dao.link("local:folder")!!.progress)
    }
    @Test fun newlyConfirmedLinkIsManualByDefault() = runBlocking {
        val dao = MemoryDao(); val repo = TrackerRepository(dao, OkHttpClient(), mockPrefs(), mockContext())
        repo.link("local:folder", "MAL", TrackerSearchHit("42", "Title", 12))
        assertFalse(dao.link("local:folder")!!.autoMatchEpisodes)
    }
    @Test fun remotePullUpdatesCleanLinksButProtectsPendingLocalChanges() = runBlocking {
        val dao = MemoryDao()
        dao.connected = TrackerAccountEntity(service = "ANILIST", accessToken = "unit-test", userName = "test")
        dao.stored["clean"] = TrackerLinkEntity("clean","ANILIST","42",progress=10,status="WATCHING")
        dao.stored["pending"] = TrackerLinkEntity("pending","ANILIST","42",progress=11,pendingSync=true)
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val b=okio.Buffer();chain.request().body!!.writeTo(b)
            val query=org.json.JSONObject(b.readUtf8()).getString("query")
            val payload=if(query.contains("Viewer")) """{"data":{"Viewer":{"id":9}}}""" else
                """{"data":{"Page":{"pageInfo":{"hasNextPage":false},"mediaList":[{"progress":4,"status":"PAUSED","media":{"id":42,"episodes":12,"title":{"userPreferred":"Test"}}}]}}}"""
            okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1).code(200).message("OK")
                .body(payload.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val repo=TrackerRepository(dao,http,mockPrefs(),mockContext())
        val pulled=repo.pullLibrary("ANILIST")
        assertEquals(1,pulled.size)
        assertEquals(4,dao.stored.getValue("clean").progress)
        assertEquals("PAUSED",dao.stored.getValue("clean").status)
        assertEquals(11,dao.stored.getValue("pending").progress)
        assertTrue(dao.stored.getValue("pending").pendingSync)
    }

}
