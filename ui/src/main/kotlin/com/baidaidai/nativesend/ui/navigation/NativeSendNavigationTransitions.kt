package com.baidaidai.nativesend.ui.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

// 前进导航动画
/**
 * 创建进入新目的地时的横向滑动与淡入淡出组合动画。
 *
 * @return 用于 NavDisplay 正向切换的内容进出动画组合。
 */
fun nativeSendForwardTransition(): ContentTransform = (
    slideInHorizontally(animationSpec = tween(durationMillis = 220)) {

        it / 8

    } +
        fadeIn(animationSpec = tween(durationMillis = 180))
    ) togetherWith
    (
        slideOutHorizontally(animationSpec = tween(durationMillis = 220)) {

            -it / 10

        } +
            fadeOut(animationSpec = tween(durationMillis = 140))
        )

// 返回导航动画
/**
 * 创建返回上一目的地时的反向滑动与淡入淡出组合动画。
 *
 * @return 用于返回与预测返回的内容进出动画组合。
 */
fun nativeSendBackTransition(): ContentTransform = (
    slideInHorizontally(animationSpec = tween(durationMillis = 220)) {

        -it / 8

    } +
        fadeIn(animationSpec = tween(durationMillis = 180))
    ) togetherWith
    (
        slideOutHorizontally(animationSpec = tween(durationMillis = 220)) {

            it / 10

        } +
            fadeOut(animationSpec = tween(durationMillis = 140))
        )
