package musorlib.trash

import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataContainer
import org.bukkit.persistence.PersistentDataHolder
import org.bukkit.persistence.PersistentDataType

const val DEFAULT_MAX_PACKED_BYTES: Int = 32_768

/**
 * Removes Minecraft's default italic styling from [ItemStack] display name and lore
 * without overriding explicit `italic(true)` decorations.
 */
fun ItemStack.noItalic(): ItemStack {
    val meta = itemMeta ?: return this
    meta.displayName()?.let { name ->
        meta.displayName(name.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE))
    }
    meta.lore()?.let { lines ->
        meta.lore(lines.map { it.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE) })
    }
    itemMeta = meta
    return this
}

/**
 * Sets a typed value on this [PersistentDataContainer].
 * Supports [String], [Int], [Long], [Double], [Float], [Byte], [Short], [Boolean], and [ByteArray].
 */
fun PersistentDataContainer.pdcSet(key: NamespacedKey, value: Any) {
    when (value) {
        is String -> set(key, PersistentDataType.STRING, value)
        is Int -> set(key, PersistentDataType.INTEGER, value)
        is Long -> set(key, PersistentDataType.LONG, value)
        is Double -> set(key, PersistentDataType.DOUBLE, value)
        is Float -> set(key, PersistentDataType.FLOAT, value)
        is Byte -> set(key, PersistentDataType.BYTE, value)
        is Short -> set(key, PersistentDataType.SHORT, value)
        is Boolean -> set(key, PersistentDataType.BOOLEAN, value)
        is ByteArray -> set(key, PersistentDataType.BYTE_ARRAY, value)
        else -> throw IllegalArgumentException("Unsupported PDC value type: ${value::class.java.name}")
    }
}

/**
 * Sets a typed PDC value on this [PersistentDataHolder].
 */
fun PersistentDataHolder.pdcSet(key: NamespacedKey, value: Any) {
    persistentDataContainer.pdcSet(key, value)
}

/**
 * Sets a typed PDC value on this [ItemStack]'s `itemMeta` and returns `this` for chaining.
 */
fun ItemStack.pdcSet(key: NamespacedKey, value: Any): ItemStack {
    editMeta { meta ->
        meta.persistentDataContainer.pdcSet(key, value)
    }
    return this
}

/**
 * Reads a typed PDC value from this [PersistentDataContainer], or `null` if absent.
 */
inline fun <reified T : Any> PersistentDataContainer.pdcGet(key: NamespacedKey): T? {
    val raw: Any? = when (T::class) {
        String::class -> get(key, PersistentDataType.STRING)
        Int::class -> get(key, PersistentDataType.INTEGER)
        Long::class -> get(key, PersistentDataType.LONG)
        Double::class -> get(key, PersistentDataType.DOUBLE)
        Float::class -> get(key, PersistentDataType.FLOAT)
        Byte::class -> get(key, PersistentDataType.BYTE)
        Short::class -> get(key, PersistentDataType.SHORT)
        Boolean::class -> get(key, PersistentDataType.BOOLEAN)
        ByteArray::class -> get(key, PersistentDataType.BYTE_ARRAY)
        else -> throw IllegalArgumentException("Unsupported PDC value type: ${T::class.java.name}")
    }
    return raw as? T
}

inline fun <reified T : Any> PersistentDataHolder.pdcGet(key: NamespacedKey): T? =
    persistentDataContainer.pdcGet(key)

inline fun <reified T : Any> ItemStack.pdcGet(key: NamespacedKey): T? =
    itemMeta?.persistentDataContainer?.pdcGet<T>(key)

fun ItemStack.pdcHas(key: NamespacedKey): Boolean =
    itemMeta?.persistentDataContainer?.has(key) == true

fun ItemStack.pdcRemove(key: NamespacedKey): ItemStack {
    editMeta { meta -> meta.persistentDataContainer.remove(key) }
    return this
}

/**
 * Serializes this [ItemStack] via `serializeAsBytes()` if the resulting payload does not exceed [maxBytes].
 * Returns `null` if the serialized size exceeds [maxBytes].
 */
fun ItemStack.serializeAsBytesBounded(maxBytes: Int = DEFAULT_MAX_PACKED_BYTES): ByteArray? {
    require(maxBytes > 0) { "maxBytes must be positive" }
    val bytes = serializeAsBytes()
    return if (bytes.size <= maxBytes) bytes else null
}

/**
 * Deserializes an [ItemStack] from [bytes] if its length does not exceed [maxBytes].
 * Returns `null` if [bytes] is empty or exceeds [maxBytes].
 */
fun deserializeItemBounded(bytes: ByteArray, maxBytes: Int = DEFAULT_MAX_PACKED_BYTES): ItemStack? {
    require(maxBytes > 0) { "maxBytes must be positive" }
    if (bytes.isEmpty() || bytes.size > maxBytes) return null
    return ItemStack.deserializeBytes(bytes)
}
