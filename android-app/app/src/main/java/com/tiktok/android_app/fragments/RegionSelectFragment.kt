package com.tiktok.android_app.fragments

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.tiktok.android_app.R
import com.tiktok.android_app.LightRegionSelectActivity

/**
 * Thin wrapper fragment that launches light theme region select Activity for result.
 */
class RegionSelectFragment : Fragment() {

    private var tvSelected: TextView? = null
    private var btnLaunch: Button? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_region_select, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        tvSelected = view.findViewById(R.id.region_selected_text)
        btnLaunch = view.findViewById(R.id.region_launch_button)

        btnLaunch?.setOnClickListener {
            launchRegionSelect()
        }

        // Auto-launch when fragment is first shown
        launchRegionSelect()
    }

    private fun launchRegionSelect() {
        // 使用浅色主题的地区选择页面
        val intent = Intent(requireContext(), LightRegionSelectActivity::class.java)
        startActivityForResult(intent, 2001)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 2001 && resultCode == Activity.RESULT_OK) {
            val location = data?.getStringExtra("location") ?: ""
            tvSelected?.text = location
            // propagate result to parent activity as well
            requireActivity().setResult(Activity.RESULT_OK, data)
            requireActivity().finish()
        }
    }
}

