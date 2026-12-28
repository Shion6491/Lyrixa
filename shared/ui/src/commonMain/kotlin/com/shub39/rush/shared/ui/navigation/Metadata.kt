/*
 * Copyright (C) 2026  Shubham Gorai
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.shub39.rush.shared.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.navigation3.runtime.metadata
import androidx.navigation3.ui.NavDisplay

fun verticalTransitionMetadata(durationMillis: Int = 500): Map<String, Any> = metadata {
    put(NavDisplay.TransitionKey) {
        slideInVertically(
            initialOffsetY = { it },
            animationSpec = tween(durationMillis),
        ) togetherWith ExitTransition.KeepUntilTransitionsFinished
    }
    put(NavDisplay.PopTransitionKey) {
        EnterTransition.None togetherWith
            slideOutVertically(targetOffsetY = { it }, animationSpec = tween(durationMillis))
    }
    put(NavDisplay.PredictivePopTransitionKey) {
        EnterTransition.None togetherWith
            slideOutVertically(targetOffsetY = { it }, animationSpec = tween(durationMillis))
    }
}

fun horizontalTransitionMetadata(durationMillis: Int = 500): Map<String, Any> = metadata {
    put(NavDisplay.TransitionKey) {
        slideInHorizontally(
            initialOffsetX = { it },
            animationSpec = tween(durationMillis),
        ) togetherWith ExitTransition.KeepUntilTransitionsFinished
    }
    put(NavDisplay.PopTransitionKey) {
        EnterTransition.None togetherWith
            slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(durationMillis))
    }
    put(NavDisplay.PredictivePopTransitionKey) {
        EnterTransition.None togetherWith
            slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(durationMillis))
    }
}

/**
 * Experimental: the lyrics screen grows out of the artwork / mini player
 * area at the bottom, like Spotify's now-playing expansion, instead of
 * sliding up as a sheet. Scale + fade anchored to the bottom center,
 * combined with the shared artwork/title bounds.
 */
fun artworkExpandTransitionMetadata(durationMillis: Int = 550): Map<String, Any> = metadata {
    put(NavDisplay.TransitionKey) {
        (scaleIn(
            initialScale = 0.82f,
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.92f),
            animationSpec = tween(durationMillis),
        ) + fadeIn(animationSpec = tween(durationMillis)) +
            slideInVertically(
                initialOffsetY = { it / 6 },
                animationSpec = tween(durationMillis),
            )) togetherWith ExitTransition.KeepUntilTransitionsFinished
    }
    put(NavDisplay.PopTransitionKey) {
        EnterTransition.None togetherWith
            (scaleOut(
                targetScale = 0.82f,
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.92f),
                animationSpec = tween(durationMillis),
            ) + fadeOut(animationSpec = tween(durationMillis)) +
                slideOutVertically(
                    targetOffsetY = { it / 6 },
                    animationSpec = tween(durationMillis),
                ))
    }
    put(NavDisplay.PredictivePopTransitionKey) {
        EnterTransition.None togetherWith
            (scaleOut(
                targetScale = 0.82f,
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.92f),
                animationSpec = tween(durationMillis),
            ) + fadeOut(animationSpec = tween(durationMillis)) +
                slideOutVertically(
                    targetOffsetY = { it / 6 },
                    animationSpec = tween(durationMillis),
                ))
    }
}
