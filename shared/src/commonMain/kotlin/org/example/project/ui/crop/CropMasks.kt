/*
 * The crop masks and their outlines are ported from ImageToolbox (DefaultOutlineProperties and
 * core/resources/shapes), Copyright (c) 2024-2026 T8RIN (Malik Mukhametzyanov), licensed under the
 * Apache License, Version 2.0 (http://www.apache.org/licenses/LICENSE-2.0). Changes: rewritten as
 * common Compose shapes (no android.graphics.Matrix), and the brand-logo and image masks left out.
 */
package org.example.project.ui.crop

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.graphics.shapes.RoundedPolygon
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * A shape the crop is cut to; what falls outside it is transparent in the result.
 *
 * [cornerShape] marks the two masks whose corners the radius slider sets (0–50 % of the shorter
 * side), as ImageToolbox's rounded and cut-corner crops do.
 */
internal data class CropMask(
    val id: String,
    val shape: Shape,
    val cornerShape: ((percent: Int) -> Shape)? = null,
) {
    /** The shape actually cut, with [cornerPercent] applied to the corner masks. */
    fun shapeFor(cornerPercent: Int): Shape = cornerShape?.invoke(cornerPercent) ?: shape

    val isRectangle: Boolean get() = id == RectMaskId
}

private const val RectMaskId = "rect"

/** The default radius of the rounded and cut-corner masks, ImageToolbox's 20 %. */
internal const val DefaultMaskCornerPercent = 20

internal val RectCropMask = CropMask(RectMaskId, RectangleShape)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal val CropMasks: List<CropMask> by lazy { listOf(
    RectCropMask,
    CropMask("rounded", RoundedCornerShape(DefaultMaskCornerPercent)) { RoundedCornerShape(it) },
    CropMask("cut", CutCornerShape(DefaultMaskCornerPercent)) { CutCornerShape(it) },
    CropMask("oval", OvalMaskShape),
    CropMask("squircle", SquircleMaskShape),
    CropMask("octagon", OctagonMaskShape),
    CropMask("pentagon", PentagonMaskShape),
    CropMask("clover", CloverMaskShape),
    CropMask("pill", PathDataShape(PillPathData)),
    CropMask("bookmark", PathDataShape(BookmarkPathData)),
    CropMask("burger", PathDataShape(BurgerPathData)),
    CropMask("shuriken", PathDataShape(ShurikenPathData)),
    CropMask("explosion", PathDataShape(ExplosionPathData)),
    CropMask("map", PathDataShape(MapPathData)),
    CropMask("material_star", MaterialStarMaskShape),
    CropMask("shield", PathDataShape(ShieldPathData)),
    CropMask("egg", PathDataShape(EggPathData)),
    CropMask("droplet", PathDataShape(DropletPathData)),
    CropMask("arrow", PathDataShape(ArrowPathData)),
    CropMask("heart", PathDataShape(HeartPathData)),
    CropMask("star", PathDataShape(StarPathData)),
) + listOf(
    MaterialShapes.Slanted,
    MaterialShapes.Arch,
    MaterialShapes.Fan,
    MaterialShapes.Arrow,
    MaterialShapes.SemiCircle,
    MaterialShapes.Triangle,
    MaterialShapes.Diamond,
    MaterialShapes.ClamShell,
    MaterialShapes.Gem,
    MaterialShapes.Sunny,
    MaterialShapes.VerySunny,
    MaterialShapes.Cookie4Sided,
    MaterialShapes.Cookie6Sided,
    MaterialShapes.Cookie9Sided,
    MaterialShapes.Cookie12Sided,
    MaterialShapes.Ghostish,
    MaterialShapes.Clover4Leaf,
    MaterialShapes.Clover8Leaf,
    MaterialShapes.Burst,
    MaterialShapes.SoftBurst,
    MaterialShapes.Boom,
    MaterialShapes.SoftBoom,
    MaterialShapes.Flower,
    MaterialShapes.Puffy,
    MaterialShapes.PuffyDiamond,
    MaterialShapes.PixelCircle,
    MaterialShapes.PixelTriangle,
    MaterialShapes.Bun,
    MaterialShapes.Heart,
).mapIndexed { index, polygon -> CropMask("material_$index", BoundsFittedShape(polygon.toPath())) } }

