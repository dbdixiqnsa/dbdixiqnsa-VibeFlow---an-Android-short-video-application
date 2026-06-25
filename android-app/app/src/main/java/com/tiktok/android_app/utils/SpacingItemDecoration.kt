package com.tiktok.android_app.utils

import android.graphics.Rect
import android.view.View
import androidx.recyclerview.widget.RecyclerView

class SpacingItemDecoration(
    private val spacing: Int,
    private val orientation: Int = RecyclerView.VERTICAL
) : RecyclerView.ItemDecoration() {

    override fun getItemOffsets(
        outRect: Rect,
        view: View,
        parent: RecyclerView,
        state: RecyclerView.State
    ) {
        val position = parent.getChildAdapterPosition(view)
        if (orientation == RecyclerView.VERTICAL) {
            outRect.bottom = spacing
            if (position == 0) {
                outRect.top = spacing
            }
            outRect.left = spacing
            outRect.right = spacing
        } else {
            outRect.right = spacing
            if (position == 0) {
                outRect.left = spacing
            }
            outRect.top = spacing / 2
            outRect.bottom = spacing / 2
        }
    }
}

