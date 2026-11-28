package com.example.engine3d

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AgentActivityStatus
import com.example.data.model.AiAgent
import com.example.data.model.CameraPreset
import com.example.data.model.OfficeZone
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun Office3DViewport(
    agents: List<AiAgent>,
    selectedAgentId: String?,
    activePreset: CameraPreset,
    presetTrigger: Int,
    isMeetingActive: Boolean,
    onAgentTapped: (AiAgent) -> Unit,
    onBackgroundTapped: () -> Unit,
    modifier: Modifier = Modifier
) {
    var yaw by remember { mutableFloatStateOf(activePreset.yaw) }
    var pitch by remember { mutableFloatStateOf(activePreset.pitch) }
    var zoom by remember { mutableFloatStateOf(activePreset.zoom) }
    var targetX by remember { mutableFloatStateOf(activePreset.targetX) }
    var targetZ by remember { mutableFloatStateOf(activePreset.targetZ) }

    LaunchedEffect(activePreset, presetTrigger) {
        yaw = activePreset.yaw
        pitch = activePreset.pitch
        zoom = activePreset.zoom
        targetX = activePreset.targetX
        targetZ = activePreset.targetZ
    }

    val animYaw by animateFloatAsState(targetValue = yaw, animationSpec = spring(stiffness = 220f), label = "yaw")
    val animPitch by animateFloatAsState(targetValue = pitch, animationSpec = spring(stiffness = 220f), label = "pitch")
    val animZoom by animateFloatAsState(targetValue = zoom, animationSpec = spring(stiffness = 220f), label = "zoom")
    val animTargetX by animateFloatAsState(targetValue = targetX, animationSpec = spring(stiffness = 200f), label = "tx")
    val animTargetZ by animateFloatAsState(targetValue = targetZ, animationSpec = spring(stiffness = 200f), label = "tz")

    var animTimeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var startMs = -1L
        while (true) {
            withFrameMillis { frameMs ->
                if (startMs < 0L) startMs = frameMs
                animTimeSec = (frameMs - startMs) / 1000f
            }
        }
    }

    val hitTargets = remember { mutableListOf<AgentHitTarget>() }
    val textMeasurer = rememberTextMeasurer()

    val quadsBuffer = remember { ArrayList<Quad3D>(600) }
    val quadPath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF16223D),
                        Color(0xFF0A101F),
                        Color(0xFF050811)
                    )
                )
            )
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    yaw = (yaw - pan.x * 0.0065f)
                    pitch = (pitch + pan.y * 0.0055f).coerceIn(0.32f, 1.32f)
                    zoom = (zoom * gestureZoom).coerceIn(0.65f, 2.2f)
                }
            }
            .pointerInput(agents) {
                detectTapGestures { tapOffset ->
                    val tapped = hitTargets.minByOrNull { target ->
                        hypot(tapOffset.x - target.center.x, tapOffset.y - target.center.y)
                    }
                    if (tapped != null &&
                        hypot(tapOffset.x - tapped.center.x, tapOffset.y - tapped.center.y) <= tapped.radiusPx
                    ) {
                        val matched = agents.firstOrNull { it.id == tapped.agentId }
                        if (matched != null) {
                            targetX = matched.currentX * 0.45f
                            targetZ = matched.currentZ * 0.45f
                            onAgentTapped(matched)
                            return@detectTapGestures
                        }
                    }
                    onBackgroundTapped()
                }
            }
    ) {
        val width = size.width
        val height = size.height
        val camera = CameraState3D(
            yaw = animYaw,
            pitch = animPitch,
            zoom = animZoom,
            targetX = animTargetX,
            targetZ = animTargetZ
        )

        quadsBuffer.clear()
        hitTargets.clear()

        // 1. Base Office Floor Slab
        Math3D.addBox(
            output = quadsBuffer,
            center = Vec3(0f, -0.2f, 0f),
            size = Vec3(12.4f, 0.4f, 12.4f),
            topColor = Color(0xFF141D33),
            sideColor = Color(0xFF0B1120),
            strokeColor = Color(0xFF233252),
            depthBias = 12f,
            camera = camera,
            width = width,
            height = height
        )

        // 2. Architectural Floor Zone Pads
        val zoneColors = mapOf(
            OfficeZone.STRATEGY to Color(0xFF22D3EE),
            OfficeZone.ENGINEERING to Color(0xFF818CF8),
            OfficeZone.CREATIVE to Color(0xFFC084FC),
            OfficeZone.ANALYTICS to Color(0xFFFBBF24)
        )
        zoneColors.forEach { (zone, accent) ->
            Math3D.addFloorPad(
                output = quadsBuffer,
                centerX = zone.deskX,
                centerZ = zone.deskZ,
                sizeX = 3.6f,
                sizeZ = 3.2f,
                y = 0.015f,
                color = accent.copy(alpha = 0.12f),
                strokeColor = accent.copy(alpha = 0.55f),
                depthBias = 10f,
                camera = camera,
                width = width,
                height = height
            )
        }

        // Central Meeting Room Pad
        Math3D.addFloorPad(
            output = quadsBuffer,
            centerX = 0f,
            centerZ = 0f,
            sizeX = 3.6f,
            sizeZ = 3.0f,
            y = 0.018f,
            color = if (isMeetingActive) Color(0xFF22D3EE).copy(alpha = 0.22f) else Color(0xFF1E2B48),
            strokeColor = if (isMeetingActive) Color(0xFF22D3EE) else Color(0xFF3B4F7A),
            depthBias = 9f,
            camera = camera,
            width = width,
            height = height
        )

        // Lounge Carpet Pad
        Math3D.addFloorPad(
            output = quadsBuffer,
            centerX = 0f,
            centerZ = 4.8f,
            sizeX = 4.2f,
            sizeZ = 2.0f,
            y = 0.015f,
            color = Color(0xFF34D399).copy(alpha = 0.12f),
            strokeColor = Color(0xFF34D399).copy(alpha = 0.45f),
            depthBias = 10f,
            camera = camera,
            width = width,
            height = height
        )

        // 3. Low Architectural Partition Walls (Back corners)
        Math3D.addBox(
            output = quadsBuffer,
            center = Vec3(0f, 0.7f, -6.05f),
            size = Vec3(12.1f, 1.4f, 0.2f),
            topColor = Color(0xFF243456),
            sideColor = Color(0xFF18233C),
            strokeColor = Color(0xFF22D3EE).copy(alpha = 0.35f),
            camera = camera,
            width = width,
            height = height
        )
        Math3D.addBox(
            output = quadsBuffer,
            center = Vec3(-6.05f, 0.7f, 0f),
            size = Vec3(0.2f, 1.4f, 12.1f),
            topColor = Color(0xFF243456),
            sideColor = Color(0xFF18233C),
            strokeColor = Color(0xFF818CF8).copy(alpha = 0.35f),
            camera = camera,
            width = width,
            height = height
        )

        // 4. Workstations in 4 Zones
        buildWorkstation(quadsBuffer, -3.8f, -3.95f, 0f, Color(0xFF22D3EE), animTimeSec, camera, width, height)
        buildWorkstation(quadsBuffer, 3.8f, -3.95f, 0f, Color(0xFF818CF8), animTimeSec, camera, width, height)
        buildWorkstation(quadsBuffer, -3.8f, 3.95f, PI.toFloat(), Color(0xFFC084FC), animTimeSec, camera, width, height)
        buildWorkstation(quadsBuffer, 3.8f, 3.95f, PI.toFloat(), Color(0xFFFBBF24), animTimeSec, camera, width, height)

        // 5. Central Conference Table + Rotating Hologram Core
        buildMeetingTable(quadsBuffer, animTimeSec, isMeetingActive, camera, width, height)

        // 6. Server Rack (Engineering Corner) + Lounge Sofa & Coffee Bar + Plants
        buildServerRack(quadsBuffer, 5.4f, -5.2f, animTimeSec, camera, width, height)
        buildLoungeProps(quadsBuffer, camera, width, height)
        buildPlant(quadsBuffer, -5.3f, -5.3f, camera, width, height)
        buildPlant(quadsBuffer, 5.3f, 5.2f, camera, width, height)
        buildPlant(quadsBuffer, -5.3f, 5.2f, camera, width, height)

        // 7. 3D AI Agent Characters
        agents.forEach { agent ->
            buildAgent3D(
                output = quadsBuffer,
                hitTargets = hitTargets,
                agent = agent,
                isSelected = agent.id == selectedAgentId,
                animTime = animTimeSec,
                camera = camera,
                width = width,
                height = height
            )
        }

        // 8. Sort all 3D faces Back-to-Front (Painter's Algorithm) and Draw
        quadsBuffer.sortByDescending { it.depth }
        quadsBuffer.forEach { quad ->
            quadPath.reset()
            quadPath.moveTo(quad.p0.x, quad.p0.y)
            quadPath.lineTo(quad.p1.x, quad.p1.y)
            quadPath.lineTo(quad.p2.x, quad.p2.y)
            quadPath.lineTo(quad.p3.x, quad.p3.y)
            quadPath.close()

            drawPath(path = quadPath, color = quad.fillColor)
            if (quad.strokeColor != null) {
                drawPath(
                    path = quadPath,
                    color = quad.strokeColor,
                    style = Stroke(width = quad.strokeWidth)
                )
            }
        }

        // 9. Draw Floor Architectural Grid Lines (subtle overlay under depth) & Meeting Hologram Beams
        drawMeetingBeams(
            agents = agents,
            isMeetingActive = isMeetingActive,
            animTime = animTimeSec,
            camera = camera,
            width = width,
            height = height
        )

        // 10. Draw Crisp Screen-Space Selection Rings & Agent Floating HUD Badges
        drawAgentHudOverlays(
            agents = agents,
            hitTargets = hitTargets,
            selectedAgentId = selectedAgentId,
            animTime = animTimeSec,
            textMeasurer = textMeasurer
        )
    }
}

