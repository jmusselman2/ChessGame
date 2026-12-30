@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.auth

import com.jmussel.chessgame.server.api.CurrentUser
import com.jmussel.chessgame.server.db.DatabaseTestSupport
import com.jmussel.chessgame.server.db.DatabaseThreads
import com.jmussel.chessgame.server.db.Databases
import com.jmussel.chessgame.server.db.UserRepository
import com.jmussel.chessgame.server.realtime.RealtimeMessage
import com.jmussel.chessgame.server.realtime.nextMessage
import com.jmussel.chessgame.server.testModule
import com.jmussel.chessgame.server.user.LastSeenTracker
import com.jmussel.chessgame.server.user.Username
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import io.ktor.websocket.close
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * A sign-in that was fully checked is remembered for three minutes (`D122`), and nothing else about
 * who a request is from changes.
 *
 * A full check asks for the signing key once, so counting those counts the checks.
 *
 * Skipped when this machine has no test database (see [DatabaseTestSupport]), but for the last ones.
 */
class RememberedSignInTest {
    private val tokens = TestTokens()
    private val checks = AtomicInteger()
    private val databaseCalls = AtomicInteger()
    private var now: Instant = Instant.now()

    private val verifier =
        SupabaseTokenVerifier(issuer = tokens.issuer, keys = { keyId ->
            checks.incrementAndGet()
            tokens.signingKeys.keyFor(keyId)
        })

    private inner class Server(
        val app: ApplicationTestBuilder,
        val users: UserRepository,
    ) {
        fun named(
            subject: String,
            name: String,
        ): Uuid = users.resolveBySubject(subject).id.also { users.claimUsername(it, Username.of(name)) }

        suspend fun get(
            token: String,
            path: String = "/me",
        ): HttpResponse = app.client.get(path) { header("Authorization", "Bearer $token") }

        suspend fun me(token: String): CurrentUser = json.decodeFromString(get(token).bodyAsText())

        suspend fun claim(
            token: String,
            name: String,
        ): HttpResponse =
            app.client.post("/username") {
                header("Authorization", "Bearer $token")
                setBody(name)
            }

        /** How many full checks [block] makes. */
        suspend fun checksOf(block: suspend () -> Unit): Int {
            val before = checks.get()
            block()
            return checks.get() - before
        }
    }

    private fun withServer(
        maximumSize: Int = 100,
        block: suspend Server.() -> Unit,
    ) = DatabaseTestSupport.withMigratedDatabase { dataSource ->
        val database = Databases.connect(dataSource)
        val users = UserRepository(database)
        testApplication {
            application {
                testModule(
                    verifier,
                    database,
                    lastSeen = LastSeenTracker(users, clock = { now }),
                    onDatabaseThread = DatabaseThreads(CountingDispatcher()),
                    signIns = RememberedSignIns(maximumSize, clock = { now }),
                )
            }
            Server(this, users).block()
        }
    }

    @Test
    fun aSignInIsCheckedAgainThreeMinutesAfterItsCheckHoweverOftenItIsUsed() =
        withServer {
            val jordan = named("auth-1", "Jordan")
            val token = tokens.tokenFor("auth-1")

            assertEquals(1, checksOf { assertEquals(jordan.toString(), me(token).userId) })
            // Used all along, which must not make it last longer.
            repeat(5) {
                now += Duration.ofSeconds(35)
                assertEquals(0, checksOf { assertEquals(jordan.toString(), me(token).userId) }, "after ${35 * (it + 1)} s")
            }
            now += Duration.ofSeconds(5)
            assertEquals(1, checksOf { assertEquals(jordan.toString(), me(token).userId) }, "after exactly three minutes")
            assertEquals(0, checksOf { me(token) }, "remembered again")
        }

    @Test
    fun aSignInIsForgottenWhenItsTokenExpires() =
        withServer {
            named("auth-1", "Jordan")
            val token = tokens.tokenFor("auth-1", expiresAt = now.plusSeconds(60))

            assertEquals(1, checksOf { me(token) })
            now += Duration.ofSeconds(58)
            assertEquals(0, checksOf { me(token) }, "a moment before")
            now += Duration.ofSeconds(2)
            assertEquals(1, checksOf { get(token) }, "from its expiry on, only the full check decides")
        }

    @Test
    fun aRememberedTokenIsOnlyThatToken() =
        withServer {
            named("auth-1", "Jordan")
            val alex = named("auth-2", "Alex")
            me(tokens.tokenFor("auth-1"))

            assertEquals(1, checksOf { me(tokens.tokenFor("auth-1", expiresAt = now.plusSeconds(1000))) }, "another of the same user")
            assertEquals(1, checksOf { assertEquals(alex.toString(), me(tokens.tokenFor("auth-2")).userId) })
        }

    @Test
    fun aCallerWithoutAUsernameIsNeverRememberedAndTakesANameAtOnce() =
        withServer {
            val token = tokens.tokenFor("auth-1")

            val nameless = me(token)
            assertNull(nameless.username)
            assertEquals(1, checksOf { assertNull(me(token).username) }, "checked every time")

            assertEquals(HttpStatusCode.OK, claim(token, "Jordan").status)

            assertEquals(CurrentUser(nameless.userId, "Jordan"), me(token))
            assertEquals(0, checksOf { assertEquals("Jordan", me(token).username) }, "and remembered from then on")
        }

