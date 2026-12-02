package io.github.emochuddam.debloater

data class Rule(val id: String, val path: String, val label: String, val impact: String, val medium: Boolean = false, val vivo: Boolean = false)

object Safety {
    val rules = listOf(
        Rule("com.facebook.appmanager", "/system/app/facebook-appmanager/facebook-appmanager.apk", "Meta App Manager", "Preloaded Meta apps may stop receiving vendor-managed updates.", vivo = true),
        Rule("com.facebook.services", "/system/priv-app/facebook-services/facebook-services.apk", "Meta Services", "Background integration for Meta apps may stop working.", true, true),
        Rule("com.facebook.system", "/system/priv-app/facebook-installer/facebook-installer.apk", "Meta App Installer", "Preloaded Meta apps may lose automatic installation and updates.", true, true),
        Rule("com.vivo.easyshare", "/system/priv-app/EasyShareGlobal/EasyShareGlobal.apk", "EasyShare", "Vivo’s device migration and direct file transfer will be unavailable.", true, true)
    )
    fun candidate(id: String, path: String, system: Boolean, manufacturer: String, model: String) =
        rules.firstOrNull { it.id == id && it.path == path && system &&
            (!it.vivo || (manufacturer.lowercase() in setOf("vivo", "iqoo") && model.equals("I2221", true))) }

    fun paths(output: String): Map<String, String> = output.lineSequence().filter { it.startsWith("package:") }
        .mapNotNull { line ->
            val value = line.removePrefix("package:").trim()
            val divide = value.lastIndexOf('=')
            if (divide <= 0) null else value.substring(divide + 1) to value.substring(0, divide)
        }.toMap()

    fun ids(output: String) = output.lineSequence().filter { it.startsWith("package:") }
        .map { it.removePrefix("package:").trim() }.toSet()
}