private fun buildWorkstation(
    output: MutableList<Quad3D>,
    x: Float,
    z: Float,
    yaw: Float,
    accent: Color,
    animTime: Float,
    camera: CameraState3D,
    width: Float,
    height: Float
) {
    // Desk tabletop
    Math3D.addBox(
        output = output,
        center = Vec3(x, 0.72f, z),
        size = Vec3(1.9f, 0.1f, 0.9f),
        yaw = yaw,
        topColor = Color(0xFF2A3958),
        sideColor = Color(0xFF1B2741),
        strokeColor = accent.copy(alpha = 0.45f),
        camera = camera,
        width = width,
        height = height
    )
    // Desk legs
    val legOffset = Vec3(0.8f, 0.34f, 0f).rotateY(yaw)
    Math3D.addBox(
        output = output,
        center = Vec3(x + legOffset.x, 0.34f, z + legOffset.z),
        size = Vec3(0.12f, 0.68f, 0.7f),
        yaw = yaw,
        topColor = Color(0xFF182238),
        camera = camera,
        width = width,
        height = height
    )
    Math3D.addBox(
        output = output,
        center = Vec3(x - legOffset.x, 0.34f, z - legOffset.z),
        size = Vec3(0.12f, 0.68f, 0.7f),
        yaw = yaw,
        topColor = Color(0xFF182238),
        camera = camera,
        width = width,
        height = height
    )

    // Dual Monitors
    val monitorShift = Vec3(0f, 1.08f, -0.22f).rotateY(yaw)
    val pulse = 0.25f + 0.15f * sin(animTime * 3.2f + x)
    Math3D.addBox(
        output = output,
        center = Vec3(x + monitorShift.x, 1.08f, z + monitorShift.z),
        size = Vec3(1.15f, 0.52f, 0.08f),
        yaw = yaw,
        topColor = Color(0xFF0F172A),
        sideColor = accent.copy(alpha = 0.92f),
        strokeColor = Color.White.copy(alpha = 0.3f),
        emissive = pulse,
        camera = camera,
        width = width,
        height = height
    )

    // Chair tucked slightly in front
    val chairOffset = Vec3(0f, 0f, 0.72f).rotateY(yaw)
    Math3D.addBox(
        output = output,
        center = Vec3(x + chairOffset.x, 0.42f, z + chairOffset.z),
        size = Vec3(0.54f, 0.12f, 0.54f),
        yaw = yaw,
        topColor = Color(0xFF283552),
        camera = camera,
        width = width,
        height = height
    )
    val chairBackOffset = Vec3(0f, 0f, 0.94f).rotateY(yaw)
    Math3D.addBox(
        output = output,
        center = Vec3(x + chairBackOffset.x, 0.72f, z + chairBackOffset.z),
        size = Vec3(0.52f, 0.52f, 0.1f),
        yaw = yaw,
        topColor = accent.copy(alpha = 0.6f),
        sideColor = Color(0xFF1E293B),
        camera = camera,
        width = width,
        height = height
    )
}

