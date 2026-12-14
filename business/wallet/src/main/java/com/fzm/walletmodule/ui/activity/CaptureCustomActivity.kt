package com.fzm.walletmodule.ui.activity

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.TextUtils
import android.view.View
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.alibaba.android.arouter.facade.annotation.Autowired
import com.alibaba.android.arouter.facade.annotation.Route
import com.alibaba.android.arouter.launcher.ARouter
import com.fzm.wallet.sdk.RouterPath
import com.fzm.wallet.sdk.base.LIVE_KEY_FROM
import com.fzm.wallet.sdk.base.LIVE_KEY_SCAN
import com.fzm.wallet.sdk.base.LIVE_KEY_SCAN_EX
import com.fzm.walletmodule.R
import com.fzm.walletmodule.ui.base.BaseActivity
import com.fzm.walletmodule.utils.ToastUtils
import com.google.zxing.Result
import com.jeremyliao.liveeventbus.LiveEventBus
import com.king.zxing.CameraScan
import com.king.zxing.DecodeConfig
import com.king.zxing.DecodeFormatManager
import com.king.zxing.DefaultCameraScan
import com.king.zxing.analyze.MultiFormatAnalyzer
import com.king.zxing.config.ResolutionCameraConfig
import com.king.zxing.util.CodeUtils
import com.permissionx.guolindev.PermissionX
import kotlinx.android.synthetic.main.activity_capture_custom.my_toolbar
import kotlinx.android.synthetic.main.activity_capture_custom.tv_picture
import kotlinx.android.synthetic.main.include_scan.previewView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


@Route(path = RouterPath.WALLET_CAPTURE)
class CaptureCustomActivity : BaseActivity(),
    CameraScan.OnScanResultCallback {
    private var mCameraScan: CameraScan? = null

    @JvmField
    @Autowired(name = LIVE_KEY_FROM)
    var liveKeyFrom: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        mCustomToobar = true
        mStatusColor = Color.TRANSPARENT
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_capture_custom)
        ARouter.getInstance().inject(this)
        initMyToolbar()
        //扫码需要相机权限，进入扫码页时按需申请
        initCameraPermission()
        initListener()
    }

    //相机权限未授予时现场申请，授予后再初始化扫码
    private fun initCameraPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            initScanUI()
        } else {
            PermissionX.init(this)
                .permissions(Manifest.permission.CAMERA)
                .onExplainRequestReason { scope, deniedList ->
                    scope.showRequestReasonDialog(
                        deniedList,
                        getString(R.string.scan_camera_permission_tip),
                        getString(R.string.ok),
                        getString(R.string.cancel)
                    )
                }
                .onForwardToSettings { scope, deniedList ->
                    scope.showForwardToSettingsDialog(
                        deniedList,
                        getString(R.string.scan_camera_permission_forward),
                        getString(R.string.ok),
                        getString(R.string.cancel)
                    )
                }
                .request { allGranted, _, _ ->
                    if (allGranted) {
                        initScanUI()
                    } else {
                        ToastUtils.show(
                            this,
                            getString(R.string.scan_camera_permission_denied)
                        )
                        finish()
                    }
                }
        }
    }

    override fun initListener() {
        super.initListener()
        tv_picture.setOnClickListener {
            startPhotoCode()
        }
    }

    private fun initScanUI() {
        setCaptureHelper()
    }

    private fun setCaptureHelper() {
        //初始化解码配置
        val decodeConfig = DecodeConfig()
        decodeConfig.setHints(DecodeFormatManager.QR_CODE_HINTS).isFullAreaScan =
            true //设置是否全区域识别，默认false


        mCameraScan = DefaultCameraScan(this, previewView)
        mCameraScan!!.setOnScanResultCallback(this)
            .setAnalyzer(MultiFormatAnalyzer(decodeConfig))
            .setVibrate(true)
            .setCameraConfig(
                ResolutionCameraConfig(
                    this,
                    ResolutionCameraConfig.IMAGE_QUALITY_720P
                )
            )
            .startCamera()
    }

    private fun initMyToolbar() {
        setSupportActionBar(my_toolbar)
        val actionBar = supportActionBar
        if (actionBar != null) {
            actionBar.setDisplayShowHomeEnabled(true)
            actionBar.setDisplayHomeAsUpEnabled(true)
            actionBar.setDisplayUseLogoEnabled(false)
            actionBar.setHomeAsUpIndicator(R.drawable.ic_back_white)
        }
        my_toolbar.setNavigationOnClickListener { finish() }
    }

    private fun startPhotoCode() {
        //相册选图按需申请媒体读取权限，Android13及以上为READ_MEDIA_IMAGES
        val imagePermission =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_IMAGES
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }
        if (ContextCompat.checkSelfPermission(this, imagePermission)
            == PackageManager.PERMISSION_GRANTED
        ) {
            openPhotoPicker()
        } else {
            PermissionX.init(this)
                .permissions(imagePermission)
                .request { _, _, _ ->
                    //选中的图片系统也会单独授权，未授予媒体权限时仍可尝试打开相册
                    openPhotoPicker()
                }
        }
    }

    private fun openPhotoPicker() {
        val pickIntent = Intent(
            Intent.ACTION_PICK,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        )
        pickIntent.setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
        startActivityForResult(pickIntent, REQUEST_IMAGE)
    }


    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == RESULT_OK && data != null) {
            when (requestCode) {
                REQUEST_IMAGE -> parsePhoto(data)
            }

        }
    }


    //解析相册二维码结果
    private fun parsePhoto(data: Intent) {
        val bitmap = MediaStore.Images.Media.getBitmap(contentResolver, data.data)
        //异步解析
        lifecycleScope.launch(Dispatchers.IO) {
            val result = CodeUtils.parseCode(bitmap)
            withContext(Dispatchers.Main) {
                if (TextUtils.isEmpty(result)) {
                    ToastUtils.show(this@CaptureCustomActivity, getString(R.string.config_code))
                } else {
                    post(result)
                    finish()
                }
            }
        }

    }

    //重启当前activity
    private fun reStartActivity() {
        val intent = intent
        finish()
        startActivity(intent)
    }


    private fun post(result: String) {
        LiveEventBus.get<String>(liveKeyFrom ?: LIVE_KEY_SCAN).post(result)
    }


    companion object {
        val REQUEST_IMAGE = 112
    }

    override fun onScanResultCallback(result: Result): Boolean {
        post(result.text)
        return false
    }
}