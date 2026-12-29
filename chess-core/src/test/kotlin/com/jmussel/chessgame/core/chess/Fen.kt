package com.jmussel.chessgame.core.chess

/** The position [fen] describes, counted once as [ChessRules.applyMove] would count it. */
fun stateFromFen(fen: String): GameState {
    val fields = fen.split(' ')
    require(fields.size == 6) { "Expected six FEN fields: $fen" }

    val placement =
        buildMap {
            fields[0].split('/').forEachIndexed { row, rankText ->
                var file = 0
                rankText.forEach { symbol ->
                    if (symbol.isDigit()) {
                        file += symbol.digitToInt()
                    } else {
                        val side = if (symbol.isUpperCase()) Side.WHITE else Side.BLACK
                        put(Square.of(file, 7 - row), Piece(side, PieceType.fromLetter(symbol)))
                        file += 1
                    }
                }
                require(file == Square.FILES) { "Invalid FEN rank: $rankText" }
            }
        }
    val rights =
        CastlingRights(
            whiteKingSide = 'K' in fields[2],
            whiteQueenSide = 'Q' in fields[2],
            blackKingSide = 'k' in fields[2],
            blackQueenSide = 'q' in fields[2],
        )

    return Repetition.recording(
        GameState(
            board = Board.of(placement),
            sideToMove = if (fields[1] == "w") Side.WHITE else Side.BLACK,
            castlingRights = rights,
            enPassantTarget = fields[3].takeUnless { it == "-" }?.let(Square::parse),
            drawRuleState = DrawRuleState(halfmoveClock = fields[4].toInt()),
            fullmoveNumber = fields[5].toInt(),
        ),
    )
}
