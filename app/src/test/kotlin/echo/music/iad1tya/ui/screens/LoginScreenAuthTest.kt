package echo.music.iad1tya.ui.screens

import org.junit.Assert.assertFalse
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
  }

  @Test
  fun acceptsAnAuthenticatedYouTubeMusicCookie() {
    assertTrue(
      hasAuthenticatedYouTubeLoginCookie(
        "https://music.youtube.com/",
        "PREF=abc; SAPISID=session",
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
}
