package com.example.domonapperfect.ui.main

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.domonapperfect.data.network.KeyResponse
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(
    camera: KeyResponse,
    token: String?,
    isAudioMuted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    if (!camera.httpVideoUrl.isNullOrEmpty() && !camera.httpVideoUrl.endsWith("whep", ignoreCase = true)) {
        val videoUrl = camera.httpVideoUrl
        val lifecycleOwner = LocalLifecycleOwner.current

        var isVideoPlaying by remember(videoUrl) { mutableStateOf(false) }
        val exoPlayer = remember(videoUrl, token) {
            ExoPlayer.Builder(context).build().apply {
                val mediaItem = MediaItem.fromUri(videoUrl)
                if (videoUrl.startsWith("rtsp", ignoreCase = true)) {
                    val mediaSource = DefaultMediaSourceFactory(context)
                        .createMediaSource(mediaItem)
                    setMediaSource(mediaSource)
                } else if (!token.isNullOrBlank()) {
                    val dataSourceFactory = DefaultHttpDataSource.Factory()
                        .setDefaultRequestProperties(mapOf("Authorization" to "Bearer $token"))
                    val mediaSource = DefaultMediaSourceFactory(dataSourceFactory)
                        .createMediaSource(mediaItem)
                    setMediaSource(mediaSource)
                } else {
                    setMediaItem(mediaItem)
                }
                addListener(object : Player.Listener {
                    override fun onRenderedFirstFrame() {
                        isVideoPlaying = true
                    }
                })
                prepare()
                playWhenReady = true
            }
        }

        LaunchedEffect(exoPlayer, isAudioMuted) {
            exoPlayer.volume = if (isAudioMuted) 0f else 1f
        }

        DisposableEffect(lifecycleOwner, exoPlayer) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> exoPlayer.pause()
                    Lifecycle.Event.ON_RESUME -> exoPlayer.play()
                    else -> {}
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                exoPlayer.release()
            }
        }

        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            key(exoPlayer) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                            keepScreenOn = true
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!isVideoPlaying && !camera.videoPreview.isNullOrEmpty()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(camera.videoPreview)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Превью камеры",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    } else if (!camera.webrtcVideoUrl.isNullOrEmpty()) {
        val videoUrl = camera.webrtcVideoUrl

        val rtcManager = remember(videoUrl) {
            WebRtcManager(
                context = context,
                token = token ?: "",
                videoUrl = videoUrl,
                initialAudioEnabled = !isAudioMuted
            )
        }
        var isVideoPlaying by remember(videoUrl) { mutableStateOf(false) }
        val videoTrack by rtcManager.videoTrack.collectAsState()
        val rtcError by rtcManager.error.collectAsState()

        LaunchedEffect(rtcManager, isAudioMuted) {
            rtcManager.setRemoteAudioEnabled(!isAudioMuted)
        }

        DisposableEffect(rtcManager) {
            onDispose {
                rtcManager.release()
            }
        }

        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            key(rtcManager) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceViewRenderer(ctx).apply {
                            keepScreenOn = true
                            init(rtcManager.eglBase.eglBaseContext, object : RendererCommon.RendererEvents {
                                override fun onFirstFrameRendered() {
                                    isVideoPlaying = true
                                }

                                override fun onFrameResolutionChanged(videoWidth: Int, videoHeight: Int, rotation: Int) {}
                            })
                            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
                            setEnableHardwareScaler(true)
                        }
                    },
                    update = { renderer ->
                        val previousTrack = renderer.tag as? VideoTrack
                        if (previousTrack !== videoTrack) {
                            previousTrack?.removeSink(renderer)
                            videoTrack?.addSink(renderer)
                            renderer.tag = videoTrack
                        }
                    },
                    onRelease = { renderer ->
                        val attachedTrack = renderer.tag as? VideoTrack
                        attachedTrack?.removeSink(renderer)
                        renderer.tag = null
                        renderer.release()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!isVideoPlaying && !camera.videoPreview.isNullOrEmpty()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(camera.videoPreview)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Превью камеры",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            rtcError?.let { err ->
                Text(
                    text = err,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .background(Color(0xAA800000))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}