private fun buildMeetingTable(
    output: MutableList<Quad3D>,
    animTime: Float,
    isMeetingActive: Boolean,
    camera: CameraState3D,
    width: Float,
    height: Float
) {
    // Table base pedestal
    Math3D.addBox(
        output = output,
        center = Vec3(0f, 0.34f, 0f),
        size = Vec3(0.7f, 0.68f, 0.7f),
        topColor = Color(0xFF1B2844),
        camera = camera,
        width = width,
        height = height
    )
    // Conference tabletop
    val tableColor = if (isMeetingActive) Color(0xFF164E63) else Color(0xFF263554)
    val border = if (isMeetingActive) Color(0xFF22D3EE) else Color(0xFF475569)
    Math3D.addBox(
        output = output,
        center = Vec3(0f, 0.72f, 0f),
        size = Vec3(2.2f, 0.12f, 1.55f),
        topColor = tableColor,
        sideColor = Color(0xFF162038),
        strokeColor = border,
        emissive = if (isMeetingActive) 0.2f else 0f,
        camera = camera,
        width = width,
        height = height
    )

    // Floating Rotating Hologram Cube in center of table
    val hoverY = 1.25f + 0.08f * sin(animTime * 2.5f)
    val holoSize = if (isMeetingActive) 0.42f else 0.28f
    Math3D.addBox(
        output = output,
        center = Vec3(0f, hoverY, 0f),
        size = Vec3(holoSize, holoSize, holoSize),
        yaw = animTime * (if (isMeetingActive) 1.8f else 0.7f),
        topColor = if (isMeetingActive) Color(0xFF67E8F9) else Color(0xFF38BDF8),
        sideColor = if (isMeetingActive) Color(0xFF818CF8) else Color(0xFF0EA5E9),
        strokeColor = Color.White.copy(alpha = 0.65f),
        emissive = 0.45f,
        camera = camera,
        width = width,
        height = height
    )
}