/** [shape] stretched over [rect], as a path in the same coordinates as [rect]. */
internal fun maskPath(shape: Shape, rect: Rect, density: Density): Path = Path().apply {
    addOutline(shape.createOutline(rect.size, LayoutDirection.Ltr, density))
    translate(rect.topLeft)
}

/** A shape drawn in a [baseWidth]×[baseHeight] box by [build], stretched to whatever size it fills. */
private class ScaledPathShape(
    private val baseWidth: Float,
    private val baseHeight: Float,
    private val build: Path.() -> Unit,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path().apply(build)
        path.transform(Matrix().apply { scale(size.width / baseWidth, size.height / baseHeight) })
        return Outline.Generic(path)
    }
}

/** An SVG path, its bounds stretched to whatever size it fills. */
private fun PathDataShape(pathData: String): Shape = BoundsFittedShape(PathParser().parsePathString(pathData).toPath())

/** The outline of a Material shape's polygon, from its cubic curves. */
private fun RoundedPolygon.toPath(): Path = Path().apply {
    cubics.forEachIndexed { index, cubic ->
        if (index == 0) moveTo(cubic.anchor0X, cubic.anchor0Y)
        cubicTo(cubic.control0X, cubic.control0Y, cubic.control1X, cubic.control1Y, cubic.anchor1X, cubic.anchor1Y)
    }
    close()
}

/** [source]'s bounds stretched to whatever size it fills. */
private class BoundsFittedShape(private val source: Path) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val bounds = source.getBounds()
        val path = Path().apply { addPath(source) }
        path.transform(
            Matrix().apply {
                scale(size.width / bounds.width, size.height / bounds.height)
                translate(-bounds.left, -bounds.top)
            },
        )
        return Outline.Generic(path)
    }
}

private val OvalMaskShape: Shape = ScaledPathShape(1000f, 1000f) {
    moveTo(1000f, 500f)
    cubicTo(1000f, 776.1424f, 776.1424f, 1000f, 500f, 1000f)
    cubicTo(223.8576f, 1000f, 0f, 776.1424f, 0f, 500f)
    cubicTo(0f, 223.8576f, 223.8576f, 0f, 500f, 0f)
    cubicTo(776.1424f, 0f, 1000f, 223.8576f, 1000f, 500f)
    close()
}

private val SquircleMaskShape: Shape = ScaledPathShape(1000f, 1000f) {
    moveTo(0f, 500f)
    cubicTo(0f, 88.25f, 88.25f, 0f, 500f, 0f)
    cubicTo(911.75f, 0f, 1000f, 88.25f, 1000f, 500f)
    cubicTo(1000f, 911.75f, 911.75f, 1000f, 500f, 1000f)
    cubicTo(88.25f, 1000f, 0f, 911.75f, 0f, 500f)
    close()
}

private val OctagonMaskShape: Shape = ScaledPathShape(1000f, 1000f) {
    moveTo(500f, 0f)
    lineTo(853.5534f, 146.4466f)
    lineTo(1000f, 500f)
    lineTo(853.5534f, 853.5534f)
    lineTo(500f, 1000f)
    lineTo(146.4466f, 853.5534f)
    lineTo(0f, 500f)
    lineTo(146.4466f, 146.4466f)
    close()
}

