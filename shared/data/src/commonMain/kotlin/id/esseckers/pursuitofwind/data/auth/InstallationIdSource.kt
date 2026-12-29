package id.esseckers.pursuitofwind.data.auth

import okio.ByteString.Companion.encodeUtf8
import kotlin.uuid.Uuid

/**
 * Where a new installation id comes from. [AuthSession][id.esseckers.pursuitofwind.data.internal.network.AuthSession]
 * asks only when the secure store has no id; an id already stored is kept as it is. Android derives it from the device
 * (see [InstallationId.derive]), so a reinstall on the same phone returns the same user; the other platforms make a
 * random one ([RandomInstallationIdSource]).
 */
internal fun interface InstallationIdSource {
    /** A UUID in its text form, never blank. */
    fun newId(): String
}

/** A random UUID: the id of an installation that has nothing of the device to go by. */
internal object RandomInstallationIdSource : InstallationIdSource {
    override fun newId(): String = Uuid.random().toString()
}

/**
 * An id derived from the device's app-scoped id, which [readDeviceId] reads on the platform. Anything that cannot tell
 * two phones apart falls back to [fallback] (a random id): no value, a blank one, a read that throws, and the values
 * listed in [isUsable]. Two phones with the same value would otherwise share one account.
 */
internal class DeviceInstallationIdSource(
    private val readDeviceId: () -> String?,
    private val fallback: InstallationIdSource = RandomInstallationIdSource,
) : InstallationIdSource {
    override fun newId(): String {
        val deviceId = runCatching(readDeviceId).getOrNull()
        return if (deviceId != null && isUsable(deviceId)) InstallationId.derive(deviceId) else fallback.newId()
    }

    internal companion object {
        private const val OLD_SHARED_ANDROID_ID = "9774d56d682e549c"

        /**
         * Not blank, not the constant `9774d56d682e549c` (the shared value of old Android versions, still returned by
         * some emulator images) and not only zeros (what spoofing and "privacy" modules on rooted phones return). The
         * length is not checked: legacy values can be shorter than 16 characters.
         */
        fun isUsable(deviceId: String): Boolean = deviceId.isNotBlank() && deviceId != OLD_SHARED_ANDROID_ID && !deviceId.all { it == '0' }
    }
}

/** The derivation of an installation id from a device's app-scoped id. */
internal object InstallationId {
    /** The package of the code when the first ids were made. It never changes: another one makes every phone a new rider. */
    private const val PREFIX = "io.github.esseckers.pursuitofwind.installation-id.v1:"
    private const val UUID_BYTES = 16
    private const val VERSION_BYTE = 6
    private const val VARIANT_BYTE = 8
    private const val LOW_NIBBLE = 0x0f
    private const val VERSION_8 = 0x80
    private const val LOW_SIX_BITS = 0x3f
    private const val VARIANT_RFC = 0x80

    /**
     * A UUID made from [deviceId] by a one-way hash: the first 16 bytes of SHA-256 over a fixed, app-specific prefix and
     * the value, with the version (8, custom) and variant bits set so the text is a well-formed UUID. The same
     * [deviceId] always gives the same id and the value cannot be read back from it, so the raw device id never has to
     * leave the phone. The prefix carries a version of the derivation; a new one would give new ids, which is why the
     * result is stored once and never derived again for an existing user.
     */
    fun derive(deviceId: String): String {
        val digest = "$PREFIX$deviceId".encodeUtf8().sha256().toByteArray()
        val bytes = digest.copyOf(UUID_BYTES)
        bytes[VERSION_BYTE] = ((bytes[VERSION_BYTE].toInt() and LOW_NIBBLE) or VERSION_8).toByte()
        bytes[VARIANT_BYTE] = ((bytes[VARIANT_BYTE].toInt() and LOW_SIX_BITS) or VARIANT_RFC).toByte()
        return Uuid.fromByteArray(bytes).toString()
    }
}
