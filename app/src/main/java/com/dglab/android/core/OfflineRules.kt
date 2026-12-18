package com.dglab.android.core

data class OfflineRule(
    val id: Long = System.currentTimeMillis(),
    val name: String = "กฎใหม่",
    val event: String = "Opossum HOME",
    val civetThresholdKpa: Double = 18.0,
    val action: String = "STOP",
    val channel: String = "A+B",
    val waveName: String = "ร่มเงา",
    val cooldownMs: Long = 500L,
    val priority: Int = 50,
    val modeCondition: String = "ทุกโหมดขณะเล่น",
    val enabled: Boolean = true
) {
    companion object {
        val EVENTS = listOf(
            "Civet ↑", "Civet ↓",
            "PawPrint กด", "PawPrint ปล่อย",
            "Opossum A", "Opossum B", "Opossum HOME",
            "COYOTE หยุด A", "COYOTE หยุด B"
        )
        val ACTIONS = listOf("เงียบ", "เปลี่ยนคลื่นจากคลัง", "STOP", "ใช้ลำดับ A/B", "ใช้การเล่นปกติ")
        val MODE_CONDITIONS = listOf("ทุกโหมดขณะเล่น", "เฉพาะเลือกคลื่นเอง", "เฉพาะลำดับ", "เฉพาะ Funscript", "เฉพาะเสียง")
    }
}

class OfflineRulesEngine {
    private val lastFireMs = HashMap<Long, Long>()

    fun evaluate(
        rules: List<OfflineRule>,
        eventName: String,
        currentModeLabel: String,
        civetPressure: Double? = null,
        nowMs: Long = System.currentTimeMillis()
    ): List<OfflineRule> {
        val matched = rules
            .filter { it.enabled && it.event == eventName }
            .filter { rule ->
                when (rule.modeCondition) {
                    "ทุกโหมดขณะเล่น" -> true
                    "เฉพาะเลือกคลื่นเอง" -> currentModeLabel == "MANUAL"
                    "เฉพาะลำดับ" -> currentModeLabel == "SEQUENCE"
                    "เฉพาะ Funscript" -> currentModeLabel == "FUNSCRIPT"
                    "เฉพาะเสียง" -> currentModeLabel == "AUDIO_FILE"
                    else -> true
                }
            }
            .filter { rule ->
                when (rule.event) {
                    "Civet ↑" -> civetPressure != null && civetPressure >= rule.civetThresholdKpa
                    "Civet ↓" -> civetPressure != null && civetPressure <= rule.civetThresholdKpa
                    else -> true
                }
            }
            .sortedByDescending { it.priority }

        val fired = ArrayList<OfflineRule>()
        val changedWaveChannels = HashSet<String>()
        for (rule in matched) {
            val prev = lastFireMs[rule.id] ?: 0L
            if (nowMs - prev < rule.cooldownMs) continue
            if (rule.action == "เปลี่ยนคลื่นจากคลัง") {
                if (rule.channel in changedWaveChannels) continue
                changedWaveChannels.add(rule.channel)
            }
            lastFireMs[rule.id] = nowMs
            fired.add(rule)
        }
        return fired
    }
}
