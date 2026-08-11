package org.sayandev.sayanvanish.bukkit

import org.bukkit.Bukkit
import org.bukkit.plugin.java.JavaPlugin
import org.sayandev.sayanvanish.api.Platform
import org.sayandev.sayanvanish.api.SayanVanishAPI
import org.sayandev.sayanvanish.api.database.DatabaseMethod
import org.sayandev.sayanvanish.api.database.databaseConfig
import org.sayandev.sayanvanish.api.database.sql.SQLConfig
import org.sayandev.sayanvanish.api.database.sql.SQLDatabase
import org.sayandev.sayanvanish.bukkit.api.Metrics
import org.sayandev.sayanvanish.bukkit.api.SayanVanishBukkitAPI
import org.sayandev.sayanvanish.bukkit.command.SayanVanishCommand
import org.sayandev.sayanvanish.bukkit.config.language
import org.sayandev.sayanvanish.bukkit.config.settings
import org.sayandev.sayanvanish.bukkit.health.HealthCheckRequestPublisher
import org.sayandev.sayanvanish.bukkit.health.ServerInfoPublisher
import org.sayandev.stickynote.bukkit.StickyNote
import org.sayandev.stickynote.bukkit.error
import org.sayandev.stickynote.bukkit.pluginDirectory
import org.sayandev.stickynote.bukkit.runAsync
import org.sayandev.stickynote.loader.bukkit.StickyNoteBukkitLoader
import java.io.File
import java.util.concurrent.ConcurrentHashMap

public lateinit var sayanvanish: SayanVanish

open class SayanVanish : JavaPlugin() {

    /**
     * Works around XSeries being unable to parse Minecraft's calendar versioning.
     *
     * XSeries (every release up to and including 13.7.1) reads the server version with
     * `^(?<major>\d+)\.(?<minor>\d+)(?:\.(?<patch>\d+))?` and treats the second group as the
     * Minecraft "minor" version. On a calendar-versioned server such as `26.2` that yields
     * minor = 2, so `XReflection` decides the server predates 1.17 and resolves NMS through the
     * legacy `net.minecraft.server.<version>.<class>` layout. Modern Paper has no versioned
     * package, so `NMS_VERSION` is null and it tries to load
     * `net.minecraft.server.null.ServerPlayer`. `XReflection.<clinit>` then throws, and because
     * stickynote's `ServerVersion.supports()` touches it, every SayanVanish feature fails to
     * construct and the plugin does not enable.
     *
     * XSeries reads the system property `xseries.xreflection.disable.minecraft` and, when it is
     * set, parses that string *instead of* `Bukkit.getBukkitVersion()`. Handing it a 1.21.11
     * version string puts `MINOR_NUMBER` at 21 so the modern NMS layout is used.
     *
     * This is applied only when the running server actually trips the bug, and never overrides a
     * value the server owner set explicitly. Remove it once XSeries understands calendar versions.
     */
    private fun applyXSeriesCalendarVersionWorkaround() {
        val property = "xseries.xreflection.disable.minecraft"
        if (System.getProperty(property) != null) return

        val bukkitVersion = Bukkit.getBukkitVersion()
        val match = Regex("""^(\d+)\.(\d+)""").find(bukkitVersion) ?: return
        val major = match.groupValues[1].toIntOrNull() ?: return
        val minor = match.groupValues[2].toIntOrNull() ?: return

        // 1.x versions parse correctly already; only calendar versions (26.2, ...) misparse, and
        // only a minor below 17 sends XSeries down the legacy NMS path that blows up.
        if (major <= 1 || minor >= 17) return

        System.setProperty(property, "1.21.11-R0.1-SNAPSHOT")
        logger.info(
            "Server reports calendar version '$bukkitVersion', which XSeries cannot parse; " +
                "set $property=1.21.11-R0.1-SNAPSHOT so it resolves NMS via the modern layout."
        )
    }

    override fun onEnable() {
        applyXSeriesCalendarVersionWorkaround()
        StickyNoteBukkitLoader(this)
        sayanvanish = this

        if (!Platform.setAndRegister(Platform("bukkit", logger, pluginDirectory, settings.general.serverId))) {
            Bukkit.getPluginManager().disablePlugin(this)
            return
        }

        SayanVanishBukkitAPI()

        HealthCheckRequestPublisher
        ServerInfoPublisher

        settings
        if (settings.general.proxyMode && databaseConfig.method == DatabaseMethod.SQL && databaseConfig.sql.method == SQLConfig.SQLMethod.SQLITE) {
            error("The `proxy-mode` is enabled, but the database method is set to SQLite, which might lead to unexpected results. If you're using proxies such as Velocity or BungeeCord, make sure to use a different database method, such as MySQL or Redis.")
        }

        language

        VanishManager

        SayanVanishCommand()

        runAsync({
            SayanVanishBukkitAPI.getInstance().database.getUsersAsync { users ->
                SayanVanishBukkitAPI.getInstance().database.cache = users.associateBy { it.uniqueId }.toMutableMap()
                SayanVanishAPI.getInstance().database.cache = users.associateBy { it.uniqueId }.toMutableMap()
            }
        }, 0, settings.general.cacheUpdatePeriodTicks)

        runAsync({
            if (databaseConfig.method == DatabaseMethod.SQL) {
                SayanVanishBukkitAPI.getInstance().database.getBasicUsersAsync { users ->
                    (SayanVanishBukkitAPI.getInstance().database as SQLDatabase).basicCache = ConcurrentHashMap(users.associateBy { it.uniqueId })
                    (SayanVanishAPI.getInstance().database as SQLDatabase).basicCache = ConcurrentHashMap(users.associateBy { it.uniqueId })
                }
            }
        }, 0, settings.general.basicCacheUpdatePeriodTicks)

        if (settings.general.bstats) {
            Metrics(this, 23914).apply {
                this.addCustomChart(Metrics.SingleLineChart("vanished") {
                    SayanVanishBukkitAPI.getInstance().getVanishedUsers().count()
                })
                this.addCustomChart(Metrics.SimplePie("proxied") {
                    if (settings.general.proxyMode) "On Proxy" else "No Proxy"
                })
                this.addCustomChart(Metrics.SimplePie("database_method") {
                    databaseConfig.method.name
                })
            }
        }
    }

    override fun onDisable() {
        Platform.get().onDisable()
        StickyNote.shutdown()
        SayanVanishBukkitAPI.getInstance().database.disconnect()
        SayanVanishAPI.getInstance().database.disconnect()
    }

    fun pluginFile(): File {
        return this.file
    }

}
