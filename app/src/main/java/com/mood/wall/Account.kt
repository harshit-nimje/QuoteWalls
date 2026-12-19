package com.mood.wall

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Sign in, sign out, sync.
 *
 * Two ways in, both real: Google through the system credential sheet, and email + password straight
 * against Firebase Auth. Nothing here is a mock — but with no Firebase project behind it the sheet
 * says so plainly instead of pretending.
 */
@Composable
fun AccountSheet(
    configured: Boolean, signedIn: Boolean, who: String, email: String,
    busy: Boolean, message: String,
    onGoogle: () -> Unit, onPassword: (String, String, Boolean) -> Unit,
    onSignOut: () -> Unit, onSync: () -> Unit, onEdit: () -> Unit,
    onExport: () -> Unit = {}, onImport: () -> Unit = {},
    light: Boolean = false, onLight: (Boolean) -> Unit = {},
    onReset: (String) -> Unit = {}, onDelete: () -> Unit = {},
) {
    var mail by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var create by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 32.dp)) {
        Txt("Account", 34f, 800, track = -.03f)
        Spacer(Modifier.height(6.dp))
        Txt(
            if (signedIn) "Your walls, everywhere you sign in." else "Sign in and your walls follow you.",
            20f, 500, alpha = .55f, serif = true
        )
        Spacer(Modifier.height(28.dp))

        if (!configured) {
            Txt("Accounts are off in this build.", 17f, 700)
            Spacer(Modifier.height(10.dp))
            Txt(
                "Add firebase.apiKey, firebase.appId, firebase.projectId and google.webClientId to " +
                    "local.properties, then rebuild. Everything else keeps working offline.",
                13f, 500, alpha = .55f, line = 1.45f
            )
        } else if (signedIn) {
            Txt(who, 24f, 800, track = -.02f, maxLines = 1)
            if (email.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Txt(email, 13f, 500, alpha = .5f, maxLines = 1)
            }
            Spacer(Modifier.height(24.dp))
            SetButton(if (busy) "Syncing…" else "Sync now", !busy) { onSync() }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(
                    "Sign out", 15f, 700, alpha = .7f,
                    modifier = Modifier.tap { onSignOut() }.padding(vertical = 16.dp)
                )
                Spacer(Modifier.width(22.dp))
                // 1.16.0 — Play requires an account that can be created to be deletable in the app
                Txt(
                    "Delete account", 15f, 700, alpha = .55f,
                    modifier = Modifier.tap { onDelete() }.padding(vertical = 16.dp)
                )
            }
        } else {
            GoogleButton(busy) { onGoogle() }
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f).height(1.dp).background(Paper.copy(alpha = .12f)))
                Txt("or email", 11f, 700, alpha = .35f, track = .14f)
                Box(Modifier.weight(1f).height(1.dp).background(Paper.copy(alpha = .12f)))
            }
            Spacer(Modifier.height(22.dp))
            Field("Email", mail, false) { mail = it }
            Spacer(Modifier.height(16.dp))
            Field("Password", pass, true) { pass = it }
            Spacer(Modifier.height(22.dp))
            SetButton(if (create) "Create account" else "Sign in", !busy && mail.isNotBlank() && pass.length >= 6) {
                focus.clearFocus()
                onPassword(mail.trim(), pass, create)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(
                    if (create) "I already have an account" else "Create an account instead",
                    13f, 700, alpha = .6f,
                    modifier = Modifier.tap { create = !create }.padding(vertical = 14.dp)
                )
                Spacer(Modifier.width(18.dp))
                if (!create) Txt(
                    "Forgot password?", 13f, 700, alpha = .6f,
                    modifier = Modifier.tap { onReset(mail) }.padding(vertical = 14.dp)
                )
            }
            Txt(
                "Edit your name", 13f, 700, alpha = .4f,
                modifier = Modifier.tap { onEdit() }.padding(vertical = 10.dp)
            )
        }

        if (message.isNotBlank()) {
            Spacer(Modifier.height(14.dp))
            Txt(message, 13f, 500, alpha = .7f, line = 1.45f)
        }

        // 1.14.0 — the library is the one thing here that a reinstall takes away. It leaves as text and comes
        // back as text, so it needs no file provider, no permission and no account.
        // 1.15.0 — paper ground, ink type. One switch, because the whole theme is two colours.
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt("Light mode", 17f, 700)
                Txt("Paper ground, ink type.", 15f, 500, alpha = .5f, serif = true)
            }
            Switch(
                light, onLight,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Ink, checkedTrackColor = Paper, checkedBorderColor = Paper,
                    uncheckedThumbColor = Paper.copy(alpha = .6f), uncheckedTrackColor = Paper.copy(alpha = .12f),
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }

        Spacer(Modifier.height(22.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.copy(alpha = .1f)))
        Spacer(Modifier.height(16.dp))
        Txt("YOUR LIBRARY", 10f, 700, alpha = .35f, track = .16f)
        Spacer(Modifier.height(6.dp))
        Txt(
            "Saved and made walls live on this phone. Export them as text; paste an export back to restore it.",
            13f, 500, alpha = .55f, line = 1.45f
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("Export", 15f, 700, alpha = .85f, modifier = Modifier.press(onExport).padding(vertical = 14.dp))
            Spacer(Modifier.width(20.dp))
            Txt("Import from clipboard", 15f, 700, alpha = .85f, modifier = Modifier.press(onImport).padding(vertical = 14.dp))
        }
        Spacer(Modifier.height(18.dp))
        Txt("QuoteWalls ${BuildConfig.VERSION_NAME}", 11f, 700, alpha = .3f, track = .12f)
    }
}

/** Paper, a hairline G, one line of type. No borrowed logo, same weight as every other button. */
@Composable
private fun GoogleButton(busy: Boolean, onClick: () -> Unit) {
    val a = if (busy) .5f else 1f
    Row(
        Modifier.fillMaxWidth().height(60.dp).background(Paper.copy(alpha = a), CircleShape)
            .tap { if (!busy) onClick() },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(22.dp).border(1.4.dp, Ink.copy(alpha = .8f), CircleShape),
            contentAlignment = Alignment.Center
        ) { Txt("G", 12f, 800, color = Ink) }
        Spacer(Modifier.width(12.dp))
        Txt(if (busy) "Opening Google…" else "Continue with Google", 17f, 800, color = Ink, track = .01f)
    }
}

@Composable
private fun Field(label: String, value: String, password: Boolean, onChange: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Txt(label.uppercase(), 10f, 700, alpha = .35f, track = .16f)
        Spacer(Modifier.height(8.dp))
        BasicTextField(
            value, onChange, Modifier.fillMaxWidth().heightIn(min = 30.dp),
            textStyle = TextStyle(
                color = Paper, fontSize = 20.sp, fontFamily = LocalType.current.sans, fontWeight = FontWeight(700)
            ),
            singleLine = true,
            cursorBrush = SolidColor(Paper),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (password) KeyboardType.Password else KeyboardType.Email,
                imeAction = ImeAction.Next
            )
        )
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.copy(alpha = .14f)))
    }
}
