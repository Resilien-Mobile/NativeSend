package com.baidaidai.nativesend.ui.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

internal fun nativeSendForwardTransition(): ContentTransform = (
    slideInHorizontally(animationSpec = tween(durationMillis = 220)) { it / 8 } +
        fadeIn(animationSpec = tween(durationMillis = 180))
    ) togetherWith
    (
        slideOutHorizontally(animationSpec = tween(durationMillis = 220)) { -it / 10 } +
            fadeOut(animationSpec = tween(durationMillis = 140))
        )

internal fun nativeSendBackTransition(): ContentTransform = (
    slideInHorizontally(animationSpec = tween(durationMillis = 220)) { -it / 8 } +
        fadeIn(animationSpec = tween(durationMillis = 180))
    ) togetherWith
    (
        slideOutHorizontally(animationSpec = tween(durationMillis = 220)) { it / 10 } +
            fadeOut(animationSpec = tween(durationMillis = 140))
        )
