package com.hdt.habittracker.ui.main

import android.view.LayoutInflater
import com.hdt.habittracker.base.BaseActivity
import com.hdt.habittracker.databinding.ActivityMainBinding

class MainActivity : BaseActivity<ActivityMainBinding>() {
    override fun inflateBinding(inflater: LayoutInflater) = ActivityMainBinding.inflate(inflater)
}
