package com.overload.app

import android.content.Context
import android.os.Build
import android.util.Base64
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCancellationException
import kotlinx.serialization.json.*

/**
 * Passkeys through the same server protocol the web app uses (/vault/challenge,
 * /vault/passkey/register, /vault/passkey/login), so a passkey made on either platform can sign
 * in on the other. That cross-platform part needs RP_ID to serve /.well-known/assetlinks.json
 * naming this app's package + signing cert -- without it, Android will refuse these calls.
 */
private const val RP_ID = "jscarp9.github.io"
private const val RP_NAME = "Overload"

private fun b64u(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
private fun b64uDecode(s: String): ByteArray = Base64.decode(s, Base64.URL_SAFE or Base64.NO_WRAP)

/** "Add passkey": registers this device's passkey against the already-signed-in account. */
suspend fun createPasskey(context: Context, vm: OverloadViewModel): Boolean {
    val acct = vm.data.value.settings.acct ?: return false
    val name = vm.data.value.settings.name.ifEmpty { "Overload lifter" }
    return try {
        val challenge = vm.sync.challenge()
        val requestJson = buildJsonObject {
            put("rp", buildJsonObject { put("id", RP_ID); put("name", RP_NAME) })
            put("user", buildJsonObject { put("id", b64u(acct.id.toByteArray())); put("name", name); put("displayName", name) })
            put("challenge", challenge)
            put("pubKeyCredParams", buildJsonArray {
                add(buildJsonObject { put("type", "public-key"); put("alg", -7) })
                add(buildJsonObject { put("type", "public-key"); put("alg", -257) })
            })
            put("authenticatorSelection", buildJsonObject { put("residentKey", "required"); put("userVerification", "preferred") })
            put("timeout", 60000)
        }.toString()
        val resp = CredentialManager.create(context).createCredential(context, CreatePublicKeyCredentialRequest(requestJson)) as CreatePublicKeyCredentialResponse
        val j = Json.parseToJsonElement(resp.registrationResponseJson).jsonObject
        val r = j["response"]!!.jsonObject
        val publicKey = r["publicKey"]?.jsonPrimitive?.contentOrNull
        if (publicKey == null) { vm.toast("This device can’t make a passkey for Overload"); return false }
        val alg = r["publicKeyAlgorithm"]?.jsonPrimitive?.intOrNull ?: -7
        vm.sync.registerPasskey(j["id"]!!.jsonPrimitive.content, publicKey, alg, Build.MODEL ?: "Android")
        vm.toast("Passkey added 🔑"); true
    } catch (e: CreateCredentialCancellationException) { false }
    catch (e: Exception) { vm.toast("Passkey not added"); false }
}

/** "Sign in with passkey": a discoverable-credential login, like the web app's passkeyLogin(). */
suspend fun loginWithPasskey(context: Context, vm: OverloadViewModel) {
    data class Assertion(val id: String, val userHandle: String, val clientDataJSON: String, val authenticatorData: String, val signature: String)
    val a = try {
        val challenge = vm.sync.challenge()
        val requestJson = buildJsonObject { put("challenge", challenge); put("rpId", RP_ID); put("userVerification", "preferred"); put("timeout", 60000) }.toString()
        val result = CredentialManager.create(context).getCredential(context, GetCredentialRequest(listOf(GetPublicKeyCredentialOption(requestJson))))
        val cred = result.credential as PublicKeyCredential
        val j = Json.parseToJsonElement(cred.authenticationResponseJson).jsonObject
        val r = j["response"]!!.jsonObject
        Assertion(j["id"]!!.jsonPrimitive.content, r["userHandle"]!!.jsonPrimitive.content, r["clientDataJSON"]!!.jsonPrimitive.content, r["authenticatorData"]!!.jsonPrimitive.content, r["signature"]!!.jsonPrimitive.content)
    } catch (e: GetCredentialCancellationException) { return }
    catch (e: Exception) { vm.toast("Passkeys aren’t supported here. Use your recovery code"); return }
    try {
        val resp = vm.sync.loginPasskey(a.id, a.userHandle, a.clientDataJSON, a.authenticatorData, a.signature)
        val token = resp["token"]!!.jsonPrimitive.content
        val acctId = b64uDecode(a.userHandle).toString(Charsets.UTF_8)
        vm.sync.afterPasskeyLogin(acctId, token)
    } catch (e: SyncService.SyncError) { vm.toast(if (e.status == 404) "No account found for that passkey" else "Sign-in failed. Try your recovery code") }
    catch (e: Exception) { vm.toast("Sign-in failed. Try your recovery code") }
}
