package com.fzm.walletdemo.ui.activity

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.alibaba.android.arouter.facade.annotation.Route
import com.alibaba.android.arouter.launcher.ARouter
import com.fzm.wallet.sdk.RouterPath
import com.fzm.wallet.sdk.utils.LocalManageUtil
import com.fzm.walletdemo.R
import com.fzm.walletmodule.ui.base.BaseActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@Route(path = RouterPath.APP_SPLASH)
class SplashActivity : BaseActivity() {

    //private var regionJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        mCustomToobar = true
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        //权限改为按需申请：如扫码时在扫码页申请相机权限，启动时不再统一申请
        gotoMain()
    }

    private fun gotoMain() {
        lifecycleScope.launch {
            ARouter.getInstance().build(RouterPath.APP_MAIN).navigation()
            finish()
        }
    }

}