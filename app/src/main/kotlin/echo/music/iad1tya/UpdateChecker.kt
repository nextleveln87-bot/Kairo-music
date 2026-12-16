package echo.music.iad1tya

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private data class PulseUpdate(
  val versionName: String,
  val downloadPage: String,
)

private object PulseUpdateChecker {
  private const val VERSION_URL =
    "https://raw.githubusercontent.com/nextleveln87-bot/Kairo-music/main/website/version.json"

  suspend fun check(): PulseUpdate? =
    withContext(Dispatchers.IO) {
      var connection: HttpURLConnection? = null
      try {
        connection = (URL(VERSION_URL).openConnection() as HttpURLConnection).apply {
          connectTimeout = 5_000
          readTimeout = 5_000
          requestMethod = "GET"
        }
        if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null

        val json = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
          JSONObject(reader.readText())
        }
        val latestVersionCode = json.optInt("latestVersionCode", -1)
        val downloadPage = json.optString("downloadPage")
        if (
          latestVersionCode <= BuildConfig.VERSION_CODE ||
            java.net.URI(downloadPage).scheme != "https"
        ) {
          return@withContext null
        }

        PulseUpdate(
          versionName = json.optString("latestVersionName").ifBlank { latestVersionCode.toString() },
          downloadPage = downloadPage,
        )
      } catch (exception: Exception) {
        if (exception is CancellationException) throw exception
        null
      } finally {
        connection?.disconnect()
      }
    }
}

@Composable
fun PulseUpdateCheckerDialog(enabled: Boolean) {
  val context = LocalContext.current
  var update by remember { mutableStateOf<PulseUpdate?>(null) }

  LaunchedEffect(enabled) {
    update = if (enabled) PulseUpdateChecker.check() else null
  }

  update?.takeIf { enabled }?.let { availableUpdate ->
    AlertDialog(
      onDismissRequest = { update = null },
      title = { Text("Update Available") },
      text = { Text("Kairo Music ${availableUpdate.versionName} is ready to download.") },
      confirmButton = {
        TextButton(
          onClick = {
            try {
              context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(availableUpdate.downloadPage)),
              )
              update = null
            } catch (_: ActivityNotFoundException) {
              Toast.makeText(
                  context,
                  "No browser is available to open the download page.",
                  Toast.LENGTH_LONG,
                )
                .show()
            }
          },
        ) {
          Text("Update Now")
        }
      },
      dismissButton = {
        TextButton(onClick = { update = null }) {
          Text("Later")
        }
      },
    )
  }
}
