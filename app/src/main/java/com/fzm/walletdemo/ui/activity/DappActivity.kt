package com.fzm.walletdemo.ui.activity

import android.app.Dialog
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Observer
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.alibaba.android.arouter.facade.annotation.Autowired
import com.alibaba.android.arouter.facade.annotation.Route
import com.alibaba.android.arouter.launcher.ARouter
import com.fzm.wallet.sdk.RouterPath
import com.fzm.wallet.sdk.RouterPath.PARAM_CHAIN_ID
import com.fzm.wallet.sdk.RouterPath.PARAM_FEE_POSITION
import com.fzm.wallet.sdk.RouterPath.PARAM_GAS
import com.fzm.wallet.sdk.RouterPath.PARAM_GAS_PRICE
import com.fzm.wallet.sdk.RouterPath.PARAM_ORIG_GAS
import com.fzm.wallet.sdk.RouterPath.PARAM_ORIG_GAS_PRICE
import com.fzm.wallet.sdk.base.COLLECT_URL_KEY
import com.fzm.wallet.sdk.base.FEE_CUSTOM_POSITION
import com.fzm.wallet.sdk.base.LIVE_KEY_FEE
import com.fzm.wallet.sdk.base.MyWallet
import com.fzm.wallet.sdk.bean.ExploreBean
import com.fzm.wallet.sdk.databinding.DialogPwdBinding
import com.fzm.wallet.sdk.db.entity.PWallet
import com.fzm.wallet.sdk.ext.toPlainStr
import com.fzm.wallet.sdk.net.walletQualifier
import com.fzm.wallet.sdk.repo.WalletRepository
import com.fzm.wallet.sdk.utils.AESForPayUtil
import com.fzm.wallet.sdk.utils.GoWallet
import com.fzm.wallet.sdk.utils.StatusBarUtil
import com.fzm.walletdemo.BuildConfig
import com.fzm.walletdemo.R
import com.fzm.walletdemo.databinding.ActivityDappBinding
import com.fzm.walletdemo.databinding.DialogDappBottomBinding
import com.fzm.walletdemo.databinding.DialogDappWalletsBinding
import com.fzm.walletdemo.meta.WalletSigner
import com.fzm.walletdemo.meta.Web3Interface
import com.fzm.walletdemo.meta.Web3InterfaceListener
import com.fzm.walletdemo.ui.JsApi
import com.fzm.walletdemo.ui.JsWCApi
import com.fzm.walletdemo.wcv2.CreateTran
import com.fzm.walletdemo.web3.URLLoadInterface
import com.fzm.walletdemo.web3.Web3ViewClient
import com.fzm.walletdemo.web3.bean.Address
import com.fzm.walletdemo.web3.bean.Web3Call
import com.fzm.walletdemo.web3.bean.Web3Transaction
import com.fzm.walletdemo.web3.listener.JsListener
import com.fzm.walletmodule.base.Constants
import com.fzm.walletmodule.bean.DGear
import com.fzm.walletmodule.ui.widget.configWindow
import com.fzm.walletmodule.utils.ClipboardUtils
import com.fzm.walletmodule.utils.FingerManager
import com.fzm.walletmodule.utils.PreferencesUtils
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import com.jeremyliao.liveeventbus.LiveEventBus
import com.tencent.soter.wrapper.SoterWrapperApi
import com.tencent.soter.wrapper.wrap_callback.SoterProcessAuthenticationResult
import com.zhy.adapter.recyclerview.CommonAdapter
import com.zhy.adapter.recyclerview.base.ViewHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.jetbrains.anko.toast
import org.json.JSONArray
import org.json.JSONObject
import org.koin.android.ext.android.inject
import org.litepal.LitePal
import org.litepal.extension.find
import org.web3j.abi.FunctionEncoder
import org.web3j.abi.FunctionReturnDecoder
import org.web3j.abi.TypeReference
import org.web3j.abi.datatypes.Function
import org.web3j.abi.datatypes.Utf8String
import org.web3j.crypto.Credentials
import org.web3j.crypto.Sign
import org.web3j.crypto.StructuredDataEncoder
import org.web3j.protocol.Web3j
import org.web3j.protocol.core.DefaultBlockParameterName
import org.web3j.protocol.core.methods.request.Transaction
import org.web3j.protocol.http.HttpService
import org.web3j.utils.Numeric
import timber.log.Timber
import wallet.core.jni.Curve
import wallet.core.jni.Hash
import wallet.core.jni.PrivateKey
import walletapi.Walletapi
import wendu.dsbridge.DWebView
import java.io.IOException
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import kotlin.concurrent.thread
import kotlin.math.pow


@Route(path = RouterPath.APP_DAPP)
class DappActivity : AppCompatActivity() {

    private val binding by lazy { ActivityDappBinding.inflate(layoutInflater) }

    @JvmField
    @Autowired
    var name: String? = null

    @JvmField
    @Autowired
    var icon: String? = null

    @JvmField
    @Autowired(name = RouterPath.PARAM_URL)
    var url: String? = null


    private var address = Address.EMPTY
    private var nodeUrl = GoWallet.WEB3_BNB
    private var chainId: Long = 0L
    private var initChainId: Long = 0L

    private var feePosition = 2

    //private var feePosition = 0
    private lateinit var cGas: BigInteger

    //原始gas
    private lateinit var origGas: BigInteger
    private lateinit var origGasPirce: BigInteger
    private lateinit var cGasPrice: BigInteger
    private var dGas: Double = 0.0
    private var tvFee: TextView? = null
    private var tvWCFee: TextView? = null
    private var tvLevel: TextView? = null
    private var chainName: String? = ""
    private var currentAddress = ""
    private var urlTitle: String? = ""