private val PentagonMaskShape: Shape = ScaledPathShape(1224.1858f, 1137.3882f) {
    moveTo(521.133f, 28.588f)
    cubicTo(575.7829f, -9.5293f, 648.4028f, -9.5293f, 703.0528f, 28.588f)
    lineTo(1156.1332f, 344.6029f)
    cubicTo(1214.148f, 385.0671f, 1238.4572f, 458.9902f, 1215.7808f, 525.9892f)
    lineTo(1045.41f, 1029.3625f)
    cubicTo(1023.5555f, 1093.9333f, 962.9716f, 1137.3882f, 894.8026f, 1137.3882f)
    lineTo(329.3832f, 1137.3882f)
    cubicTo(261.2142f, 1137.3882f, 200.6302f, 1093.9333f, 178.7757f, 1029.3625f)
    lineTo(8.405f, 525.9893f)
    cubicTo(-14.2714f, 458.9903f, 10.0377f, 385.0671f, 68.0526f, 344.6029f)
    close()
}

private val CloverMaskShape: Shape = ScaledPathShape(200f, 200f) {
    moveTo(12f, 100f)
    cubicTo(12f, 76f, 0f, 77.6142f, 0f, 50f)
    cubicTo(0f, 22.3858f, 22.3858f, 0f, 50f, 0f)
    cubicTo(77.6142f, 0f, 76f, 12f, 100f, 12f)
    cubicTo(124f, 12f, 122.3858f, 0f, 150f, 0f)
    cubicTo(177.6142f, 0f, 200f, 22.3858f, 200f, 50f)
    cubicTo(200f, 77.6142f, 188f, 76f, 188f, 100f)
    cubicTo(188f, 124f, 200f, 122.3858f, 200f, 150f)
    cubicTo(200f, 177.6142f, 177.6142f, 200f, 150f, 200f)
    cubicTo(122.3858f, 200f, 124f, 188f, 100f, 188f)
    cubicTo(76f, 188f, 77.6142f, 200f, 50f, 200f)
    cubicTo(22.3858f, 200f, 0f, 177.6142f, 0f, 150f)
    cubicTo(0f, 122.3858f, 12f, 124f, 12f, 100f)
    close()
}

private val MaterialStarMaskShape: Shape = ScaledPathShape(865.0807f, 865.0807f) {
    moveTo(403.3913f, 8.7356f)
    cubicTo(421.0787f, -2.9119f, 444.002f, -2.9119f, 461.6894f, 8.7356f)
    lineTo(518.743f, 46.3066f)
    cubicTo(528.2839f, 52.5895f, 539.5995f, 55.6215f, 551.0036f, 54.9508f)
    lineTo(619.1989f, 50.9402f)
    cubicTo(640.3404f, 49.6968f, 660.1926f, 61.1585f, 669.6865f, 80.0892f)
    lineTo(700.3109f, 141.1534f)
    cubicTo(705.4321f, 151.365f, 713.7157f, 159.6486f, 723.9273f, 164.7699f)
    lineTo(784.9915f, 195.3942f)
    cubicTo(803.9222f, 204.8881f, 815.3839f, 224.7403f, 814.1406f, 245.8818f)
    lineTo(810.1299f, 314.0771f)
    cubicTo(809.4593f, 325.4812f, 812.4913f, 336.7969f, 818.7742f, 346.3378f)
    lineTo(856.3451f, 403.3913f)
    cubicTo(867.9926f, 421.0787f, 867.9927f, 444.002f, 856.3452f, 461.6894f)
    lineTo(818.7742f, 518.743f)
    cubicTo(812.4913f, 528.2839f, 809.4593f, 539.5995f, 810.1299f, 551.0036f)
    lineTo(814.1406f, 619.1989f)
    cubicTo(815.3839f, 640.3404f, 803.9223f, 660.1926f, 784.9916f, 669.6865f)
    lineTo(723.9274f, 700.3109f)
    cubicTo(713.7158f, 705.4321f, 705.4321f, 713.7157f, 700.3109f, 723.9273f)
    lineTo(669.6866f, 784.9915f)
    cubicTo(660.1926f, 803.9222f, 640.3404f, 815.3839f, 619.1989f, 814.1406f)
    lineTo(551.0036f, 810.1299f)
    cubicTo(539.5995f, 809.4593f, 528.2839f, 812.4913f, 518.743f, 818.7742f)
    lineTo(461.6894f, 856.3451f)
    cubicTo(444.0021f, 867.9926f, 421.0787f, 867.9927f, 403.3914f, 856.3452f)
    lineTo(346.3378f, 818.7742f)
    cubicTo(336.7969f, 812.4913f, 325.4812f, 809.4593f, 314.0771f, 810.1299f)
    lineTo(245.8818f, 814.1406f)
    cubicTo(224.7404f, 815.3839f, 204.8882f, 803.9223f, 195.3942f, 784.9916f)
    lineTo(164.7699f, 723.9274f)
    cubicTo(159.6486f, 713.7158f, 151.365f, 705.4321f, 141.1534f, 700.3109f)
    lineTo(80.0892f, 669.6866f)
    cubicTo(61.1585f, 660.1926f, 49.6968f, 640.3404f, 50.9402f, 619.199f)
    lineTo(54.9508f, 551.0036f)
    cubicTo(55.6215f, 539.5995f, 52.5895f, 528.2839f, 46.3066f, 518.743f)
    lineTo(8.7356f, 461.6894f)
    cubicTo(-2.9119f, 444.0021f, -2.9119f, 421.0787f, 8.7356f, 403.3914f)
    lineTo(46.3066f, 346.3378f)
    cubicTo(52.5895f, 336.7969f, 55.6215f, 325.4813f, 54.9508f, 314.0771f)
    lineTo(50.9402f, 245.8818f)
    cubicTo(49.6968f, 224.7404f, 61.1585f, 204.8882f, 80.0892f, 195.3942f)
    lineTo(141.1534f, 164.7699f)
    cubicTo(151.365f, 159.6486f, 159.6486f, 151.365f, 164.7699f, 141.1534f)
    lineTo(195.3942f, 80.0892f)
    cubicTo(204.8882f, 61.1585f, 224.7403f, 49.6968f, 245.8818f, 50.9402f)
    lineTo(314.0771f, 54.9508f)
    cubicTo(325.4813f, 55.6215f, 336.7969f, 52.5895f, 346.3378f, 46.3066f)
    close()
}

