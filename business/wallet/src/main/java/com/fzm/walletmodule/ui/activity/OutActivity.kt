package com.fzm.walletmodule.ui.activity


import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.View.OnFocusChangeListener
import android.widget.ImageView
import android.widget.RelativeLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.alibaba.android.arouter.facade.annotation.Autowired
import com.alibaba.android.arouter.facade.annotation.Route
import com.alibaba.android.arouter.launcher.ARouter
import com.alibaba.fastjson.JSON
import com.fzm.wallet.sdk.IPConfig
import com.fzm.wallet.sdk.IPConfig.Companion.BTY_FEE
import com.fzm.wallet.sdk.IPConfig.Companion.PARA
import com.fzm.wallet.sdk.IPConfig.Companion.RWA
import com.fzm.wallet.sdk.IPConfig.Companion.YBF_TOKEN_FEE
import com.fzm.wallet.sdk.RouterPath
import com.fzm.wallet.sdk.base.FEE_CUSTOM_POSITION
import com.fzm.wallet.sdk.base.LIVE_KEY_FEE
import com.fzm.wallet.sdk.base.LIVE_KEY_SCAN
import com.fzm.wallet.sdk.bean.Miner
import com.fzm.wallet.sdk.bean.StringResult
import com.fzm.wallet.sdk.databinding.DialogPwdBinding
import com.fzm.wallet.sdk.db.entity.Coin
import com.fzm.wallet.sdk.db.entity.PWallet
import com.fzm.wallet.sdk.ext.toPlainStr
import com.fzm.wallet.sdk.ext.toastError
import com.fzm.wallet.sdk.net.walletQualifier
import com.fzm.wallet.sdk.repo.WalletRepository
import com.fzm.wallet.sdk.utils.AESForPayUtil
import com.fzm.wallet.sdk.utils.AddressCheckUtils
import com.fzm.wallet.sdk.utils.GoWallet
import com.fzm.wallet.sdk.utils.GoWallet.Companion.LOW
import com.fzm.wallet.sdk.utils.GoWallet.Companion.LOW_GAS_PRICE
import com.fzm.wallet.sdk.utils.ListUtils
import com.fzm.wallet.sdk.utils.MMkvUtil
import com.fzm.wallet.sdk.utils.RegularUtils
import com.fzm.walletmodule.R
import com.fzm.walletmodule.base.Constants
import com.fzm.walletmodule.bean.DGear
import com.fzm.walletmodule.databinding.ActivityOutBinding
import com.fzm.walletmodule.databinding.DialogWalletsBinding
import com.fzm.walletmodule.ui.base.BaseActivity
import com.fzm.walletmodule.ui.widget.RemarksTipsDialogView
import com.fzm.walletmodule.ui.widget.configWindow
import com.fzm.walletmodule.utils.AppUtils
import com.fzm.walletmodule.utils.ClickUtils
import com.fzm.walletmodule.utils.FingerManager
import com.fzm.walletmodule.utils.ToastUtils
import com.fzm.walletmodule.vm.OutViewModel
import com.fzm.walletmodule.vm.WalletViewModel
import com.google.gson.Gson
import com.jeremyliao.liveeventbus.LiveEventBus
import com.tencent.soter.wrapper.SoterWrapperApi
import com.tencent.soter.wrapper.wrap_callback.SoterProcessAuthenticationResult
import com.zhy.adapter.recyclerview.CommonAdapter
import com.zhy.adapter.recyclerview.MultiItemTypeAdapter
import com.zhy.adapter.recyclerview.base.ViewHolder
import kotlinx.android.synthetic.main.activity_out.et_note
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.anko.backgroundResource
import org.jetbrains.anko.imageResource
import org.jetbrains.anko.toast
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.litepal.LitePal
import org.litepal.LitePal.where
import org.litepal.extension.find
import org.litepal.extension.findAll
import org.web3j.protocol.Web3j
import org.web3j.protocol.http.HttpService
import walletapi.GsendTx
import walletapi.WalletRecover
import walletapi.Walletapi
import java.math.BigInteger
import java.math.RoundingMode
import java.text.DecimalFormat
import kotlin.math.pow

