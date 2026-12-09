/*
 * Adapted from RikkaApps/Shizuku (Apache License 2.0).
 * Modified for BlackMan Ad AI on 2026-12-09.
 * See THIRD_PARTY_LICENSES/SHIZUKU-APACHE-2.0.txt.
 */

package moe.shizuku.manager.adb

@Suppress("NOTHING_TO_INLINE")
inline fun adbError(message: Any): Nothing = throw AdbException(message.toString())

open class AdbException : Exception {

    constructor(message: String, cause: Throwable?) : super(message, cause)
    constructor(message: String) : super(message)
    constructor(cause: Throwable) : super(cause)
    constructor()
}

class AdbInvalidPairingCodeException : AdbException()

class AdbKeyException(cause: Throwable) : AdbException(cause)
