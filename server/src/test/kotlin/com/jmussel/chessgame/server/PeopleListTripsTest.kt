@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server

import com.jmussel.chessgame.server.api.FriendSummary
import com.jmussel.chessgame.server.api.GroupSummary
import com.jmussel.chessgame.server.api.RecordView
import com.jmussel.chessgame.server.api.UserSummary
import com.jmussel.chessgame.server.api.toSummaryOrNull
import com.jmussel.chessgame.server.auth.TestTokens
import com.jmussel.chessgame.server.db.ChessRecord
import com.jmussel.chessgame.server.db.DatabaseTestSupport
import com.jmussel.chessgame.server.db.DatabaseWire
import com.jmussel.chessgame.server.db.Databases
import com.jmussel.chessgame.server.db.FriendshipRepository
import com.jmussel.chessgame.server.db.GroupRepository
import com.jmussel.chessgame.server.db.RoundTrip
import com.jmussel.chessgame.server.db.StoredGroup
import com.jmussel.chessgame.server.db.UserRepository
import com.jmussel.chessgame.server.user.Username
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * The lists of people and groups, however long: the same number of trips to the database
 * (`M24.9`, as in `DatabaseTripsTest`), and the same people as one read per person would give.
 *
 * Skipped when this machine has no test database (see [DatabaseTestSupport]).
 */
class PeopleListTripsTest {
    private val tokens = TestTokens()

    private inner class Fixture(
        val app: ApplicationTestBuilder,
        val wire: DatabaseWire,
        val users: UserRepository,
        val friendships: FriendshipRepository,
        val groups: GroupRepository,
        val caller: Uuid,
    ) {
        var made = 0

        /** Someone new, with a username unless [named] is false. */
        fun someone(named: Boolean = true): Uuid {
            made += 1
            val id = users.resolveBySubject("auth-$made").id
            if (named) users.claimUsername(id, Username.of("Person$made"))
            return id
        }

        fun friend(named: Boolean = true): Uuid = someone(named).also { friendships.add(caller, it) }

        /** What [path] answers the caller, and the trips it took. */
        fun read(
            path: String,
            subject: String = CALLER,
        ): Pair<String, List<RoundTrip>> {
            lateinit var body: String
            val trips =
                wire.roundTripsOf {
                    runBlocking {
                        val response = app.client.get(path) { header("Authorization", "Bearer ${tokens.tokenFor(subject)}") }
                        body = response.bodyAsText()
                        assertEquals(HttpStatusCode.OK, response.status, body)
                    }
                }
            return body to trips
        }

        /** One read per person, as these routes once did. */
        fun eachOf(people: List<Uuid>): List<UserSummary> = people.mapNotNull(users::find).mapNotNull { it.toSummaryOrNull() }
    }

    private fun withFixture(block: Fixture.() -> Unit) =
        DatabaseTestSupport.withMigratedDatabase {
            DatabaseWire(assertNotNull(DatabaseTestSupport.config)).use { wire ->
                val dataSource = wire.config.dataSource()
                try {
                    val database = Databases.connect(dataSource)
                    val users = UserRepository(database)
                    val friendships = FriendshipRepository(database)
                    val caller = users.resolveBySubject(CALLER).id
                    users.claimUsername(caller, Username.of("Caller"))

                    testApplication {
                        application { testModule(tokens.verifier(), database) }
                        // The first request also records that the caller was seen (`D010`).
                        client.get("/me") { header("Authorization", "Bearer ${tokens.tokenFor(CALLER)}") }
                        Fixture(this, wire, users, friendships, GroupRepository(database, friendships), caller).block()
                    }
                } finally {
                    (dataSource as AutoCloseable).close()
                }
            }
        }

    @Test
    fun friendsTakeTheSameTripsHoweverManyThereAre() =
        withFixture {
            friend()
            val withOne = read("/friends").second
            repeat(11) { friend() }
            val (body, withTwelve) = read("/friends")

            assertEquals(12, json.decodeFromString<List<FriendSummary>>(body).size)
            assertEquals(withOne.size, withTwelve.size, withTwelve.show())
            assertEquals(LIST_TRIPS + RECORD_TRIPS, withTwelve.size, withTwelve.show())
        }

