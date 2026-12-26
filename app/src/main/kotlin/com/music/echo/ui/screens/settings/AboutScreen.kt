package echo.music.iad1tya.ui.screens.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.navigation.NavController
import echo.music.iad1tya.BuildConfig
import echo.music.iad1tya.LocalPlayerAwareWindowInsets
import echo.music.iad1tya.R
import echo.music.iad1tya.ui.component.IconButton
import echo.music.iad1tya.ui.component.Material3SettingsGroup
import echo.music.iad1tya.ui.component.Material3SettingsItem
import echo.music.iad1tya.ui.utils.backToMain
import java.io.File

private const val KAIRO_REPOSITORY = "https://github.com/nextleveln87-bot/Kairo-music"
private const val KAIRO_WEBSITE = "https://nextleveln87-bot.github.io/Kairo-music"
private const val UPSTREAM_REPOSITORY = "https://github.com/EchoMusicApp/Echo-Music"
private const val LICENSE_URL = "https://github.com/nextleveln87-bot/Kairo-music/blob/main/LICENSE"
private const val CONTACT_EMAIL = "patilniraj878060@gmail.com"
private const val RESUME_ASSET_NAME = "Niraj_Patil_resume.pdf"

@Composable
fun AboutScreen(
  navController: NavController,
  scrollBehavior: TopAppBarScrollBehavior,
  onBack: (() -> Unit)? = null,
  highlightKey: String? = null,
) {
  val context = LocalContext.current
  val uriHandler = LocalUriHandler.current

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.surface,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.about),
            fontWeight = FontWeight.Bold,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = { onBack?.invoke() ?: navController.navigateUp() },
            onLongClick = navController::backToMain,
          ) {
            androidx.compose.material3.Icon(
              painter = painterResource(R.drawable.arrow_back),
              contentDescription = null,
            )
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
          ),
        scrollBehavior = scrollBehavior,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(
            LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal),
          ),
      contentPadding =
        PaddingValues(
          start = 16.dp,
          top = innerPadding.calculateTopPadding() + 8.dp,
          end = 16.dp,
          bottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + 32.dp,
        ),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Text(
          text = "Kairo Music",
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 8.dp),
        )
      }

      item {
        Material3SettingsGroup(
          title = "Developer",
          items =
            listOf(
              Material3SettingsItem(
                icon = painterResource(R.drawable.website),
                title = { Text("Niraj Patil") },
                description = { Text("Kairo Music developer · View resume") },
                onClick = { openDeveloperResume(context) },
              ),
              Material3SettingsItem(
                icon = painterResource(R.drawable.github),
                title = { Text("GitHub") },
                description = { Text("nextleveln87-bot/Kairo-music") },
                onClick = { uriHandler.openUri(KAIRO_REPOSITORY) },
              ),
              Material3SettingsItem(
                icon = painterResource(R.drawable.website),
                title = { Text("Website") },
                description = { Text(KAIRO_WEBSITE) },
                onClick = { uriHandler.openUri(KAIRO_WEBSITE) },
              ),
              Material3SettingsItem(
                icon = painterResource(R.drawable.website),
                title = { Text("Contact") },
                description = { Text(CONTACT_EMAIL) },
              ),
            ),
        )
      }

      item {
        Material3SettingsGroup(
          title = "License & Attribution",
          items =
            listOf(
              Material3SettingsItem(
                icon = painterResource(R.drawable.info),
                title = { Text(stringResource(R.string.license)) },
                description = { Text("Kairo Music is distributed under GPL-3.0") },
                onClick = { uriHandler.openUri(LICENSE_URL) },
              ),
              Material3SettingsItem(
                icon = painterResource(R.drawable.github),
                title = { Text("Based on Echo Music") },
                description = { Text("Modified fork of EchoMusicApp/Echo-Music") },
                onClick = { uriHandler.openUri(UPSTREAM_REPOSITORY) },
              ),
            ),
        )
      }

      item {
        Text(
          text = "Version ${BuildConfig.VERSION_NAME}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        )
      }
    }
  }
}

private fun openDeveloperResume(context: Context) {
  try {
    val resumeFile = File(context.cacheDir, RESUME_ASSET_NAME)
    context.assets.open(RESUME_ASSET_NAME).use { input ->
      resumeFile.outputStream().use { output -> input.copyTo(output) }
    }
    val uri =
      FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", resumeFile)
    val viewIntent =
      Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/pdf")
        clipData = ClipData.newRawUri("Resume", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    val chooser =
      Intent.createChooser(viewIntent, "Open resume").apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    context.startActivity(chooser)
  } catch (_: ActivityNotFoundException) {
    Toast.makeText(context, "No PDF viewer or browser found", Toast.LENGTH_SHORT).show()
  } catch (_: Exception) {
    Toast.makeText(context, "Could not open resume", Toast.LENGTH_SHORT).show()
  }
}