//原BTY,BTC和ETH格式的BTY，查余额，账单，构造签名发送都是 "BTY",BNB的BTY是"BNB"
//原YCC查余额，账单，构造签名发送都是"ETH",BTC和ETH格式的YCC，查余额，账单，构造签名发送都是 "YCC",BNB的YCC是"BNB"
@Route(path = RouterPath.WALLET_OUT)
class OutActivity : BaseActivity() {
    private var mSelectedId: Long = 0
    protected val gson by lazy { Gson() }
    private var toAddress: String = ""
    private lateinit var privkey: String
    private val outViewModel by viewModel<OutViewModel>(walletQualifier)
    private val walletViewModel by viewModel<WalletViewModel>(walletQualifier)
    private val walletRepository: WalletRepository by inject(walletQualifier)
    private val binding by lazy { ActivityOutBinding.inflate(layoutInflater) }
    private val loading by lazy {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_loading, null)
        return@lazy AlertDialog.Builder(this).setView(view).create().apply {
            window?.setBackgroundDrawableResource(android.R.color.transparent)
        }
    }

    @JvmField
    @Autowired
    var coin: Coin? = null

    @JvmField
    @Autowired(name = RouterPath.PARAM_ADDRESS)
    var address: String? = null

    //主链余额
    var chainBalance: Double = 0.0
    private var oldName = ""
    private var oldChain = ""
    private lateinit var coinToken: GoWallet.Companion.CoinToken

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        ARouter.getInstance().inject(this)
        initObserver()
        initView()
        initData()
        initListener()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val address = intent.getStringExtra(RouterPath.PARAM_ADDRESS)
        binding.etToAddress.setText(address)
    }

    override fun initObserver() {
        super.initObserver()
    }


    override fun initView() {
        coin?.let {
            oldName = it.name
            oldChain = it.chain
            it.oldName = oldName
            title = "${it.uiName}(${it.nickname})${getString(R.string.home_transfer)}"
            binding.tvBalance.text = "${it.balance} ${it.uiName}"
            coinToken = it.newChain
            //危险操作，此页面不可对coin进行数据库修改，不然chain和name也会被修改
            it.chain = coinToken.cointype
            it.name = coinToken.tokenSymbol
            //替换好主链后再去查询主链余额，此操作只为判断矿工费使用,加个地址以判断不同主链,再测试下其他币种
            lifecycleScope.launch(Dispatchers.IO) {
                val chainBeans = where(
                    "name = ? and pwallet_id = ? and address = ?",
                    it.chain,
                    java.lang.String.valueOf(it.getpWallet().id),
                    it.address
                ).find<Coin>()
                withContext(Dispatchers.Main) {
                    if (!ListUtils.isEmpty(chainBeans)) {
                        chainBalance = chainBeans[0].balance.toDouble()
                    }
                }
            }

            binding.tvWalletName.text = it.getpWallet().name
            if ("TRX" == it.chain) {
                binding.llOutMiner.visibility = View.GONE
            }

            if (!address.isNullOrEmpty()) {
                binding.etToAddress.setText(address)
            }


            binding.etToAddress.onFocusChangeListener =
                OnFocusChangeListener { v, hasFocus ->
                    if (!hasFocus) {
                        val etText = binding.etToAddress.text.toString()
                        val input = AppUtils.removeWhiteSpace(etText)
                        if (input.isNotEmpty()) {
                            binding.llHistory.visibility = View.VISIBLE
                            lifecycleScope.launch(Dispatchers.IO) {
                                val countResult = walletRepository.queryTxHistoryCount(
                                    it.chain,
                                    it.name,
                                    it.address,
                                    input
                                )
                                withContext(Dispatchers.Main) {
                                    if (countResult.isSucceed()) {
                                        countResult.data()?.let { count ->
                                            val historyCount = count.toInt()
                                            binding.tvOutDetail.visibility =
                                                if (historyCount > 0) View.VISIBLE else View.GONE
                                            binding.tvOutNum.text =
                                                "${getString(R.string.transferred_str)}$historyCount ${
                                                    getString(R.string.num_str)
                                                }"
                                            binding.tvOutNum.setTextColor(
                                                if (historyCount == 0) Color.RED else ContextCompat.getColor(
                                                    this@OutActivity,
                                                    R.color.color37
                                                )
                                            )
                                        }
                                    } else {
                                        toast(countResult.error())
                                    }
                                }
                            }

                            // DNS
                            handleDNS(input)

                            binding.tvOutDetail.setOnClickListener {
                                ARouter.getInstance().build(RouterPath.WALLET_HISTORY)
                                    .withSerializable(RouterPath.PARAM_COIN, coin)
                                    .withString(RouterPath.PARAM_ADDRESS, input)
                                    .navigation()
                            }
                        }


                    }
                }
        }
    }

    private fun handleDNS(input: String) {
        if (input.contains(".") && oldName in listOf("BTY", "BTC", "ETH", "TRX", "BNB")) {
            getAddressByDns(input)
        } else {
            getDnsByAddress(input)
        }
    }

    //通过地址查询域名为反向解析kind=1，只有地址类型才支持
    private fun getDnsByAddress(address: String) {
        walletViewModel.getDNSResolve(key = address, kind = 1)

    }

    //通过域名查询地址为正向解析kind=0，类型不重要
    private fun getAddressByDns(dns: String) {
        val newDNS = getDNS(dns)
        if (newDNS.isEmpty()) {
            toast(getString(R.string.home_receipt_address_is_illegal))
            return
        }
        walletViewModel.getDNSResolve(key = newDNS, kind = 0)
    }

    private fun getDNS(dns: String): String {
        val count = dns.count { it == '.' }
        //至少要有一个.
        if (count >= 2) {
            return dns
        } else if (count == 1) {
            return "${oldName.lowercase()}.$dns"
        }
        return ""
    }

    private var min = 0
    private var fee = 0.0
    override fun initData() {
        walletViewModel.getDNSResolve.observe(this, Observer {
            if (it.isSucceed()) {
                it.data()?.let { list ->
                    showDnsList(list)
                }
            }
        })
        outViewModel.getMiner.observe(this, Observer {
            dismiss()
            if (it.isSucceed()) {
                it.data()?.let { miner: Miner ->
                    val max = miner.high.toDouble().times(100000000).toInt()
                    min = miner.low.toDouble().times(100000000).toInt()
                    val maxValue = max.minus(min)
                    binding.seekbarFee.max = maxValue
                    binding.seekbarFee.progress = maxValue.div(2)

                }
            } else {
                toastError(it.error())
            }
        })

        outViewModel.createByContract.observe(this, Observer {
            if (it.isSucceed()) {
                val createResult = it.data()
                val createJson = gson.toJson(createResult)
                coin?.let {

//                    val gasPrice = Convert.toWei("20", Convert.Unit.GWEI).toBigInteger()
//                    val gasLimit = BigInteger.valueOf(21000)
//                    val value = Convert.toWei(money, Convert.Unit.ETHER).toBigInteger()
//
//                    val rawTransaction = RawTransaction.createEtherTransaction(
//                        createResult!!.nonce.toBigInteger(), gasPrice, gasLimit, toAddress, value
//                    )
//
//                    val credentials = Credentials.create(privkey)
//                    val signedMessage = TransactionEncoder.signMessage(rawTransaction, 12999, credentials)
//                    val hexValue = Numeric.toHexString(signedMessage)

                    //sendTrans("CCC",hexValue,it.name)
                    signAndSends(oldChain, it.name, createJson, PARA, 5188)
                }

            }
        })
        if (oldName == RWA) {
            binding.seekbarFee.visibility = View.GONE
            binding.llVMiner.visibility = View.GONE
            binding.llSetFee.visibility = View.GONE
            binding.tvFee.text = "0.001 $PARA"
        } else {
            if (coinToken.proxy) {
                binding.seekbarFee.visibility = View.GONE
                binding.llVMiner.visibility = View.GONE
                binding.llSetFee.visibility = View.GONE
                binding.tvFee.text =
                    "${if (coin?.platform == IPConfig.YBF_CHAIN) YBF_TOKEN_FEE else BTY_FEE} $oldName"
            } else {
                if (customChain()) {
                    binding.seekbarFee.visibility = View.GONE
                    binding.llVMiner.visibility = View.GONE
                    initFee()
                } else {
                    binding.llSetFee.visibility = View.GONE
                    //val minerChain = if (coin?.chain == "ETH" && coin?.name != "ETH") "ETHTOKEN" else coin?.chain
                    outViewModel.getMiner(coin?.chain!!)
                }
            }
        }


        binding.seekbarFee.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value: Double = progress.plus(min).div(100000000.00000000)
                //val rmb = eth.rmb.times(value)
                val format = DecimalFormat("0.########")
                //未保留小数的舍弃规则，RoundingMode.FLOOR表示直接舍弃。
                format.roundingMode = RoundingMode.FLOOR
                val formatValue = format.format(value)


                fee = value
                binding.tvFee.text = "$formatValue ${coin?.chain}"

            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
            }

        })

        //扫一扫
        LiveEventBus.get<String>(LIVE_KEY_SCAN).observe(this, Observer { scan ->
            handleDNS(scan)
            binding.etToAddress.setText(scan)
        })
    }


    private fun showDnsList(list: List<String>) {
        try {
            if (list.isNotEmpty()) {
                binding.rvDnsList.visibility = View.VISIBLE
                binding.rvDnsList.layoutManager = LinearLayoutManager(this)
                val dnsAdapter = object : CommonAdapter<String>(this, R.layout.item_text, list) {
                    override fun convert(
                        holder: ViewHolder, t: String, position: Int
                    ) {
                        holder.setText(R.id.tv_text, t)

                    }

                }
                binding.rvDnsList.adapter = dnsAdapter
                dnsAdapter.setOnItemClickListener(object :
                    MultiItemTypeAdapter.OnItemClickListener {
                    override fun onItemClick(
                        view: View, viewHolder: RecyclerView.ViewHolder, position: Int
                    ) {
                        val item = list[position]
                        binding.etToAddress.setText(item)
                        binding.etToAddress.requestFocus()
                        binding.etToAddress.setSelection(item.length)
                    }

                    override fun onItemLongClick(
                        view: View, viewHolder: RecyclerView.ViewHolder, position: Int
                    ): Boolean {
                        return false
                    }

                })
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }


    override fun initListener() {
        binding.ivChainTitle.setOnClickListener {
            if (ClickUtils.isFastDoubleClick()) {
                return@setOnClickListener
            }
            RemarksTipsDialogView(this, false)
        }

        binding.ivContact.setOnClickListener {
            coin?.let {
                ARouter.getInstance().build(RouterPath.WALLET_CONTACTS)
                    .withSerializable(RouterPath.PARAM_COIN, coin).navigation()
            }

        }
        binding.ivScan.setOnClickListener {
            if (ClickUtils.isFastDoubleClick()) {
                return@setOnClickListener
            }
            ARouter.getInstance().build(RouterPath.WALLET_CAPTURE).navigation()
        }
        binding.btnOut.setOnClickListener {
            if (ClickUtils.isFastDoubleClick()) {
                return@setOnClickListener
            }
            val ctAddress = binding.etToAddress.text.toString()
            toAddress = AppUtils.removeWhiteSpace(ctAddress)
            val money = binding.etMoney.text.toString()
            if (!checkAddressAndMoney(toAddress, money)) {
                return@setOnClickListener
            }

            coin?.let {
                try {
                    val decValue = MMkvUtil.decodeString("value${it.netId}")
                    if (decValue.isNotEmpty()) {
                        val decValues = decValue.split(",")
                        if (decValues[0] == toAddress && decValues[1] == money) {
                            if (!gotoNext) {
                                showTipDialog(getString(R.string.out_tip1))
                                return@setOnClickListener
                            }

                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }




            if (customChain()) {
                if (fee > 0.1) {
                    toast(getString(R.string.tip_fee_high))
                    return@setOnClickListener
                }
                if (!::cGasPrice.isInitialized || !::cGas.isInitialized) {
                    toast(getString(R.string.tip_init_fee))
                    return@setOnClickListener
                }
            }

            if (!checkFee(money)) {
                return@setOnClickListener
            }

            if (RegularUtils.isAddress(toAddress)) {
                showPayDialog()
            } else {
                loading.show()
                lifecycleScope.launch(Dispatchers.IO) {
                    val newDNS = getDNS(toAddress)
                    if (newDNS.isEmpty()) {
                        toast(getString(R.string.home_receipt_address_is_illegal))
                        return@launch
                    }
                    val dnsRep = walletRepository.getDNSResolve(1, newDNS, 0)
                    withContext(Dispatchers.Main) {
                        if (dnsRep.isSucceed()) {
                            dnsRep.data()?.let { list ->
                                if (list.isNotEmpty()) {
                                    showDnsList(list)
                                    loading.dismiss()
                                    toAddress = list[0]
                                    if (RegularUtils.isAddress(toAddress)) {
                                        showPayDialog()
                                    } else {
                                        ToastUtils.show(
                                            this@OutActivity,
                                            getString(R.string.home_receipt_address_is_illegal)
                                        )
                                    }
                                }
                            }
                        }
                    }

                }
            }


        }


        //自定义矿工费
        binding.llSetFee.setOnClickListener {
            gotoSetFee()
        }
        binding.tvWcFee.setOnClickListener {
            gotoSetFee()
        }

        binding.ivWallets.setOnClickListener {
            try {
                val wallets = LitePal.findAll<PWallet>(true)
                val netId = coin?.netId
                val walletsDialog = AlertDialog.Builder(this).create()
                val walletsBinding = DialogWalletsBinding.inflate(layoutInflater)
                walletsDialog.setView(walletsBinding.root)
                walletsBinding.rvList.layoutManager = LinearLayoutManager(this)
                val fWallets = wallets.filter { wa ->
                    wa.coinList.find { it.netId == netId } != null
                }


                val adapter =
                    object : CommonAdapter<PWallet>(this, R.layout.item_wallet, fWallets) {
                        override fun convert(holder: ViewHolder, t: PWallet, position: Int) {
                            val coin = t.coinList.find { it.netId == netId }
                            holder.setText(R.id.tv_wallet_name, t.name)
                            val address =
                                if (coin == null) getString(R.string.current_coin_noadd) else coin.address
                            holder.setText(R.id.tv_address, address)

                            val ivWalletType = holder.getView<ImageView>(R.id.iv_wallet_type)
                            val tvWalletType = holder.getView<TextView>(R.id.tv_wallet_type)
                            val tvCurrentWallet = holder.getView<TextView>(R.id.tv_current_wallet)
                            val rlWallet = holder.getView<RelativeLayout>(R.id.rl_wallet)


                            tvCurrentWallet.visibility =
                                if (t.id == mSelectedId) View.VISIBLE else View.GONE

                            when (t.type) {
                                PWallet.TYPE_NOMAL -> {
                                    tvWalletType.text = getString(R.string.wallet_mnem)
                                    ivWalletType.imageResource = R.mipmap.my_wallet_coins
                                    rlWallet.backgroundResource = R.mipmap.my_wallet_bg_black
                                }

                                PWallet.TYPE_PRI_KEY -> {
                                    tvWalletType.text = getString(R.string.wallet_priv)
                                    val chain = t.coinList[0].chain
                                    ivWalletType.imageResource = Constants.getWalletIcon(chain)
                                    rlWallet.backgroundResource = Constants.getWalletBg(chain)
                                }

                                PWallet.TYPE_ADDR_KEY -> {
                                    tvWalletType.text = getString(R.string.my_wallets_chose2)
                                    val chain = t.coinList[0].chain
                                    ivWalletType.imageResource = Constants.getWalletIcon(chain)
                                    rlWallet.backgroundResource = Constants.getWalletBg(chain)
                                }

                                PWallet.TYPE_RECOVER -> {
                                    tvWalletType.text = getString(R.string.wallet_recover)
                                    ivWalletType.visibility = View.GONE
                                    rlWallet.backgroundResource = R.mipmap.my_wallet_bg_recover
                                }

                                else -> {}
                            }
                        }

                    }
                walletsBinding.rvList.adapter = adapter
                walletsBinding.rvList.setOnItemClickListener { viewHolder, i ->
                    try {
                        val coin = fWallets[i].coinList.find { it.netId == netId }
                        coin?.let {
                            mSelectedId = fWallets[i].id
                            binding.etToAddress.setText(it.address)
                            walletsDialog.dismiss()
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                configWindow(walletsDialog)
                walletsDialog.show()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

    }


    private fun checkFee(money: String): Boolean {
        coin?.let {
            val inputMoney = money.toDouble()
            val dBalance = it.balance.toDouble()

            if (it.chain == it.name) {
                if (inputMoney + fee > dBalance) {
                    toast(getString(R.string.home_balance_insufficient))
                    return false
                }
            } else {
                if (inputMoney > dBalance) {
                    toast(getString(R.string.home_balance_insufficient))
                    return false
                } else if (fee > chainBalance) {
                    toast(getString(R.string.fee_not_enough))
                    return false
                }
            }
        }

        return true
    }


    private fun showPayDialog() {
        if (coin?.getpWallet()?.fingerState == PWallet.OPEN) {
            showFingerPay()
        } else {
            showPwdDialog()
        }
    }


    private fun showFingerPay() {
        val fm = FingerManager()
        fm.setOnPasswordListener(object : FingerManager.UserPasswordListener {
            override fun onPassword() {
                showPwdDialog()
            }

        })
        val authParam = fm.getAuthParam(this)
        SoterWrapperApi.requestAuthorizeAndSign({ result ->
            if (result.isSuccess) {
                coin?.getpWallet()?.let {
                    val fid = result.extData.fid
                    val password = AESForPayUtil.decrypt(fid, it.fingerPassword)
                    // [SECURITY] 指纹解出的密码必须与钱包密码一致，否则会拿错误密码去解助记词/私钥
                    if (password == null || !GoWallet.checkPasswd(password, it.password)) {
                        toast(getString(R.string.veriry_finger_opened))
                    } else {
                        toast(getString(R.string.verify_suc))
                        if (!loading.isShowing) {
                            loading.show()
                        }
                        lifecycleScope.launch(Dispatchers.IO) {
                            sendTrans(password)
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
            toast(getString(R.string.finger_only_tip))
        } else {
            toast(result.errMsg)
        }
    }

    private var addressId = 0
    private fun showPwdDialog() {
        if (!AddressCheckUtils.check(coin?.chain, toAddress)) {
            ToastUtils.show(this, getString(R.string.home_receipt_address_is_illegal))
            return
        }
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_pwd, null)
        val dialog = AlertDialog.Builder(this).setView(view).create().apply {
            window?.setBackgroundDrawableResource(android.R.color.transparent)
            show()
        }
        val bindingDialog = DialogPwdBinding.bind(view)
        bindingDialog.ivClose.setOnClickListener {
            dialog.dismiss()
        }
        bindingDialog.btnOk.setOnClickListener {
            val password = bindingDialog.etInput.text.toString()
            if (password.isEmpty()) {
                toast(getString(R.string.my_wallet_password_tips))
                return@setOnClickListener
            }
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    coin?.let {
                        withContext(Dispatchers.Main) {
                            loading.show()
                        }
                        val check = GoWallet.checkPasswd(password, it.getpWallet().password)
                        if (!check) {
                            withContext(Dispatchers.Main) {
                                toast(getString(R.string.pwd_fail_str))
                                loading.dismiss()
                            }
                            return@let
                        }
                        withContext(Dispatchers.Main) {
                            dialog.dismiss()
                            if (!loading.isShowing) {
                                loading.show()
                            }

                        }
                        sendTrans(password)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    private var money = "0.0"
    private suspend fun sendTrans(password: String) {
        coin?.let {
            money = binding.etMoney.text.toString()
            when (it.getpWallet().type) {
                PWallet.TYPE_NOMAL -> {
                    val bPassword = GoWallet.encPasswd(password)!!
                    val mnem: String = GoWallet.decMenm(bPassword, it.getpWallet().mnem)
                    configNomalWallet(it, mnem)


                    if (oldName == RWA) {
                        outViewModel.createByContract(
                            PARA,
                            "",
                            it.address,
                            toAddress,
                            money.toDouble(),
                            0.001,
                            it.contract_address
                        )

                    } else {
                        //如果需要代扣
                        if (coinToken.proxy) {
                            toPara(it, money)
                        } else {
                            handleTransactions(toAddress, money)
                        }

                    }

                }

                PWallet.TYPE_PRI_KEY -> {
                    configPrikeyWallet(it)
                    privkey = it.getPrivkey(password)
                    //如果需要代扣
                    if (coinToken.proxy) {
                        toPara(it, money)
                    } else {
                        handleTransactions(toAddress, money)
                    }
                }

                PWallet.TYPE_RECOVER -> {
                    configPrikeyWallet(it)
                    privkey = it.getPrivkey(password)
                    //找回钱包发送交易
                    doRecover(toAddress, money)
                }
            }
        }


    }

    private fun toPara(it: Coin, money: String) {
        val gsendTx = GsendTx().apply {
            feepriv = privkey
            to = toAddress
            tokenSymbol = it.name
            execer = coinToken.exer
            amount = money.toDouble()
            txpriv = privkey
            //消耗的BTY
            fee = BTY_FEE
            //扣的手续费接收地址
            //tokenFeeAddr = YBF_FEE_ADDR
            //扣多少手续费
            //tokenFee = if (it.platform == IPConfig.YBF_CHAIN) YBF_TOKEN_FEE else TOKEN_FEE
            coinsForFee = false

            //feeAddressID是收比特元的手续费地址格式，txAddressID是当前用户地址格式
            feeAddressID = if (it.address.startsWith("0x")) 2 else 0
            txAddressID = if (it.address.startsWith("0x")) 2 else 0
        }
        val gsendTxResp = Walletapi.coinsTxGroup(gsendTx)
        GoWallet.sendTran(it.chain, gsendTxResp.signedTx, it.name)
        val sendTx = gsendTxResp.txId
        runOnUiThread {
            loading.dismiss()
            ToastUtils.show(
                this@OutActivity, R.string.home_transfer_currency_success
            )
            finish()
        }
    }
//    private fun toPara(it: Coin, money: String) {
//        val gsendTx = GsendTx().apply {
//            feepriv = if (it.platform == IPConfig.YBF_CHAIN) YBF_BTY_PR else BTY_PR
//            to = toAddress
//            tokenSymbol = it.name
//            //execer = coinToken.exer
//            execer = "user.p.chatprochain2test.coins"
//            amount = money.toDouble()
//            txpriv = privkey
//            //消耗的BTY
//            fee = BTY_FEE
//            //扣的手续费接收地址
//            tokenFeeAddr = YBF_FEE_ADDR
//            //扣多少手续费
//            tokenFee = if (it.platform == IPConfig.YBF_CHAIN) YBF_TOKEN_FEE else TOKEN_FEE
//            if (it.treaty == "1") {
//                coinsForFee = false
//                tokenFeeSymbol = oldName
//            } else if (it.treaty == "2") {
//                coinsForFee = true
//            }
//
//            val feeAddr = GoWallet.privToAddr("BTY",feepriv)
//            //feeAddressID是收比特元的手续费地址格式，txAddressID是当前用户地址格式
//            feeAddressID = if (feeAddr!!.startsWith("0x")) 2 else 0
//            txAddressID = if (it.address.startsWith("0x")) 2 else 0
//        }
//        val gsendTxResp = Walletapi.coinsTxGroup(gsendTx)
//        GoWallet.sendTran("CCC", gsendTxResp.signedTx, "")
//        val sendTx = gsendTxResp.txId
//        runOnUiThread {
//            loading.dismiss()
//            ToastUtils.show(
//                this@OutActivity, R.string.home_transfer_currency_success
//            )
//            finish()
//        }
//    }

    private fun configNomalWallet(coin: Coin, mnem: String) {
        if ("YCC" == coin.chain || "BTY" == coin.chain || "HXC" == coin.chain) {
            if ("ethereum" == coin.platform || "yhchain" == coin.platform || RWA == oldName) {
                addressId = 2
                privkey = coin.getPrivkey("ETH", mnem)
            } else if ("btc" == coin.platform) {
                privkey = coin.getPrivkey("BTC", mnem)
                addressId = 0
            } else if ("bty" == coin.platform) {
                privkey = coin.getPrivkey("BTY", mnem)
                addressId = 0
            } else if ("btymain" == coin.platform) {
                privkey = coin.getPrivkey("BNB", mnem)
                addressId = 2
            } else {
                if (coinToken.priCoinType.isNotEmpty()) {
                    privkey = coin.getPrivkey(coinToken.priCoinType, mnem)
                } else {
                    privkey = coin.getPrivkey(coin.chain, mnem)
                }

            }
        } else {
            
            val privChain = if ("BNB" == coin.chain) {
                //同一个钱包里ETH地址和BNB地址相同，说明BNB是用ETH方式派生的（新钱包），需用ETH私钥；否则BNB是用BNB方式派生的（旧钱包），用BNB私钥
                val walletId = java.lang.String.valueOf(coin.getpWallet().id)
                val ethAddress = where("chain = ? and pwallet_id = ?", "ETH", walletId)
                    .find<Coin>().firstOrNull()?.address
                val bnbAddress = where("chain = ? and pwallet_id = ?", "BNB", walletId)
                    .find<Coin>().firstOrNull()?.address
                if (!ethAddress.isNullOrEmpty() && ethAddress == bnbAddress) "ETH" else "BNB"
            } else if ("POL" == coin.chain) {
                "ETH"
            } else {
                coin.chain
            }
            privkey = coin.getPrivkey(privChain, mnem)

        }

    }

    private fun configPrikeyWallet(coin: Coin) {
        if ("YCC" == coin.chain || "BTY" == coin.chain) {
            if ("ethereum" == coin.platform || "yhchain" == coin.platform) {
                addressId = 2
            } else if ("btc" == coin.platform) {
                addressId = 0
            } else if ("bty" == coin.platform) {
                addressId = 0
            } else if ("btymain" == coin.platform) {
                privkey = coin.getPrivkey("BNB")
                addressId = 2
            }
        }
    }

    private suspend fun doRecover(toAddress: String, money: String) {
        coin?.let {
            val tokenSymbol = coinToken.tokenSymbol
            val walletRecoverParam = GoWallet.queryRecover(it.address, it.chain)
            val walletRecover = WalletRecover()
            walletRecover.param = walletRecoverParam
            val createRaw = GoWallet.createTran(
                it.chain, it.address, toAddress, money.toDouble(), fee, "", tokenSymbol
            )
            val strResult = JSON.parseObject(createRaw, StringResult::class.java)
            val createRawResult: String? = strResult.result
            if (!createRawResult.isNullOrEmpty()) {
                val signtx = walletRecover.signRecoverTxWithCtrKey(
                    Walletapi.stringTobyte(createRawResult), privkey
                )
                val sendRawTransaction = GoWallet.sendTran(it.chain, signtx, tokenSymbol)
                withContext(Dispatchers.Main) {
                    loading.dismiss()
                    if (sendRawTransaction.isNullOrEmpty()) {
                        toast(getString(R.string.home_transfer_currency_fails))
                        finish()
                        return@withContext
                    }
                    val result: StringResult? = parseResult(sendRawTransaction)
                    if (result == null) {
                        toast(getString(R.string.out_result_fails))
                        finish()
                        return@withContext
                    }
                    if (!TextUtils.isEmpty(result.error)) {
                        toast(result.error!!)
                        finish()
                        return@withContext
                    }
                    toast(getString(R.string.home_transfer_currency_success))
                    finish()
                }
            }

        }


    }


    private fun handleTransactions(toAddress: String, money: String) {
        coin?.let {
            try {
                val tokensymbol = coinToken.tokenSymbol
                //构造交易
                val createRaw = GoWallet.createTran(
                    it.chain,
                    it.address,
                    toAddress,
                    money.toDouble(),
                    fee,
                    et_note.text.toString(),
                    tokensymbol
                )
                val stringResult = JSON.parseObject(createRaw, StringResult::class.java)
                val createRawResult: String? = stringResult.result
                if (createRawResult.isNullOrEmpty()) {
                    return
                }
                signAndSends(it.chain, tokensymbol, createRawResult, it.chain, -1)

            } catch (e: Exception) {
                e.printStackTrace()
            }
        }


    }

    private fun signAndSends(
        coinType: String,
        tokenSymbol: String,
        createRawResult: String,
        sendChain: String,
        chainId: Int
    ) {
        //签名交易
        val signtx = GoWallet.signTran(
            coinType, Walletapi.stringTobyte(createRawResult), privkey, addressId, chainId
        )
        if (signtx.isNullOrEmpty()) {
            return
        }
        sendTrans(sendChain, signtx, tokenSymbol)
    }

    private fun sendTrans(sendChain: String, signtx: String, tokenSymbol: String) {
        //发送交易
        val sendRawTransaction = GoWallet.sendTran(sendChain, signtx, tokenSymbol)
        runOnUiThread {
            try {
                loading.dismiss()
                if (sendRawTransaction.isNullOrEmpty()) {
                    ToastUtils.show(this, getString(R.string.home_transfer_currency_fails))
                    finish()
                    return@runOnUiThread
                }
                val result: StringResult? = parseResult(sendRawTransaction)
                if (result == null) {
                    ToastUtils.show(this, getString(R.string.out_result_fails))
                    finish()
                    return@runOnUiThread
                }
                if (!TextUtils.isEmpty(result.error)) {
                    if (result.error == "transaction underpriced") {
                        ToastUtils.show(this, getString(R.string.fee_to_low))
                    } else {
                        ToastUtils.show(this, result.error)
                    }
                    finish()
                    return@runOnUiThread
                }
                ToastUtils.show(this, R.string.home_transfer_currency_success)
                MMkvUtil.encode("value${coin?.netId}", "$toAddress,$money")
                finish()
            } catch (e: Exception) {
                toast("$sendRawTransaction:$e")
            }

        }
    }


    private fun parseResult(json: String): StringResult? {
        return if (TextUtils.isEmpty(json)) {
            null
        } else Gson().fromJson(json, StringResult::class.java)
    }

    private fun checkAddressAndMoney(toAddress: String, moneyStr: String): Boolean {
        if (TextUtils.isEmpty(toAddress)) {
            ToastUtils.show(this, R.string.home_please_input_receipt_address)
            return false
        } else if (TextUtils.isEmpty(moneyStr)) {
            ToastUtils.show(this, R.string.home_please_input_amount)
            return false
        } else if (toAddress == coin?.address) {
            ToastUtils.show(this, R.string.home_receipt_send_address_is_same)
            return false
        }/* else if (!RegularUtils.isEnglish(toAddress)) {
            ToastUtils.show(this, R.string.home_receipt_address_is_illegal)
            return false
        } else if (!AddressCheckUtils.check(coin?.chain, toAddress)) {
            ToastUtils.show(this, getString(R.string.home_receipt_address_is_illegal))
            return false
        }*/
        return true
    }


    //-----------------------------------------自定义fee-------------------------------------
    private var chainId: Long? = GoWallet.CHAIN_ID_BNB_L
    private var chainName: String? = ""
    var gasPrice = 0L
    private var feePosition = 2

    //Long类型不可用于lateinit
    private lateinit var origGas: BigInteger
    private lateinit var cGas: BigInteger
    private lateinit var origGasPirce: BigInteger
    private lateinit var cGasPrice: BigInteger
    private fun gotoSetFee() {
        if (::cGasPrice.isInitialized && ::cGas.isInitialized) {
            ARouter.getInstance().build(RouterPath.APP_SETFEE)
                .withInt(RouterPath.PARAM_FEE_POSITION, feePosition)
                .withLong(RouterPath.PARAM_CHAIN_ID, chainId!!)
                .withLong(RouterPath.PARAM_ORIG_GAS, origGas.toLong())
                .withLong(RouterPath.PARAM_GAS, cGas.toLong())
                .withLong(RouterPath.PARAM_ORIG_GAS_PRICE, origGasPirce.toLong())
                .withLong(RouterPath.PARAM_GAS_PRICE, cGasPrice.toLong())
                .navigation()
        } else {
            toast(getString(R.string.tip_init_fee))
        }

    }

    private fun initFeeObserver() {
        LiveEventBus.get<DGear>(LIVE_KEY_FEE).observe(this, Observer { dGear ->
            feePosition = dGear.position
            cGas = dGear.gas
            cGasPrice = dGear.gasPrice
            showGasUI(cGasPrice.toLong(), cGas.toLong(), chainName)
            setLevel(binding.tvLevel)
        })
    }

    private fun initFee() {
        initFeeObserver()
        chainName = coin?.chain
        chainId = GoWallet.CHAIN_MAPS[chainName]
        val gas = GoWallet.GAS_OUT
        setLevel(binding.tvLevel)
        if (chainName == "BTY") {
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    val gasPriceResult = walletRepository.getGasPrice()
                    withContext(Dispatchers.Main) {
                        if (gasPriceResult.isSucceed()) {
                            gasPriceResult.data()?.let {
                                gasPrice = it.substringAfter("0x").toLong(16)
                                origGas = gas.toBigInteger()
                                cGas = gas.toBigInteger()
                                cGasPrice = gasPrice.toBigInteger()
                                origGasPirce = gasPrice.toBigInteger()
                                showGasUI(gasPrice, gas, chainName)
                            }
                        }

                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }

            }
        } else if (chainName == "BNB" || chainName == "ETH") {
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    val web3Url = GoWallet.getWeb3UrlL(chainId)
                    val web3j = Web3j.build(HttpService(web3Url))
                    val gasPriceResult = web3j.ethGasPrice().send()
                    withContext(Dispatchers.Main) {
                        val price = gasPriceResult.gasPrice.toLong()
                        val lowGasPrice = (LOW_GAS_PRICE * LOW).toLong()
                        gasPrice =
                            if (price <= LOW_GAS_PRICE) lowGasPrice else (price * LOW).toLong()
                        origGas = gas.toBigInteger()
                        cGas = gas.toBigInteger()
                        cGasPrice = gasPrice.toBigInteger()
                        origGasPirce = gasPrice.toBigInteger()
                        showGasUI(gasPrice, gas, chainName)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }

            }
        }

    }


    private fun showGasUI(gasPrice: Long, gas: Long, chainName: String?) {
        try {
            val va9 = 10.0.pow(9.0)
            val va18 = 10.0.pow(18.0)
            val newGasPirce = "${gasPrice / va9}".toPlainStr(2)

            val dGas = (gasPrice * gas) / va18
            val newGas = "$dGas".toPlainStr(6)
            binding.tvFee.text = "$newGas $chainName"
            binding.tvWcFee.text = "$newGas $chainName = Gas($gas)*GasPrice($newGasPirce GWEI)"
            fee = newGas.toDouble()

        } catch (e: Exception) {
            e.printStackTrace()
        }

    }

    private fun customChain(): Boolean {
        /*coin?.let {
            if (it.chain == "ETH" || it.chain == "BNB") {
                return true
            }
        }*/
        return false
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


    private var gotoNext = false
    private fun showTipDialog(content: String) {
        val dialog = AlertDialog.Builder(this).create()
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_out_tip, null)
        dialog.setCancelable(false)
        dialog.setView(view)
        val tvContent = view.findViewById<TextView>(R.id.tv_content)
        tvContent.text = content
        val tvOk = view.findViewById<TextView>(R.id.tv_ok)
        configWindow(dialog, Gravity.CENTER)
        tvOk.setOnClickListener {
            dialog.dismiss()
            gotoNext = true
        }
        dialog.show()
    }
}