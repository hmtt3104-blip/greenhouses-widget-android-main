package ua.codex.greenhouseswidget

data class CommandTargetOption(
    val value: String,
    val label: String,
)

data class CommandActionOption(
    val value: String,
    val label: String,
    val requiresMode: Boolean = false,
)

object CommandCatalog {
    val targets: List<CommandTargetOption> = listOf(
        CommandTargetOption("bridge", "Bridge / параметри"),
        CommandTargetOption("g1", "G1 контролер"),
        CommandTargetOption("g1.zone1", "G1 зона 1"),
        CommandTargetOption("g1.zone2", "G1 зона 2"),
        CommandTargetOption("g1.aux", "G1 штора"),
        CommandTargetOption("g1.system", "G1 системні параметри"),
        CommandTargetOption("g1.service_motor", "G1 сервісний мотор"),
        CommandTargetOption("g2", "G2 контролер"),
    )

    fun actionsFor(target: String): List<CommandActionOption> {
        return when (target) {
            "bridge" -> listOf(
                CommandActionOption("refresh_configs", "Підтягнути параметри"),
            )

            "g1" -> listOf(
                CommandActionOption("set_mode", "Змінити режим", requiresMode = true),
                CommandActionOption("full_open", "Відкрити все"),
                CommandActionOption("full_close", "Закрити все"),
                CommandActionOption("stop", "Стоп"),
                CommandActionOption("reset_alarm", "Скинути тривогу"),
                CommandActionOption("clear_wifi", "Очистити Wi-Fi"),
            )

            "g1.zone1", "g1.zone2" -> listOf(
                CommandActionOption("step_open", "Відкрити крок"),
                CommandActionOption("step_close", "Закрити крок"),
                CommandActionOption("full_open", "Відкрити повністю"),
                CommandActionOption("full_close", "Закрити повністю"),
                CommandActionOption("extra_close", "Дотяжка"),
                CommandActionOption("update_config", "Застосувати параметри"),
            )

            "g1.aux" -> listOf(
                CommandActionOption("aux_open", "Відкрити"),
                CommandActionOption("aux_close", "Закрити"),
                CommandActionOption("aux_stop", "Стоп"),
            )

            "g1.system", "g1.service_motor" -> listOf(
                CommandActionOption("update_config", "Застосувати параметри"),
            )

            "g2" -> listOf(
                CommandActionOption("set_mode", "Змінити режим", requiresMode = true),
                CommandActionOption("step_open", "Відкрити крок"),
                CommandActionOption("step_close", "Закрити крок"),
                CommandActionOption("full_open", "Відкрити повністю"),
                CommandActionOption("full_close", "Закрити повністю"),
                CommandActionOption("extra_close", "Дотяжка"),
                CommandActionOption("stop", "Стоп"),
                CommandActionOption("clear_wifi", "Очистити Wi-Fi"),
                CommandActionOption("update_config", "Застосувати параметри"),
            )

            else -> emptyList()
        }
    }
}
