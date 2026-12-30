package com.jmussel.chessgame.core.chess

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [ChessRules.san] writes every move exactly as it did before `M24.9` stopped it from listing every
 * legal move and applying every move ([FrozenNotation]).
 */
class NotationEquivalenceTest {
    @Test
    fun everyMoveInTheLegalityPositionsIsWrittenAsBefore() = LegalityShortcutsTest.POSITIONS.forEach(::assertWrittenAsBefore)

    @Test
    fun everyMoveInRandomGamesIsWrittenAsBefore() {
        repeat(RANDOM_GAMES) { seed ->
            val random = Random(seed)
            var state = StandardPosition.newGame()
            repeat(RANDOM_PLIES) {
                if (state.isOver) return@repeat
                assertWrittenAsBefore(state)
                state = ChessRules.applyMove(state, ChessRules.legalMoves(state).random(random))
            }
        }
    }

    @Test
    fun everyMoveInTheHandMadePositionsIsWrittenAsBefore() = HAND_MADE.keys.map(::stateFromFen).forEach(::assertWrittenAsBefore)

    /** The hand-made positions really contain the move each was made for. */
    @Test
    fun theHandMadePositionsHoldTheirMoves() {
        HAND_MADE.forEach { (fen, expected) ->
            val state = stateFromFen(fen)
            val written = ChessRules.legalMoves(state).map { ChessRules.san(state, it) }
            expected.forEach { assertTrue(it in written, "$it in $fen, which has $written") }
        }
    }

    /** Keeps the comparisons above meaningful if the positions are ever changed. */
    @Test
    fun thePositionsIncludeEverySpecialCase() {
        val states = LegalityShortcutsTest.POSITIONS + HAND_MADE.keys.map(::stateFromFen)
        val moves = states.flatMap { state -> ChessRules.legalMoves(state).map { Written(state, it, FrozenNotation.san(state, it)) } }

        fun assertIncludes(
            case: String,
            matches: (Written) -> Boolean,
        ) = assertTrue(moves.any(matches), "No move with $case")

        assertIncludes("a file to tell it apart") { FILE.matches(it.san) }
        assertIncludes("a rank to tell it apart") { RANK.matches(it.san) }
        assertIncludes("a full square to tell it apart") { FULL_SQUARE.matches(it.san) }
        assertIncludes("a full square to tell a capture apart") { FULL_SQUARE.matches(it.san) && 'x' in it.san }
        assertIncludes("a pinned rival that is not named") { it.hasPinnedRival() && PLAIN.matches(it.san) }
        assertIncludes("a piece's capture") { it.san[0].isUpperCase() && 'x' in it.san }
        assertIncludes("a pawn's capture") { it.san[0].isLowerCase() && 'x' in it.san && !it.isEnPassant() }
        assertIncludes("an en passant capture") { it.isEnPassant() }
        assertIncludes("an en passant capture that checks") { it.isEnPassant() && it.san.endsWith('+') }
        listOf("O-O", "O-O-O", "O-O+", "O-O-O+").forEach { castling -> assertIncludes(castling) { it.san == castling } }
        PieceType.PROMOTION_CHOICES.forEach { type -> assertIncludes("a promotion to $type") { it.move.promotion == type } }
        assertIncludes("a promotion that checks") { it.move.promotion != null && it.san.endsWith('+') }
        assertIncludes("a promotion that mates") { it.move.promotion != null && it.san.endsWith('#') }
        assertIncludes("a check") { it.san.endsWith('+') }
        assertIncludes("a mate") { it.san.endsWith('#') }
        Side.entries.forEach { side ->
            assertIncludes("$side telling a piece apart") { it.state.sideToMove == side && (FILE.matches(it.san) || RANK.matches(it.san)) }
        }
    }

    private fun assertWrittenAsBefore(state: GameState) =
        ChessRules.legalMoves(state).forEach { move ->
            assertEquals(FrozenNotation.san(state, move), ChessRules.san(state, move), "$move, ${state.sideToMove} to move\n${state.board}")
        }

