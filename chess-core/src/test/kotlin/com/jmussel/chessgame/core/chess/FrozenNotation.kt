package com.jmussel.chessgame.core.chess

/**
 * [ChessRules.san] exactly as it was before `M24.9` made it cheaper, kept so that
 * [NotationEquivalenceTest] can compare the two. Do not fix, tidy or speed this up.
 */
internal object FrozenNotation {
    fun san(
        state: GameState,
        move: Move,
    ): String {
        require(ChessRules.isLegal(state, move)) { "Illegal move $move" }

        val piece = requireNotNull(state.board.pieceAt(move.from)) { "No piece on ${move.from}" }
        val body =
            when {
                piece.type == PieceType.KING && move.to.file - move.from.file == 2 -> "O-O"
                piece.type == PieceType.KING && move.from.file - move.to.file == 2 -> "O-O-O"
                piece.type == PieceType.PAWN -> pawnMove(move)
                else -> pieceMove(state, move, piece)
            }

        return body + checkSuffix(ChessRules.applyMove(state, move))
    }

    private fun pawnMove(move: Move): String {
        val capture = move.from.file != move.to.file
        val promotion = move.promotion?.let { "=${it.letter}" }.orEmpty()
        return (if (capture) "${move.from.fileChar}x" else "") + move.to.name + promotion
    }

    private fun pieceMove(
        state: GameState,
        move: Move,
        piece: Piece,
    ): String {
        val rivals =
            ChessRules
                .legalMoves(state)
                .filter { it.to == move.to && it.from != move.from && state.board.pieceAt(it.from) == piece }
                .map { it.from }
                .distinct()
        val from =
            when {
                rivals.isEmpty() -> ""
                rivals.none { it.file == move.from.file } -> move.from.fileChar.toString()
                rivals.none { it.rank == move.from.rank } -> move.from.rankNumber.toString()
                else -> move.from.name
            }
        val capture = if (state.board.pieceAt(move.to) != null) "x" else ""

        return "${piece.type.letter}$from$capture${move.to.name}"
    }

    private fun checkSuffix(after: GameState): String =
        when {
            ChessRules.isCheckmate(after) -> "#"
            ChessRules.isInCheck(after) -> "+"
            else -> ""
        }
}
