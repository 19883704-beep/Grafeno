package com.example.ui.theme

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import com.example.core.model.AnimationCurvePreset
import com.example.core.model.MotionProfile
import com.example.core.model.TransitionStyle
import kotlin.math.roundToInt

/**
 * Centralized motion and transition engine driven by effective user settings:
 * (MotionProfile, TransitionStyle, AnimationCurvePreset, animationSpeedScale).
 */
object LumaTransitions {

    private fun isInstant(config: LumaVisualConfig): Boolean =
        config.motionProfile == MotionProfile.INSTANT || config.animationSpeedScale <= 0.01f

    private fun scaledDuration(baseMs: Int, config: LumaVisualConfig): Int {
        if (isInstant(config)) return 0
        val speed = config.animationSpeedScale.coerceIn(0.5f, 1.6f)
        val profileMultiplier = when (config.motionProfile) {
            MotionProfile.FLUID_120HZ -> 1.0f
            MotionProfile.REDUCED -> 0.78f
            MotionProfile.INSTANT -> 0f
        }
        return ((baseMs * profileMultiplier) / speed).roundToInt().coerceIn(40, 900)
    }

    private fun easingFor(curve: AnimationCurvePreset): Easing = when (curve) {
        AnimationCurvePreset.SPRING_ORGANIC -> FastOutSlowInEasing
        AnimationCurvePreset.EASE_CINEMATIC -> FastOutSlowInEasing
        AnimationCurvePreset.SNAPPY_LINEAR -> LinearOutSlowInEasing
    }

    fun floatSpec(
        config: LumaVisualConfig,
        baseMs: Int = 240,
        dampingRatio: Float = 0.78f,
        stiffness: Float = Spring.StiffnessMedium,
    ): FiniteAnimationSpec<Float> {
        if (isInstant(config)) return snap()
        return if (config.animationCurve == AnimationCurvePreset.SPRING_ORGANIC &&
            config.motionProfile == MotionProfile.FLUID_120HZ
        ) {
            spring(
                dampingRatio = dampingRatio,
                stiffness = (stiffness * config.animationSpeedScale).coerceIn(140f, 1200f),
            )
        } else {
            tween(
                durationMillis = scaledDuration(baseMs, config),
                easing = easingFor(config.animationCurve),
            )
        }
    }

    fun dpSpec(
        config: LumaVisualConfig,
        baseMs: Int = 240,
        dampingRatio: Float = 0.76f,
        stiffness: Float = 400f,
    ): FiniteAnimationSpec<Dp> {
        if (isInstant(config)) return snap()
        return if (config.animationCurve == AnimationCurvePreset.SPRING_ORGANIC &&
            config.motionProfile == MotionProfile.FLUID_120HZ
        ) {
            spring(
                dampingRatio = dampingRatio,
                stiffness = (stiffness * config.animationSpeedScale).coerceIn(140f, 1200f),
            )
        } else {
            tween(
                durationMillis = scaledDuration(baseMs, config),
                easing = easingFor(config.animationCurve),
            )
        }
    }

    fun colorSpec(config: LumaVisualConfig, baseMs: Int = 220): FiniteAnimationSpec<Color> {
        if (isInstant(config)) return snap()
        return if (config.animationCurve == AnimationCurvePreset.SPRING_ORGANIC &&
            config.motionProfile == MotionProfile.FLUID_120HZ
        ) {
            spring(stiffness = (Spring.StiffnessMedium * config.animationSpeedScale).coerceIn(160f, 1000f))
        } else {
            tween(
                durationMillis = scaledDuration(baseMs, config),
                easing = easingFor(config.animationCurve),
            )
        }
    }

    fun intOffsetSpec(
        config: LumaVisualConfig,
        baseMs: Int = 260,
        dampingRatio: Float = 0.84f,
        stiffness: Float = 380f,
    ): FiniteAnimationSpec<IntOffset> {
        if (isInstant(config)) return snap()
        return if (config.animationCurve == AnimationCurvePreset.SPRING_ORGANIC &&
            config.motionProfile == MotionProfile.FLUID_120HZ
        ) {
            spring(
                dampingRatio = dampingRatio,
                stiffness = (stiffness * config.animationSpeedScale).coerceIn(140f, 1000f),
            )
        } else {
            tween(
                durationMillis = scaledDuration(baseMs, config),
                easing = easingFor(config.animationCurve),
            )
        }
    }

