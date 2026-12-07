package com.ta.konstruksi.presentation.ui.component

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.ta.konstruksi.presentation.ui.theme.Navy

/**
 * PullToRefreshBox dengan indikator yang mengikuti palet aplikasi (lingkaran putih, putaran Navy).
 * Bawaan Material 3 memakai `surfaceContainerHigh` (ungu/merah muda) yang tidak ada di palet kita.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPullToRefreshBox(
    isRefreshing: Boolean,
    isOnline: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val state = rememberPullToRefreshState()
    val showRefreshing = isOnline && isRefreshing
    PullToRefreshBox(
        isRefreshing = showRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        indicator = {
            if (isOnline) {
                PullToRefreshDefaults.Indicator(
                    state = state,
                    isRefreshing = showRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = Color.White,
                    color = Navy
                )
            }
        },
        content = content
    )
}