// SVG outlines from ImageToolbox's core/resources/shapes and the cropper's Paths.
private const val PillPathData =
    "M48 20.4342C48 9.14772 38.8281 0 27.5193 0C21.8632 0 16.743 2.28863 13.036 5.98382L5.99744 13.1154C2.29384 16.814 0 21.9225 0 27.5658C0 38.8523 9.16854 48 20.4807 48C26.1368 48 31.257 45.7114 34.964 42.0162L42.0026 34.8846C45.7096 31.186 48 26.0775 48 20.4342Z"
private const val BookmarkPathData =
    "M10 0C4.47715 0 0 4.47715 0 10V44.3522C0 46.1924 0.832489 48.0327 4 47.9996C5.04582 47.9996 11.1957 46.5617 16.3492 45.3564C18.5872 44.833 20.6375 44.3535 22 44.0549C22.5203 43.9314 23 44.0549 23 44.0549C26.0208 44.6465 29.2917 45.4016 32.2846 46.0925C36.4967 47.0648 40.158 47.91 41.796 47.9935L42.0617 47.9925C45.2368 47.8668 46 46.0449 46 43.8424V10C46 4.47715 41.5228 0 36 0H10Z"
private const val BurgerPathData =
    "M0.369565 7.44186C0.369565 3.33212 3.67833 0 7.76087 0H43.6087C47.6912 0 51 3.33212 51 7.44186V8.55814C51 12.6679 47.6912 16 43.6087 16C47.6912 16 51 19.3321 51 23.4419V24.5581C51 28.6679 47.6912 32 43.6087 32H43.2391C47.3217 32 50.6304 35.3321 50.6304 39.4419V40.5581C50.6304 44.6679 47.3217 48 43.2391 48H7.3913C3.30876 48 0 44.6679 0 40.5581V39.4419C0 35.3321 3.30876 32 7.3913 32H7.76087C3.67833 32 0.369565 28.6679 0.369565 24.5581V23.4419C0.369565 19.3321 3.67833 16 7.76087 16C3.67833 16 0.369565 12.6679 0.369565 8.55814V7.44186Z"
