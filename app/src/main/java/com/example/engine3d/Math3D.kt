package com.example.engine3d

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(other: Vec3) = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: Vec3) = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun times(scalar: Float) = Vec3(x * scalar, y * scalar, z * scalar)

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

    fun cross(other: Vec3): Vec3 = Vec3(
        y * other.z - z * other.y,
        z * other.x - x * other.z,
        x * other.y - y * other.x
    )

    fun normalized(): Vec3 {
        val len = sqrt(x * x + y * y + z * z)
        return if (len > 1e-5f) Vec3(x / len, y / len, z / len) else Vec3(0f, 1f, 0f)
    }

    fun rotateY(angleRad: Float): Vec3 {
        val c = cos(angleRad)
        val s = sin(angleRad)
        return Vec3(
            x * c + z * s,
            y,
            -x * s + z * c
        )
    }
}

data class CameraState3D(
    val yaw: Float = 0.72f,
    val pitch: Float = 0.58f,
    val zoom: Float = 1.0f,
    val targetX: Float = 0f,
    val targetZ: Float = 0f,
    val distance: Float = 18.5f
)

data class ProjectedPoint(
    val screen: Offset,
    val camZ: Float
)

class Quad3D(
    val p0: Offset,
    val p1: Offset,
    val p2: Offset,
    val p3: Offset,
    val fillColor: Color,
    val strokeColor: Color? = null,
    val strokeWidth: Float = 1f,
    val depth: Float
)

data class AgentHitTarget(
    val agentId: String,
    val center: Offset,
    val headTop: Offset,
    val radiusPx: Float
)

object Math3D {
    private val LIGHT_DIR = Vec3(0.42f, 0.84f, 0.34f).normalized()

    fun project(
        world: Vec3,
        camera: CameraState3D,
        viewportWidth: Float,
        viewportHeight: Float
    ): ProjectedPoint {
        val dx = world.x - camera.targetX
        val dy = world.y - 0.6f
        val dz = world.z - camera.targetZ

        val cosY = cos(camera.yaw)
        val sinY = sin(camera.yaw)
        val rx = dx * cosY - dz * sinY
        val rz = dx * sinY + dz * cosY

        val cosP = cos(camera.pitch)
        val sinP = sin(camera.pitch)
        val py = dy * cosP - rz * sinP
        val pz = dy * sinP + rz * cosP

        val camZ = camera.distance + pz
        val safeCamZ = max(2.5f, camZ)
        val baseScale = min(viewportWidth, viewportHeight) * 1.15f * camera.zoom
        val perspective = baseScale / safeCamZ

        val screenX = viewportWidth * 0.5f + rx * perspective
        val screenY = viewportHeight * 0.49f - py * perspective

        return ProjectedPoint(
            screen = Offset(screenX, screenY),
            camZ = camZ
        )
    }

    fun shadeColor(base: Color, normal: Vec3, emissiveBoost: Float = 0f): Color {
        val n = normal.normalized()
        val diffuse = max(0f, n.dot(LIGHT_DIR))
        val ambient = 0.44f
        val factor = (ambient + diffuse * 0.62f + emissiveBoost).coerceIn(0.28f, 1.25f)
        return Color(
            red = (base.red * factor).coerceIn(0f, 1f),
            green = (base.green * factor).coerceIn(0f, 1f),
            blue = (base.blue * factor).coerceIn(0f, 1f),
            alpha = base.alpha
        )
    }

