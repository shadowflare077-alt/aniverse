package com.aniverse.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.aniverse.app.data.Monetization
import com.aniverse.app.data.Repo
import com.aniverse.app.data.model.PremiumConfig
import com.aniverse.app.data.model.PremiumOrder
import com.aniverse.app.ui.theme.AniMuted
import com.aniverse.app.ui.theme.AniOrange
import com.aniverse.app.ui.theme.AniPurple
import kotlinx.coroutines.launch
import java.net.URLEncoder

private data class UiPlan(val id: String, val name: String, val priceInr: Int, val note: String)

/** Encode one UPI query value. Spaces become %20 and special characters are escaped. */
internal fun upiEncode(value: String): String =
    URLEncoder.encode(value.trim(), Charsets.UTF_8.name()).replace("+", "%20")

/** Build the UPI payment link with pa, pn and tn properly URL-encoded. */
internal fun buildUpiPayUri(upiId: String, upiName: String, amountInr: Int, note: String): String =
    "upi://pay?pa=${upiEncode(upiId)}" +
        "&pn=${upiEncode(upiName)}" +
        "&am=$amountInr&cu=INR" +
        "&tn=${upiEncode(note)}"

@Composable
fun SupportScreen(nav: NavHostController) {
    val session by Repo.session.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var busy by remember { mutableStateOf(false) }
    var order by remember { mutableStateOf<PremiumOrder?>(null) }
    var premiumUntil by remember { mutableStateOf<String?>(null) }
    var utr by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var config by remember { mutableStateOf<PremiumConfig?>(null) }
    var selectedPlanId by remember { mutableStateOf<String?>(null) }

    var supportName by remember { mutableStateOf("") }
    var supportEmailInput by remember { mutableStateOf("") }
    var supportText by remember { mutableStateOf("") }
    var supportBusy by remember { mutableStateOf(false) }
    var supportResult by remember { mutableStateOf<String?>(null) }
    var supportError by remember { mutableStateOf<String?>(null) }

    val upiId = config?.upiId?.takeIf { it.isNotBlank() } ?: Monetization.SUPPORT_UPI_ID
    val upiName = config?.upiName?.takeIf { it.isNotBlank() } ?: Monetization.SUPPORT_UPI_NAME
    val supportEmail = config?.email?.takeIf { it.isNotBlank() } ?: Monetization.SUPPORT_EMAIL
    val plans: List<UiPlan> = remember(config) {
        val fromServer = config?.plans.orEmpty().map {
            UiPlan(
                id = it.id,
                name = it.name,
                priceInr = it.amountInr,
                note = if (it.days == 365) "Ads off for 12 months" else "Ads off for ${it.days} days",
            )
        }
        if (fromServer.isNotEmpty()) fromServer
        else Monetization.plans.map { UiPlan(it.name.lowercase(), it.name, it.priceInr, it.note) }
    }
    val selectedPlan: UiPlan? = plans.firstOrNull { it.id == selectedPlanId } ?: plans.firstOrNull()

    fun refreshStatus() {
        scope.launch {
            Repo.refreshSupporter()
                .onSuccess {
                    premiumUntil = it.premiumUntil
                    order = it.pendingOrder
                }
                .onFailure { error = it.message }
        }
    }

    fun sendSupportMessage() {
        if (supportText.isBlank()) {
            supportError = "Write a message first."
            return
        }
        supportError = null
        supportResult = null
        supportBusy = true
        scope.launch {
            Repo.sendSupport(
                name = supportName.trim(),
                email = supportEmailInput.trim(),
                message = supportText.trim(),
            ).onSuccess {
                supportResult = it.message.ifBlank { "Message sent. We will reply soon." }
                supportText = ""
            }.onFailure { supportError = it.message }
            supportBusy = false
        }
    }

    fun pay(plan: UiPlan) {
        if (!session.isLoggedIn) {
            error = "Log in first. Premium is added to your account."
            return
        }
        error = null
        message = null
        busy = true
        scope.launch {
            Repo.startPremium(plan.id)
                .onSuccess { created ->
                    order = created
                    val upi = buildUpiPayUri(
                        upiId = upiId,
                        upiName = upiName,
                        amountInr = created.amountInr,
                        note = "Brijanime ${created.reference}",
                    )
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(upi)))
                        message = "Pay ₹${created.amountInr} with the note ${created.reference}. " +
                            "Then enter the UPI reference number below."
                    } catch (_: ActivityNotFoundException) {
                        clipboard.setText(AnnotatedString(upiId))
                        message = "No UPI app found. Pay to $upiId " +
                            "with the note ${created.reference}."
                    }
                }
                .onFailure { error = it.message }
            busy = false
        }
    }

    LaunchedEffect(Unit) {
        refreshStatus()
        Repo.premiumConfig().onSuccess {
            config = it
            selectedPlanId = it.plans.firstOrNull()?.id
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // The app draws edge to edge, so keep the last button above the system bars.
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.popBackStack() }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Brijanime Premium", style = MaterialTheme.typography.headlineMedium)
        }

        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(AniOrange, AniPurple)))
                .padding(16.dp),
        ) {
            Column {
                Text(
                    if (session.isSupporter) "Premium is active" else "Remove ads, support the app",
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    color = androidx.compose.ui.graphics.Color(0xFF14060B),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    when {
                        session.isSupporter && premiumUntil != null ->
                            "Paid until ${premiumUntil!!.take(10)}. Ads are off on this account."
                        session.isSupporter -> "Thank you. Ads are off on this account."
                        else -> "A small payment keeps the servers running."
                    },
                    color = androidx.compose.ui.graphics.Color(0xFF14060B).copy(alpha = 0.8f),
                    fontSize = 13.sp,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("What you get", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Monetization.benefits.forEach { benefit ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = AniOrange, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(benefit, style = MaterialTheme.typography.bodyMedium)
            }
        }

        Spacer(Modifier.height(20.dp))

        if (session.isSupporter) {
            OutlinedButton(
                onClick = { refreshStatus() },
                enabled = !busy,
                shape = RoundedCornerShape(10.dp),
            ) { Text("Check status again") }
            Spacer(Modifier.height(8.dp))
            Text(
                "Premium is tied to your account and checked on the server.",
                color = AniMuted,
                fontSize = 11.sp,
            )
        } else {
            Text("Choose a plan", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            plans.forEach { plan ->
                val selected = selectedPlan?.id == plan.id
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clickable(enabled = !busy) { selectedPlanId = plan.id },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) MaterialTheme.colorScheme.surfaceVariant
                        else MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { selectedPlanId = plan.id },
                            enabled = !busy,
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(plan.name, fontWeight = FontWeight.SemiBold)
                            Text(plan.note, color = AniMuted, fontSize = 12.sp)
                        }
                        Text(
                            "₹${plan.priceInr}",
                            color = AniOrange,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Button(
                enabled = !busy && selectedPlan != null,
                onClick = { selectedPlan?.let { pay(it) } },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (selectedPlan != null) "Pay ₹${selectedPlan.priceInr} with UPI"
                    else "Choose a plan",
                )
            }

            Spacer(Modifier.height(16.dp))
            Text("I already paid", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                if (order != null) "Order ${order!!.reference}. Enter the UPI reference (UTR) number from your payment app."
                else "Enter the UPI reference (UTR) number from your payment app.",
                color = AniMuted,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = utr,
                onValueChange = { utr = it.filter { c -> c.isLetterOrDigit() }.take(30) },
                label = { Text("UPI reference / UTR number") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Button(
                enabled = !busy && utr.length >= 6,
                shape = RoundedCornerShape(10.dp),
                onClick = {
                    if (!session.isLoggedIn) {
                        error = "Log in first. Premium is added to your account."
                        return@Button
                    }
                    error = null
                    message = null
                    busy = true
                    scope.launch {
                        Repo.claimPremium(utr.trim(), order?.reference)
                            .onSuccess {
                                message = it.message.ifBlank {
                                    "Payment sent for checking. Premium turns on after we check it."
                                }
                                refreshStatus()
                            }
                            .onFailure { error = it.message }
                        busy = false
                    }
                },
            ) { Text("Send for checking") }
            Spacer(Modifier.height(8.dp))
            Text(
                "A person checks the payment first. Premium turns on only after that. " +
                    "The app cannot unlock it by itself.",
                color = AniMuted,
                fontSize = 11.sp,
            )
        }

        message?.let {
            Spacer(Modifier.height(16.dp))
            Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(Modifier.height(24.dp))
        Text("Other ways to support", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text("Send a message to us", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = supportName,
            onValueChange = { supportName = it.take(60) },
            label = { Text("Name (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = supportEmailInput,
            onValueChange = { supportEmailInput = it.take(120) },
            label = { Text("Your email (optional, for reply)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = supportText,
            onValueChange = { supportText = it.take(2000) },
            label = { Text("Message") },
            modifier = Modifier.fillMaxWidth().height(120.dp),
        )
        Spacer(Modifier.height(8.dp))
        Button(
            enabled = !supportBusy,
            onClick = { sendSupportMessage() },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (supportBusy) "Sending..." else "Send message") }
        supportResult?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        supportError?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = {
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$supportEmail"))
                    .putExtra(Intent.EXTRA_SUBJECT, "Brijanime support")
                runCatching { context.startActivity(intent) }
            },
            shape = RoundedCornerShape(10.dp),
        ) { Text("Or email $supportEmail") }

        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                clipboard.setText(AnnotatedString(upiId))
                message = "UPI ID copied: $upiId"
            },
            shape = RoundedCornerShape(10.dp),
        ) { Text("Copy UPI ID ($upiId)") }

        if (Monetization.SUPPORT_URL.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Monetization.SUPPORT_URL))) } },
                shape = RoundedCornerShape(10.dp),
            ) { Text("Open support page") }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "Ads come from Google AdMob. Premium removes them for the account after the payment is checked.",
            color = AniMuted,
            fontSize = 11.sp,
        )
        Spacer(Modifier.height(40.dp))
    }
}
