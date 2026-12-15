package arun.com.chromer.apps

import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import arun.com.chromer.R
import arun.com.chromer.theme.LynketTheme
import arun.com.chromer.ui.rememberAppIcon

/**
 * LinkSheet-inspired Verified Link Handlers screen: lists apps that claim
 * http/https links or verified App Links, and opens their "Open by default"
 * settings page so users can disable conflicting auto-handling.
 */
class VerifiedLinksActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContent {
      LynketTheme {
        VerifiedLinksScreen(onBack = { finish() })
      }
    }
  }
}

private data class VerifiedHandlerItem(
  val packageName: String,
  val label: String,
  val domainCount: Int,
  val linkHandlingAllowed: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VerifiedLinksScreen(onBack: () -> Unit) {
  val context = LocalContext.current
  var query by remember { mutableStateOf("") }

  val handlers = remember {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).apply {
      addCategory(Intent.CATEGORY_BROWSABLE)
    }
    @Suppress("DEPRECATION")
    val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
    val pkgs = resolved.mapNotNull { it.activityInfo?.packageName }.distinct()
      .filter { it != context.packageName }

    val dvm = if (Build.VERSION.SDK_INT >= 31) {
      try {
        context.getSystemService(DomainVerificationManager::class.java)
      } catch (_: Exception) {
        null
      }
    } else null

    pkgs.mapNotNull { pkg ->
      val label = try {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
      } catch (_: Exception) {
        pkg
      }
      var domainCount = 0
      var allowed = true
      if (Build.VERSION.SDK_INT >= 31 && dvm != null) {
        try {
          val state = dvm.getDomainVerificationUserState(pkg)
          if (state != null) {
            allowed = state.isLinkHandlingAllowed
            domainCount = state.hostToStateMap.count {
              it.value == DomainVerificationUserState.DOMAIN_STATE_VERIFIED ||
                it.value == DomainVerificationUserState.DOMAIN_STATE_SELECTED
            }
          }
        } catch (_: Exception) {
        }
      }
      VerifiedHandlerItem(pkg, label, domainCount, allowed)
    }.sortedWith(compareByDescending<VerifiedHandlerItem> { it.domainCount }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.label })
  }

  val filtered = remember(query, handlers) {
    if (query.isBlank()) handlers
    else handlers.filter {
      it.label.contains(query, ignoreCase = true) ||
        it.packageName.contains(query, ignoreCase = true)
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.verified_links_title)) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.act_back))
          }
        }
      )
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 16.dp)
    ) {
      Text(
        text = stringResource(R.string.verified_links_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Spacer(modifier = Modifier.height(8.dp))
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text(stringResource(R.string.app_rules_search)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
      Spacer(modifier = Modifier.height(10.dp))
      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
      ) {
        items(filtered, key = { it.packageName }) { item ->
          val icon = rememberAppIcon(item.packageName)
          Card(
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                val intent = if (Build.VERSION.SDK_INT >= 31) {
                  Intent(
                    Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
                    Uri.parse("package:" + item.packageName)
                  )
                } else {
                  Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + item.packageName)
                  )
                }
                try {
                  context.startActivity(intent)
                } catch (_: Exception) {
                  try {
                    context.startActivity(
                      Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + item.packageName)
                      )
                    )
                  } catch (_: Exception) {
                  }
                }
              }
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              if (icon != null) {
                Image(
                  bitmap = icon,
                  contentDescription = null,
                  modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = item.label,
                  style = MaterialTheme.typography.bodyLarge,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = item.packageName,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = if (item.linkHandlingAllowed) {
                  stringResource(R.string.verified_links_enabled, item.domainCount)
                } else {
                  stringResource(R.string.verified_links_disabled)
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (item.linkHandlingAllowed) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                }
              )
            }
          }
        }
      }
    }
  }
}
