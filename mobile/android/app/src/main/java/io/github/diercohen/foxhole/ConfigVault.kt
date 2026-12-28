package io.github.diercohen.foxhole

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// Only the embedded core receives the unwrapped file key over its private socket.
internal object ConfigVault {
  private const val alias = "foxhole-profiles-v1"
  @Synchronized fun open(ctx: Context): String {
    val blob = AtomicFile(File(ctx.noBackupFilesDir, "profiles.key"))
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    val wrapping = store.getKey(alias, null) as? SecretKey
    val key = if (blob.baseFile.exists()) {
      val bytes = blob.readFully()
      require(bytes.size == 60)
      cipher.init(Cipher.DECRYPT_MODE, requireNotNull(wrapping), GCMParameterSpec(128, bytes, 0, 12))
      cipher.doFinal(bytes, 12, bytes.size - 12)
    } else {
      val secret = wrapping ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
        init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
          .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
          .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        generateKey()
      }
      val fresh = ByteArray(32).also { SecureRandom().nextBytes(it) }
      cipher.init(Cipher.ENCRYPT_MODE, secret)
      val data = cipher.iv + cipher.doFinal(fresh)
      val out = blob.startWrite()
      try { out.write(data); blob.finishWrite(out) }
      catch (e: Exception) { blob.failWrite(out); throw e }
      fresh
    }
    return Base64.encodeToString(key, Base64.NO_WRAP).also { key.fill(0) }
  }
}
