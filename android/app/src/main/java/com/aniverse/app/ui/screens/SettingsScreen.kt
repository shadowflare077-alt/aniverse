package com.aniverse.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.aniverse.app.BuildConfig
import com.aniverse.app.data.Repo
import com.aniverse.app.ui.theme.AniMuted
import com.aniverse.app.ui.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(nav: NavHostController, vm: SettingsViewModel = viewModel()) {
    val session by Repo.session.state.collectAsStateWithLifecycle()
    var serverUrl by rememberSaveable { mutableStateOf(session.serverUrl) }
    var currentPassword by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var deletePassword by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(vm.accountDeleted) {
        if (vm.accountDeleted) {
            nav.navigate("login") { popUpTo(0) { inclusive = true } }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // Edge to edge: keep the last item above the system bars and the keyboard.
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.popBackStack() }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Settings", style = MaterialTheme.typography.headlineMedium)
        }

        Spacer(Modifier.height(20.dp))
        Text("Appearance", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Dark theme")
                Text("Black background with orange accents", color = AniMuted, fontSize = 12.sp)
            }
            Switch(
                checked = session.darkTheme,
                onCheckedChange = { vm.setDarkTheme(it) },
            )
        }

        Spacer(Modifier.height(24.dp))
        Text("Server", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = serverUrl,
            onValueChange = { serverUrl = it },
            label = { Text("API base URL") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = { vm.setServerUrl(serverUrl) }, shape = RoundedCornerShape(10.dp)) {
            Text("Save server URL")
        }
        Text(
            "Use http://10.0.2.2:4000/ on the Android emulator, or your computer's LAN IP on a phone.",
            color = AniMuted,
            fontSize = 11.sp,
        )

        Spacer(Modifier.height(24.dp))
        Text("Change password", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = currentPassword,
            onValueChange = { currentPassword = it },
            label = { Text("Current password") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = newPassword,
            onValueChange = { newPassword = it },
            label = { Text("New password (min 8 characters)") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { vm.changePassword(currentPassword, newPassword) },
            enabled = !vm.busy,
            shape = RoundedCornerShape(10.dp),
        ) { Text("Update password") }

        vm.message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        vm.error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(Modifier.height(24.dp))
        Text("Log out", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                Repo.logout()
                nav.navigate("login") { popUpTo(0) { inclusive = true } }
            },
        ) { Text("Log out of this device") }

        Spacer(Modifier.height(24.dp))
        Text("Delete account", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "This removes your account, profiles, watchlist and watch history. It cannot be undone.",
            color = AniMuted,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                deletePassword = ""
                showDeleteDialog = true
            },
            enabled = !vm.busy,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) { Text("Delete my account") }

        Spacer(Modifier.height(28.dp))
        Text("About", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "${BuildConfig.APP_NAME} ${BuildConfig.VERSION_NAME}\nAPI: ${BuildConfig.API_BASE_URL}",
            color = AniMuted,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(40.dp))
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete account?") },
            text = {
                Column {
                    Text("Type your password to confirm. Your account and all its data will be removed.")
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = deletePassword,
                        onValueChange = { deletePassword = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { vm.deleteAccount(deletePassword) },
                    enabled = !vm.busy && deletePassword.isNotBlank(),
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") } },
        )
    }
}
