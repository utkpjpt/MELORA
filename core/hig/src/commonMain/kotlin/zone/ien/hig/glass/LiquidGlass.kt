package zone.ien.hig.glass

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melora.music.designsystem.MeloraDesignTokens
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow

/** Tunable liquid-glass material shared by the KMP clients. */
@Immutable
data class LiquidGlassMaterial(
    val tint: Color,
    val blurRadius: Dp = 2.dp,
    val saturation: Float = 1.6f,
    val refractionHeight: Dp = 19.2.dp,
    val refractionAmount: Dp = 28.8.dp,
    val highlightAlpha: Float = 0.38f,
    val shadowAlpha: Float = 0.28f,
    val depthEffect: Boolean = false,
    val chromaticAberration: Boolean = false,
)

object LiquidGlassMaterials {
    val SidePanel = LiquidGlassMaterial(
        tint = Color.Black.copy(alpha = MeloraDesignTokens.Glass.SidePanelTintOpacity),
        blurRadius = MeloraDesignTokens.Glass.SidePanelBlurDp.dp,
        saturation = MeloraDesignTokens.Glass.SidePanelSaturation,
        refractionHeight = (MeloraDesignTokens.Glass.SidePanelLensHeight * MeloraDesignTokens.Glass.MaxLensDp).dp,
        refractionAmount = (MeloraDesignTokens.Glass.SidePanelLensAmount * MeloraDesignTokens.Glass.MaxLensDp).dp,
        highlightAlpha = MeloraDesignTokens.Glass.SidePanelHighlightOpacity,
        shadowAlpha = 0.3f,
    )

    val SelectedTab = LiquidGlassMaterial(
        tint = Color(0xFF333333).copy(alpha = MeloraDesignTokens.Glass.DarkSelectedPuckOpacity),
        blurRadius = 2.dp,
        saturation = 1f,
        refractionHeight = 32.dp,
        refractionAmount = 28.dp,
        highlightAlpha = 0f,
        shadowAlpha = 0.35f,
        chromaticAberration = true,
    )

    val MiniPlayer = LiquidGlassMaterial(
        tint = Color.White.copy(alpha = MeloraDesignTokens.Glass.DarkSurfaceLift),
        blurRadius = MeloraDesignTokens.Glass.MiniPlayerBlurDp.dp,
        saturation = MeloraDesignTokens.Glass.MiniPlayerSaturation,
        refractionHeight = (MeloraDesignTokens.Glass.MiniPlayerLensHeight * MeloraDesignTokens.Glass.MaxLensDp).dp,
        refractionAmount = (MeloraDesignTokens.Glass.MiniPlayerLensAmount * MeloraDesignTokens.Glass.MaxLensDp).dp,
        highlightAlpha = MeloraDesignTokens.Glass.MiniPlayerHighlightOpacity,
        shadowAlpha = 0.32f,
    )
}

/** Draws a live, refractive glass surface over [backdrop]. */
fun Modifier.liquidGlass(
    backdrop: LayerBackdrop,
    shape: Shape,
    material: LiquidGlassMaterial = LiquidGlassMaterials.SidePanel,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        colorControls(saturation = material.saturation)
        blur(material.blurRadius.toPx())
        lens(
            refractionHeight = material.refractionHeight.toPx(),
            refractionAmount = material.refractionAmount.toPx(),
            depthEffect = material.depthEffect,
            chromaticAberration = material.chromaticAberration,
        )
    },
    highlight = if (material.highlightAlpha <= 0f) null else {
        {
            Highlight(
                width = 0.7.dp,
                blurRadius = 0.45.dp,
                alpha = material.highlightAlpha,
                style = HighlightStyle.Default(angle = 135f),
            )
        }
    },
    shadow = {
        Shadow(radius = 24.dp, offset = androidx.compose.ui.unit.DpOffset(0.dp, 8.dp), alpha = material.shadowAlpha)
    },
    onDrawSurface = { drawRect(material.tint) },
)
