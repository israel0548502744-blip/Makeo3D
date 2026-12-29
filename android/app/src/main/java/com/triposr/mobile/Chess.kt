package com.triposr.mobile

/** A chess set of one's own: a saved model for each kind of piece, on feet of matching sizes. */
object Chess {
    /** The usual proportions of a set for squares of about 45 mm. */
    enum class Role(private val he: String, val count: Int, val heightMm: Float, val footMm: Float) {
        KING("מלך", 1, 78f, 34f), QUEEN("מלכה", 1, 72f, 33f), BISHOP("רץ", 2, 63f, 30f),
        KNIGHT("פרש", 2, 57f, 30f), ROOK("צריח", 2, 51f, 30f), PAWN("רגלי", 8, 44f, 26f);

        val label get() = tr(he)
    }

    /**
     * One player's pieces for [roles], laid out on as few beds as they need. [model] is asked for one
     * role at a time, so only one full model is in memory.
     */
    fun make(roles: Set<Role>, model: (Role) -> Mesh): List<Mesh> {
        val pieces = ArrayList<Mesh>()
        for (r in Role.entries) {
            if (r !in roles) continue
            val piece = PrintTools.onFoot(model(r), r.heightMm, r.footMm, if (r.count > 2) 40_000 else 60_000)
            repeat(r.count) { pieces += piece }
        }
        return PrintTools.beds(pieces)
    }
}
