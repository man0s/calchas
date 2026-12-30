package ceid.katefidis.calchas.ui.onboarding

import androidx.compose.ui.platform.testTag
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.remember
import kotlinx.coroutines.runBlocking
import android.app.role.RoleManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ceid.katefidis.calchas.BuildConfig
import ceid.katefidis.calchas.R
import ceid.katefidis.calchas.graph
import kotlinx.coroutines.launch

/**
 * First run: what Calchas does, a prominent disclosure of the data it reads (on the device
 * only), the default Phone app role, then runtime permissions. Optional sources are offered
 * later in Settings, each with its own disclosure.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    // The setup was finished before, with something missing.
    val retry = remember { runBlocking { graph.settings.current().onboardingDone } }
    var step by rememberSaveable { mutableIntStateOf(0) }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        // Android does not ask again after two refusals. Coming back here to finish the setup would
        // then do nothing, so the settings of the app open instead.
        val refused = answers.filterValues { !it }.keys.filter { it in needed }
        val activity = context.findActivity()
        if (retry && activity != null && refused.isNotEmpty() && refused.none(activity::shouldShowRequestPermissionRationale)) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        }
        scope.launch { graph.settings.update { it.copy(onboardingDone = true) } }
        graph.contacts.invalidate()
        onDone()
    }
    fun requestPermissions() {
        val list = buildList {
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.CALL_PHONE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
            // Play build: the call log only once Calchas is the default Phone app.
            if (BuildConfig.SMS_SOURCE || graph.capabilities.isDefaultDialer) add(Manifest.permission.READ_CALL_LOG)
            if (BuildConfig.SMS_SOURCE) add("android.permission.READ_SMS")
        }
        permissions.launch(list.toTypedArray())
    }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { step = 2 }

    AnimatedContent(step, label = "onboarding", modifier = Modifier.fillMaxSize()) { s ->
        when (s) {
            0 -> Page(
                Icons.Default.AutoAwesome, stringResource(R.string.onboarding_welcome_title), stringResource(R.string.onboarding_welcome_body),
                primary = stringResource(R.string.next) to { step = 1 },
            ) {
                Bullet(Icons.Default.Lock, stringResource(R.string.onboarding_privacy_point))
                Bullet(Icons.Default.Contacts, stringResource(R.string.onboarding_data_point))
            }
            1 -> Page(
                Icons.Default.Call, stringResource(R.string.onboarding_dialer_title), stringResource(R.string.onboarding_dialer_body),
                primary = stringResource(R.string.onboarding_dialer_button) to {
                    val rm = context.getSystemService(RoleManager::class.java)
                    if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_DIALER) && !rm.isRoleHeld(RoleManager.ROLE_DIALER)) {
                        role.launch(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER))
                    } else step = 2
                },
                secondary = stringResource(R.string.not_now) to { step = 2 },
            )
            else -> Page(
                Icons.Default.Contacts, stringResource(R.string.onboarding_permissions_title), stringResource(R.string.onboarding_permissions_body),
                primary = stringResource(R.string.grant) to ::requestPermissions,
            )
        }
    }
}

/** Without these there are no suggestions; the other permissions can be refused for good. */
private val needed = setOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun Page(
    icon: ImageVector, title: String, body: String,
    primary: Pair<String, () -> Unit>, secondary: Pair<String, () -> Unit>? = null,
    extra: @Composable () -> Unit = {},
) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(96.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(24.dp))
        }
        Spacer(Modifier.height(32.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        extra()
        Spacer(Modifier.weight(1f))
        Button(onClick = primary.second, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("onboarding_primary")) { Text(primary.first) }
        secondary?.let { (label, action) -> TextButton(onClick = action, modifier = Modifier.padding(top = 8.dp).testTag("onboarding_secondary")) { Text(label) } }
    }
}

@Composable
private fun Bullet(icon: ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