    private val walletRepository: WalletRepository by inject(walletQualifier)
    private val loading by lazy {
        val view =
            LayoutInflater.from(this).inflate(com.fzm.walletmodule.R.layout.dialog_loading, null)
        return@lazy AlertDialog.Builder(this).setView(view).create().apply {
            window?.setBackgroundDrawableResource(android.R.color.transparent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        initData()
        ARouter.getInstance().inject(this)
        initObserve()
        configChainNet()
        initChainId = chainId
        chainName = GoWallet.CHAIN_ID_MAPS_L[chainId]
        doBar()
        initWebView()
        url?.let {
            binding.webDapp.loadUrl(it)
        }

    }

    private val mAppList: MutableList<ExploreBean.AppsBean> = ArrayList()
    private fun initData() {
        val testurl = PreferencesUtils.getString(this, COLLECT_URL_KEY)
        if (!TextUtils.isEmpty(testurl)) {
            val appList =
                Gson().fromJson<List<ExploreBean.AppsBean>>(
                    testurl,
                    object : TypeToken<List<ExploreBean.AppsBean?>?>() {}.type
                )
            mAppList.clear()
            mAppList.addAll(appList)
        }
    }

    private fun initObserve() {
        LiveEventBus.get<DGear>(LIVE_KEY_FEE).observe(this, Observer { dGear ->
            feePosition = dGear.position
            cGas = dGear.gas
            cGasPrice = dGear.gasPrice
            showGasUI(cGasPrice.toLong(), cGas.toLong(), chainName)
            setLevel(tvLevel)
            //cache
            Constants.setGear(dGear)
        })
    }

    private fun setLevel(tvLevel: TextView?) {
        val level = when (feePosition) {
            0 -> getString(R.string.high_str)
            1 -> getString(R.string.standard_str)
            2 -> getString(R.string.low_str)
            FEE_CUSTOM_POSITION -> getString(R.string.custom_str)
            else -> getString(R.string.low_str)
        }
        tvLevel?.text = level
    }

    private fun configChainNet() {
        //默认使用 BTY 链（2999），DApp 需要时通过 wallet_switchEthereumChain 切换
        chainId = GoWallet.CHAIN_ID_BTY_L
        chainName = GoWallet.CHAIN_ID_MAPS_L[chainId]
        nodeUrl = GoWallet.getWeb3UrlL(chainId)
        val addrChain = GoWallet.CHAIN_ID_MAPS_ADDR[chainId]
        val addr = addrChain?.let { GoWallet.getChain(it)?.address }
        addr?.let {
            currentAddress = it
            address = Address(it)
        }
    }

    private fun doBar() {
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressed() }
        val view = (findViewById<View>(android.R.id.content) as ViewGroup).getChildAt(0)
        view.fitsSystemWindows = true
        StatusBarUtil.StatusBarLightMode(this)

        binding.ivMenu.setOnClickListener {
            showBottomDialog()
        }
    }

    override fun onTitleChanged(title: CharSequence?, color: Int) {
        super.onTitleChanged(title, color)
        binding.toolbar.title = ""
    }


    override fun onBackPressed() {
        if (binding.webDapp.canGoBack()) {
            binding.webDapp.goBack()
        } else {
            super.onBackPressed()
        }

    }


    private fun initWebView() {
        DWebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        binding.webDapp.addJavascriptObject(JsApi(binding.webDapp, this), null)
        binding.webDapp.addJavascriptInterface(JsWCApi(binding.webDapp, this, jsListener), "alpha")
        //注入 EIP-1193 Provider 的原生桥（window.ethereum => AndroidHost.callNative）
        binding.webDapp.addJavascriptInterface(
            Web3Interface(this, binding.webDapp, web3InterfaceListener), "AndroidHost"
        )
        binding.webDapp.settings.javaScriptEnabled = true
        binding.webDapp.settings.domStorageEnabled = true
        //解决http图片不显示
        binding.webDapp.settings.blockNetworkImage = false
        val userAgentString = binding.webDapp.settings.userAgentString
        val resultAgent = "$userAgentString;wallet;1.0"
        binding.webDapp.settings.userAgentString = resultAgent
        //https://www.cnblogs.com/ufreedom/p/4229590.html
        //禁用_blank打开新窗口，解决打开外部超链接失效问题
        binding.webDapp.settings.setSupportMultipleWindows(false)
        setupWeb3(chainId, nodeUrl, address)

    }


    /**
     * android 5.0(含) 以上开启图片选择（原生）
     *
     * 可以自己改图片选择框架。
     */
    private fun onenFileChooseImpleForAndroid(filePathCallback: ValueCallback<Array<Uri>>) {
        mUploadMessageForAndroid5 = filePathCallback
        val contentSelectionIntent = Intent(Intent.ACTION_GET_CONTENT)
        contentSelectionIntent.addCategory(Intent.CATEGORY_OPENABLE)
        contentSelectionIntent.type = "image/*"
        val chooserIntent = Intent(Intent.ACTION_CHOOSER)
        chooserIntent.putExtra(Intent.EXTRA_INTENT, contentSelectionIntent)
        chooserIntent.putExtra(Intent.EXTRA_TITLE, "Image Chooser")
        startActivityForResult(chooserIntent, FILE_CHOOSER_RESULT_CODE_FOR_ANDROID_5)
    }

    private lateinit var web3ViewClient: Web3ViewClient
    private fun setupWeb3(cchainId: Long, nodeUrl: String, address: Address) {
        try {
            web3ViewClient = Web3ViewClient(this)
            binding.webDapp.webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    binding.progressWeb.progress = newProgress
                }


                override fun onShowFileChooser(
                    webView: WebView?,
                    uploadMsg: ValueCallback<Array<Uri>>,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    onenFileChooseImpleForAndroid(uploadMsg);

                    return true
                }
            }



            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                binding.webDapp.webViewClient = object : WebViewClient() {
                    private var loadInterface: URLLoadInterface? = null
                    private var loadingError = false

                    //跳转新的dapp 导致连接不上的问题
                    private var redirect = false

                    val dWebView: DWebView = binding.webDapp
                    val progressBar: ProgressBar = binding.progressWeb
                    val internalClient: Web3ViewClient = web3ViewClient
                    val externalClient: WebViewClient = binding.webDapp.webViewClient


                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        chainId = initChainId
                        dWebView.clearCache(true)
                        if (!redirect) {
                            //优先注入EIP-1193 Provider（Object.defineProperty防止被后续脚本覆盖）
                            injectWeb3Provider(view)
                            internalClient.let {
                                view.evaluateJavascript(it.getProviderString(view), null)
                                view.evaluateJavascript(it.getInitString(view), null)
                                it.resetInject()
                            }

                        }
                        redirect = false
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        super.onPageFinished(view, url)
                        urlTitle = view.title
                        binding.tvToolbar.text = urlTitle ?: getString(R.string.exp_str)
                        progressBar.visibility = View.GONE
                        if (!redirect && !loadingError) {
                            if (loadInterface != null) {
                                loadInterface!!.onWebpageLoaded(url, view.title)
                            }
                        } else if (!loadingError && loadInterface != null) {
                            loadInterface!!.onWebpageLoadComplete()
                        }
                        redirect = false
                        loadingError = false
                        //onPageFinished 兜底注入
                        injectWeb3Provider(view)
                    }

                    //API 23+: 页面内容首次可见时注入（早于onPageFinished）
                    override fun onPageCommitVisible(view: WebView, url: String?) {
                        super.onPageCommitVisible(view, url)
                        injectWeb3Provider(view)
                    }

                    //读取 assets/js/provider.js 注入 window.ethereum
                    private fun injectWeb3Provider(view: WebView) {
                        try {
                            val input = assets.open("js/provider.js")
                            val buffer = ByteArray(input.available())
                            input.read(buffer)
                            input.close()
                            view.evaluateJavascript(String(buffer), null)
                            //注入初始链/账户状态，部分DApp会同步读取 chainId / selectedAddress
                            val initState = buildString {
                                append("if (window.ethereum) {")
                                append("window.ethereum.chainId = '${chainIdHex()}';")
                                append("window.ethereum.networkVersion = '$chainId';")
                                if (currentAddress.isNotEmpty()) {
                                    append("window.ethereum.selectedAddress = '$currentAddress';")
                                }
                                append("}")
                            }
                            view.evaluateJavascript(initState, null)
                        } catch (e: IOException) {
                            e.printStackTrace()
                        }
                    }

                    override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                        //redirect = true
                        chainId = initChainId
                        return (externalClient!!.shouldOverrideUrlLoading(
                            view,
                            url
                        ) || internalClient.shouldOverrideUrlLoading(view, url))
                    }

                    override fun onReceivedError(
                        view: WebView?, request: WebResourceRequest?, error: WebResourceError?
                    ) {
                        loadingError = true
                        externalClient?.onReceivedError(view, request, error)
                    }

