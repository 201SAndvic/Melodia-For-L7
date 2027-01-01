package com.lin0721.linmusic.core.player

import android.content.Context
import android.os.Build
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

@UnstableApi
internal object OptionalFfmpeg {
    private data class Asset(val size: Int, val sha256: String)
    private val assets = mapOf(
        "arm64-v8a" to Asset(1074968, "4e83548d11eaa3200caf7fe31635372802ddc9632e6af753f268fa0c862bd318"),
        "armeabi-v7a" to Asset(1000520, "ff56e48eeec90a4e8ad30277abb1ebdb539ad3f35fa2526d3c6d620309b033a1"),
        "x86_64" to Asset(1078776, "7673fe25c127c57648aa7cfee23004ba89742f3e04eafbbfff2d8b554961d918")
    )
    private const val VERSION = "ffmpeg-decoder-v1.11.1-1"
    private val lock = Mutex()
    private val client by lazy { OkHttpClient() }

    private fun abi() = (if (android.os.Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS
        else Build.SUPPORTED_32_BIT_ABIS).firstOrNull { it in assets }

    private fun target(context: Context, abi: String) =
        File(context.noBackupFilesDir, "$VERSION/$abi/libffmpegJNI.so")

    fun supported() = abi() != null
    fun installed(context: Context) = abi()?.let { target(context, it).length() == assets.getValue(it).size.toLong() } ?: false

    fun configure(context: Context) {
        FfmpegLibrary.setLibraryPath(abi()?.let { target(context, it).absolutePath })
    }

    suspend fun install(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            val abi = abi() ?: throw IOException("这台设备没有适用的组件")
            val asset = assets.getValue(abi)
            val target = target(context, abi)
            val directory = checkNotNull(target.parentFile)
            directory.mkdirs()
            val temp = File.createTempFile("download-", ".so", directory)
            try {
                val request = Request.Builder()
                    .url("https://github.com/rinchao0721/melodia-plugins/releases/download/$VERSION/libffmpegJNI-$abi.so")
                    .build()
                val digest = MessageDigest.getInstance("SHA-256")
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("下载失败（HTTP ${response.code}）")
                    val body = response.body ?: throw IOException("下载内容为空")
                    body.byteStream().use { input ->
                        temp.outputStream().use { output ->
                            val buffer = ByteArray(8192)
                            var size = 0
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                size += count
                                if (size > asset.size) throw IOException("组件大小不正确")
                                digest.update(buffer, 0, count)
                                output.write(buffer, 0, count)
                            }
                            if (size != asset.size) throw IOException("组件下载不完整")
                        }
                    }
                }
                if (digest.digest().joinToString("") { "%02x".format(it) } != asset.sha256) {
                    throw IOException("组件校验失败")
                }
                if (!temp.setReadOnly()) throw IOException("无法保护组件文件")
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                configure(context)
                if (!FfmpegLibrary.isAvailable()) {
                    target.delete()
                    throw IOException("这台设备无法加载解码组件")
                }
            } finally {
                temp.delete()
            }
        }
    }
}
