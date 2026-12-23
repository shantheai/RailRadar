package com.railradar.android.data.remote

import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Wire protocol for the official NTES (CRIS) mobile enquiry endpoint
 * `https://enquiry.indianrail.gov.in/crisns/AppServAnd` — the backend that
 * Indian Railways' own National Train Enquiry System app talks to.
 *
 * Every request is a POST of `{"jsonIn": "<md5>#<hex>"}` where:
 *  - `md5`  = uppercase hex MD5 of `(payload + shared service key)`
 *  - `hex`  = uppercase hex of `base64(AES-128-CBC-PKCS7(payload))`
 *
 * Responses carry the encrypted payload in their `jsonIn` field, prefixed
 * with a `<md5>#` signature that is stripped before decryption. The AES
 * key, IV and service key are static constants shared by every NTES
 * client (they identify the app, not a user), so no per-user credentials
 * are involved and nothing here needs to be kept secret from the binary.
 *
 * Cross-language test vectors live in [NtesWireTest] and were generated
 * with an independent implementation of the same scheme.
 */
object NtesWire {

  const val BASE_URL: String = "https://enquiry.indianrail.gov.in/crisns/AppServAnd"
  const val SERVICE_PREFIX: String = "service=TrainRunningMob&subService="
  const val MOBILE_USER_AGENT: String = "Dalvik/2.1.0 (Linux; Android 11)"

  private const val SERVICE_KEY = "645fbc1e56e23365f2f3c204ae0899f6"
  private val AES_KEY = "8EA4DB2CC1EB3DC5".toByteArray(Charsets.US_ASCII)
  private val AES_IV = "7DC5EB3BB4DB6EA8".toByteArray(Charsets.US_ASCII)

  /** Builds the `jsonIn` value: `"MD5(payload + secret)#HEX(BASE64(AES(payload)))"`. */
  fun encode(payload: String): String {
    require(payload.isNotEmpty()) { "NTES payload must not be empty" }
    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(AES_KEY, "AES"), IvParameterSpec(AES_IV))
    val encrypted = cipher.doFinal(payload.toByteArray(Charsets.UTF_8))
    val hexBody = Base64.getEncoder().encodeToString(encrypted)
      .toByteArray(Charsets.US_ASCII)
      .joinToString("") { byte -> "%02X".format(byte) }
    val signature = MessageDigest.getInstance("MD5")
      .digest((payload + SERVICE_KEY).toByteArray(Charsets.UTF_8))
      .joinToString("") { byte -> "%02X".format(byte) }
    return "$signature#$hexBody"
  }

  /**
   * Decodes a response `jsonIn` value back to plaintext. Accepts the full
   * `<signature>#<hex>` form or a bare hex body; the signature part carries
   * no data and is stripped before decryption.
   */
  fun decode(jsonIn: String): String {
    val body = if (jsonIn.contains('#')) jsonIn.substringAfter('#') else jsonIn
    val base64Body = hexDecodeToAscii(body.trim())
    val cipherBytes = Base64.getDecoder().decode(base64Body)
    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(AES_KEY, "AES"), IvParameterSpec(AES_IV))
    return String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
  }

  private fun hexDecodeToAscii(hex: String): String {
    require(hex.length % 2 == 0) { "NTES response hex body has odd length" }
    val out = ByteArray(hex.length / 2)
    for (i in out.indices) {
      val high = Character.digit(hex[i * 2], 16)
      val low = Character.digit(hex[i * 2 + 1], 16)
      require(high >= 0 && low >= 0) { "NTES response hex body has invalid characters" }
      out[i] = ((high shl 4) or low).toByte()
    }
    return String(out, Charsets.US_ASCII)
  }
}
