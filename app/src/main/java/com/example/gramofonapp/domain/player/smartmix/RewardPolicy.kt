package com.example.gramofonapp.domain.player.smartmix

interface RewardPolicy {
    fun calculateReward(event: PlaybackEvent): Reward
}

object DefaultRewardPolicy : RewardPolicy {
    private const val FULL_LISTEN = 1.0f
    private const val HARD_SKIP_PENALTY = -1.0f
    private const val SOFT_SKIP_PENALTY = -0.3f
    private const val HARD_SKIP_THRESHOLD = 0.1f // Скип на первых 10%

    override fun calculateReward(event: PlaybackEvent): Reward = when (event) {
        is PlaybackEvent.Completed, is PlaybackEvent.Liked -> Reward(FULL_LISTEN)
        is PlaybackEvent.Disliked -> Reward(HARD_SKIP_PENALTY)
        is PlaybackEvent.Skipped -> {
            if (event.listenedFraction < HARD_SKIP_THRESHOLD) {
                Reward(HARD_SKIP_PENALTY)
            } else {
                Reward(SOFT_SKIP_PENALTY)
            }
        }
        // Нейтральные события не дают награды
        is PlaybackEvent.Started,
        is PlaybackEvent.Progress,
        is PlaybackEvent.Failed -> Reward(0f)
    }
}