    @Test
    fun groupsTakeTheSameTripsHoweverManyThereAre() =
        withFixture {
            groups.create(caller, "First")
            val withOne = read("/groups").second
            repeat(7) { groups.create(caller, "Group $it") }
            val (body, withEight) = read("/groups")

            assertEquals(8, json.decodeFromString<List<GroupSummary>>(body).size)
            assertEquals(withOne.size, withEight.size, withEight.show())
            assertEquals(LIST_TRIPS, withEight.size, withEight.show())
        }

    @Test
    fun aGroupsMembersTakeTheSameTripsHoweverManyThereAre() =
        withFixture {
            val group = groups.create(caller, "Tuesday")
            val withOne = read("/groups/${group.id}/members").second
            repeat(11) { groups.addMember(group.id, caller, friend()) }
            val (body, withTwelve) = read("/groups/${group.id}/members")

            assertEquals(12, json.decodeFromString<List<UserSummary>>(body).size)
            assertEquals(withOne.size, withTwelve.size, withTwelve.show())
            assertEquals(LIST_TRIPS, withTwelve.size, withTwelve.show())
        }

    @Test
    fun friendsAreTheOnesAReadPerPersonGivesInTheSameOrder() =
        withFixture {
            val someoneElse = someone()
            repeat(3) { friend() }
            friend(named = false)
            friendships.remove(caller, friend())
            // Not the caller's: two of their friends, and someone they do not know.
            friendships.add(friend(), someoneElse)
            repeat(2) { friend() }
            // Removed and added back: the friendship keeps its place.
            val first = friendships.friendsOf(caller).first()
            friendships.remove(caller, first)
            friendships.add(first, caller)

            val listed = json.decodeFromString<List<FriendSummary>>(read("/friends").first)

            val expected = eachOf(friendships.friendsOf(caller))
            assertEquals(6, expected.size)
            assertEquals(expected.map { FriendSummary(it.userId, it.username, RecordView.of(ChessRecord())) }, listed)
        }

    @Test
    fun aGroupsMembersAreTheOnesAReadPerPersonGivesInTheSameOrder() =
        withFixture {
            val group = groups.create(caller, "Tuesday")
            val members = List(3) { friend() } + friend(named = false) + friend()
            members.forEach { groups.addMember(group.id, caller, it) }
            // Left and was added back, so this one goes to the end; the other is out.
            groups.leave(group.id, members[1])
            groups.addMember(group.id, caller, members[1])
            groups.leave(group.id, members[2])
            val other = groups.create(members[0], "Another group")
            groups.addMember(other.id, members[0], caller)

            val listed = json.decodeFromString<List<UserSummary>>(read("/groups/${group.id}/members").first)

            val current = groups.membersOf(group.id)
            assertEquals(listOf(caller, members[0], members[3], members[4], members[1]), current)
            assertEquals(eachOf(current), listed)
            assertEquals(4, listed.size, "the nameless member is not listed")
        }

    @Test
    fun eachGroupIsCountedAsItsOwnMembersAre() =
        withFixture {
            val friends = List(3) { friend() } + friend(named = false)
            val made: List<StoredGroup> = List(3) { groups.create(caller, "Group $it") }
            friends.forEach { groups.addMember(made[0].id, caller, it) }
            groups.addMember(made[1].id, caller, friends[0])
            groups.leave(made[0].id, friends[1])
            // Not the caller's any more, and never the caller's.
            val left = groups.create(caller, "Left").also { groups.leave(it.id, caller) }
            val strangers = groups.create(friends[0], "Strangers")

            val listed = json.decodeFromString<List<GroupSummary>>(read("/groups").first)

            assertEquals(groups.groupsOf(caller).map { GroupSummary.of(it, groups.membersOf(it.id).size) }, listed)
            assertEquals(listOf(4, 2, 1), listed.map { it.memberCount }, "a nameless member counts")
            assertTrue(listed.none { it.groupId in setOf(left.id.toString(), strangers.id.toString()) })
        }

    private companion object {
        const val CALLER = "auth-caller"

        /** Two to know the caller, then the list and its commit. */
        const val LIST_TRIPS = 4

        /** The caller's chess records with nothing finished yet, and their commit. */
        const val RECORD_TRIPS = 2

        val json = Json { ignoreUnknownKeys = true }

        fun List<RoundTrip>.show(): String = joinToString("") { "\n  " + it.statements.joinToString("; ") { sql -> sql.take(90) } }
    }
}
