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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private data class KairoUpdate(
  val versionName: String,
)

private object KairoUpdateChecker {
  private val VERSION_URLS =
    listOf(
      "https://nextleveln87-bot.github.io/Kairo-music/version.json",
      "https://raw.githubusercontent.com/nextleveln87-bot/Kairo-music/main/docs/version.json",
    )
  const val DOWNLOAD_PAGE = "https://nextleveln87-bot.github.io/Kairo-music/download.html"

  suspend fun check(): KairoUpdate? =
    withContext(Dispatchers.IO) {
      for (versionUrl in VERSION_URLS) {
        var connection: HttpURLConnection? = null
        try {
          connection =
            (URL(versionUrl).openConnection() as HttpURLConnection).apply {
              connectTimeout = 2_500
              readTimeout = 2_500
              requestMethod = "GET"
              instanceFollowRedirects = true
            }
          if (connection.responseCode != HttpURLConnection.HTTP_OK) continue

          val json =
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
              JSONObject(reader.readText())
            }
          val latestVersionCode = json.optInt("versionCode", json.optInt("latestVersionCode", -1))
          val downloadPage = java.net.URI(DOWNLOAD_PAGE)
          if (
            latestVersionCode <= BuildConfig.VERSION_CODE ||
              downloadPage.scheme != "https" ||
              downloadPage.host != "nextleveln87-bot.github.io"
          ) {
            return@withContext null
          }

          return@withContext KairoUpdate(
            versionName =
              json.optString("versionName", json.optString("latestVersionName")).ifBlank {
                latestVersionCode.toString()
              },
          )
        } catch (exception: Exception) {
          if (exception is CancellationException) throw exception
        } finally {
          connection?.disconnect()
        }
      }
      null
    }
}

@Composable
fun KairoUpdateCheckerDialog(
  enabled: Boolean,
  onCheckResult: (String?) -> Unit = {},
) {
  val context = LocalContext.current
  var update by remember { mutableStateOf<KairoUpdate?>(null) }

  LaunchedEffect(enabled) {
    if (enabled) {
      withFrameNanos {}
      update = KairoUpdateChecker.check()
      onCheckResult(update?.versionName)
    } else {
      update = null
    }
  }

  update
    ?.takeIf { enabled }
    ?.let { availableUpdate ->
      AlertDialog(
        onDismissRequest = { update = null },
        title = { Text("Update Available") },
        text = { Text("Kairo Music ${availableUpdate.versionName} is ready to download.") },
        confirmButton = {
          TextButton(
            onClick = {
              try {
                context.startActivity(
                  Intent(Intent.ACTION_VIEW, Uri.parse(KairoUpdateChecker.DOWNLOAD_PAGE)),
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
