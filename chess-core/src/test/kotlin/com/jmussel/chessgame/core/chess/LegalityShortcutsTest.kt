package com.jmussel.chessgame.core.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [ChessRules.isLegal] and [ChessRules.hasNoLegalMoves] answer without listing every legal
 * move, so each is compared here with [ChessRules.legalMoves], which does list them.
 *
 * That list must stay independent of both: if it were built from either, these comparisons
 * would prove nothing.
 */
class LegalityShortcutsTest {
    private val positions = POSITIONS

    @Test
    fun isLegalAcceptsExactlyTheListedMoves() {
        positions.forEach { position ->
            assertEquals(
                ChessRules.legalMoves(position).toSet(),
                EVERY_MOVE.filterTo(mutableSetOf()) { ChessRules.isLegal(position, it) },
                describe(position),
            )
        }
    }

    @Test
    fun hasNoLegalMovesIsTrueExactlyWhenTheListIsEmpty() {
        positions.forEach { position ->
            assertEquals(ChessRules.legalMoves(position).isEmpty(), ChessRules.hasNoLegalMoves(position), describe(position))
        }
    }

    /** Keeps the two comparisons above meaningful if the positions are ever changed. */
    @Test
    fun thePositionsIncludeEverySpecialCase() {
        fun assertIncludes(
            case: String,
            matches: (GameState) -> Boolean,
        ) = assertTrue(positions.any(matches), "No position with $case")

        assertIncludes("a single check") { checkers(it) == 1 }
        assertIncludes("a double check") { checkers(it) == 2 }
        assertIncludes("a pinned piece") { position ->
            checkers(position) == 0 &&
                PseudoLegalMoves.forSide(position.board, position.sideToMove).any {
                    position.board.pieceAt(it.from)?.type != PieceType.KING && LegalMoves.leavesOwnKingInCheck(position, it)
                }
        }
        CastlingSide.entries.forEach { side ->
            assertIncludes("legal $side castling") { position ->
                ChessRules.legalMoves(position).any { Castling.isCastlingMove(position.board, it) && Castling.castlingSideOf(it) == side }
            }
            assertIncludes("$side castling refused although the right is held") {
                it.castlingRights.has(it.sideToMove, side) && !Castling.canCastle(it, it.sideToMove, side)
            }
        }
        assertIncludes("a legal en passant capture") { position ->
            ChessRules.legalMoves(position).any { EnPassant.isCapture(position, it) }
        }
        assertIncludes("an en passant capture that exposes the king") { position ->
            EnPassant.availableMoves(position).any { LegalMoves.leavesOwnKingInCheck(position, it) }
        }
        assertIncludes("a promotion") { position -> ChessRules.legalMoves(position).any { it.promotion != null } }
        assertIncludes("checkmate") { checkers(it) > 0 && ChessRules.legalMoves(it).isEmpty() }
        assertIncludes("stalemate") { checkers(it) == 0 && ChessRules.legalMoves(it).isEmpty() }
    }

    private fun checkers(position: GameState): Int {
        val king = requireNotNull(Attacks.kingSquare(position.board, position.sideToMove))
        return Attacks.attackersOf(position.board, king, position.sideToMove.opposite).size
    }

    private fun describe(position: GameState): String =
        "${position.sideToMove} to move, ${position.castlingRights}, en passant ${position.enPassantTarget}\n${position.board}"

    internal companion object {
        private val FENS =
            listOf(
                // M3ReferencePerftTest's positions.
                "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
                "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
                "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1",
                "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8",
                "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10",
                "8/8/8/8/k2Pp2Q/8/8/3K4 b - d3 0 1",
                "n1n5/PPPk4/8/8/8/8/4Kppp/5N1N b - - 0 1",
                "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1",
                // Double check from the rook and the knight: only the king may move.
                "4r1k1/8/8/8/8/5n2/3P1P2/3QK2R w K - 0 1",
                // Checkmate, then stalemate.
                "rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3",
                "7k/5K2/6Q1/8/8/8/8/8 b - - 0 1",
            )

        /**
         * The perft positions, one of each ending and a double check, and every position one move
         * after each. Results are cleared, because a finished game answers without looking at the
         * board. [NotationEquivalenceTest] uses them too.
         */
        val POSITIONS: List<GameState> =
            (FENS.map(::stateFromFen) + StandardPosition.newGame())
                .flatMap { start -> listOf(start) + ChessRules.legalMoves(start).map { ChessRules.applyMove(start, it) } }
                .map { it.copy(result = null) }

        /** Every move that can be expressed: each pair of squares, with and without each promotion. */
        private val EVERY_MOVE: List<Move> =
            Square.ALL.flatMap { from ->
                (Square.ALL - from).flatMap { to ->
                    (listOf(null) + PieceType.PROMOTION_CHOICES).map { Move(from, to, it) }
                }
            }
    }
}
