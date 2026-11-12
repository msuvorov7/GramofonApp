package com.example.gramofonapp.domain.player.smartmix

import android.util.Log
import com.example.gramofonapp.utils.VectorMath
import kotlin.random.Random


class DefaultSmartMixAgent(
    private val learningRate: Float = 0.3f,   // твой дефолт — преемственность
    private val epsilon: Float = 0.2f,        // было 0.15 — тюнить на телеметрии
    private val noiseRadius: Float = 0.25f,   // норма шума, см. находку №1
    private val random: Random = Random.Default,  // инъекция → детерминированные тесты
) : SmartMixAgent {

    private lateinit var anchor: Vec   // единичной длины — инвариант класса

    override fun restore(snapshot: AgentSnapshot) {
        anchor = VectorMath.normalize(snapshot.preferenceVector)
        Log.d("SmartMixAgent", "Restored Global Profile. Model version: ${snapshot.modelVersion}")
    }

    override fun setAnchor(vector: Vec) {
        anchor = VectorMath.normalize(vector)
    }

    override fun proposeTarget(): TargetVibe {
        check(::anchor.isInitialized) { "Agent not initialized: restore() first" }

        return if (random.nextFloat() < epsilon) {
            // Exploration: случайная точка на единичной сфере.
            // При D=512 она почти ортогональна якорю → дистанция ~1.41,
            // nearest к ней ≈ случайный трек, но с уклоном в плотные
            // области коллекции — серендипити без попадания в пустоту.
            val vibe = VectorMath.normalize(Vec(anchor.size) { random.nextFloat() * 2f - 1f })
            Log.d("SmartMixAgent", "Propose: ORBITAL JUMP (Exploration)")
            TargetVibe(vibe, isExploration = true, rationale = "Serendipity: прыжок в новую область")
        } else {
            val noise = VectorMath.normalize(Vec(anchor.size) { random.nextFloat() * 2f - 1f })
            val vibe = VectorMath.normalize(
                Vec(anchor.size) { anchor[it] + noise[it] * noiseRadius }
            )
            Log.d("SmartMixAgent", "Propose: EXPLOITATION (Near Anchor)")
            TargetVibe(vibe, isExploration = false, rationale = "Exploit: окрестность текущего вайба")
        }
    }

    override fun learn(trackId: TrackId, vector: Vec, reward: Reward) {
        if (!::anchor.isInitialized) return
        val r = reward.value.coerceIn(-1f, 1f)

        val oldSimilarity = VectorMath.dotProduct(anchor, vector)

        // твоя формула, без изменений:
        anchor = VectorMath.normalize(Vec(anchor.size) { i ->
            anchor[i] + learningRate * r * (vector[i] - anchor[i])
        })

        val newSimilarity = VectorMath.dotProduct(anchor, vector)
        Log.d("SmartMixAgent", "Learn [Reward: $r]. Anchor shifted to track. Sim: ${String.format("%.4f", oldSimilarity)} -> ${String.format("%.4f", newSimilarity)}")
    }

    override fun snapshot() = AgentSnapshot(anchor.clone(), MODEL_VERSION, System.currentTimeMillis())

    companion object {
        const val MODEL_VERSION = "clap-mobilenet-v3-distilled-512"
    }
}

