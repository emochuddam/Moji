package io.github.emochuddam.debloater

data class Rule(val id: String, val path: String, val label: String, val impact: String, val medium: Boolean = false, val vivo: Boolean = false)

object Safety {
    val rules = listOf(
        Rule("com.facebook.appmanager", "/system/app/facebook-appmanager/facebook-appmanager.apk", "Meta App Manager", "Preloaded Meta apps may stop receiving vendor-managed updates.", vivo = true),
        Rule("com.facebook.services", "/system/priv-app/facebook-services/facebook-services.apk", "Meta Services", "Background integration for Meta apps may stop working.", true, true),
        Rule("com.facebook.system", "/system/priv-app/facebook-installer/facebook-installer.apk", "Meta App Installer", "Preloaded Meta apps may lose automatic installation and updates.", true, true),
        Rule("com.vivo.easyshare", "/system/priv-app/EasyShareGlobal/EasyShareGlobal.apk", "EasyShare", "Vivo’s device migration and direct file transfer will be unavailable.", true, true),
        Rule("com.vivo.calculator", "/system/app/BBKCalculator/BBKCalculator.apk", "Vivo Calculator", "The bundled calculator and shortcuts that open it will be unavailable.", medium = true, vivo = true),
        Rule("com.vivo.compass", "/system/app/Compass/Compass.apk", "Vivo Compass", "The bundled compass app will be unavailable.", medium = true, vivo = true),
        Rule("com.vivo.feedback", "/system/custom/app/Feedback/Feedback.apk", "Vivo Feedback", "The bundled tool for submitting feedback to Vivo will be unavailable.", medium = true, vivo = true),
        Rule("com.vivo.game", "/system/dyn/app/vivogame/vivogame.apk", "Vivo Game Center", "Vivo’s game catalog, recommendations and Game Center links may stop working.", medium = true, vivo = true),
        Rule("com.android.bbkmusic", "/system/app/BBKMusic/BBKMusic.apk", "Vivo Music", "The bundled music player, its widgets and its playlists may be unavailable while disabled.", medium = true, vivo = true),
        Rule("com.android.VideoPlayer", "/system/dyn/app/VideoPlayer/VideoPlayer.apk", "Vivo Video Player", "The bundled video player and shortcuts that open it will be unavailable. You may need another player.", medium = true, vivo = true),
        Rule("com.vivo.videoeditor", "/system/app/VideoEditor/VideoEditor.apk", "Vivo Video Editor", "Gallery’s built-in video editing and existing editor projects may be inaccessible while disabled.", medium = true, vivo = true),
        Rule("com.vivo.weather", "/system/app/BBKWeather/BBKWeather.apk", "Vivo Weather", "The Weather app and widgets or shortcuts that depend on it may stop working.", medium = true, vivo = true)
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
