package io.github.angle084.weatherbridge.ui

import android.app.LocaleManager
import android.provider.Settings
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.angle084.weatherbridge.BuildConfig
import io.github.angle084.weatherbridge.Contract
import io.github.angle084.weatherbridge.R
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val AUTHOR = "Angle084"
private const val PROFILE = "https://github.com/$AUTHOR"
private const val PROJECT = "$PROFILE/WeatherBridge"

@Composable
internal fun Brand() {
    val palette = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(90.dp).clip(RoundedCornerShape(27.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF55CFE9), Color(0xFF2758D7)))),
            contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_cloud), null, Modifier.size(104.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold,
            fontSize = 29.sp, lineHeight = 36.sp, color = palette.onSurface)
        Text(stringResource(R.string.tagline), fontSize = 15.sp, color = palette.onSurfaceVariantSummary,
            modifier = Modifier.padding(vertical = 6.dp))
        Text("v${BuildConfig.VERSION_NAME}  ·  API ${Contract.API}",
            color = palette.onSurfaceVariantSummary, fontSize = 13.sp)
    }
}

@Composable
internal fun Author() {
    val context = LocalContext.current
    Section(R.string.developer) {
        InfoRow(AUTHOR, "${stringResource(R.string.author)} · GitHub", onClick = { context.open(PROFILE) },
            leading = {
                Image(painterResource(R.drawable.author_angle084), contentDescription = null,
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)))
            })
    }
}

@Composable
internal fun DeviceInfo() {
    val context = LocalContext.current
    val displayLocale = LocalConfiguration.current.locales[0]
    val appLocales = context.getSystemService(LocaleManager::class.java).applicationLocales
    val language = if (appLocales.isEmpty) stringResource(R.string.follow_system)
        else appLocales[0].getDisplayName(displayLocale)
    val os = Build.VERSION.INCREMENTAL
    val name = if (Build.DEVICE == "myron" && Build.MODEL == "25102RKBEC") {
        // This model reports only its regulatory identifier in Build.MODEL.
        "REDMI K90 Pro Max"
    } else listOf(Build.MANUFACTURER.takeUnless { Build.MODEL.startsWith(it, true) }, Build.MODEL)
        .filterNotNull().joinToString(" ")
    Section(R.string.device) {
        InfoRow(name, "${stringResource(R.string.model)} · ${Build.DEVICE}")
        DividerLine()
        InfoRow(if (os.startsWith("OS")) "HyperOS ${os.removePrefix("OS")}" else os,
            "${stringResource(R.string.system)} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        DividerLine()
        InfoRow(stringResource(R.string.language), language, onClick = { context.openLanguageSettings() })
    }
}

private fun Context.openLanguageSettings() {
    val packageUri = "package:$packageName".toUri()
    for (action in listOf(Settings.ACTION_APP_LOCALE_SETTINGS, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)) {
        try {
            startActivity(Intent(action, packageUri))
            return
        } catch (_: ActivityNotFoundException) {
            // Some vendor ROMs remove the per-app language screen.
        } catch (_: SecurityException) {
            // The standard app details page is the only fallback.
        }
    }
    Toast.makeText(this, R.string.language_unavailable, Toast.LENGTH_SHORT).show()
}

@Composable
internal fun ProjectInfo() {
    val context = LocalContext.current
    val copy = stringResource(R.string.copy_project)
    Section(R.string.about) {
        Text(stringResource(R.string.description), fontSize = 16.sp, lineHeight = 24.sp,
            color = MiuixTheme.colorScheme.onSurface, modifier = Modifier.padding(18.dp))
        DividerLine()
        InfoRow(stringResource(R.string.project), PROJECT, onClick = { context.open(PROJECT) },
            copyAction = {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText(copy, PROJECT))
            })
    }
}

@Composable
internal fun References() {
    val context = LocalContext.current
    Section(R.string.references) {
        Reference("Miuix", R.string.miuix_info, "compose-miuix-ui/miuix", context)
        DividerLine()
        Reference("libxposed", R.string.api_info, "libxposed/api", context)
        DividerLine()
        Reference("HyperLight", R.string.hyperlight_info, "KiminonawaResa/HyperLight", context)
        DividerLine()
        Reference("KeiHome", R.string.keihome_info, "hosizoraru/KeiHome", context)
    }
}

@Composable
private fun Reference(title: String, summary: Int, repo: String, context: Context) {
    InfoRow(title, stringResource(summary), onClick = { context.open("https://github.com/$repo") })
}

@Composable
private fun Section(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Heading(title)
        Card(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
internal fun DividerLine() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(0.5.dp)
        .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f)))
}

@Composable
private fun InfoRow(title: String, summary: String, onClick: (() -> Unit)? = null,
                    copyAction: (() -> Unit)? = null, leading: (@Composable () -> Unit)? = null) {
    val colors = MiuixTheme.colorScheme
    val clickable = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    Row(Modifier.fillMaxWidth().then(clickable).padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, lineHeight = 23.sp, color = colors.onSurface,
                fontWeight = FontWeight.Medium)
            Text(summary, modifier = Modifier.padding(top = 3.dp), fontSize = 14.sp,
                lineHeight = 20.sp, color = colors.onSurfaceVariantSummary)
        }
        if (copyAction != null) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = copyAction)
                .padding(8.dp).background(colors.primary.copy(alpha = .10f), CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(painter = painterResource(R.drawable.ic_copy), contentDescription = stringResource(R.string.copy_project),
                    modifier = Modifier.size(18.dp), tint = colors.primary)
            }
        } else if (onClick != null) {
            Icon(MiuixIcons.Symbol.ChevronForward.toImageVector(), null,
                modifier = Modifier.size(18.dp), tint = colors.onSurfaceVariantSummary)
        }
    }
}

private fun Context.open(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.open_failed, Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(this, R.string.open_failed, Toast.LENGTH_SHORT).show()
    }
}