private const val ShurikenPathData =
    "M46.1183 46.1349C46.1183 46.1349 44.5771 44.149 46.1183 41.3152 55.7085 25.337 50.6851 6.5989 50.6851 6.5989L46.1183 9.8651C46.1183 9.8651 44.0233 11.2763 41.4317 9.8651 25.4025.2998 6.599 5.3129 6.599 5.3129L9.8756 9.8651C9.8756 9.8651 11.5539 11.5722 9.8756 14.6905 9.8185 14.7929 9.7729 14.8783 9.7215 14.9579.3483 30.8736 5.3146 49.4011 5.3146 49.4011L9.8813 46.1349C9.8813 46.1349 11.8621 44.6668 14.5622 46.1349 30.5971 55.7002 49.395 50.6871 49.395 50.6871L46.1183 46.1349Z"
private const val ExplosionPathData =
    "M24.3629 0.130582C24.0071 -0.0526879 23.5886 -0.0422153 23.2434 0.156763C21.2763 1.29304 14.6586 5.04745 13.1833 5.04745C11.9748 5.04745 6.27256 2.52356 2.91398 0.984095C1.97755 0.55472 0.988809 1.45012 1.31839 2.42407C2.57394 6.1523 4.68221 12.6505 4.30554 13.2684C3.84518 14.0224 0.873717 21.6936 0.0890009 23.7357C-0.0313222 24.0499 -0.0103964 24.3955 0.146547 24.6992C1.13529 26.579 4.72929 33.5695 4.44156 35.1299C4.20614 36.4023 2.04556 42.0941 0.790014 45.3406C0.434276 46.2622 1.3027 47.1785 2.23912 46.8801C5.82789 45.7386 12.3463 43.686 12.9217 43.686C13.6227 43.686 21.925 47.0791 23.9601 47.9116C24.2478 48.0321 24.5669 48.0268 24.8546 47.9116C26.9211 47.0476 35.4745 43.487 35.8302 43.487C36.1179 43.487 41.7417 45.6286 44.9381 46.8591C45.8379 47.2047 46.743 46.3774 46.4866 45.4506C45.5554 42.0994 43.9285 36.1143 43.9756 35.3969C44.0331 34.5225 47.1458 26.223 47.9358 24.1284C48.0508 23.8247 48.0352 23.4844 47.8887 23.1912C46.9784 21.3689 43.6512 14.5984 43.7088 12.8704C43.7558 11.5038 45.6653 5.93238 46.8738 2.53403C47.2243 1.54961 46.2094 0.633265 45.2625 1.08358C41.7731 2.75396 35.9348 5.51871 35.4221 5.51871C34.7891 5.51871 26.6072 1.29827 24.3629 0.130582Z"
private const val MapPathData =
    "M25.0702 4.38833C28.2859 2.26692 31.4412 0.185367 35.9294 0.00690002C41.3166 -0.204493 48 4.51158 48 4.51158L47.914 43.5389C41.8695 39.5777 37.3361 38.7019 34.1848 38.9888C29.4365 39.4182 26.0316 41.6001 22.7395 43.7097C19.4728 45.803 16.3173 47.8251 12.0706 47.9931C6.68339 48.2045 0 43.4884 0 43.4884V4.80351C5.84797 8.59348 10.4858 9.24276 13.8152 9.01123C18.563 8.68117 21.847 6.51473 25.0702 4.38833Z"