private fun buildServerRack(
    output: MutableList<Quad3D>,
    x: Float,
    z: Float,
    animTime: Float,
    camera: CameraState3D,
    width: Float,
    height: Float
) {
    Math3D.addBox(
        output = output,
        center = Vec3(x, 0.95f, z),
        size = Vec3(0.95f, 1.9f, 0.75f),
        topColor = Color(0xFF1E293B),
        sideColor = Color(0xFF0F172A),
        strokeColor = Color(0xFF38BDF8).copy(alpha = 0.4f),
        camera = camera,
        width = width,
        height = height
    )
    // Blinking LED Strip
    val blink = if ((animTime * 3f).toInt() % 2 == 0) Color(0xFF22D3EE) else Color(0xFF34D399)
    Math3D.addBox(
        output = output,
        center = Vec3(x, 1.25f, z + 0.39f),
        size = Vec3(0.62f, 0.14f, 0.04f),
        topColor = blink,
        emissive = 0.55f,
        camera = camera,
        width = width,
        height = height
    )
    Math3D.addBox(
        output = output,
        center = Vec3(x, 0.85f, z + 0.39f),
        size = Vec3(0.62f, 0.14f, 0.04f),
        topColor = Color(0xFF818CF8),
        emissive = 0.45f,
        camera = camera,
        width = width,
        height = height
    )
}

private fun buildLoungeProps(
    output: MutableList<Quad3D>,
    camera: CameraState3D,
    width: Float,
    height: Float
) {
    // Cozy Sofa
    Math3D.addBox(
        output = output,
        center = Vec3(0f, 0.28f, 5.2f),
        size = Vec3(2.4f, 0.42f, 0.85f),
        topColor = Color(0xFF334155),
        sideColor = Color(0xFF1E293B),
        strokeColor = Color(0xFF34D399).copy(alpha = 0.4f),
        camera = camera,
        width = width,
        height = height
    )
    Math3D.addBox(
        output = output,
        center = Vec3(0f, 0.62f, 5.52f),
        size = Vec3(2.4f, 0.48f, 0.22f),
        topColor = Color(0xFF3B4D6B),
        camera = camera,
        width = width,
        height = height
    )
    // Coffee Table
    Math3D.addBox(
        output = output,
        center = Vec3(0f, 0.24f, 4.15f),
        size = Vec3(1.1f, 0.36f, 0.55f),
        topColor = Color(0xFF475569),
        camera = camera,
        width = width,
        height = height
    )
}