    /** The attached installation's first user is deleted, so remembering it would lock the player out (`D083`). */
    @Test
    fun anInstallationThatAttachesToAUserIsThatUserAtOnce() =
        withServer {
            val jordan = named("auth-phone", "Jordan")
            val tablet = tokens.tokenFor("auth-tablet")
            assertNotEquals(jordan.toString(), me(tablet).userId)

            assertEquals(HttpStatusCode.OK, claim(tablet, "jordan").status)

            repeat(2) { assertEquals(CurrentUser(jordan.toString(), "Jordan"), me(tablet)) }
        }

    @Test
    fun aRefusedTokenIsCheckedEveryTime() =
        withServer {
            named("auth-1", "Jordan")
            val good = tokens.tokenFor("auth-1")
            me(good)

            listOf(
                tokens.tokenFromAnotherKey("auth-1"),
                tokens.tokenFor("auth-1", expiresAt = now.minusSeconds(60)),
                tokens.tokenFor("auth-1", issuer = "https://another.supabase.co/auth/v1"),
                good.dropLast(4) + "AAAA",
            ).forEach { bad ->
                repeat(2) {
                    assertEquals(1, checksOf { assertEquals(HttpStatusCode.Unauthorized, get(bad).status) })
                }
            }
            assertEquals(HttpStatusCode.Unauthorized, get("not-a-token").status)
        }

    @Test
    fun requestsThatArriveTogetherAreAllTheSameCaller() =
        withServer {
            val jordan = named("auth-1", "Jordan")
            val token = tokens.tokenFor("auth-1")
            val newcomer = tokens.tokenFor("auth-2")

            coroutineScope {
                val known = List(TOGETHER) { async { me(token).userId } }
                val new = List(TOGETHER) { async { me(newcomer).userId } }
                assertEquals(setOf(jordan.toString()), known.awaitAll().toSet())
                assertEquals(1, new.awaitAll().toSet().size, "one new user, however many first requests")
            }
            assertEquals(0, checksOf { me(token) })
        }

    @Test
    fun theOldestSignInMakesRoomForANewOne() =
        withServer(maximumSize = 2) {
            val (first, second, third) =
                listOf("One", "Two", "Three").map {
                    named("auth-$it", it).let { _ ->
                        tokens.tokenFor("auth-$it")
                    }
                }
            me(first)
            me(second)
            me(first)

            me(third)

            assertEquals(0, checksOf { listOf(first, third).forEach { me(it) } })
            assertEquals(1, checksOf { me(second) }, "used longest ago")
        }

    /** The one write a sign-in makes: at most every five minutes, and none lost (`D010`, `D043`). */
    @Test
    fun activityIsStillRecordedEveryFiveMinutes() =
        withServer {
            val jordan = named("auth-1", "Jordan")
            val token = tokens.tokenFor("auth-1")

            fun lastSeen() = users.find(jordan)?.lastSeenAt

            me(token)
            val first = assertNotNull(lastSeen())
            now += Duration.ofSeconds(170)
            me(token)
            assertEquals(first, lastSeen(), "within five minutes")

            // Checked again here, so that the write below comes on a request that is remembered.
            now += Duration.ofSeconds(125)
            me(token)
            assertEquals(first, lastSeen(), "295 s after")
            now += Duration.ofSeconds(6)
            assertEquals(0, checksOf { me(token) })
            assertEquals(Duration.ofSeconds(301), Duration.between(first, lastSeen()))
        }

    @Test
    fun aRequestThatNeedsNoDatabaseTakesNoDatabaseThread() =
        withServer {
            named("auth-1", "Jordan")
            val token = tokens.tokenFor("auth-1")
            me(token)
            val before = databaseCalls.get()

            assertEquals(HttpStatusCode.BadRequest, get(token, "/games/not-a-game").status)
            val socket =
                app.createClient { install(WebSockets) }.webSocketSession("/ws") { header("Authorization", "Bearer $token") }
            assertEquals(RealtimeMessage.CONNECTED, socket.nextMessage().type)
            socket.close()

            assertEquals(before, databaseCalls.get())
        }

    @Test
    fun aSignInIsKeptByAHashAndNeverByItsToken() {
        val token = tokens.tokenFor("auth-1")

        val key = RememberedSignIns.keyOf(token)

        assertEquals(64, key.length)
        assertEquals(key, RememberedSignIns.keyOf(token))
        assertNotEquals(key, RememberedSignIns.keyOf(token + "A"))
        // SHA-256 of "abc", from FIPS 180-2.
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", RememberedSignIns.keyOf("abc"))
    }

    @Test
    fun itRemembersThreeMinutesByDefault() {
        assertEquals(Duration.ofMinutes(3), RememberedSignIns.LIFETIME)
    }

    private inner class CountingDispatcher : CoroutineDispatcher() {
        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            databaseCalls.incrementAndGet()
            Dispatchers.IO.dispatch(context, block)
        }
    }

    private companion object {
        const val TOGETHER = 12
        val json = Json { ignoreUnknownKeys = true }
    }
}
