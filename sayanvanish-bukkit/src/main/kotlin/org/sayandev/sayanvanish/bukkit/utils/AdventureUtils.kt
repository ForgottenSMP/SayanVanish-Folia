package org.sayandev.sayanvanish.bukkit.utils

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.sayandev.stickynote.bukkit.hook.PlaceholderAPIHook

/**
 * MiniMessage/Adventure helpers that talk straight to the *server's* Adventure implementation.
 *
 * This exists because `org.sayandev.stickynote.bukkit.utils.AdventureUtils` cannot be touched on
 * Minecraft 26.2. Its static initializer runs, unconditionally and before anything else:
 *
 *   val audience = BukkitAudiences.create(plugin)                  // adventure-platform-bukkit 4.4.1
 *   var bungeeComponentSerializer = BungeeComponentSerializer.get() // adventure-text-serializer-bungeecord 4.4.1
 *
 * paper-api 26.2 bundles Adventure **5.2.0**, and the adventure-platform 4.4.1 line (the last one
 * ever published - there is no Adventure-5 build of adventure-platform-*) links against Adventure 4
 * signatures that Adventure 5 removed:
 *
 *  * `FacetComponentFlattener.get(...)` calls `ComponentFlattener.toBuilder()` expecting the deleted
 *    `net.kyori.adventure.util.Buildable$Builder`; 5.2.0 declares `toBuilder()ComponentFlattener$Builder`
 *    -> `NoSuchMethodError` while `BukkitAudiences.create` builds its facet audience provider.
 *  * `BungeeComponentSerializer.<clinit>` calls `GsonComponentSerializer$Builder.downsampleColors()` /
 *    `.emitLegacyHoverEvent()`, both removed in Adventure 5 -> a second `NoSuchMethodError`.
 *
 * So the first message SayanVanish sent used to blow up with `ExceptionInInitializerError`, and every
 * later message with `NoClassDefFoundError: Could not initialize class ...AdventureUtils`.
 *
 * No platform bridge is needed in the first place: Paper's `CommandSender` already extends
 * `net.kyori.adventure.audience.Audience`, so `sendMessage(Component)` / `sendActionBar(Component)`
 * are native. Everything below is the same behaviour stickynote's helper produced on a working
 * server, minus the `BukkitAudiences` detour.
 */
object AdventureUtils {

    /**
     * Mirrors stickynote's `AdventureUtils.Options.removeStartingItalic`, whose default is `true`
     * and which SayanVanish never overrode: deserialized MiniMessage is prefixed with an explicitly
     * non-italic empty component so text does not inherit Minecraft's italic default.
     */
    var removeStartingItalic: Boolean = true

    /**
     * MiniMessage resolves to the server's own adventure-text-minimessage 5.2.0 at runtime, which is
     * exactly what Paper renders with - no serializer round-trip is required to hand the result to
     * a player. (stickynote re-serialized every component through Gson to bridge its own relocated
     * Adventure copy back onto the server's; with nothing relocated that round-trip is the identity
     * function and pure overhead.)
     */
    val miniMessage: MiniMessage = MiniMessage.miniMessage()

    @JvmStatic
    fun toComponent(content: String, vararg placeholder: TagResolver): Component {
        val component = miniMessage.deserialize(content, *placeholder)
        return if (removeStartingItalic) {
            Component.empty().decoration(TextDecoration.ITALIC, false).append(component)
        } else {
            component
        }
    }

    /**
     * Kept under the name SayanVanish already used for stickynote's equivalent extension, so the
     * MiniPlaceholders expansion reads unchanged. Same output as [toComponent].
     */
    fun String.adventureComponent(vararg placeholder: TagResolver): Component {
        return toComponent(this, *placeholder)
    }

    @JvmStatic
    fun sendComponent(sender: CommandSender, message: String, vararg placeholder: TagResolver) {
        sender.sendMessage(
            toComponent(PlaceholderAPIHook.injectPlaceholders(sender as? Player, message), *placeholder)
        )
    }

    @JvmStatic
    fun sendComponent(sender: CommandSender, message: Component) {
        sender.sendMessage(message)
    }

    @JvmStatic
    fun sendComponentActionbar(player: Player, content: String, vararg placeholder: TagResolver) {
        player.sendActionBar(
            toComponent(PlaceholderAPIHook.injectPlaceholders(player, content), *placeholder)
        )
    }

    @JvmStatic
    fun sendComponentActionbar(sender: CommandSender, content: Component) {
        sender.sendActionBar(content)
    }
}
