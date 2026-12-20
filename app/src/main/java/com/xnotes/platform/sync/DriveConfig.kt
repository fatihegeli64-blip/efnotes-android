package com.xnotes.platform.sync

/**
 * The Google Cloud OAuth client xnotes signs in as: a "Desktop app" client, the one kind Google still
 * lets a sign-in return to on the device's loopback address without its own SDK. These values are not
 * secret (Google treats an installed app as a public client), and every build carries the same ones,
 * F-Droid's included, so its bytes match the released APK. Google Cloud project xmotes-org, Desktop
 * app client; with these empty, Connect explains that the build has no Drive client.
 */
// Efnotes çatalı: xnotes'un kendi Google Cloud istemcisi çıkarıldı (başkasının anahtarı kullanılmaz).
// Drive eşitlemesi için kendi "Desktop app" OAuth istemcimiz oluşturulunca buraya yazılacak; boşken Drive kapalıdır.
object DriveConfig {
    const val CLIENT_ID = ""
    const val CLIENT_SECRET = ""

    val configured: Boolean get() = CLIENT_ID.isNotBlank()
}
