package com.example.mythicbot

enum class BotState {
    GAMEPLAY,
    SKILL_SELECT,
    LUCKY_SLOT,
    IDLE
}

data class SkillCard(
    val indexLeftToRight: Int,
    val rarityScore: Int,
    val centerX: Float,
    val centerY: Float
)

object SkillSelector {
    fun pickBest(cards: List<SkillCard>): SkillCard? {
        if (cards.isEmpty()) return null
        return cards.maxWithOrNull(
            compareBy<SkillCard> { it.rarityScore }
                .thenByDescending { -it.indexLeftToRight }
        )
    }
}