private fun buildPlant(
    output: MutableList<Quad3D>,
    x: Float,
    z: Float,
    camera: CameraState3D,
    width: Float,
    height: Float
) {
    // Pot
    Math3D.addBox(
        output = output,
        center = Vec3(x, 0.22f, z),
        size = Vec3(0.45f, 0.44f, 0.45f),
        topColor = Color(0xFF475569),
        sideColor = Color(0xFF334155),
        camera = camera,
        width = width,
        height = height
    )
    // Foliage tiers
    Math3D.addBox(
        output = output,
        center = Vec3(x, 0.62f, z),
        size = Vec3(0.68f, 0.42f, 0.68f),
        yaw = 0.3f,
        topColor = Color(0xFF10B981),
        sideColor = Color(0xFF059669),
        camera = camera,
        width = width,
        height = height
    )
    Math3D.addBox(
        output = output,
        center = Vec3(x, 0.94f, z),
        size = Vec3(0.44f, 0.34f, 0.44f),
        yaw = 0.8f,
        topColor = Color(0xFF34D399),
        sideColor = Color(0xFF10B981),
        camera = camera,
        width = width,
        height = height
    )
}

private fun buildAgent3D(
    output: MutableList<Quad3D>,
    hitTargets: MutableList<AgentHitTarget>,
    agent: AiAgent,
    isSelected: Boolean,
    animTime: Float,
    camera: CameraState3D,
    width: Float,
    height: Float
) {
    val isWalking = agent.status == AgentActivityStatus.WALKING
    val isActiveAi = agent.status == AgentActivityStatus.THINKING || agent.status == AgentActivityStatus.MEETING
    val isTyping = agent.status == AgentActivityStatus.TYPING

    val walkCycle = if (isWalking) sin(animTime * 11f) else 0f
    val bobY = if (isWalking) kotlin.math.abs(walkCycle) * 0.08f else sin(animTime * 2.2f + agent.currentX) * 0.02f
    val typingBob = if (isTyping) sin(animTime * 14f) * 0.05f else 0f

    val posX = agent.currentX
    val posZ = agent.currentZ
    val yaw = agent.facingYaw
    val accent = agent.accentColor

    // Ground glow pad under agent
    Math3D.addFloorPad(
        output = output,
        centerX = posX,
        centerZ = posZ,
        sizeX = if (isSelected) 0.92f else 0.7f,
        sizeZ = if (isSelected) 0.92f else 0.7f,
        y = 0.025f,
        color = accent.copy(alpha = if (isSelected) 0.35f else 0.18f),
        strokeColor = if (isSelected) Color.White else accent,
        depthBias = 7f,
        camera = camera,
        width = width,
        height = height
    )

    // Left & Right Legs
    val legShift = 0.11f
    val leftLegWorld = Vec3(-legShift, 0f, walkCycle * 0.14f).rotateY(yaw)
    val rightLegWorld = Vec3(legShift, 0f, -walkCycle * 0.14f).rotateY(yaw)
    Math3D.addBox(
        output = output,
        center = Vec3(posX + leftLegWorld.x, 0.25f, posZ + leftLegWorld.z),
        size = Vec3(0.16f, 0.5f, 0.18f),
        yaw = yaw,
        topColor = Color(0xFF1E293B),
        camera = camera,
        width = width,
        height = height
    )
    Math3D.addBox(
        output = output,
        center = Vec3(posX + rightLegWorld.x, 0.25f, posZ + rightLegWorld.z),
        size = Vec3(0.16f, 0.5f, 0.18f),
        yaw = yaw,
        topColor = Color(0xFF1E293B),
        camera = camera,
        width = width,
        height = height
    )

    // Torso
    Math3D.addBox(
        output = output,
        center = Vec3(posX, 0.78f + bobY, posZ),
        size = Vec3(0.42f, 0.52f, 0.26f),
        yaw = yaw,
        topColor = accent,
        sideColor = accent,
        strokeColor = if (isSelected) Color.White else Color.Black.copy(alpha = 0.25f),
        emissive = if (isActiveAi) 0.25f else 0.05f,
        camera = camera,
        width = width,
        height = height
    )

    // Arms
    val armShift = 0.28f
    val leftArmOffset = Vec3(-armShift, 0f, -walkCycle * 0.16f + (if (isTyping) -0.14f else 0f)).rotateY(yaw)
    val rightArmOffset = Vec3(armShift, 0f, walkCycle * 0.16f + (if (isTyping) -0.14f else 0f)).rotateY(yaw)
    Math3D.addBox(
        output = output,
        center = Vec3(posX + leftArmOffset.x, 0.76f + bobY + typingBob, posZ + leftArmOffset.z),
        size = Vec3(0.12f, 0.42f, 0.14f),
        yaw = yaw,
        topColor = accent.copy(alpha = 0.85f),
        camera = camera,
        width = width,
        height = height
    )
    Math3D.addBox(
        output = output,
        center = Vec3(posX + rightArmOffset.x, 0.76f + bobY - typingBob, posZ + rightArmOffset.z),
        size = Vec3(0.12f, 0.42f, 0.14f),
        yaw = yaw,
        topColor = accent.copy(alpha = 0.85f),
        camera = camera,
        width = width,
        height = height
    )

    // Head
    Math3D.addBox(
        output = output,
        center = Vec3(posX, 1.24f + bobY, posZ),
        size = Vec3(0.36f, 0.34f, 0.34f),
        yaw = yaw,
        topColor = Color(0xFFE2E8F0),
        sideColor = Color(0xFFCBD5E1),
        strokeColor = if (isSelected) Color.White else null,
        camera = camera,
        width = width,
        height = height
    )

    // Glowing Visor on Front (-Z local facing)
    val visorOffset = Vec3(0f, 0f, -0.18f).rotateY(yaw)
    Math3D.addBox(
        output = output,
        center = Vec3(posX + visorOffset.x, 1.25f + bobY, posZ + visorOffset.z),
        size = Vec3(0.28f, 0.11f, 0.04f),
        yaw = yaw,
        topColor = Color(0xFF0F172A),
        sideColor = accent,
        emissive = 0.55f,
        camera = camera,
        width = width,
        height = height
    )

    // Floating Thinking/Meeting AI Halo Cube above head
    if (isActiveAi) {
        Math3D.addBox(
            output = output,
            center = Vec3(posX, 1.66f + 0.06f * sin(animTime * 4f), posZ),
            size = Vec3(0.16f, 0.16f, 0.16f),
            yaw = animTime * 3.2f,
            topColor = Color(0xFF67E8F9),
            sideColor = accent,
            emissive = 0.6f,
            camera = camera,
            width = width,
            height = height
        )
    }

    // Record screen-space hit target
    val bodyCenter = Math3D.project(Vec3(posX, 0.85f, posZ), camera, width, height)
    val headTop = Math3D.project(Vec3(posX, 1.56f, posZ), camera, width, height)
    val baseRadius = (46f * camera.zoom).coerceIn(34f, 76f)
    hitTargets.add(
        AgentHitTarget(
            agentId = agent.id,
            center = bodyCenter.screen,
            headTop = headTop.screen,
            radiusPx = baseRadius
        )
    )
}

