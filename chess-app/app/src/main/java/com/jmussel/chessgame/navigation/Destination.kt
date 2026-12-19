package com.jmussel.chessgame.navigation

/**
 * A screen the application can be showing.
 *
 * These are the top-level destinations of the MVP and nothing else: the app is small
 * enough that the whole set fits in one file, and a route/deep-link framework would be
 * machinery with nothing to do (`docs/ARCHITECTURE.md`).
 */
sealed interface Destination {
    /** Restoring or creating the anonymous session before anything else can be shown. */
    data object Startup : Destination

    /** Claiming a username, which a new anonymous account has to do before playing. */
    data object UsernameOnboarding : Destination

    /** The home screen a returning player lands on (`docs/PRODUCT.md`). */
    data object Dashboard : Destination

    /** Adding and removing friends, and the way to groups. */
    data object Friends : Destination

    /** Everyone the player could add as a friend: a testing aid, reached from Friends (`D071`). */
    data object AllUsers : Destination

    /** The groups the player is in, reached from Friends (`D076`). */
    data object Groups : Destination

    /** One group: its members, who can all be played, and friends who could join it. */
    data class Group(
        val groupId: String,
    ) : Destination {
        init {
            require(groupId.isNotBlank()) { "A group needs an id" }
        }
    }

    /** Another player's relationship profile, by immutable user id (`D099`). */
    data class Profile(
        val userId: String,
    ) : Destination {
        init {
            require(userId.isNotBlank()) { "A profile needs a user id" }
        }
    }

    /** Games that are over. */
    data object History : Destination

    /**
     * This device's own choices (`M23.5`, `D109`): reached from the dashboard's username
     * and from the startup screen, and usable without the server.
     */
    data object Settings : Destination

    /** Pass-and-play on one device, which needs no account and no server, even to reach it (`D084`). */
    data object LocalGame : Destination

    /** A game against the computer, on this device and without the server (`D086`). */
    data object ComputerGame : Destination

    /** Finished local games, kept on this device (`D084`). */
    data object PastLocalGames : Destination

    /** One finished local game, read-only, identified as the device's store identifies it. */
    data class PastLocalGame(
        val gameId: Long,
    ) : Destination

    /** A finished online game, read-only and ply by ply (`D100`). */
    data class OnlineReview(
        val gameId: String,
    ) : Destination {
        init {
            require(gameId.isNotBlank()) { "A review needs a game id" }
        }
    }

    /** One server-owned game, identified the way the server identifies it. */
    data class OnlineGame(
        val gameId: String,
    ) : Destination {
        init {
            require(gameId.isNotBlank()) { "A game needs an id" }
        }
    }
}

/**
 * Which screen is showing and what is behind it.
 *
 * Immutable, and free of Compose and Android, so every transition is decided in one place
 * and tested without a screen. The stack is never empty: [current] is always the last
 * thing pushed.
 *
 * Nothing here is persisted. After the process is recreated the app starts at
 * [Destination.Startup] again and reaches the dashboard through the stored session, which
 * is the only thing that has to survive (`D006`).
 */
data class AppNavigation(
    val stack: List<Destination> = listOf(Destination.Startup),
) {
    init {
        require(stack.isNotEmpty()) { "There is always a screen showing" }
    }

    /** The screen showing now. */
    val current: Destination
        get() = stack.last()

    /** Whether [back] has somewhere to go rather than leaving the app. */
    val canGoBack: Boolean
        get() = stack.size > 1

    /**
     * [destination] in front of the current screen, which stays behind it.
     *
     * Opening the screen already showing changes nothing, so a double tap cannot stack a
     * screen on top of itself.
     */
    fun open(destination: Destination): AppNavigation = if (destination == current) this else copy(stack = stack + destination)

    /**
     * [destination] in place of the current screen, with everything behind it kept.
     *
     * This is how a finished online game hands over to the game its series moved on to
     * (`D106`): the finished game is not somewhere to go back to, so Back from the next game
     * leads to wherever the finished one was opened from.
     */
    fun replace(destination: Destination): AppNavigation = copy(stack = stack.dropLast(1) + destination)

    /**
     * [destination] as the only screen, with nothing behind it.
     *
     * This is how startup and onboarding hand over: neither is somewhere to go back to —
     * the session is already restored, the username is already claimed — so the dashboard
     * becomes the screen the player leaves the app from.
     */
    fun restartAt(destination: Destination): AppNavigation = AppNavigation(listOf(destination))

    /**
     * [destination] in place of the bottom screen, with every screen above it kept.
     *
     * This is how startup hands over when the player has already gone on to a local game
     * while it ran (`D084`): they stay where they are, and Back leads to where startup
     * arrived instead of to the startup screen.
     */
    fun rebasedOn(destination: Destination): AppNavigation = copy(stack = listOf(destination) + stack.drop(1))

    /**
     * The screen behind this one, or `null` when there is none.
     *
     * `null` means the back press belongs to the system: there is nothing left to go back
     * to and the app closes.
     */
    fun back(): AppNavigation? = if (canGoBack) copy(stack = stack.dropLast(1)) else null
}