    fun contentTransform(config: LumaVisualConfig): ContentTransform {
        if (isInstant(config)) {
            return fadeIn(snap()) togetherWith fadeOut(snap())
        }
        val fadeSpec = floatSpec(config, baseMs = 210)
        val offsetSpec = intOffsetSpec(config, baseMs = 250)
        return when (config.transitionStyle) {
            TransitionStyle.CINEMA_SPRING -> {
                (fadeIn(fadeSpec) + scaleIn(fadeSpec, initialScale = 0.96f) +
                    slideInVertically(offsetSpec) { it / 28 }) togetherWith
                    (fadeOut(fadeSpec) + scaleOut(fadeSpec, targetScale = 0.98f))
            }
            TransitionStyle.SILK_SLIDE -> {
                (fadeIn(fadeSpec) + slideInHorizontally(offsetSpec) { it / 16 }) togetherWith
                    (fadeOut(fadeSpec) + slideOutHorizontally(offsetSpec) { -it / 20 })
            }
            TransitionStyle.CROSSFADE_PURE -> {
                fadeIn(fadeSpec) togetherWith fadeOut(fadeSpec)
            }
            TransitionStyle.IRIS_SCALE -> {
                (fadeIn(fadeSpec) + scaleIn(fadeSpec, initialScale = 0.92f)) togetherWith
                    (fadeOut(fadeSpec) + scaleOut(fadeSpec, targetScale = 1.03f))
            }
        }
    }

    fun overlayEnter(config: LumaVisualConfig): EnterTransition {
        if (isInstant(config)) return fadeIn(snap())
        val fadeSpec = floatSpec(config, baseMs = 200)
        val offsetSpec = intOffsetSpec(config, baseMs = 240)
        return when (config.transitionStyle) {
            TransitionStyle.CROSSFADE_PURE -> fadeIn(fadeSpec)
            TransitionStyle.IRIS_SCALE -> fadeIn(fadeSpec) + scaleIn(fadeSpec, initialScale = 0.94f)
            TransitionStyle.SILK_SLIDE -> fadeIn(fadeSpec) + slideInHorizontally(offsetSpec) { it / 10 }
            TransitionStyle.CINEMA_SPRING -> fadeIn(fadeSpec) + slideInVertically(offsetSpec) { it / 12 }
        }
    }

    fun overlayExit(config: LumaVisualConfig): ExitTransition {
        if (isInstant(config)) return fadeOut(snap())
        val fadeSpec = floatSpec(config, baseMs = 170)
        val offsetSpec = intOffsetSpec(config, baseMs = 200)
        return when (config.transitionStyle) {
            TransitionStyle.CROSSFADE_PURE -> fadeOut(fadeSpec)
            TransitionStyle.IRIS_SCALE -> fadeOut(fadeSpec) + scaleOut(fadeSpec, targetScale = 0.95f)
            TransitionStyle.SILK_SLIDE -> fadeOut(fadeSpec) + slideOutHorizontally(offsetSpec) { it / 10 }
            TransitionStyle.CINEMA_SPRING -> fadeOut(fadeSpec) + slideOutVertically(offsetSpec) { it / 12 }
        }
    }

    fun navEnter(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        config: LumaVisualConfig,
    ): EnterTransition {
        if (isInstant(config)) return fadeIn(snap())
        val fadeSpec = floatSpec(config, baseMs = 230)
        val offsetSpec = intOffsetSpec(config, baseMs = 270)
        return when (config.transitionStyle) {
            TransitionStyle.CROSSFADE_PURE -> fadeIn(fadeSpec)
            TransitionStyle.IRIS_SCALE -> fadeIn(fadeSpec) + scaleIn(fadeSpec, initialScale = 0.94f)
            TransitionStyle.CINEMA_SPRING,
            TransitionStyle.SILK_SLIDE -> fadeIn(fadeSpec) + with(scope) {
                slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, offsetSpec)
            }
        }
    }

    fun navExit(
        @Suppress("UNUSED_PARAMETER") scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        config: LumaVisualConfig,
    ): ExitTransition {
        if (isInstant(config)) return fadeOut(snap())
        val fadeSpec = floatSpec(config, baseMs = 200)
        return when (config.transitionStyle) {
            TransitionStyle.IRIS_SCALE -> fadeOut(fadeSpec) + scaleOut(fadeSpec, targetScale = 0.97f)
            else -> fadeOut(fadeSpec)
        }
    }

    fun navPopEnter(
        @Suppress("UNUSED_PARAMETER") scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        config: LumaVisualConfig,
    ): EnterTransition {
        if (isInstant(config)) return fadeIn(snap())
        val fadeSpec = floatSpec(config, baseMs = 220)
        return when (config.transitionStyle) {
            TransitionStyle.IRIS_SCALE -> fadeIn(fadeSpec) + scaleIn(fadeSpec, initialScale = 0.97f)
            else -> fadeIn(fadeSpec)
        }
    }

    fun navPopExit(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        config: LumaVisualConfig,
    ): ExitTransition {
        if (isInstant(config)) return fadeOut(snap())
        val fadeSpec = floatSpec(config, baseMs = 220)
        val offsetSpec = intOffsetSpec(config, baseMs = 260)
        return when (config.transitionStyle) {
            TransitionStyle.CROSSFADE_PURE -> fadeOut(fadeSpec)
            TransitionStyle.IRIS_SCALE -> fadeOut(fadeSpec) + scaleOut(fadeSpec, targetScale = 0.94f)
            TransitionStyle.CINEMA_SPRING,
            TransitionStyle.SILK_SLIDE -> fadeOut(fadeSpec) + with(scope) {
                slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, offsetSpec)
            }
        }
    }
}
