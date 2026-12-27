import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

val assetDir = extra["ASSET_DIR"] as String

fun File.sha256Hex(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    inputStream().use { input ->
        val buf = ByteArray(8192)
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            digest.update(buf, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

data class VerifiedModelDownload(
    val url: String,
    val destFile: File,
    val sha256: String,
)

val poseLiteTask = VerifiedModelDownload(
    url = "https://huggingface.co/litert-community/MediaPipe-PoseLandmarker-Lite/resolve/105f65fd3484e46a25fe517a3722932d4392083c/pose_landmarker_lite.task",
    destFile = file("$assetDir/pose_landmarker_lite.task"),
    sha256 = "59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a",
)

val downloadPoseLiteTask = tasks.register("downloadPoseLiteTask") {
    outputs.file(poseLiteTask.destFile)
    onlyIf { !poseLiteTask.destFile.exists() }
    doLast {
        poseLiteTask.destFile.parentFile?.mkdirs()
        val tmpFile = file("${poseLiteTask.destFile.absolutePath}.tmp")
        try {
            URI(poseLiteTask.url).toURL().openStream().use { input ->
                Files.copy(input, tmpFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            val actual = tmpFile.sha256Hex()
            if (actual != poseLiteTask.sha256) {
                throw GradleException(
                    "Checksum mismatch for ${poseLiteTask.destFile.name}: expected ${poseLiteTask.sha256}, got $actual"
                )
            }
            Files.move(tmpFile.toPath(), poseLiteTask.destFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmpFile.delete()
        }
    }
}

tasks.register("verifyModels") {
    dependsOn(downloadPoseLiteTask)
    doLast {
        if (!poseLiteTask.destFile.exists() || poseLiteTask.destFile.length() == 0L) {
            throw GradleException("Missing ${poseLiteTask.destFile.name}")
        }
        val actual = poseLiteTask.destFile.sha256Hex()
        if (actual != poseLiteTask.sha256) {
            throw GradleException(
                "Checksum mismatch for ${poseLiteTask.destFile.name}: expected ${poseLiteTask.sha256}, got $actual"
            )
        }
    }
}

tasks.named("preBuild") {
    dependsOn("verifyModels")
}