    fun addBox(
        output: MutableList<Quad3D>,
        center: Vec3,
        size: Vec3,
        yaw: Float = 0f,
        topColor: Color,
        sideColor: Color = topColor,
        strokeColor: Color? = null,
        emissive: Float = 0f,
        depthBias: Float = 0f,
        camera: CameraState3D,
        width: Float,
        height: Float
    ) {
        val hx = size.x * 0.5f
        val hy = size.y * 0.5f
        val hz = size.z * 0.5f

        val localCorners = arrayOf(
            Vec3(-hx, -hy, -hz), // 0: back-left-bottom
            Vec3(hx, -hy, -hz),  // 1: back-right-bottom
            Vec3(hx, -hy, hz),   // 2: front-right-bottom
            Vec3(-hx, -hy, hz),  // 3: front-left-bottom
            Vec3(-hx, hy, -hz),  // 4: back-left-top
            Vec3(hx, hy, -hz),   // 5: back-right-top
            Vec3(hx, hy, hz),    // 6: front-right-top
            Vec3(-hx, hy, hz)    // 7: front-left-top
        )

        val worldCorners = Array(8) { idx ->
            val rotated = if (yaw != 0f) localCorners[idx].rotateY(yaw) else localCorners[idx]
            center + rotated
        }
        val projected = Array(8) { idx ->
            project(worldCorners[idx], camera, width, height)
        }

        fun emitFace(i0: Int, i1: Int, i2: Int, i3: Int, baseColor: Color) {
            val v0 = worldCorners[i0]
            val v1 = worldCorners[i1]
            val v2 = worldCorners[i2]
            val normal = (v1 - v0).cross(v2 - v0)

            val p0 = projected[i0]
            val p1 = projected[i1]
            val p2 = projected[i2]
            val p3 = projected[i3]

            // 2D screen-space backface culling (only draw faces oriented toward viewer)
            val cross2d = (p1.screen.x - p0.screen.x) * (p2.screen.y - p0.screen.y) -
                (p1.screen.y - p0.screen.y) * (p2.screen.x - p0.screen.x)
            if (cross2d <= 0f && baseColor.alpha >= 0.99f) return

            val avgDepth = (p0.camZ + p1.camZ + p2.camZ + p3.camZ) * 0.25f + depthBias
            output.add(
                Quad3D(
                    p0 = p0.screen,
                    p1 = p1.screen,
                    p2 = p2.screen,
                    p3 = p3.screen,
                    fillColor = shadeColor(baseColor, normal, emissive),
                    strokeColor = strokeColor,
                    strokeWidth = 1f,
                    depth = avgDepth
                )
            )
        }

        // Top face (4, 7, 6, 5) -> CCW in screen space when viewed from above
        emitFace(4, 7, 6, 5, topColor)
        // Front face (+Z): (3, 2, 6, 7)
        emitFace(3, 2, 6, 7, sideColor)
        // Back face (-Z): (1, 0, 4, 5)
        emitFace(1, 0, 4, 5, sideColor)
        // Right face (+X): (2, 1, 5, 6)
        emitFace(2, 1, 5, 6, sideColor)
        // Left face (-X): (0, 3, 7, 4)
        emitFace(0, 3, 7, 4, sideColor)
    }

    fun addFloorPad(
        output: MutableList<Quad3D>,
        centerX: Float,
        centerZ: Float,
        sizeX: Float,
        sizeZ: Float,
        y: Float = 0.01f,
        color: Color,
        strokeColor: Color? = null,
        depthBias: Float = 8f,
        camera: CameraState3D,
        width: Float,
        height: Float
    ) {
        val hx = sizeX * 0.5f
        val hz = sizeZ * 0.5f
        val p0 = project(Vec3(centerX - hx, y, centerZ - hz), camera, width, height)
        val p1 = project(Vec3(centerX - hx, y, centerZ + hz), camera, width, height)
        val p2 = project(Vec3(centerX + hx, y, centerZ + hz), camera, width, height)
        val p3 = project(Vec3(centerX + hx, y, centerZ - hz), camera, width, height)

        val avgDepth = (p0.camZ + p1.camZ + p2.camZ + p3.camZ) * 0.25f + depthBias
        output.add(
            Quad3D(
                p0 = p0.screen,
                p1 = p1.screen,
                p2 = p2.screen,
                p3 = p3.screen,
                fillColor = color,
                strokeColor = strokeColor,
                strokeWidth = 1.4f,
                depth = avgDepth
            )
        )
    }
}
