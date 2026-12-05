package app.tapslate.settings

/** Encrypts API keys before they are written to disk. [KeyVault] is the real one. */
interface KeyCipher {
    fun encrypt(plain: String): String
    fun decrypt(blob: String): String
}
