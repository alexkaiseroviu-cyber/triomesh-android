package com.triomesh.android.ui

import android.content.Context
import android.os.SystemClock
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.triomesh.android.engine.TriomeshEngine
import com.triomesh.android.viewport.SceneRenderer
import kotlin.math.sqrt

@Composable
fun StudioScreen(studio: StudioState) {
    val renderer = remember { SceneRenderer { studio.engine } }
    LaunchedEffect(studio.document, studio.selectedId) {
        renderer.frame = studio.renderFrame()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Header(studio)
        if (!studio.engineAvailable) EngineUnavailableBanner()
        Viewport(renderer, studio, Modifier.weight(1f).fillMaxWidth())
        HierarchyStrip(studio)
        Toolbar(studio)
        Inspector(studio)
        StatusLine(studio)
    }
}

@Composable
private fun Header(studio: StudioState) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("TRIOMESH", color = Ink, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
            Text("ANDROID · MODELING", color = Accent, fontSize = 10.sp, letterSpacing = 1.5.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("OBJECT MODE", color = Muted, fontSize = 10.sp)
            Text("${studio.objectCount} OBJECT(S)", color = Muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun EngineUnavailableBanner() {
    Box(
        Modifier
            .fillMaxWidth()
            .background(PanelRaised, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            "The native engine library could not be loaded, so the viewport is empty.",
            color = Ink,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun Viewport(renderer: SceneRenderer, studio: StudioState, modifier: Modifier) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val surfaceHolder = remember { arrayOfNulls<ViewportSurface>(1) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> surfaceHolder[0]?.onResume()
                Lifecycle.Event.ON_PAUSE -> surfaceHolder[0]?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            surfaceHolder[0]?.onPause()
            surfaceHolder[0] = null
        }
    }

    Box(modifier.background(Panel, RoundedCornerShape(18.dp))) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context: Context ->
                ViewportSurface(context, renderer) { objectId -> studio.select(objectId) }.also {
                    surfaceHolder[0] = it
                    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        it.onResume()
                    }
                }
            }
        )
        Text(
            "DRAG TO ORBIT  ·  PINCH TO ZOOM  ·  TAP TO SELECT",
            modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
            color = Muted,
            fontSize = 9.sp
        )
    }
}

@Composable
private fun HierarchyStrip(studio: StudioState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (studio.document.objects.isEmpty()) {
            Text("No objects yet — add a primitive below.", color = Muted, fontSize = 11.sp)
        }
        for (sceneObject in studio.document.objects) {
            FilterChip(
                selected = sceneObject.id == studio.selectedId,
                onClick = { studio.select(sceneObject.id) },
                label = { Text(sceneObject.name, fontSize = 11.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Accent,
                    selectedLabelColor = Ink,
                    labelColor = Muted
                )
            )
        }
    }
}

@Composable
private fun Toolbar(studio: StudioState) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { studio.addPrimitive(TriomeshEngine.PrimitiveKind.BOX) },
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Ink)
        ) { Text("+ Cube", fontSize = 11.sp) }
        Button(
            onClick = { studio.addPrimitive(TriomeshEngine.PrimitiveKind.SPHERE) },
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Ink)
        ) { Text("+ Sphere", fontSize = 11.sp) }
        Button(
            onClick = { studio.addPrimitive(TriomeshEngine.PrimitiveKind.CONE) },
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Ink)
        ) { Text("+ Cone", fontSize = 11.sp) }
        OutlinedButton(
            onClick = { studio.deleteSelected() },
            modifier = Modifier.weight(1f),
            enabled = studio.selected() != null
        ) { Text("Delete", fontSize = 11.sp) }
    }
}