                    @RequiresApi(api = Build.VERSION_CODES.N)
                    override fun shouldOverrideUrlLoading(
                        view: WebView?, request: WebResourceRequest?
                    ): Boolean {
                        //redirect = true
                        chainId = initChainId
                        return (externalClient.shouldOverrideUrlLoading(
                            view,
                            request
                        ) || internalClient.shouldOverrideUrlLoading(view, request))
                    }
                }
            }
            web3ViewClient.jsInjectorClient.chainId = chainId
            web3ViewClient.jsInjectorClient.rpcUrl = nodeUrl
            web3ViewClient.jsInjectorClient.walletAddress = address
        } catch (e: Exception) {
            e.printStackTrace()
        }


    }
    var mUploadMessageForAndroid5: ValueCallback<Array<Uri>>? = null
    private val FILE_CHOOSER_RESULT_CODE_FOR_ANDROID_5 = 2
    override fun onActivityResult(requestCode: Int, resultCode: Int, intent: Intent?) {
        super.onActivityResult(requestCode, resultCode, intent)
        val result = if (intent == null || resultCode !== RESULT_OK) null else intent.data
        when (requestCode) {

            FILE_CHOOSER_RESULT_CODE_FOR_ANDROID_5 -> {
                if (null == mUploadMessageForAndroid5) return
                if (result != null) {
                    mUploadMessageForAndroid5?.onReceiveValue(arrayOf<Uri>(result))
                } else {
                    mUploadMessageForAndroid5?.onReceiveValue(arrayOf<Uri>())
                }
                mUploadMessageForAndroid5 = null
            }
        }

    }


    //---------------------------------------web3-------------------------------------------


    //-------------------------web3 listener--------------------------------
    private val JS_CALLBACK = "AlphaWallet.executeCallback(%1\$s, null, %2\$s)"
    private val JS_CALLBACK_ON = "AlphaWallet.executeCallback(%1\$s, null, \"%2\$s\")"
    private val JS_CALLBACK_ON_FAILURE = "AlphaWallet.executeCallback(%1\$s, \"%2\$s\", null)"

    private val JS_PROTOCOL_EXPR_ON_SUCCESSFUL = "AlphaWallet.executeCallback(%1\$s, null, %2\$s)"
    private val JS_CANCELLED = "cancelled"
    private val JS_FAIL = "Fail"

    var gasPrice = 0L
    var count = 0L
    private var payDialog: AlertDialog? = null
    private var messageDialog: AlertDialog? = null

    private val jsListener = object : JsListener {
        override fun onRequestAccounts(callbackId: Long) {
            try {
                val callback = String.format(
                    JS_CALLBACK, callbackId, "[\"$address\"]"
                )

                binding.webDapp.evaluateJavascript(callback) { message: String? ->
                    Timber.d(message)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

        }


        override fun onEthCall(call: Web3Call) {
            try {
                lifecycleScope.launch(Dispatchers.IO) {
                    val httpService = HttpService(nodeUrl)
                    val web3j = Web3j.build(httpService)
                    val tran = Transaction.createFunctionCallTransaction(
                        address.toString(),
                        null,
                        null,
                        call.gasLimit,
                        call.to.toString(),
                        call.value,
                        call.payload
                    )
                    var value: String? = ""
                    try {
                        value = web3j?.ethCall(tran, call.blockParam)?.send()?.value
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            //优化报错提示，去掉自动刷新
                            //longToast("${getString(R.string.basic_error_all)}  $e")
                            toast("${getString(R.string.tp_error)}")
                            dis()
                            //binding.webDapp.reload()
                            e.printStackTrace()
                        }
                    }

                    withContext(Dispatchers.Main) {
                        val callback: String =
                            String.format(JS_CALLBACK_ON, call.leafPosition, value)
                        //All WebView methods must be called on the same thread
                        //所以都放在主线程
                        binding.webDapp.evaluateJavascript(callback) { message: String? ->
                            Timber.d(message)
                        }
                    }

                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

        }


        override fun onSignTransaction(transaction: Web3Transaction?) {
            try {
                lifecycleScope.launch(Dispatchers.Main) {
                    val view = LayoutInflater.from(this@DappActivity)
                        .inflate(R.layout.fragment_session_request, null)
                    val ivDappIcon = view.findViewById<ImageView>(R.id.iv_dapp_icon)
                    val tvDappName = view.findViewById<TextView>(R.id.tv_dapp_name)
                    val tvDappUrl = view.findViewById<TextView>(R.id.tv_dapp_url)
                    ivDappIcon.visibility = View.GONE
                    val tvPayMsg = view.findViewById<TextView>(R.id.tv_pay_msg)
                    val tvValue = view.findViewById<TextView>(R.id.tv_value)
                    val tvOutAddress = view.findViewById<TextView>(R.id.tv_out_address)
                    val tvInAddress = view.findViewById<TextView>(R.id.tv_in_address)
                    tvFee = view.findViewById<TextView>(R.id.tv_fee)
                    tvWCFee = view.findViewById<TextView>(R.id.tv_wc_fee)
                    tvLevel = view.findViewById<TextView>(R.id.tv_level)
                    val tvCancel = view.findViewById<TextView>(R.id.tv_cancel)
                    val btnNext = view.findViewById<Button>(R.id.btn_next)
                    val llSetFee = view.findViewById<LinearLayout>(R.id.ll_set_fee)
                    transaction?.let { tran ->
                        try {
                            val dGear = Constants.getGear()
                            if (dGear != null) {
                                feePosition = dGear.position
                                cGas = dGear.gas
                            } else {
                                cGas = tran.gasLimit
                            }

                            setLevel(tvLevel)
                            origGas = tran.gasLimit


                            var pValue = "0"
                            val valStr = tran.value.toString()
                            if (valStr != "0") {
                                val subvalStr = valStr.substring(0, valStr.length - 10)
                                val va8 = 10.0.pow(8.0)
                                pValue = "${subvalStr.toLong() / va8}".toPlainStr(8)
                            }
                            val netName = GoWallet.NET_MAPS[chainId]
                            chainName = GoWallet.CHAIN_ID_MAPS_L[chainId]
                            val addrChain = GoWallet.CHAIN_ID_MAPS_ADDR[chainId]

                            val addr = addrChain?.let { GoWallet.getChain(it)?.address }
                            addr?.let {
                                currentAddress = it
                                address = Address(it)
                                nodeUrl = GoWallet.getWeb3UrlL(chainId)
                            }


                            tvDappName.text = "$netName"
                            tvDappUrl.text = url
                            if (chainName == "BNB") {
                                if (tran.recipient == Address.EMPTY) {
                                    //为空是bnb转账
                                    tvValue.text = "$pValue $chainName"
                                } else {
                                    tvValue.text = "$pValue USDT"
                                }
                            } else {
                                tvValue.text = "$pValue $chainName"
                            }

                            tvOutAddress.text = address.toString()
                            tvInAddress.text = tran.recipient.toString()
                            tvPayMsg.text = "$chainName ${getString(R.string.home_transfer)}"

                            if (chainName == "BTY") {
                                lifecycleScope.launch(Dispatchers.IO) {
                                    try {
                                        val gasPriceResult = walletRepository.getGasPrice()
                                        val countResult =
                                            walletRepository.getTransactionCount(address.toString())
                                        withContext(Dispatchers.Main) {
                                            if (gasPriceResult.isSucceed()) {
                                                gasPriceResult.data()?.let {
                                                    gasPrice = it.substringAfter("0x").toLong(16)
                                                    origGasPirce = gasPrice.toBigInteger()
                                                }
                                            }
                                            if (countResult.isSucceed()) {
                                                countResult.data()?.let {
                                                    count = it.substringAfter("0x").toLong(16)
                                                }
                                            }



                                            if (dGear == null) {
                                                showGasUI(
                                                    gasPrice,
                                                    transaction.gasLimit.toLong(),
                                                    chainName
                                                )
                                            } else {
                                                showGasUI(
                                                    dGear.gasPrice.toLong(),
                                                    dGear.gas.toLong(),
                                                    chainName
                                                )
                                            }

                                        }
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }

                                }
                            } else {
                                lifecycleScope.launch(Dispatchers.IO) {
                                    try {
                                        val web3Url = GoWallet.getWeb3UrlL(chainId)
                                        val web3j = Web3j.build(HttpService(web3Url))
                                        val gasPriceResult = web3j.ethGasPrice().send()
                                        val countResult = web3j.ethGetTransactionCount(
                                            address.toString(), DefaultBlockParameterName.LATEST
                                        ).send()
                                        withContext(Dispatchers.Main) {
                                            gasPrice = gasPriceResult.gasPrice.toLong()
                                            origGasPirce = gasPriceResult.gasPrice
                                            count = countResult.transactionCount.toLong()
                                            showGasUI(
                                                gasPrice, transaction.gasLimit.toLong(), chainName
                                            )
                                        }
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }

                                }
                            }


                            payDialog =
                                AlertDialog.Builder(this@DappActivity).setView(view).create()
                                    .apply {
                                        window?.setBackgroundDrawableResource(android.R.color.transparent)
                                    }
                            payDialog?.setCancelable(false)
                            payDialog?.show()

                            tvCancel.setOnClickListener {
                                feePosition = 2
                                payDialog?.dismiss()
                                val callback: String = String.format(
                                    JS_CALLBACK_ON_FAILURE, tran.leafPosition, JS_CANCELLED
                                )
                                binding.webDapp.evaluateJavascript(callback) { value: String? ->
                                    Timber.tag("WEB_VIEW").d(value)
                                }
                            }
                            btnNext.setOnClickListener {
                                try {
                                    if (customChain()) {
                                        if (dGas > 0.1) {
                                            toast(getString(com.fzm.walletmodule.R.string.tip_fee_high))
                                            return@setOnClickListener
                                        }
                                        if (!::cGasPrice.isInitialized || !::cGas.isInitialized) {
                                            toast(getString(R.string.tip_init_fee))
                                            return@setOnClickListener
                                        }
                                    }

                                    //普通转账input64就传null
                                    var input64: String? = null
                                    tran.payload?.let { data ->
                                        val input = data.substringAfter("0x")
                                        input64 = Base64.encodeToString(
                                            Walletapi.hexTobyte(input), Base64.DEFAULT
                                        )
                                    }

                                    val createTran = CreateTran(
                                        address.toString(),
                                        cGas,
                                        cGasPrice,
                                        input64,
                                        count,
                                        tran.recipient.toString(),
                                        tran.value,
                                        tran.leafPosition
                                    )

                                    lifecycleScope.launch(Dispatchers.IO) {
                                        val wallet = LitePal.find<PWallet>(MyWallet.getId(), true)
                                        withContext(Dispatchers.Main) {
                                            wallet?.let { w ->
                                                if (w.fingerState == PWallet.OPEN) {
                                                    showFingerPay(w, createTran)
                                                } else {
                                                    showPWD(w, createTran)
                                                }
                                            }

                                        }
                                    }


                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
                            }



                            llSetFee.setOnClickListener {
                                gotoSetFee()
                            }
                            tvWCFee?.setOnClickListener {
                                gotoSetFee()
                            }
                            //
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }

                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

        }

        override fun onSignPersonalMessage(callbackId: Int, data: String) {
            doMessage(callbackId, data)
        }

        override fun onSignMessage(callbackId: Int, data: String) {
            //同理onSignPersonalMessage
            doMessage(callbackId, data)
        }


        override fun walletSwitchEthereumChain(callbackId: Int, data: String?) {
            val callback: String = String.format(
                JS_PROTOCOL_EXPR_ON_SUCCESSFUL, callbackId, null
            )
            val json = JSONObject(data)
            val cid = json.getString("chainId")
            val chainType = json.getString("chainType")
            chainId = cid.substringAfter("0x").toLong(16)

            binding.webDapp.evaluateJavascript(callback) { value: String? ->
                Timber.tag("WEB_VIEW").d(value)
            }
        }

        override fun walletAddEthereumChain(callbackId: Int, data: String?) {
            val callback: String = String.format(
                JS_PROTOCOL_EXPR_ON_SUCCESSFUL, callbackId, null
            )
            binding.webDapp.evaluateJavascript(callback) { value: String? ->
                Timber.tag("WEB_VIEW").d(value)
            }
        }

    }

    private var msgPwdDialog: Dialog? = null
    private fun doMessage(callbackId: Int, data: String) {
        val view = LayoutInflater.from(this@DappActivity)
            .inflate(R.layout.fragment_session_message, null)
        val tvDappName = view.findViewById<TextView>(R.id.tv_dapp_name)
        val tvDappUrl = view.findViewById<TextView>(R.id.tv_dapp_url)
        val tvMessage = view.findViewById<TextView>(R.id.tv_message)
        val tvAddress = view.findViewById<TextView>(R.id.tv_wallet_addr)
        val tvCancel = view.findViewById<TextView>(R.id.tv_cancel)
        val btnNext = view.findViewById<Button>(R.id.btn_next)


        val addrChain = GoWallet.CHAIN_ID_MAPS_ADDR[chainId]

        val addr = addrChain?.let { GoWallet.getChain(it)?.address }
        addr?.let {
            currentAddress = it
            address = Address(it)
            nodeUrl = GoWallet.getWeb3UrlL(chainId)
        }


        val netName = GoWallet.NET_MAPS[chainId]
        tvDappName.text = "$netName"
        tvDappUrl.text = url
        tvMessage.text = data
        tvAddress.text = address.toString()

        messageDialog =
            AlertDialog.Builder(this@DappActivity).setView(view).create()
                .apply {
                    window?.setBackgroundDrawableResource(android.R.color.transparent)
                }
        messageDialog?.setCancelable(false)
        messageDialog?.show()

        tvCancel.setOnClickListener {
            messageDialog?.dismiss()
            val callback: String = String.format(
                JS_CALLBACK_ON_FAILURE, callbackId, JS_CANCELLED
            )
            binding.webDapp.evaluateJavascript(callback) { value: String? ->
                Timber.tag("WEB_VIEW").d(value)
            }
        }
        btnNext.setOnClickListener {

            lifecycleScope.launch(Dispatchers.IO) {
                val wallet = LitePal.find<PWallet>(MyWallet.getId(), true)
                withContext(Dispatchers.Main) {
                    wallet?.let { w ->
                        if (wallet.fingerState == PWallet.OPEN) {
                            showMsgFingerPay(w, callbackId, data)
                        } else {
                            showMsgPWD(w, callbackId, data)
                        }
                    }

                }
            }


        }


    }


    private fun showMsgPWD(wallet: PWallet, callbackId: Int, data: String) {
        val view =
            LayoutInflater.from(this).inflate(R.layout.dialog_pwd, null)
        msgPwdDialog = AlertDialog.Builder(this).setView(view).create().apply {
            window?.setBackgroundDrawableResource(android.R.color.transparent)
            show()
        }
        val bindingDialog = DialogPwdBinding.bind(view)
        bindingDialog.ivClose.setOnClickListener {
            msgPwdDialog?.dismiss()

        }
        bindingDialog.btnOk.setOnClickListener {
            val password = bindingDialog.etInput.text.toString()
            if (password.isEmpty()) {
                toast(getString(R.string.my_wallet_password_tips))
                return@setOnClickListener
            }
            loading.show()
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    wallet.let { w ->
                        val check = GoWallet.checkPasswd(password, w.password)
                        if (!check) {
                            withContext(Dispatchers.Main) {
                                toast(getString(R.string.pwd_fail_str))
                                loading.dismiss()
                            }
                        } else {
                            sendMsgTrans(w, password, callbackId, data)

                        }

                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }

            }


        }
    }


    private fun sendMsgTrans(w: PWallet, password: String, callbackId: Int, data: String) {
        when (w.type) {
            PWallet.TYPE_NOMAL -> {
                val bPassword = GoWallet.encPasswd(password)!!
                val mnem: String = GoWallet.decMenm(bPassword, w.mnem)
                chainId?.let { cid ->
                    val privKey = GoWallet.getPrikey(
                        "ETH", mnem
                    )
                    handleMessageSign(privKey, callbackId, data)
                }
            }

            PWallet.TYPE_PRI_KEY -> {
                val priCoin = w.coinList[0]
                val privKey = priCoin.getPrivkey(password)
                handleMessageSign(privKey, callbackId, data)

            }

            else -> {}
        }
    }

    private fun handleMessageSign(prikey: String, callbackId: Int, data: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val bData = getEthereumMessage(data)
                val digest = Hash.keccak256(bData)
                val pk = PrivateKey(Walletapi.hexTobyte(prikey))
                val signature = pk.sign(digest, Curve.SECP256K1)
                val signHex = Numeric.toHexString(signature)
                withContext(Dispatchers.Main) {
                    disMessage()
                    val callback: String =
                        String.format(JS_CALLBACK_ON, callbackId, signHex)
                    //All WebView methods must be called on the same thread
                    //所以都放在主线程
                    binding.webDapp.evaluateJavascript(callback) { message: String? ->
                        Timber.d(message)
                    }
                }

            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun gotoSetFee() {
        if (::cGas.isInitialized && ::cGasPrice.isInitialized) {
            ARouter.getInstance().build(RouterPath.APP_SETFEE)
                .withInt(PARAM_FEE_POSITION, feePosition)
                .withLong(PARAM_CHAIN_ID, chainId)
                .withLong(PARAM_ORIG_GAS, origGas.toLong())
                .withLong(PARAM_GAS, cGas.toLong())
                .withLong(PARAM_GAS_PRICE, cGasPrice.toLong())
                .withLong(PARAM_ORIG_GAS_PRICE, origGasPirce.toLong())
                .navigation()
        }

    }


    private fun showGasUI(gasPrice: Long, gas: Long, chainName: String?) {
        try {
            cGasPrice = gasPrice.toBigInteger()
            val va9 = 10.0.pow(9.0)
            val va18 = 10.0.pow(18.0)
            val newGasPirce = "${gasPrice / va9}".toPlainStr(2)

            dGas = (gasPrice * gas) / va18
            val newGas = "$dGas".toPlainStr(6)
            tvFee?.text = "$newGas $chainName"
            tvWCFee?.text = "$newGas $chainName = Gas($gas)*GasPrice($newGasPirce GWEI)"
        } catch (e: Exception) {
            e.printStackTrace()
        }

    }

    private fun customChain(): Boolean {
        chainName?.let {
            if (it == "ETH" || it == "BNB") {
                return true
            }
        }
        return false
    }


    private fun showFingerPay(wallet: PWallet, createTran: CreateTran) {
        val fm = FingerManager()
        fm.setOnPasswordListener(object : FingerManager.UserPasswordListener {
            override fun onPassword() {
                showPWD(wallet, createTran)
            }

        })
        val authParam = fm.getAuthParam(this)
        SoterWrapperApi.requestAuthorizeAndSign({ result ->
            if (result.isSuccess) {
                wallet.let { w ->
                    val fid = result.extData.fid
                    val password = AESForPayUtil.decrypt(fid, w.fingerPassword)
                    // [SECURITY] 指纹解出的密码必须与钱包密码一致，否则会拿错误密码去解助记词/私钥
                    if (password == null || !GoWallet.checkPasswd(password, w.password)) {
                        toast(getString(com.fzm.walletmodule.R.string.veriry_finger_opened))
                    } else {
                        toast(getString(com.fzm.walletmodule.R.string.verify_suc))
                        if (!loading.isShowing) {
                            loading.show()
                        }
                        lifecycleScope.launch(Dispatchers.IO) {
                            sendTrans(w, password, createTran)
                        }
                    }

                }

            } else {
                showFingerError(result)

            }
        }, authParam)
    }

    private fun showMsgFingerPay(wallet: PWallet, callbackId: Int, data: String) {
        val fm = FingerManager()
        fm.setOnPasswordListener(object : FingerManager.UserPasswordListener {
            override fun onPassword() {
                showMsgPWD(wallet, callbackId, data)
            }

        })
        val authParam = fm.getAuthParam(this)
        SoterWrapperApi.requestAuthorizeAndSign({ result ->
            if (result.isSuccess) {
                wallet.let { w ->
                    val fid = result.extData.fid
                    val password = AESForPayUtil.decrypt(fid, w.fingerPassword)
                    // [SECURITY] 指纹解出的密码必须与钱包密码一致，否则会拿错误密码去解助记词/私钥
                    if (password == null || !GoWallet.checkPasswd(password, w.password)) {
                        toast(getString(com.fzm.walletmodule.R.string.veriry_finger_opened))
                    } else {
                        toast(getString(com.fzm.walletmodule.R.string.verify_suc))
                        if (!loading.isShowing) {
                            loading.show()
                        }
                        lifecycleScope.launch(Dispatchers.IO) {
                            sendMsgTrans(w, password, callbackId, data)
                        }
                    }

                }

            } else {
                showFingerError(result)

            }
        }, authParam)
    }

    private fun showFingerError(result: SoterProcessAuthenticationResult) {
        if (result.errCode == 1013) {
            toast(getString(com.fzm.walletmodule.R.string.finger_only_tip))
        } else {
            toast(result.errMsg)
        }
    }

    private var pwdDialog: Dialog? = null
    private fun showPWD(wallet: PWallet, createTran: CreateTran) {
        try {
            val view =
                LayoutInflater.from(this).inflate(R.layout.dialog_pwd, null)
            pwdDialog = AlertDialog.Builder(this).setView(view).create().apply {
                window?.setBackgroundDrawableResource(android.R.color.transparent)
                show()
            }
            val bindingDialog = DialogPwdBinding.bind(view)
            bindingDialog.ivClose.setOnClickListener {
                pwdDialog?.dismiss()
            }
            bindingDialog.btnOk.setOnClickListener {
                try {
                    val password = bindingDialog.etInput.text.toString()
                    if (password.isEmpty()) {
                        toast(getString(R.string.my_wallet_password_tips))
                        return@setOnClickListener
                    }
                    loading.show()
                    lifecycleScope.launch(Dispatchers.IO) {
                        try {
                            wallet.let { w ->
                                val check = GoWallet.checkPasswd(password, w.password)
                                if (!check) {
                                    withContext(Dispatchers.Main) {
                                        toast(getString(R.string.pwd_fail_str))
                                        loading.dismiss()
                                    }
                                } else {
                                    sendTrans(w, password, createTran)
                                }

                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }


                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }

            }

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }


    private suspend fun sendTrans(w: PWallet, password: String, createTran: CreateTran) {
        when (w.type) {
            PWallet.TYPE_NOMAL -> {
                val bPassword = GoWallet.encPasswd(password)!!
                val mnem: String = GoWallet.decMenm(bPassword, w.mnem)
                chainName?.let { name ->
                    val privKey = GoWallet.getPrikey(
                        if (name == "BTY") "ETH" else name, mnem
                    )
                    signAndSend(name, privKey, createTran)
                }
            }

            PWallet.TYPE_PRI_KEY -> {
                val priCoin = w.coinList[0]
                val privKey = priCoin.getPrivkey(password)
                chainName?.let { name ->
                    signAndSend(name, privKey, createTran)
                }

            }

            else -> {}
        }

    }

    private suspend fun signAndSend(name: String, privKey: String, createTran: CreateTran) {
        try {
            //发送后重置为经济
            feePosition = 2
            val createJson = gson.toJson(createTran)
            val bCreate = Walletapi.stringTobyte(createJson)

            val signed = GoWallet.signTran(
                if (name == "BTY") "BTYETH" else name, bCreate, privKey, 2
            )
            signed?.let {
                if (name == "BTY") {
                    val send = walletRepository.sendRawTransaction(signed)
                    withContext(Dispatchers.Main) {
                        if (send.isSucceed()) {
                            send.data()?.let { sendHash ->
                                sendSuccess(sendHash, createTran.leafPosition)
                            }
                        } else {
                            //给H5一个反馈来刷新按钮
                            //弹出发送失败，数据解析失败，一般是发送到主网超时，或者主网卡住了
                            sendFail(send.error(), createTran.leafPosition);
                        }
                    }
                } else {
                    val send = GoWallet.sendTran(name, signed, "")
                    val sendHash = JSONObject(send!!).getString("result")
                    withContext(Dispatchers.Main) {
                        sendSuccess(sendHash, createTran.leafPosition)
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

    }

    private val gson = GsonBuilder().serializeNulls().create()

    private fun sendSuccess(sendHash: String, leafPosition: Long) {
        dis()
        toast(getString(R.string.send_suc_str))
        val callback = String.format(JS_CALLBACK_ON, leafPosition, sendHash)
        binding.webDapp.evaluateJavascript(callback) { value: String? ->
            Timber.tag("WEB_VIEW").d(value)
        }
    }

    private fun sendFail(error: String, leafPosition: Long) {
        dis()
        toast("${getString(R.string.basic_error_send)}")
        val callback: String = String.format(
            JS_CALLBACK_ON_FAILURE, leafPosition, JS_FAIL
        )
        binding.webDapp.evaluateJavascript(callback) { value: String? ->
            Timber.tag("WEB_VIEW").d(value)
        }
    }

    private fun dis() {
        loading.dismiss()
        pwdDialog?.dismiss()
        payDialog?.dismiss()
    }

    private fun disMessage() {
        loading.dismiss()
        msgPwdDialog?.dismiss()
        messageDialog?.dismiss()
    }


    //---------------------------------------meta web3 interface（window.ethereum）-------------------------------------------

    private var metaPayDialog: AlertDialog? = null
    private var metaApproveDialog: AlertDialog? = null

    private fun chainIdHex(): String {
        return "0x" + java.lang.Long.toHexString(chainId)
    }

    //给H5的 window.ethereum._onResponse 回调（主线程执行）
    private fun sendToJs(id: String, result: String) {
        binding.webDapp.post {
            binding.webDapp.evaluateJavascript(
                "window.ethereum._onResponse('$id', $result, null)", null
            )
        }
    }

    private fun sendToJsError(id: String, message: String) {
        binding.webDapp.post {
            val errorJson = "{\"code\": -32603, \"message\": \"$message\"}"
            binding.webDapp.evaluateJavascript(
                "window.ethereum._onResponse('$id', null, $errorJson)", null
            )
        }
    }

    private fun sendErrorToJs(id: String, code: Int, message: String) {
        // 构造符合 EIP-1193 的错误对象给 _onResponse 的第三个参数
        val errorJson = "{\"code\": $code, \"message\": \"$message\"}"
        val js = "window.ethereum._onResponse('$id', null, $errorJson);"
        binding.webDapp.post { binding.webDapp.evaluateJavascript(js, null) }
    }

    /** 校验密码并获取当前钱包的ETH私钥（需在子线程调用） */
    private fun getEthPrivKey(password: String): String? {
        return try {
            val wallet = LitePal.find<PWallet>(MyWallet.getId(), true) ?: return null
            when (wallet.type) {
                PWallet.TYPE_NOMAL -> {
                    if (!GoWallet.checkPasswd(password, wallet.password)) {
                        null
                    } else {
                        val bPassword = GoWallet.encPasswd(password)
                        val mnem: String = GoWallet.decMenm(bPassword!!, wallet.mnem)
                        if (mnem.isEmpty()) null else GoWallet.getPrikey("ETH", mnem)
                    }
                }

                PWallet.TYPE_PRI_KEY -> wallet.coinList[0].getPrivkey(password)

                else -> null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    //meta流程的密码输入框
    private fun showMetaPwdDialog(onPassword: (String) -> Unit) {
        val bindingDialog = DialogPwdBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this).setView(bindingDialog.root).create().apply {
            window?.setBackgroundDrawableResource(android.R.color.transparent)
            show()
        }
        bindingDialog.ivClose.setOnClickListener {
            dialog.dismiss()
        }
        bindingDialog.btnOk.setOnClickListener {
            val password = bindingDialog.etInput.text.toString()
            if (password.isEmpty()) {
                toast(getString(R.string.my_wallet_password_tips))
                return@setOnClickListener
            }
            dialog.dismiss()
            onPassword(password)
        }
    }

    private val web3InterfaceListener = object : Web3InterfaceListener {

        override fun ethAccounts(id: String) {
            try {
                sendToJs(id, "[\"$address\"]")
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        override fun ethCoinbase(id: String) {
            try {
                //eth_coinbase 返回单个地址字符串（不是数组）
                sendToJs(id, "\"$address\"")
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        override fun ethChainId(id: String) {
            try {
                sendToJs(id, "\"${chainIdHex()}\"")
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        override fun netVersion(id: String) {
            sendToJs(id, "\"$chainId\"")
        }

        override fun personalSign(id: String, params: JSONArray) {
            showMetaPwdDialog { password ->
                lifecycleScope.launch(Dispatchers.IO) {
                    val privKey = getEthPrivKey(password)
                    if (privKey.isNullOrEmpty()) {
                        withContext(Dispatchers.Main) {
                            toast(getString(R.string.pwd_fail_str))
                        }
                        return@launch
                    }
                    // 子线程签名并回调
                    thread {
                        try {
                            val message = params.getString(0)
                            val signature = WalletSigner.signPersonalMessage(message, privKey)
                            sendToJs(id, "\"$signature\"")
                        } catch (e: Exception) {
                            e.printStackTrace()
                            sendErrorToJs(id, 4001, "User rejected or sign failed")
                        }
                    }
                }
            }
        }

        //是否无限授权
        fun isUnlimitedAmount(amountStr: String): Boolean {
            return try {
                val amount = BigInteger(amountStr)
                // 1. Permit2 标准的无限额度 (2^160 - 1)
                val permit2Max = BigInteger("2").pow(160).subtract(BigInteger.ONE)
                // 2. 传统的 ERC20 approve 无限额度 (2^256 - 1)
                val uint256Max = BigInteger("2").pow(256).subtract(BigInteger.ONE)
                // 3. 常见的"极大值"判断（超过一定阈值，例如 10^30）
                val veryLargeThreshold = BigInteger("10").pow(30)
                amount == permit2Max || amount == uint256Max || amount >= veryLargeThreshold
            } catch (e: Exception) {
                false
            }
        }

        override fun ethSignTypedDataV4(id: String, params: JSONArray) {
            try {
                val view = LayoutInflater.from(this@DappActivity)
                    .inflate(R.layout.dialog_meta_approve, null)
                val tvAmount = view.findViewById<TextView>(R.id.tv_amount)
                val tvVerifyingContract = view.findViewById<TextView>(R.id.tv_verifying_contract)
                val tvChainid = view.findViewById<TextView>(R.id.tv_chainid)
                val tvOutAddress = view.findViewById<TextView>(R.id.tv_out_address)
                val tvCancel = view.findViewById<TextView>(R.id.tv_cancel)
                val btnNext = view.findViewById<Button>(R.id.btn_next)

                val address = params.getString(0) // 第一个参数是地址
                val jsonData = params.getString(1) // 第二个参数是结构化数据字符串
                // 解析顶层 JSON 对象
                val jsonObject = JSONObject(jsonData)
                // 提取 domain 对象，获取 chainId 和 verifyingContract
                val domainObject = jsonObject.getJSONObject("domain")
                val domainChainId = domainObject.optString("chainId")
                val verifyingContract = domainObject.optString("verifyingContract")
                // 从 message -> details 中获取 amount
                val messageObject = jsonObject.optJSONObject("message")
                val amount = messageObject?.optJSONObject("details")?.optString("amount")

                tvVerifyingContract.text = verifyingContract
                tvAmount.text = when {
                    amount.isNullOrEmpty() -> "--"
                    isUnlimitedAmount(amount) -> getString(R.string.meta_approve_unlimited)
                    else -> amount
                }
                tvChainid.text = getSChainName(domainChainId)
                tvOutAddress.text = address

                tvCancel.setOnClickListener {
                    metaApproveDialog?.dismiss()
                    sendErrorToJs(id, 4001, "User rejected the request")
                }
                btnNext.setOnClickListener {
                    metaApproveDialog?.dismiss()
                    showMetaPwdDialog { password ->
                        lifecycleScope.launch(Dispatchers.IO) {
                            val privKey = getEthPrivKey(password)
                            if (privKey.isNullOrEmpty()) {
                                withContext(Dispatchers.Main) {
                                    toast(getString(R.string.pwd_fail_str))
                                }
                                return@launch
                            }
                            thread {
                                try {
                                    // 1. 使用 Web3j 的 StructuredDataEncoder 解析并编码数据（自动处理 EIP-712 的 DomainHash 和 MessageHash）
                                    val encoder = StructuredDataEncoder(jsonData)
                                    // 2. 生成结构化数据的哈希值
                                    val hash = encoder.hashStructuredData()
                                    // 3. 使用私钥进行签名
                                    val credentials = Credentials.create(privKey)
                                    val signatureData =
                                        Sign.signMessage(hash, credentials.ecKeyPair, false)
                                    // 4. 将签名结果组合成标准的十六进制字符串 (r + s + v)
                                    val retval = StringBuilder("0x")
                                    retval.append(Numeric.toHexStringNoPrefix(signatureData.r))
                                    retval.append(Numeric.toHexStringNoPrefix(signatureData.s))
                                    // 关键：确保 v 是2位字符（如果是 "b" 则补成 "0b"）
                                    val vNoPrefix =
                                        Numeric.toHexString(signatureData.v).replace("0x", "")
                                    if (vNoPrefix.length == 1) {
                                        retval.append("0")
                                    }
                                    retval.append(vNoPrefix)
                                    sendToJs(id, "\"$retval\"")
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                    sendErrorToJs(id, 4001, "User rejected or sign failed")
                                }
                            }
                        }
                    }
                }

                metaApproveDialog =
                    AlertDialog.Builder(this@DappActivity).setView(view).create().apply {
                        window?.setBackgroundDrawableResource(android.R.color.transparent)
                    }
                metaApproveDialog?.setCancelable(false)
                metaApproveDialog?.show()
            } catch (e: Exception) {
                e.printStackTrace()
                sendErrorToJs(id, -32603, "Failed to parse typed data")
            }
        }

        override fun ethSendTransaction(id: String, params: JSONArray) {
            try {
                val view = LayoutInflater.from(this@DappActivity)
                    .inflate(R.layout.fragment_session_request, null)
                val ivDappIcon = view.findViewById<ImageView>(R.id.iv_dapp_icon)
                val tvDappName = view.findViewById<TextView>(R.id.tv_dapp_name)
                val tvDappUrl = view.findViewById<TextView>(R.id.tv_dapp_url)
                val tvValue = view.findViewById<TextView>(R.id.tv_value)
                val tvInValue = view.findViewById<TextView>(R.id.tv_in_value)
                val tvOutValue = view.findViewById<TextView>(R.id.tv_out_value)
                val tvInAddress = view.findViewById<TextView>(R.id.tv_in_address)
                val tvOutAddress = view.findViewById<TextView>(R.id.tv_out_address)
                val tvCancel = view.findViewById<TextView>(R.id.tv_cancel)
                val btnNext = view.findViewById<Button>(R.id.btn_next)
                val llSetFee = view.findViewById<LinearLayout>(R.id.ll_set_fee)
                tvFee = view.findViewById(R.id.tv_fee)
                tvWCFee = view.findViewById(R.id.tv_wc_fee)
                tvLevel = view.findViewById(R.id.tv_level)
                ivDappIcon.visibility = View.GONE

                // 1. 获取交易参数对象
                val txParams = params.getJSONObject(0)
                val to = txParams.getString("to")
                val data = txParams.optString("data", "0x")
                val value = txParams.optString("value", "0x0") // 十六进制字符串
                // 便于排查：打印原始交易参数
                Timber.d("ethSendTransaction to=$to value=$value data=$data")
                // 设置 100w 作为默认 gasLimit，覆盖绝大多数 DEX 换币场景，多余的 Gas 会自动退回
                val gasLimit = txParams.optString("gas", "0xF4240")
                val gasLimitBI = Numeric.toBigInt(gasLimit)

                //授权和交易：ERC20 标准的 Method ID
                val METHOD_APPROVE = "0x095ea7b3"    // approve(address,uint256)
                val METHOD_TRANSFER = "0xa9059cbb"   // transfer(address,uint256)
                val METHOD_SET_APPROVAL_FOR_ALL = "0xa22cb465" // NFT 常用授权

                // 只有已知"最后一个参数是金额"的 ERC20 方法才从 data 解析金额。
                // 注意：BTY 链质押绑定/委托等自定义调用会把整段原始交易(RawTx)放进 data，
                // 盲目截取最后 64 位十六进制会解析出超大的错误数字
                val isErc20AmountCall =
                    data.startsWith(METHOD_APPROVE) || data.startsWith(METHOD_TRANSFER)
                //data中提取amount：截取最后 64 位字符
                val amountHex = if (isErc20AmountCall && data.length >= 138) {
                    data.substring(data.length - 64)
                } else {
                    "0"
                }
                // 将十六进制转为大整数 (Wei 单位)
                val rawAmount = BigInteger(amountHex, 16)
                // 转换为人类可读金额（精度18位）
                val divisor = BigDecimal.TEN.pow(18)
                val readableAmount = BigDecimal(rawAmount).divide(divisor).toPlainString()
                when {
                    // 授权行为
                    data.startsWith(METHOD_APPROVE) -> {
                        tvInValue.text = getString(R.string.meta_approve_contract)
                        tvOutValue.text = getString(R.string.meta_from_address)
                    }
                    // ERC20 代币转账
                    data.startsWith(METHOD_TRANSFER) -> {
                        tvInValue.text = getString(R.string.home_receipt_address)
                        tvOutValue.text = getString(R.string.wc_pay_address)
                    }
                }

                // 当前节点 gasPrice，加20%缓冲
                val web3j = Web3j.build(HttpService(GoWallet.getWeb3UrlL(chainId)))
                val bufferedGasPrice = try {
                    web3j.ethGasPrice().send().gasPrice
                        .multiply(BigInteger.valueOf(120))
                        .divide(BigInteger.valueOf(100))
                } catch (e: Exception) {
                    e.printStackTrace()
                    BigInteger.valueOf(5_000_000_000L)
                }

                chainName = GoWallet.CHAIN_ID_MAPS_L[chainId]
                tvDappName.text = "${GoWallet.NET_MAPS[chainId]}"
                tvDappUrl.text = url
                tvOutAddress.text = address.toString()
                tvInAddress.text = to

                try {
                    // 交易的原生币金额（Wei → 18 位精度）：原生转账与合约调用兜底展示都用它
                    val valueWei = try {
                        if (value.startsWith("0x")) Numeric.toBigInt(value) else BigInteger(value)
                    } catch (e: Exception) {
                        BigInteger.ZERO
                    }
                    val nativeAmount =
                        BigDecimal(valueWei).divide(BigDecimal.TEN.pow(18)).toPlainString()

                    if (data.isEmpty() || data == "0x") {
                        // 原生币转账：金额必须取 value（data 为空时解析 data 恒为 0）
                        tvValue.text = "$nativeAmount$chainName"
                    } else if (isErc20AmountCall) {
                        // ERC20 转账/授权：查询合约 symbol 显示代币名称与金额
                        val contractAddress = extractTokenAddress(data) ?: to
                        // 1. 定义 symbol() 函数 (ERC-20 标准)
                        val function = Function(
                            "symbol",
                            emptyList(),
                            listOf(object : TypeReference<Utf8String>() {})
                        )
                        // 2. 编码函数调用数据
                        val encodedFunction = FunctionEncoder.encode(function)
                        // 3. 发送 eth_call 请求
                        val response = web3j.ethCall(
                            Transaction.createEthCallTransaction(
                                null,
                                contractAddress,
                                encodedFunction
                            ),
                            DefaultBlockParameterName.LATEST
                        ).send()
                        // 4. 解码返回结果
                        val results = FunctionReturnDecoder.decode(
                            response.value, function.outputParameters
                        )
                        val symbol = if (results.isNotEmpty()) results[0].value.toString() else ""
                        // 无限授权（uint256 最大值等）不展示超长数字，统一显示"无限"
                        val amountText = if (isUnlimitedAmount(rawAmount.toString())) {
                            getString(R.string.meta_approve_unlimited)
                        } else {
                            readableAmount
                        }
                        tvValue.text = "$amountText$symbol"
                    } else {
                        // 其他合约调用（如 BTY 链质押的绑定/委托节点，data 是原始交易 RawTx）：
                        // 不能把 data 当 ERC20 金额解析，展示交易原生币 value 兜底
                        tvValue.text = "$nativeAmount$chainName"
                    }

                    // 计算总矿工费 GASLimit * GasPrice
                    val totalWei = BigDecimal(bufferedGasPrice).multiply(BigDecimal(gasLimitBI))
                    val totalFee = totalWei.divide(BigDecimal(1e18), 18, RoundingMode.HALF_UP)
                        .stripTrailingZeros()
                    val priceInGwei = BigDecimal(bufferedGasPrice)
                        .divide(BigDecimal(1e9), 8, RoundingMode.HALF_UP).stripTrailingZeros()
                    tvFee?.text = "${totalFee.toPlainString()} $chainName"
                    tvWCFee?.text =
                        "${totalFee.toPlainString()} $chainName = GasLimit($gasLimitBI) * GasPrice(${priceInGwei.toPlainString()} GWEI)"
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                // 矿工费选择：设置类级变量供 gotoSetFee() 使用
                if (customChain()) {
                    origGasPirce = bufferedGasPrice
                    origGas = gasLimitBI
                    setLevel(tvLevel)
                    llSetFee.visibility = View.VISIBLE
                    llSetFee.setOnClickListener { gotoSetFee() }
                    tvWCFee?.setOnClickListener { gotoSetFee() }
                }

                tvCancel.setOnClickListener {
                    metaPayDialog?.dismiss()
                    sendErrorToJs(id, 4001, "User rejected the request")
                }
                btnNext.setOnClickListener {
                    metaPayDialog?.dismiss()
                    showMetaPwdDialog { password ->
                        lifecycleScope.launch(Dispatchers.IO) {
                            val privKey = getEthPrivKey(password)
                            if (privKey.isNullOrEmpty()) {
                                withContext(Dispatchers.Main) {
                                    toast(getString(R.string.pwd_fail_str))
                                }
                                return@launch
                            }
                            thread {
                                try {
                                    // 使用最新设置的 gasPrice 和 gasLimit（可能通过费用选择弹窗修改）
                                    val finalGasPrice =
                                        if (::cGasPrice.isInitialized) cGasPrice else bufferedGasPrice
                                    val finalGasLimit =
                                        if (::cGas.isInitialized) cGas else gasLimitBI
                                    // 使用 Web3j 发送交易并获取 Hash
                                    val txHash = WalletSigner.sendTransaction(
                                        to,
                                        data,
                                        value,
                                        finalGasLimit,
                                        privKey,
                                        web3j,
                                        finalGasPrice,
                                        chainId
                                    )
                                    // 返回交易哈希给 DApp
                                    sendToJs(id, "\"$txHash\"")
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                    sendErrorToJs(id, 4001, "User rejected or transaction failed")
                                }
                            }
                        }
                    }
                }

                metaPayDialog =
                    AlertDialog.Builder(this@DappActivity).setView(view).create().apply {
                        window?.setBackgroundDrawableResource(android.R.color.transparent)
                    }
                metaPayDialog?.setCancelable(false)
                metaPayDialog?.show()
            } catch (e: Exception) {
                e.printStackTrace()
                sendErrorToJs(id, -32603, "Failed to send transaction")
            }
        }

        private fun extractTokenAddress(data: String): String? {
            return try {
                if (data.length >= 74) {
                    // 截取第一参数位置的地址 (去掉前面的 0 填充)
                    "0x" + data.substring(34, 74)
                } else {
                    null
                }
            } catch (e: Exception) {
                null
            }
        }

        override fun walletSwitchEthereumChain(id: String, params: JSONArray) {
            try {
                val targetHex = params.getJSONObject(0).getString("chainId")
                // 1. 将 16 进制转换为 10 进制字符串，方便匹配
                val decimalId = try {
                    java.lang.Long.decode(targetHex).toString()
                } catch (e: Exception) {
                    sendErrorToJs(id, 4200, "Invalid chain ID format")
                    return
                }

                // 2. 严格限制只能切换到已支持的链
                if (decimalId != "1" && decimalId != "56" && decimalId != "2999") {
                    // 如果是其他链，告知 DApp 暂不支持（或返回 4902 让其尝试 addChain）
                    sendErrorToJs(id, 4902, "Only ETH(1), BSC(56) and BTY(2999) are supported.")
                    return
                }

                // 3. 如果已经是当前链，直接返回成功
                if (decimalId == chainId.toString()) {
                    sendToJs(id, "null")
                    return
                }

                // 4. 弹出对话框让用户确认
                AlertDialog.Builder(this@DappActivity)
                    .setTitle(getString(R.string.meta_switch_chain))
                    .setMessage(
                        getString(
                            R.string.meta_switch_chain_msg,
                            getSChainName(chainId.toString()),
                            getSChainName(decimalId)
                        )
                    )
                    .setPositiveButton(getString(R.string.dialog_approve)) { _, _ ->
                        performSwitch(id, decimalId, targetHex)
                    }
                    .setNegativeButton(getString(R.string.cancel)) { _, _ ->
                        // 4001 是 EIP 定义的"用户拒绝"错误码
                        sendErrorToJs(id, 4001, "User rejected the switch.")
                    }
                    .setCancelable(false)
                    .show()
            } catch (e: Exception) {
                e.printStackTrace()
                sendErrorToJs(id, 4200, "Failed to switch chain")
            }
        }

        override fun walletAddEthereumChain(id: String, params: JSONArray) {
            try {
                val chainParams = params.getJSONObject(0)
                val targetHex = chainParams.optString("chainId", "")
                val decimalId = try {
                    java.lang.Long.decode(targetHex).toString()
                } catch (e: Exception) {
                    sendErrorToJs(id, 4200, "Invalid chain ID format")
                    return
                }

                if (decimalId == "1" || decimalId == "56" || decimalId == "2999") {
                    // 已支持的链，直接返回成功
                    sendToJs(id, "null")
                } else {
                    sendErrorToJs(id, 4200, "Only ETH(1), BSC(56) and BTY(2999) are supported.")
                }
            } catch (e: Exception) {
                sendErrorToJs(id, 4200, "Failed to add chain: ${e.message}")
            }
        }

        override fun ethGetTransactionReceipt(id: String, params: JSONArray) {
            val txHash = params.optString(0) // 获取 DApp 传来的交易哈希
            if (txHash.isNullOrEmpty()) {
                sendToJsError(id, "Invalid transaction hash")
                return
            }

            // 开启异步线程请求 RPC 节点
            thread {
                try {
                    // 1. 构造标准的 JSON-RPC 请求体
                    val rpcRequestBody = JSONObject().apply {
                        put("jsonrpc", "2.0")
                        put("id", System.currentTimeMillis())
                        put("method", "eth_getTransactionReceipt")
                        put("params", JSONArray().put(txHash))
                    }

                    // 2. 发送请求到 RPC 节点
                    val request = Request.Builder()
                        .url(GoWallet.getWeb3UrlL(chainId))
                        .post(rpcRequestBody.toString().toRequestBody(JSON_TYPE))
                        .build()

                    client.newCall(request).execute().use { response ->
                        val responseBody = response.body?.string()
                        if (response.isSuccessful && responseBody != null) {
                            val rpcResponse = JSONObject(responseBody)

                            // 3. 获取 result 部分
                            // 如果交易没出块，result 是 null (JSONObject.NULL)
                            val result = rpcResponse.opt("result")

                            // 4. 返回给前端 JS
                            if (result == null || result == JSONObject.NULL) {
                                // 必须返回 null 字符串，DApp 会继续轮询
                                sendToJs(id, "null")
                            } else {
                                // 返回收据对象字符串，例如 {"status":"0x1", "blockNumber":"0x..."}
                                sendToJs(id, result.toString())
                            }
                        } else {
                            sendToJsError(id, "RPC Node Error")
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    sendToJsError(id, e.message ?: "Unknown Error")
                }
            }
        }

        private val client = OkHttpClient()
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

        /**
         * 转发只读请求到 RPC 节点
         * @param id JS 传过来的随机字符串 ID
         * @param method RPC 方法名 (eth_call, eth_getBalance 等)
         * @param paramsString JS 传过来的 params 数组字符串 (例如 "[{...}, \"latest\"]")
         */
        override fun handleReadRpcCall(id: String, method: String, paramsString: String) {
            // 1. 构造符合 JSON-RPC 2.0 规范的请求体
            val jsonRequestBody = """
                {
                    "jsonrpc": "2.0",
                    "id": "$id",
                    "method": "$method",
                    "params": $paramsString
                }
            """.trimIndent()

            val request = Request.Builder()
                .url(GoWallet.getWeb3UrlL(chainId))
                .post(jsonRequestBody.toRequestBody(JSON_TYPE))
                .build()

            // 2. 发送异步请求
            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    // 网络错误回调给 JS
                    sendErrorToJs(id, -32000, "Network error: ${e.message}")
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        if (!response.isSuccessful) {
                            sendErrorToJs(id, response.code, "RPC Node error: ${response.message}")
                            return
                        }

                        val responseBody = response.body?.string()
                        if (responseBody != null) {
                            try {
                                val jsonResponse = JSONObject(responseBody)

                                // 从 RPC 响应中提取 result 或 error
                                if (jsonResponse.has("result")) {
                                    val result = jsonResponse.get("result")
                                    // 将结果传回 JS。如果是字符串要加引号，如果是对象/数组直接传
                                    val resultString =
                                        if (result is String) "\"$result\"" else result.toString()
                                    sendToJs(id, resultString)
                                } else if (jsonResponse.has("error")) {
                                    val error = jsonResponse.getJSONObject("error")
                                    //记录是哪个只读方法出错，便于排查DApp兼容问题
                                    Timber.d("read rpc error: $method -> ${error.getString("message")}")
                                    sendErrorToJs(
                                        id,
                                        error.getInt("code"),
                                        error.getString("message")
                                    )
                                }
                            } catch (e: Exception) {
                                sendErrorToJs(id, -32603, "Internal JSON parse error")
                            }
                        }
                    }
                }
            })
        }

        //链名称（domain中可能是10进制或16进制）
        private fun getSChainName(id: String): String {
            return when (id) {
                "1", "0x1" -> "Ethereum"
                "56", "0x38" -> "BNB Smart Chain"
                "2999", "0xbb7" -> "BTY Chain"
                else -> id
            }
        }
    }

    private fun performSwitch(id: String, newDecimalId: String, newHexId: String) {
        // 1. 更新Android本地链状态，确保后续逻辑读取到新链
        chainId = newDecimalId.toLong()
        nodeUrl = GoWallet.getWeb3UrlL(chainId)
        chainName = GoWallet.CHAIN_ID_MAPS_L[chainId]
        val addrChain = GoWallet.CHAIN_ID_MAPS_ADDR[chainId]
        val addr = addrChain?.let { GoWallet.getChain(it)?.address }
        addr?.let {
            currentAddress = it
            address = Address(it)
        }
        web3ViewClient.jsInjectorClient.chainId = chainId
        web3ViewClient.jsInjectorClient.rpcUrl = nodeUrl
        web3ViewClient.jsInjectorClient.walletAddress = address

        binding.webDapp.post {
            // 2. 先更新 Provider 内部属性（同步操作），防止 DApp 在收到回调后立刻读取到旧属性
            binding.webDapp.evaluateJavascript(
                """
                if (window.ethereum) {
                    window.ethereum.chainId = '$newHexId';
                    window.ethereum.networkVersion = '$newDecimalId';
                    console.log('[Provider] Internal state updated to: $newHexId');
                }
                """.trimIndent(), null
            )

            // 3. 【核心】回复 DApp 发起的 switch 请求 (Resolve Promise)
            // 注意：这里的 null 不要加引号，确保 JS 接收到的是 null 对象
            binding.webDapp.evaluateJavascript(
                "window.ethereum._onResponse('$id', null, null);", null
            )

            // 4. 【广播】触发标准事件通知 DApp（异步通知）
            binding.webDapp.evaluateJavascript(
                "window.ethereum.emit('chainChanged', '$newHexId');", null
            )
            binding.webDapp.evaluateJavascript(
                "window.ethereum.emit('networkChanged', '$newDecimalId');", null
            )
        }
    }


    private fun showBottomDialog() {
        val bottomDialog = AlertDialog.Builder(this).create()
        val bottomBinding = DialogDappBottomBinding.inflate(layoutInflater)
        bottomBinding.tvSwitchAccount.setOnClickListener {
            try {
                bottomDialog.dismiss()
                val wallets = LitePal.where("type = ?", "${PWallet.TYPE_NOMAL}").find<PWallet>(true)
                val cName = if (chainName == "BTY") "ETH" else chainName
                val walletsDialog = AlertDialog.Builder(this).create()
                val walletsBinding = DialogDappWalletsBinding.inflate(layoutInflater)
                walletsDialog.setView(walletsBinding.root)
                walletsBinding.rvList.layoutManager = LinearLayoutManager(this)
                val adapter =
                    object : CommonAdapter<PWallet>(this, R.layout.item_dapp_wallet, wallets) {
                        override fun convert(holder: ViewHolder, t: PWallet, position: Int) {
                            val coin = t.coinList.find { it.name == cName }
                            holder.setVisible(
                                R.id.tv_current_wallet,
                                currentAddress == "${coin?.address}"
                            )
                            holder.setText(R.id.tv_wallet_name, t.name)
                            holder.setText(R.id.tv_address, "${coin?.address}")
                        }

                    }
                walletsBinding.rvList.adapter = adapter
                walletsBinding.rvList.setOnItemClickListener { viewHolder, i ->
                    val coin = wallets[i].coinList.find { it.name == cName }
                    coin?.let {
                        currentAddress = it.address
                        address = Address(currentAddress)
                        setupWeb3(chainId, nodeUrl, address)
                        binding.webDapp.reload()
                        MyWallet.setId(wallets[i].id)
                        walletsDialog.dismiss()
                    }

                }
                configWindow(walletsDialog)
                walletsDialog.show()
            } catch (e: Exception) {
                e.printStackTrace()
            }


        }
        bottomBinding.tvRefresh.setOnClickListener {
            binding.webDapp.reload()
            bottomDialog.dismiss()
        }
        bottomBinding.tvBrowserOpen.setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW)
            intent.addCategory(Intent.CATEGORY_BROWSABLE)
            intent.data = Uri.parse(url)
            startActivity(intent)
            bottomDialog.dismiss()
        }
        bottomBinding.tvCopyUrl.setOnClickListener {
            ClipboardUtils.clip(this, url)
            bottomDialog.dismiss()
        }
        bottomBinding.tvLike.setOnClickListener {
            val localList = mAppList.filter { it.app_url == url }
            if (localList.isEmpty()) {
                val appBean = ExploreBean.AppsBean()
                appBean.name = name ?: urlTitle
                appBean.icon = icon
                appBean.app_url = url
                appBean.style = 2
                mAppList.add(appBean)
                val urls = Gson().toJson(mAppList)
                PreferencesUtils.putString(this, COLLECT_URL_KEY, urls)
            }
            toast(getString(R.string.collect_suc_str))
            bottomDialog.dismiss()
        }
        bottomBinding.tvExit.setOnClickListener {
            bottomDialog.dismiss()
            finish()
        }
        configWindow(bottomDialog)
        bottomDialog.setView(bottomBinding.root)
        bottomDialog.show()
    }


    //--------------------------test--------------------------
    private val MESSAGE_PREFIX: String = "\u0019Ethereum Signed Message:\n"
    private fun getEthereumMessagePrefix(messageLength: Int): ByteArray {
        val pre = "$MESSAGE_PREFIX${messageLength}"
        return pre.toByteArray()
    }

    private fun getEthereumMessage(message: String): ByteArray {
        val encodedMessage: ByteArray = message.toByteArray()
        val prefix: ByteArray = getEthereumMessagePrefix(encodedMessage.size)
        val result = ByteArray(prefix.size + encodedMessage.size)
        System.arraycopy(prefix, 0, result, 0, prefix.size)
        System.arraycopy(encodedMessage, 0, result, prefix.size, encodedMessage.size)
        return result
    }
}