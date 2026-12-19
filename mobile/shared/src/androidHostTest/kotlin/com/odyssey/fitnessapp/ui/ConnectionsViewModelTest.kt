package com.odyssey.fitnessapp.ui

import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.auth.TokenStore
import com.odyssey.fitnessapp.data.inMemoryDatabase
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.ui.profile.ConnectionsState
import com.odyssey.fitnessapp.ui.profile.ConnectionsViewModel
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionsViewModelTest {
    private val main = UnconfinedTestDispatcher()
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val requests = mutableListOf<String>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(main)

    @AfterTest
    fun tearDown() {
        background.cancel()
        Dispatchers.resetMain()
    }

    private fun viewModel(onDelete: HttpStatusCode): ConnectionsViewModel {
        val engine = MockEngine { request ->
            requests += "${request.method.value} ${request.url.encodedPath}"
            if (request.method == HttpMethod.Delete) respond("", onDelete)
            else respond(
                """{"mcpUrl":"https://x.test/mcp","connections":[
                   {"id":"c-1","app":"Claude","scopes":["training:read","plans:write"],"connectedAt":"2026-12-19T08:00:00Z","lastUsedAt":null},
                   {"id":"c-2","app":"ChatGPT","scopes":["training:read"],"connectedAt":"2026-12-18T08:00:00Z","lastUsedAt":"2026-12-19T08:00:00Z"}]}""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val auth = AuthRepository(object : TokenStore {
            override suspend fun read(): String? = null
            override suspend fun write(token: String) = Unit
            override suspend fun clear() = Unit
        }, inMemoryDatabase(main).second, background)
        return ConnectionsViewModel(FitnessApi("http://test", tokenProvider = { "token" }, engine = engine), auth)
    }

    private suspend fun ConnectionsViewModel.settled(): ConnectionsState.Loaded =
        assertIs(state.first { it !is ConnectionsState.Loading && (it as? ConnectionsState.Loaded)?.ending == null })

    @Test
    fun endingAConnectionRemovesOnlyThatOne() = runTest(main) {
        val viewModel = viewModel(HttpStatusCode.NoContent)
        assertEquals(listOf("Claude", "ChatGPT"), viewModel.settled().data.connections.map { it.app })
        viewModel.disconnect("c-1")
        assertEquals(listOf("ChatGPT"), viewModel.settled().data.connections.map { it.app })
        assertTrue("DELETE /api/connections/c-1" in requests)
    }

    @Test
    fun aFailedEndingKeepsItListedAndSaysSo() = runTest(main) {
        val viewModel = viewModel(HttpStatusCode.ServiceUnavailable)
        viewModel.settled()
        viewModel.disconnect("c-1")
        val state = viewModel.settled()
        assertEquals(2, state.data.connections.size)
        assertTrue(state.endFailed)
    }
}
