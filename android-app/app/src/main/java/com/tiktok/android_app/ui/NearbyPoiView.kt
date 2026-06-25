package com.tiktok.android_app.ui

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.fragments.PoiAdapter

class NearbyPoiView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : FrameLayout(context, attrs, defStyle) {

    private val recycler: RecyclerView
    private var currentAdapter: PoiAdapter? = null

    init {
        LayoutInflater.from(context).inflate(R.layout.view_nearby_poi, this, true)
        recycler = findViewById(R.id.nearby_poi_list)
        recycler.layoutManager = LinearLayoutManager(context)
        // default background is set in layout (white)
    }

    fun setItems(items: List<Pair<String, String>>, onClick: (String, String) -> Unit, selectable: Boolean = true): PoiAdapter {
        val adapter = PoiAdapter(items, onClick, selectable)
        recycler.adapter = adapter
        currentAdapter = adapter
        return adapter
    }

    /**
     * 设置适配器（用于管理选中状态）
     */
    fun setAdapter(adapter: PoiAdapter?) {
        recycler.adapter = adapter
        currentAdapter = adapter
    }

    /**
     * 获取当前适配器
     */
    fun getAdapter(): PoiAdapter? = currentAdapter
}