private const val ShieldPathData =
    "M22.8468 0.551384C24.8376 2.58461 34.1326 7.39938 41.7392 9.94215C42.1061 10.0645 42.4253 10.2994 42.6515 10.6135C42.8778 10.9276 42.9997 11.305 43 11.6923C43 32.5957 39.9697 42.7864 22.0137 47.9286C21.6828 48.0238 21.3319 48.0238 21.0011 47.9286C3.14341 42.8184 1.89533e-09 32.2757 1.89533e-09 12.0123C-1.82005e-05 11.6104 0.131069 11.2195 0.373309 10.8992C0.615549 10.5788 0.955673 10.3465 1.34191 10.2375C8.26315 8.39719 14.7081 5.08702 20.2392 0.531692C20.5968 0.202432 21.0611 0.0136179 21.5467 0C21.789 0.00155783 22.0286 0.051074 22.2517 0.145701C22.4748 0.240328 22.6771 0.378198 22.8468 0.551384Z"
private const val EggPathData =
    "M37 29.0542C36.8496 35.2815 34.6566 40.4326 29.781 44.0763C24.0677 48.3452 17.7493 49.1448 11.1127 46.4063C6.52734 44.5131 3.32181 41.1353 1.35268 36.5987C0.595451 34.8535 0.132022 32.9832 0.0428338 31.0619C-0.236972 25.0372 0.852523 19.2731 3.35679 13.7856C5.28745 9.55367 7.91064 5.81135 11.3033 2.65723C13.3004 0.799282 15.7172 0.0455345 18.4891 0.00150717C22.8523 -0.0689365 25.743 2.33848 28.263 5.43624C30.0888 7.67987 31.7082 10.0732 32.997 12.6972C35.0484 16.871 36.346 21.2403 36.7639 25.8755C36.8636 26.9849 36.93 28.0962 37 29.056V29.0542Z"
private const val DropletPathData =
    "M24 0C10.7452 0 0 10.7452 0 24C0 24.2317 0.00328295 24.4626 0.00980488 24.6927C0.00329738 24.8032 0 24.9144 0 25.0264V42.3896C0 45.4881 2.51186 48 5.61039 48H23.2847C23.3623 48 23.4396 47.9984 23.5167 47.9952C23.6774 47.9984 23.8385 48 24 48C37.2548 48 48 37.2548 48 24C48 10.7452 37.2548 0 24 0Z"
private const val ArrowPathData =
    "M0.00127574 36.4191C0.00127574 42.8145 5.14768 48 11.4949 48C13.2236 48 14.863 47.6147 16.3341 46.9262C16.3341 46.9262 16.343 46.9223 16.3583 46.9146C16.496 46.8491 16.6337 46.7823 16.7676 46.7117C18.1252 46.0476 22.3143 44.0656 24.2634 43.9205C26.6065 43.7458 30.7293 45.0136 30.7293 45.0136L34.1891 46.6885C34.4147 46.808 34.6455 46.9185 34.88 47.0225L34.8915 47.0289H34.8953C35.8655 47.4579 36.9057 47.7559 37.9944 47.9011H37.997L38.0033 47.9024C38.2914 47.9409 38.5834 47.9679 38.8778 47.9833H38.8855C39.0907 47.9949 39.2973 48 39.5063 48C45.8536 48 51 42.8145 51 36.4191V36.3703C51 34.1995 50.4059 32.1687 49.3746 30.4321L35.905 6.40702C34.0195 2.6088 30.1225 1.30422e-06 25.6198 1.30422e-06C21.1172 1.30422e-06 17.2214 2.6088 15.3347 6.40702L1.88672 30.0133C1.63175 30.4051 1.39846 30.8123 1.19067 31.2349L1.18557 31.2439C0.427059 32.7904 -3.11934e-07 34.5296 -3.11934e-07 36.3703V36.4191H0.00127574Z"
private const val HeartPathData =
    "M12 21.35L10.55 20.03C5.4 15.36 2 12.28 2 8.5C2 5.42 4.42 3 7.5 3C9.24 3 10.91 3.81 12 5.09C13.09 3.81 14.76 3 16.5 3C19.58 3 22 5.42 22 8.5C22 12.28 18.6 15.36 13.45 20.04L12 21.35Z"
private const val StarPathData =
    "M12 17.27L18.18 21L16.54 13.97L22 9.24L14.81 8.63L12 2L9.19 8.63L2 9.24L7.46 13.97L5.82 21Z"
