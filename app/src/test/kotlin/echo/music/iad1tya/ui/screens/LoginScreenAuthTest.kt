package echo.music.iad1tya.ui.screens

import com.music.innertube.utils.buildYouTubeAuthorizationHeader
import com.music.innertube.utils.hasYouTubeAuthCookie
import com.music.innertube.utils.parseCookieString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginScreenAuthTest {
  @Test
  fun doesNotAcceptAnUnauthenticatedYouTubeMusicCookie() {
    assertFalse(
      hasAuthenticatedYouTubeLoginCookie(
        "https://music.youtube.com/",
        "PREF=abc; VISITOR_INFO1_LIVE=visitor",
      ),
    )
    assertFalse(
      hasAuthenticatedYouTubeLoginCookie(
        "https://music.youtube.com/",
        "PREF=abc; LOGIN_INFO=session; __Secure-3PSID=sid",
      ),
    )
  }

  @Test
  fun acceptsAnAuthenticatedYouTubeMusicCookie() {
    assertTrue(
      hasAuthenticatedYouTubeLoginCookie(
        "https://music.youtube.com/",
        "PREF=abc; SAPISID=session",
      ),
    )
    assertTrue(
      hasAuthenticatedYouTubeLoginCookie(
        "https://music.youtube.com/",
        "PREF=abc; __Secure-3PAPISID=session3p",
      ),
    )
  }

  @Test
  fun rejectsCookiesFromOtherHostsAndInsecureUrls() {
    assertFalse(
      hasAuthenticatedYouTubeLoginCookie(
        "http://music.youtube.com/",
        "SAPISID=session",
      ),
    )
    assertFalse(
      hasAuthenticatedYouTubeLoginCookie(
        "https://music.youtube.com.attacker.example/",
        "SAPISID=session",
      ),
    )
  }

  @Test
  fun parseAndMergeYouTubeCookiesPreserveAuthKeys() {
    val parsed = parseCookieString("PREF=abc;SAPISID=s1; __Secure-3PAPISID= s3 ")
    assertTrue(hasYouTubeAuthCookie(parsed))
    assertEquals("s1", parsed["SAPISID"])
    assertEquals("s3", parsed["__Secure-3PAPISID"])

    val merged =
      mergeCookieStrings(
        "PREF=old; SAPISID=root",
        "PREF=new; __Secure-3PSID=psid",
      )
    val mergedMap = parseCookieString(merged)
    assertEquals("new", mergedMap["PREF"])
    assertEquals("root", mergedMap["SAPISID"])
    assertEquals("psid", mergedMap["__Secure-3PSID"])

    val authHeader =
      buildYouTubeAuthorizationHeader(
        cookieMap = parsed,
        origin = "https://music.youtube.com",
        timestampSeconds = 1700000000L,
      )
    assertNotNull(authHeader)
    assertTrue(authHeader!!.contains("SAPISIDHASH 1700000000_"))
    assertTrue(authHeader.contains("SAPISID3PHASH 1700000000_"))
  }
}
