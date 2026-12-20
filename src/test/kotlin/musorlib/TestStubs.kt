package musorlib

import java.lang.reflect.Method
import java.lang.reflect.Proxy

/**
 * Lightweight JDK-proxy stub helper for Paper interfaces in unit tests (avoids ByteBuddy agent issues on Java 25).
 */
inline fun <reified T : Any> stub(
    crossinline handler: (method: Method, args: Array<out Any?>) -> Any?,
): T {
    val iface = T::class.java
    require(iface.isInterface) { "${iface.name} must be an interface" }
    val instance = Proxy.newProxyInstance(iface.classLoader, arrayOf(iface)) { proxy, method, args ->
        when (method.name) {
            "equals" -> proxy === args?.firstOrNull()
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "Stub(${iface.simpleName})"
            else -> handler(method, args ?: emptyArray())
        }
    }
    return iface.cast(instance)
}