private fun DrawScope.drawMeetingBeams(
    agents: List<AiAgent>,
    isMeetingActive: Boolean,
    animTime: Float,
    camera: CameraState3D,
    width: Float,
    height: Float
) {
    if (!isMeetingActive) return
    val holoCenter = Math3D.project(Vec3(0f, 1.25f, 0f), camera, width, height).screen
    agents.filter {
        it.status == AgentActivityStatus.MEETING || it.status == AgentActivityStatus.THINKING
    }.forEach { agent ->
        val head = Math3D.project(Vec3(agent.currentX, 1.3f, agent.currentZ), camera, width, height).screen
        val alpha = 0.45f + 0.35f * sin(animTime * 5f + agent.currentX)
        drawLine(
            color = agent.accentColor.copy(alpha = alpha.coerceIn(0.2f, 0.85f)),
            start = head,
            end = holoCenter,
            strokeWidth = 3.2f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawAgentHudOverlays(
    agents: List<AiAgent>,
    hitTargets: List<AgentHitTarget>,
    selectedAgentId: String?,
    animTime: Float,
    textMeasurer: TextMeasurer
) {
    val targetById = hitTargets.associateBy { it.agentId }

    agents.forEach { agent ->
        val hit = targetById[agent.id] ?: return@forEach
        val isSelected = agent.id == selectedAgentId
        val anchor = hit.headTop

        // Selection ring pulse
        if (isSelected) {
            val pulse = 1f + 0.14f * sin(animTime * 4.5f)
            drawCircle(
                color = agent.accentColor.copy(alpha = 0.4f),
                radius = 28f * pulse,
                center = hit.center,
                style = Stroke(width = 3f)
            )
        }

        // Nameplate pill above head
        val nameStyle = TextStyle(
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = Color.White
        )
        val measuredName = textMeasurer.measure(
            text = agent.name,
            style = nameStyle,
            maxLines = 1
        )
        val pillW = measuredName.size.width + 26f
        val pillH = measuredName.size.height + 10f
        val pillX = (anchor.x - pillW * 0.5f).coerceIn(8f, size.width - pillW - 8f)
        val pillY = (anchor.y - pillH - 8f).coerceIn(8f, size.height - pillH - 8f)

        drawRoundRect(
            color = if (isSelected) agent.accentColor.copy(alpha = 0.92f) else Color(0xDD0F172A),
            topLeft = Offset(pillX, pillY),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(14f, 14f)
        )
        drawRoundRect(
            color = if (isSelected) Color.White else agent.accentColor.copy(alpha = 0.85f),
            topLeft = Offset(pillX, pillY),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(14f, 14f),
            style = Stroke(width = if (isSelected) 2f else 1.2f)
        )
        // Status dot
        val statusColor = when (agent.status) {
            AgentActivityStatus.THINKING, AgentActivityStatus.MEETING -> Color(0xFF22D3EE)
            AgentActivityStatus.TYPING -> Color(0xFF34D399)
            AgentActivityStatus.WALKING -> Color(0xFFFBBF24)
            else -> Color(0xFF94A3B8)
        }
        drawCircle(
            color = if (isSelected) Color(0xFF0F172A) else statusColor,
            radius = 4f,
            center = Offset(pillX + 10f, pillY + pillH * 0.5f)
        )
        drawText(
            textLayoutResult = measuredName,
            color = if (isSelected) Color(0xFF090F1D) else Color.White,
            topLeft = Offset(pillX + 18f, pillY + 5f)
        )

        // Thought / Activity Bubble when active or selected
        val bubbleText = agent.currentBubble.takeIf {
            it.isNotBlank() && (isSelected || agent.status == AgentActivityStatus.THINKING || agent.status == AgentActivityStatus.MEETING)
        }
        if (bubbleText != null) {
            val bubbleStyle = TextStyle(
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp,
                color = Color(0xFFE2E8F0)
            )
            val measuredBubble = textMeasurer.measure(
                text = bubbleText,
                style = bubbleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = 175)
            )
            val bW = measuredBubble.size.width + 18f
            val bH = measuredBubble.size.height + 10f
            val bX = (anchor.x - bW * 0.5f).coerceIn(8f, size.width - bW - 8f)
            val bY = (pillY - bH - 6f).coerceAtLeast(6f)

            drawRoundRect(
                color = Color(0xE6131D35),
                topLeft = Offset(bX, bY),
                size = Size(bW, bH),
                cornerRadius = CornerRadius(10f, 10f)
            )
            drawRoundRect(
                color = agent.accentColor.copy(alpha = 0.65f),
                topLeft = Offset(bX, bY),
                size = Size(bW, bH),
                cornerRadius = CornerRadius(10f, 10f),
                style = Stroke(width = 1f)
            )
            drawText(
                textLayoutResult = measuredBubble,
                topLeft = Offset(bX + 9f, bY + 5f)
            )
        }
    }
}