    private class Written(
        val state: GameState,
        val move: Move,
        val san: String,
    ) {
        fun isEnPassant(): Boolean = EnPassant.isCapture(state, move)

        /** Whether another such piece could reach the square too, if its own king were not behind it. */
        fun hasPinnedRival(): Boolean {
            val piece = state.board.pieceAt(move.from)
            return PseudoLegalMoves.forSide(state.board, state.sideToMove).any {
                it.to == move.to &&
                    it.from != move.from &&
                    state.board.pieceAt(it.from) == piece &&
                    LegalMoves.leavesOwnKingInCheck(state, it)
            }
        }
    }

    private companion object {
        /** Enough for every ordinary case in a few seconds. */
        const val RANDOM_GAMES = 12
        const val RANDOM_PLIES = 100

        val PLAIN = Regex("[NBRQ]x?[a-h][1-8][+#]?")
        val FILE = Regex("[NBRQ][a-h]x?[a-h][1-8][+#]?")
        val RANK = Regex("[NBRQ][1-8]x?[a-h][1-8][+#]?")
        val FULL_SQUARE = Regex("[NBRQ][a-h][1-8]x?[a-h][1-8][+#]?")

        /** Positions a random game almost never reaches, and the moves each is here for. */
        val HAND_MADE =
            mapOf(
                // Three queens, or three knights, reach one square: one shares the file, one the rank.
                "2k5/8/8/K7/4Q2Q/8/8/7Q w - - 0 1" to listOf("Qh4e1", "Qee1", "Q1e1"),
                "2k5/8/8/K7/4Q2Q/8/8/4r2Q w - - 0 1" to listOf("Qh4xe1", "Qexe1", "Q1xe1"),
                "7q/8/8/4q2q/K7/8/8/2k5 b - - 0 1" to listOf("Qh5e8+", "Qee8+", "Q8e8+"),
                "7k/2N5/8/8/8/2N1N3/8/6K1 w - - 0 1" to listOf("Nc3d5", "Ned5", "N7d5"),
                // The same file: the rank tells them apart.
                "7k/8/8/4R3/8/8/8/K3R3 w - - 0 1" to listOf("R1e3", "R5e3"),
                // A knight and a rook that are pinned, so the other one needs nothing.
                "7k/8/8/7b/8/5N2/8/1N1K4 w - - 0 1" to listOf("Nd2"),
                "4r2k/8/8/8/8/8/R3R3/4K3 w - - 0 1" to listOf("Rd2"),
                // Pinned, but free to move along the pin.
                "4r2k/8/8/8/R7/8/4R3/4K3 w - - 0 1" to listOf("Rae4", "Ree4"),
                // En passant: alone, opening the file, and taking both pawns off a rook's rank.
                "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1" to listOf("exd6"),
                "4k3/8/8/3pP3/8/8/8/4R1K1 w - d6 0 1" to listOf("exd6+"),
                "8/8/8/R2pP2k/8/8/8/6K1 w - d6 0 1" to listOf("exd6+"),
                // A check that only an en passant capture answers is not mate.
                "8/4N3/R7/4k3/4p3/6P1/3P4/6BK w - - 0 1" to listOf("d4+"),
                "4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1" to listOf("O-O", "O-O-O"),
                "5k2/8/8/8/8/8/8/R3K2R w KQ - 0 1" to listOf("O-O+"),
                "3k4/8/8/8/8/8/8/R3K2R w KQ - 0 1" to listOf("O-O-O+"),
                "7k/4P3/8/8/8/8/8/K7 w - - 0 1" to listOf("e8=Q+", "e8=R+", "e8=B", "e8=N"),
                "3r3k/4P3/8/8/8/8/8/K7 w - - 0 1" to listOf("exd8=Q+", "exd8=N"),
                "6k1/4Pppp/8/8/8/8/8/K7 w - - 0 1" to listOf("e8=Q#", "e8=R#"),
                "rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq g3 0 2" to listOf("Qh4#"),
            )
    }
}
