package com.jmussel.chessgame.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Reading what arrives on the socket, from a server older or newer than this app (`D123`). */
class RealtimeMessageTest {
    private val updated = RealtimeMessageDto(type = RealtimeMessageDto.GAME_UPDATED, gameId = "game-1", version = 3)

    private val game =
        """
        {"gameId":"game-1","seriesId":"series-1","opponent":{"userId":"user-2","username":"Alex"},"version":3,
        "yourSide":"WHITE","sideToMove":"WHITE","yourTurn":true,"inCheck":false,"board":["........"],"moves":[],
        "lastMove":null,"moveNumber":2,"halfmoveClock":0,"result":null,"drawOffer":null,"somethingNew":{"a":1}}
        """.trimIndent()

    @Test
    fun aGameInAMessageIsReadAsAnAnswerIs() {
        val message = RealtimeMessageDto.parse("""{"type":"game-updated","gameId":"game-1","version":3,"game":$game}""")

        assertEquals(ChessApiClient.Json.decodeFromString(GameViewDto.serializer(), game), message?.game)
        assertEquals(updated, message?.copy(game = null))
    }

    @Test
    fun aServerFromBeforeThisSendsNone() {
        assertEquals(updated, RealtimeMessageDto.parse("""{"type":"game-updated","gameId":"game-1","version":3}"""))
        assertEquals(RealtimeMessageDto(type = RealtimeMessageDto.CONNECTED), RealtimeMessageDto.parse("""{"type":"connected"}"""))
    }

    /** That the game changed is worth more than the game, which can still be asked for. */
    @Test
    fun aGameThisAppCannotReadStillSaysThatItChanged() {
        listOf("""{"board":7}""", "[1]", "\"text\"", "null").forEach { unreadable ->
            val text = """{"type":"game-updated","gameId":"game-1","version":3,"game":$unreadable}"""
            assertEquals(unreadable, updated, RealtimeMessageDto.parse(text))
        }
    }

    @Test
    fun whatIsNotAMessageIsIgnored() {
        listOf("", "not json", "[]", "{}", """{"type":7}""", """{"gameId":"game-1"}""").forEach { text ->
            assertNull(text, RealtimeMessageDto.parse(text))
        }
    }
}
