package com.uzylabs.sentinelshield.prosec.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml

@Composable
internal fun PrivacyPolicyButton() {
    var visible by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { visible = true }, modifier = Modifier.testTag("privacy_policy")) {
        Text("Privacy policy")
    }
    if (visible) {
        val assets = LocalContext.current.assets
        val policy = remember(assets) {
            // Render the public notice offline, without loading a web page or running scripts.
            val page = assets.open("privacy.html").bufferedReader().use { it.readText() }
            AnnotatedString.fromHtml(page.substringAfter("</h1>").substringBefore("</main>"))
        }
        AlertDialog(
            onDismissRequest = { visible = false },
            title = { Text("Privacy policy") },
            text = {
                Text(policy, modifier = Modifier.testTag("privacy_notice").verticalScroll(rememberScrollState()))
            },
            confirmButton = {
                TextButton(onClick = { visible = false }, modifier = Modifier.testTag("privacy_close")) {
                    Text("Close")
                }
            }
        )
    }
}

internal enum class VpnAction(val label: String) {
    AUTHORIZE("Authorize VPN"), CONNECT("Connect VPN"), REGISTER("Agree and register")
}

@Composable
internal fun VpnDisclosure(
    action: VpnAction,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val register = action == VpnAction.REGISTER
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (register) "Set up Cloudflare WARP?" else "How VPN routing works") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (register) {
                    Text("Registration sends a generated public key, random install ID, device model, " +
                        "platform, locale and acceptance time to Cloudflare. Your private key stays on this device. " +
                        "Setup does not connect the VPN. You can import your own profile instead.")
                    Text(AnnotatedString.fromHtml(
                        "By registering, you accept <a href=\"https://www.cloudflare.com/application/terms/\">Cloudflare’s terms</a>."
                    ))
                } else {
                    Text("Sentinel Shield PRO uses Android VpnService to send traffic and DNS selected " +
                        "by your WireGuard profile through an encrypted tunnel. The VPN operator can " +
                        "see your IP address, destinations and any traffic not separately encrypted. " +
                        "Connection events and endpoint details are logged on this device. " +
                        "Disconnect in VPN Center at any time.")
                    if (action == VpnAction.AUTHORIZE) Text("Authorization alone does not connect the VPN.")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("vpn_disclosure_accept")) {
                Text(action.label)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("vpn_disclosure_cancel")) {
                Text("Cancel")
            }
        }
    )
}