@Composable
private fun Inspector(studio: StudioState) {
    val selected = studio.selected()
    if (selected == null) {
        Text("Select an object to inspect it.", color = Muted, fontSize = 11.sp)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = selected.name,
                onValueChange = { studio.renameSelected(it) },
                label = { Text("Name", fontSize = 10.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { studio.toggleVisibility() }) {
                Text(if (selected.visible) "Hide" else "Show", fontSize = 11.sp)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AxisSlider("X", selected.position.x, -6f..6f, { studio.setPosition(0, it) }) {
                studio.commitTransform()
            }
            AxisSlider("Y", selected.position.y, -6f..6f, { studio.setPosition(1, it) }) {
                studio.commitTransform()
            }
            AxisSlider("Z", selected.position.z, -6f..6f, { studio.setPosition(2, it) }) {
                studio.commitTransform()
            }
            AxisSlider("SCALE", selected.uniformScale, 0.2f..4f, { studio.setUniformScale(it) }) {
                studio.commitTransform()
            }
        }
    }
}

@Composable
private fun AxisSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onFinished: () -> Unit
) {
    Column(Modifier.width(124.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Muted, fontSize = 9.sp)
            Text(formatValue(value), color = Ink, fontSize = 9.sp)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            onValueChangeFinished = onFinished
        )
    }
}

@Composable
private fun StatusLine(studio: StudioState) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { studio.undo() }, enabled = studio.canUndo) {
            Text("Undo", fontSize = 11.sp)
        }
        TextButton(onClick = { studio.redo() }, enabled = studio.canRedo) {
            Text("Redo", fontSize = 11.sp)
        }
        TextButton(onClick = { studio.saveNow() }) {
            Text("Save", fontSize = 11.sp)
        }
        Spacer(Modifier.weight(1f))
        Text(
            studio.status.ifBlank { "Engine ABI ${studio.abiVersion}" },
            color = Muted,
            fontSize = 9.sp
        )
    }
}

private fun formatValue(value: Float): String = "%.2f".format(value)

private class ViewportSurface(
    context: Context,
    private val renderer: SceneRenderer,
    private val onPick: (String?) -> Unit
) : GLSurfaceView(context) {

    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var lastX = 0f
    private var lastY = 0f
    private var lastDistance = 0f

    @Volatile
    private var moved = false

    init {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                downTime = SystemClock.uptimeMillis()
                moved = false
                lastDistance = 0f
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2) lastDistance = spread(event)
                moved = true
            }

            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2) {
                    val next = spread(event)
                    if (lastDistance > 0f) renderer.zoomBy((lastDistance - next) * 0.01f)
                    lastDistance = next
                    moved = true
                } else {
                    renderer.orbit((event.x - lastX) * 0.4f, (event.y - lastY) * 0.4f)
                    if (isBeyondSlop(event.x, event.y)) moved = true
                }
                lastX = event.x
                lastY = event.y
            }

            MotionEvent.ACTION_UP -> {
                val elapsed = SystemClock.uptimeMillis() - downTime
                if (!moved && elapsed < TAP_TIMEOUT_MS) {
                    onPick(renderer.pick(event.x, event.y))
                }
                lastDistance = 0f
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (event.pointerCount == 2) {
                    val remaining = if (event.actionIndex == 0) 1 else 0
                    lastX = event.getX(remaining)
                    lastY = event.getY(remaining)
                }
                lastDistance = 0f
            }

            MotionEvent.ACTION_CANCEL -> {
                lastDistance = 0f
            }
        }
        return true
    }

    private fun isBeyondSlop(x: Float, y: Float): Boolean {
        val dx = x - downX
        val dy = y - downY
        return sqrt(dx * dx + dy * dy) > TAP_SLOP_PX
    }

    private fun spread(event: MotionEvent): Float {
        if (event.pointerCount < 2) return 0f
        val dx = event.getX(0) - event.getX(1)
        val dy = event.getY(0) - event.getY(1)
        return sqrt(dx * dx + dy * dy)
    }

    private companion object {
        const val TAP_TIMEOUT_MS = 350L
        const val TAP_SLOP_PX = 16f
    }
}
