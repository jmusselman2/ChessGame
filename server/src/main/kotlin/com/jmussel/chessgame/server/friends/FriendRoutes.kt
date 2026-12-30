@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.friends

import com.jmussel.chessgame.server.api.FriendSummary
import com.jmussel.chessgame.server.api.RecordView
import com.jmussel.chessgame.server.api.toSummaryOrNull
import com.jmussel.chessgame.server.auth.authenticatedUser
import com.jmussel.chessgame.server.db.AddFriendResult
import com.jmussel.chessgame.server.db.ChessRecord
import com.jmussel.chessgame.server.db.DashboardQueries
import com.jmussel.chessgame.server.db.DatabaseThreads
import com.jmussel.chessgame.server.db.FriendshipRepository
import com.jmussel.chessgame.server.db.RemoveFriendResult
import com.jmussel.chessgame.server.db.UserRepository
import com.jmussel.chessgame.server.user.Username
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Listing friends, each with the caller's chess record against them (`D096`), adding one by
 * username, and removing one.
 *
 * A friendship is mutual the moment it is made, with no request to accept (`D009`). The
 * caller is always one side of it — a client cannot make two other people friends, and can
 * only list its own friends. Both sides need a claimed username, so that mutuality is
 * something both of them can actually see (`D045`).
 *
 * Routes must sit behind authentication.
 */
fun Route.friendRoutes(
    users: UserRepository,
    friendships: FriendshipRepository,
    dashboard: DashboardQueries,
    onDatabaseThread: DatabaseThreads,
) {
    get("/friends") {
        val caller = call.authenticatedUser()

        // Each friend with the caller's lifetime chess record against them, counted by the server
        // from stored results in one pass over the caller's games (`D096`).
        val (stored, records) =
            onDatabaseThread {
                friendships.friendsOf(caller.userId).mapNotNull(users::find) to dashboard.chessRecordsFor(caller.userId)
            }
        // A friend who has not claimed a username cannot be listed, because there is
        // nothing to show. Adding requires a name on both sides (`D045`), so this drops
        // nothing an add made — only a row written before that was decided.
        val friends = stored.mapNotNull { it.toSummaryOrNull() }

        call.respond(
            friends.map { friend ->
                FriendSummary(
                    userId = friend.userId,
                    username = friend.username,
                    record = RecordView.of(records[Uuid.parse(friend.userId)] ?: ChessRecord()),
                )
            },
        )
    }

    post("/friends") {
        val caller = call.authenticatedUser()

        // A caller who has not claimed a username yet cannot be a friend to anyone: the
        // friendship would exist in the database while being invisible from the other
        // side, whose list can only show people who have a name (`D045`).
        if (onDatabaseThread { users.find(caller.userId) }?.username == null) {
            call.respondText("Claim a username before adding friends", status = HttpStatusCode.Forbidden)
            return@post
        }

        val requested = call.receiveText().trim()

        if (Username.ofOrNull(requested) == null) {
            call.respondText("Not a username", status = HttpStatusCode.BadRequest)
            return@post
        }

        val friend = onDatabaseThread { users.findByUsername(requested) }
        if (friend?.username == null) {
            call.respondText("No such user", status = HttpStatusCode.NotFound)
            return@post
        }

        when (onDatabaseThread { friendships.add(caller.userId, friend.id) }) {
            is AddFriendResult.Added ->
                call.respondText(friend.username, status = HttpStatusCode.OK)

            AddFriendResult.AlreadyFriends ->
                call.respondText("Already friends with ${friend.username}", status = HttpStatusCode.Conflict)

            AddFriendResult.Yourself ->
                call.respondText("You cannot add yourself", status = HttpStatusCode.BadRequest)
        }
    }

    delete("/friends/{username}") {
        val caller = call.authenticatedUser()
        val requested = call.parameters["username"].orEmpty()

        if (Username.ofOrNull(requested) == null) {
            call.respondText("Not a username", status = HttpStatusCode.BadRequest)
            return@delete
        }

        val friend = onDatabaseThread { users.findByUsername(requested) }
        if (friend?.username == null) {
            call.respondText("No such user", status = HttpStatusCode.NotFound)
            return@delete
        }

        when (onDatabaseThread { friendships.remove(caller.userId, friend.id) }) {
            // Removing a friend changes the friends list and nothing else (`D053`), so there
            // is nothing more to say about games.
            RemoveFriendResult.Removed ->
                call.respondText("Removed ${friend.username}", status = HttpStatusCode.OK)

            RemoveFriendResult.NotFriends ->
                call.respondText("Not friends with ${friend.username}", status = HttpStatusCode.NotFound)
        }
    }
}
