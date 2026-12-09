package com.lumen.app.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidUpdateInstallerTest {
    @Test
    fun acceptsOnlyOfficialLumenReleaseAssetsOverHttps() {
        assertTrue(
            AndroidUpdateInstaller.isTrustedReleaseAssetUrl(
                "https://github.com/sinamp00/Carbon/releases/download/android-v1.2.0/Carbon-1.2.0-arm64-v8a.apk"
            )
        )
        assertFalse(
            AndroidUpdateInstaller.isTrustedReleaseAssetUrl(
                "http://github.com/sinamp00/Carbon/releases/download/android-v1.2.0/Carbon.apk"
            )
        )
        assertFalse(
            AndroidUpdateInstaller.isTrustedReleaseAssetUrl(
                "https://github.com/other/Carbon/releases/download/android-v1.2.0/Carbon.apk"
            )
        )
        assertFalse(
            AndroidUpdateInstaller.isTrustedReleaseAssetUrl(
                "https://user@github.com/sinamp00/Carbon/releases/download/android-v1.2.0/Carbon.apk"
            )
        )
    }

    @Test
    fun trustedDownloadRedirectHostsAllowGitHubCdnAndRejectSpoofs() {
        assertTrue(AndroidUpdateInstaller.isTrustedDownloadRedirectHost("objects.githubusercontent.com"))
        assertTrue(AndroidUpdateInstaller.isTrustedDownloadRedirectHost("release-assets.githubusercontent.com"))
        assertTrue(AndroidUpdateInstaller.isTrustedDownloadRedirectHost("github.com"))
        assertFalse(AndroidUpdateInstaller.isTrustedDownloadRedirectHost("evil-github.com"))
        assertFalse(AndroidUpdateInstaller.isTrustedDownloadRedirectHost("githubusercontent.com.attacker.tld"))
    }
}
